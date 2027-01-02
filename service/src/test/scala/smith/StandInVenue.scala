package smith

import ankka.agent.Json

import java.io.{BufferedReader, InputStream, InputStreamReader}
import java.net.http.{HttpClient, HttpRequest, HttpResponse, WebSocket}
import java.net.{ServerSocket, URI, URLEncoder}
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.{Files, Path}
import java.time.Instant
import java.util.concurrent.{CompletableFuture, CompletionStage, ConcurrentLinkedQueue, TimeUnit}
import scala.jdk.CollectionConverters.*
import scala.util.Try

/** The programs of `stage` and `edge`, run as they are and not through `uv`, so one is one kill. */
object Programs:
  def run(project: String, name: String, directory: Path, log: Path, env: Map[String, String])(
      arguments: String*
  ): Process =
    val program = ProcessBuilder((made(project, name).toString +: arguments)*)
      .directory(directory.toFile)
      .redirectErrorStream(true)
      .redirectOutput(log.toFile)
    program.environment.putAll(env.asJava)
    program.start()

  /** Where it is, made first if it is not there. */
  def made(project: String, name: String): Path =
    val made = Path.of(s"../$project/.venv/bin/$name").toAbsolutePath.normalize
    synchronized {
      if !Files.exists(made) then
        val synced = ProcessBuilder("uv", "sync", "-q", "--locked", "--project", s"../$project")
          .inheritIO()
          .start()
        assert(synced.waitFor(2, TimeUnit.MINUTES) && synced.exitValue == 0, s"no $made")
    }
    made

  def freePort(): Int =
    val socket = ServerSocket(0)
    try socket.getLocalPort
    finally socket.close()

/** Somebody's seat in the stand-in venue, kept until they leave it. */
final class Sitter(val name: String, venue: StandInVenue, room: String, stream: InputStream):
  @volatile private var mine = ("", "")
  private val seated         = CompletableFuture[Unit]()
  private val reading        = Thread.ofVirtual().start { () =>
    venue.events(stream) { told =>
      (told("seat"), told("key")) match
        case (Some(Json.Str(seat)), Some(Json.Str(key))) =>
          mine = (seat, key)
          seated.complete(()): Unit
        case _ => ()
    }
  }
  seated.get(10, TimeUnit.SECONDS)

  /** Its id. A venue that was restarted gives it another. */
  def id: String = mine(0)

  private def ask(method: String, what: String, body: String = ""): String =
    venue.ask(method, s"$room/seats/$id$what", body, "authorization" -> s"Bearer ${mine(1)}")

  /** Says it for as long as it takes, and answers the id the venue heard it under. */
  def say(words: String, how: (String, String)*): String =
    val query = how.map((k, v) => s"$k=$v").mkString("?", "&", "")
    Json.parse(ask("POST", s"/say$query", words)).toOption.get("utterance").get.asString.get

  def echo(): Unit  = ask("PUT", "/echo"): Unit
  def leave(): Unit =
    ask("DELETE", ""): Unit
    close()
  def close(): Unit =
    Try(stream.close()): Unit
    reading.interrupt()

/** The stage's stand-in speech venue, a process of its own. */
final class StandInVenue(directory: Path, rate: Int, more: String*):
  val key: String  = "a-speech-venue-key"
  val port: Int    = Programs.freePort()
  val host: String = s"ws://127.0.0.1:$port"
  val log: Path    = directory.resolve("speech-venue.log")

  private val http    = HttpClient.newBuilder.version(HttpClient.Version.HTTP_1_1).build()
  private val process = Programs.run("stage", "smith-stage", directory, log, Map.empty)(
    Vector("speech-venue", "--port", s"$port", "--key", key, "--rate", s"$rate") ++ more*
  )
  Iterator
    .continually(Try(ServerSocketProbe.open(port)).isSuccess)
    .take(200)
    .find { up =>
      if !up then Thread.sleep(50)
      up
    }
    .getOrElse(sys.error(s"the speech venue did not start: ${Files.readString(log)}"))

  def stop(): Unit = process.destroyForcibly().waitFor(): Unit

  def address(room: String): String = s"$host/meetings/$room"

  private def at(path: String) = URI.create(s"http://127.0.0.1:$port/meetings/$path")

  def ask(method: String, path: String, body: String = "", headers: (String, String)*): String =
    val request = HttpRequest
      .newBuilder(at(path))
      .method(method, HttpRequest.BodyPublishers.ofString(body))
    headers.foreach((name, value) => request.header(name, value))
    val answer = http.send(request.build(), HttpResponse.BodyHandlers.ofString())
    if answer.statusCode / 100 != 2 then
      sys.error(s"the venue answered ${answer.statusCode}: $path ${answer.body}")
    answer.body

  private def open(path: String): InputStream =
    http
      .send(HttpRequest.newBuilder(at(path)).build(), HttpResponse.BodyHandlers.ofInputStream())
      .body

  /** Every event of a stream, until it ends or is closed. */
  def events(stream: InputStream)(each: Json => Unit): Unit =
    val lines = BufferedReader(InputStreamReader(stream, UTF_8))
    Try {
      Iterator
        .continually(lines.readLine())
        .takeWhile(_ != null)
        .filter(_.startsWith("data:"))
        .foreach(line => each(Json.parse(line.drop(5)).toOption.get))
    }: Unit

  def sit(room: String, name: String): Sitter =
    Sitter(name, this, room, open(s"$room/sit?name=${URLEncoder.encode(name, UTF_8)}"))

  def speaking(room: String): SpokenLog = SpokenLog(this, open(s"$room/spoken"))

  /** Whether the smith has a seat: another that asks for one is refused it, or is given it. */
  def hasSmith(room: String): Boolean =
    val first = CompletableFuture[String]()
    val text  = StringBuilder()
    val takes = new WebSocket.Listener:
      override def onText(w: WebSocket, data: CharSequence, last: Boolean): CompletionStage[?] =
        text.append(data): Unit
        if last then first.complete(text.toString): Unit
        w.request(1)
        null
    val socket = http
      .newWebSocketBuilder()
      .header("authorization", s"Bearer $key")
      .subprotocols("ankka.venue.v1")
      .buildAsync(URI.create(s"${address(room)}/participant"), takes)
      .get(10, TimeUnit.SECONDS)
    try
      socket.sendText("""{"type":"join","name":"another","participant":"a-test"}""", true).get
      val told = Json.parse(first.get(10, TimeUnit.SECONDS)).toOption.get
      told("why").flatMap(_.asString).contains("held")
    finally socket.abort()

/** What the venue was given to speak in a meeting, and how each went. */
final class SpokenLog(venue: StandInVenue, stream: InputStream):
  private val all = ConcurrentLinkedQueue[Json]()
  Thread.ofVirtual().start(() => venue.events(stream)(all.add(_): Unit)): Unit
  def entries: Vector[Spoke] = all.iterator.asScala.toVector.map(Spoke(_))
  def close(): Unit          = Try(stream.close()): Unit

/** One step of one speech. */
final case class Spoke(json: Json):
  private def text(name: String) = json(name).flatMap(_.asString).getOrElse("")
  def speech: String             = text("speech")
  def words: String              = text("words")
  def marked: String             = text("marked")
  def state: String              = text("state")
  def why: String                = text("why")
  def characters: Int            = json("characters").flatMap(_.asDouble).fold(0)(_.toInt)
  def at: Instant                = java.time.OffsetDateTime.parse(text("at")).toInstant

private object ServerSocketProbe:
  def open(port: Int): Unit = java.net.Socket("127.0.0.1", port).close()
