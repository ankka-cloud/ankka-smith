package smith

import ankka.agent.Json
import com.sun.net.httpserver.{HttpExchange, HttpServer}
import smith.application.Speech

import java.net.{InetSocketAddress, URLDecoder}
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.{Files, Path}
import java.util.concurrent.TimeUnit
import scala.concurrent.duration.DurationInt
import scala.jdk.CollectionConverters.*

/** What a playing left: how the stage exited, and its report. */
final case class Told(exit: Int, report: Json)

/** The stage as people run it, a process of its own, against the service the kit started. */
trait StageProcess extends SmithFixture:

  protected val directory: Path = Files.createTempDirectory("scene")

  // Where a person the stage plays answers their leave.
  private val leaves = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
  leaves.createContext("/give", (asked: HttpExchange) => answerLeave(asked))
  leaves.start()

  /** The meeting the last leave was given for: the smith asks for a leave with its meeting. */
  @volatile protected var lastPlayed = ""
  private var askedFor               = Map.empty[String, String]

  // Not the suite itself, which is held while a test runs.
  private val queue = Object()

  /** Several scenes may be played at once, and the kit has one queue of what was asked for. */
  private def meetingOf(code: String): String = queue.synchronized {
    while !askedFor.contains(code) do
      val asked = testKit.leaves.next()
      askedFor += asked.code -> asked.reference.stripPrefix("meeting ")
    askedFor(code)
  }

  private def answerLeave(asked: HttpExchange): Unit =
    val query = asked.getRequestURI.getRawQuery
      .split('&')
      .map(_.split("=", 2))
      .collect { case Array(name, value) =>
        name -> URLDecoder.decode(value, UTF_8)
      }
      .toMap
    lastPlayed = meetingOf(query("code"))
    give(query("code"), query("as")): Unit
    asked.sendResponseHeaders(204, -1)
    asked.close()

  override def afterAll(): Unit =
    leaves.stop(0)
    super.afterAll()

  /** Plays a scene to its end. It fails when the scene could not be played. */
  protected def plays(
      scene: Path,
      people: Vector[String],
      within: Int = 60,
      more: Vector[String] = Vector.empty,
      env: Map[String, String] = Map.empty
  ): Told =
    val here   = Files.createTempDirectory(directory, "playing")
    val file   = here.resolve("people.yaml")
    val report = here.resolve("report.json")
    val log    = here.resolve("log")
    // JSON is YAML.
    val known = Json.obj(
      "smith"     -> Json.str(s"http://127.0.0.1:$port"),
      "venue-key" -> Json.str(venueKey),
      "kit"       -> Json.str(s"http://127.0.0.1:${leaves.getAddress.getPort}"),
      "people"    -> Json.obj(people.map { name =>
        val token = Json.str(testKit.leaves.personToken(name))
        name -> Json.obj("token" -> token, "leave" -> Json.str("kit"))
      }*)
    )
    Files.writeString(file, known.render): Unit
    val running = Programs.run("stage", "smith-stage", here, log, env)(
      Vector("play", scene.toAbsolutePath.toString, "--people", file.toString) ++
        Vector("--report", report.toString) ++ more*
    )
    try
      assert(running.waitFor(within, TimeUnit.SECONDS), "the stage did not end")
      val exit = running.exitValue
      assert(exit == 0 || exit == 1, s"exit $exit: ${Files.readString(log)}")
      Told(exit, Json.parse(Files.readString(report)).fold(e => fail(e.toString), identity))
    finally running.destroyForcibly(): Unit

/** Scenes played in the stage's own speech venue, several at once if a suite likes. */
trait StageInSpeech extends StageProcess:

  protected def together: Int = 1
  private lazy val hosts      = Vector.fill(together)(s"ws://127.0.0.1:${Programs.freePort()}")
  private lazy val free       = java.util.concurrent.LinkedBlockingQueue[String](hosts.asJava)

  override protected def speech: Speech = Speech(hosts, edgeHold = 4.seconds)

  protected def playsInSpeech(
      scene: Path,
      people: Vector[String],
      within: Int = 60,
      rate: Int = 200
  ): Told =
    val host = free.take()
    val edge = Programs.made("edge", "smith-edge")
    val more = Vector("--venue", "speech", "--rate", s"$rate", "--edge-command", edge.toString)
    val env  = Map("SMITH_SPEECH_VENUES" -> host, "SMITH_SPEECH_VENUE_KEY" -> "a-key")
    try plays(scene, people, within, more, env)
    finally free.put(host)

object StageProcess:

  /** A report without its times, which is what two playings share. */
  def timeless(json: Json): Json = json match
    case Json.Obj(fields) => Json.Obj((fields - "at").map((name, v) => name -> timeless(v)))
    case Json.Arr(items)  => Json.Arr(items.map(timeless))
    case other            => other
