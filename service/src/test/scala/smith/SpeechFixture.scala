package smith

import ankka.agent.Json
import smith.application.Calls.*
import smith.application.Speech

import java.nio.file.{Files, Path}
import java.util.concurrent.atomic.AtomicInteger
import scala.collection.concurrent.TrieMap
import scala.concurrent.duration.*
import scala.jdk.StreamConverters.*

/** One process of the edge, in a directory of its own that is empty when it starts. */
final class EdgeProcess(val directory: Path, val log: Path, val process: Process):
  def said: String                     = Files.readString(log)
  def alive: Boolean                   = process.isAlive
  def hasSeatIn(room: String): Boolean = alive && said.contains(s"has the seat in $room")
  def kill(): Unit                     = process.destroyForcibly().waitFor(): Unit
  def files: Vector[Path]              = Files.walk(directory).toScala(Vector).tail

/**
 * The service the kit started, the stage's stand-in speech venue and edges as they are run, each a
 * process of its own. What is said in a speech venue reaches the service through them alone.
 */
trait SpeechFixture extends SmithFixture:

  /** One to have the meeting's seat, one to take over, and one more while the last meeting ends. */
  protected def edgeCount: Int = 3
  protected def rate: Int      = 200

  /** `SMITH_VENUE_BREAKS=V-09` plays everything with a venue that does not keep that rule. */
  protected def venueArguments: Vector[String] =
    sys.env.get("SMITH_VENUE_BREAKS").toVector.flatMap(Vector("--break", _))
  protected def edgeSettings: Map[String, String] = Map.empty

  protected val away: Path                     = Files.createTempDirectory("speech")
  protected lazy val speechVenue: StandInVenue = StandInVenue(away, rate, venueArguments*)

  override protected def speech: Speech =
    Speech(Vector(speechVenue.host), edgeHold = 4.seconds)

  // ── The edges ──────────────────────────────────────────────────────────────

  @volatile private var keeping = false
  @volatile private var running = true
  private val started           = AtomicInteger()
  @volatile protected var edges = Vector.empty[EdgeProcess]

  private def startEdge(): EdgeProcess =
    val n         = started.incrementAndGet()
    val directory = Files.createDirectory(away.resolve(s"edge-$n"))
    val log       = away.resolve(s"edge-$n.log")
    val env       = Map(
      "SMITH_URL"              -> s"http://127.0.0.1:$port",
      "SMITH_VENUE_KEY"        -> venueKey,
      "SMITH_SPEECH_VENUES"    -> speechVenue.host,
      "SMITH_SPEECH_VENUE_KEY" -> speechVenue.key
    ) ++ edgeSettings
    EdgeProcess(directory, log, Programs.run("edge", "smith-edge", directory, log, env)())

  /** What whoever runs the edges does: another is started when one exits. */
  private val keeper = Thread.ofVirtual().unstarted { () =>
    while running do
      edges.synchronized {
        if keeping then
          val alive = edges.filter(_.alive)
          edges = alive ++ Vector.fill(edgeCount - alive.size)(startEdge())
      }
      Thread.sleep(50)
  }

  override def beforeAll(): Unit =
    super.beforeAll()
    keeping = true
    keeper.start()

  override def afterAll(): Unit =
    running = false
    stopEdges()
    speechVenue.stop()
    super.afterAll()

  override def beforeEach(context: BeforeEach): Unit =
    super.beforeEach(context)
    keeping = true

  /** A meeting has an edge until it ends, so what a test leaves is ended. */
  override def afterEach(context: AfterEach): Unit =
    rooms.keys.foreach { meeting =>
      client.meetingIfAny(meeting).filter(_.attended).foreach { m =>
        as(m.convener, "POST", s"/meetings/$meeting/end"): Unit
      }
    }
    rooms.values.foreach(_.close())
    rooms.clear()
    super.afterEach(context)

  protected def stopEdges(): Unit = edges.synchronized {
    keeping = false
    edges.foreach(_.kill())
  }

  protected def holder(meeting: String): EdgeProcess =
    soon("an edge has the seat")(edges.find(_.hasSeatIn(meeting)))

  /** The holder is killed where it stands, and its hold runs out: another has the seat then. */
  protected def killHolder(meeting: String): EdgeProcess =
    val edge = holder(meeting)
    val id   = client.meeting(meeting).edge.map(_.id)
    edge.kill()
    clock.pass(speech.edgeHold + 1.second)
    soon("another edge has the seat") {
      val now = client.meeting(meeting)
      Option.when(now.edge.isDefined && now.edge.map(_.id) != id && now.away.isEmpty)(())
    }
    edge

  protected def edgesGo(meeting: String): Unit =
    stopEdges()
    clock.pass(speech.edgeHold + 1.second)
    soon("the edge is away")(client.meeting(meeting).away): Unit

  protected def edgesReturn(meeting: String): Unit =
    keeping = true
    hears(meeting)

  /** Waits until an edge has the seat and has told who is here. */
  protected def hears(meeting: String): Unit =
    soon("an edge has the seat") {
      Option.when(client.meeting(meeting).away.isEmpty)(())
    }

  // ── A meeting in the speech venue ──────────────────────────────────────────

  final class Room(val name: String):
    val spoken: SpokenLog                      = speechVenue.speaking(name)
    @volatile var sitters: Map[String, Sitter] = Map.empty
    def sitter(id: String): Option[Sitter]     = sitters.values.find(_.id == id)
    def sits(who: String): Sitter              =
      val sitter = speechVenue.sit(name, who)
      sitters += who -> sitter
      sitter
    def close(): Unit =
      sitters.values.foreach(_.close())
      spoken.close()

  private val counted = AtomicInteger()

  /** Of each meeting. A suite may hold several at once. */
  protected val rooms           = TrieMap.empty[String, Room]
  protected def newRoom(): Room = Room(s"m-${counted.incrementAndGet()}")

  protected def askToSpeech(name: String, address: String): Answered =
    val body = Json.obj("venue" -> Json.str("speech"), "at" -> Json.str(address))
    as(name, "POST", "/meetings", Some(body))

  protected def inviteToSpeech(name: String, room: Room = newRoom()): String =
    val meeting = askToSpeech(name, speechVenue.address(room.name)).ok.text("id")
    rooms += meeting -> room
    meeting

  /** Takes a seat there, and waits until the smith knows of it if an edge would tell it. */
  protected def takesSeat(meeting: String, name: String): Sitter =
    val sitter = rooms(meeting).sits(name)
    if client.meeting(meeting).away.isEmpty then
      soon(s"the seat of $name is known") {
        client.meeting(meeting).seat(sitter.id).filter(_.here)
      }: Unit
    sitter

  override protected def leaves(meeting: String, seat: String): Answered =
    rooms.get(meeting).flatMap(_.sitter(seat)) match
      case None         => super.leaves(meeting, seat)
      case Some(sitter) =>
        sitter.leave()
        if client.meeting(meeting).away.isEmpty then
          soon("the seat has left") {
            Option.when(!client.meeting(meeting).seat(seat).exists(_.here))(())
          }
        Answered(204, "")

  /** Through the venue and the edge, and answered once the smith has heard it. */
  override protected def says(meeting: String, seat: String, words: String): (String, Answered) =
    rooms.get(meeting).flatMap(_.sitter(seat)) match
      case None         => super.says(meeting, seat, words)
      case Some(sitter) => (saysHow(meeting, sitter, words), Answered(202, ""))

  protected def saysHow(
      meeting: String,
      sitter: Sitter,
      words: String,
      how: (String, String)*
  ): String =
    val id = sitter.say(words, how*)
    soon("the smith has heard it")(client.meeting(meeting).utterance(id)): Unit
    id

  /** Every step of every speech the venue was given in a meeting. */
  protected def spoke(meeting: String): Vector[Spoke] = rooms(meeting).spoken.entries

  /** Waits until these words have got so far, by themselves or as part of what is said. */
  protected def untilSpoken(meeting: String, words: String, state: String, after: Int = 0): Spoke =
    soon(s"\"${words.take(60)}\" is $state") {
      spoke(meeting).drop(after).find(s => s.state == state && s.words.contains(words))
    }
