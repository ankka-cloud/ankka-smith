package smith.api

import ankka.agent.Json
import ankka.core.{Codecs, EntityId}
import ankka.http.{Acl, EndpointClients, HttpEndpoint, HttpProblem, SseEvent}
import ankka.runtime.SqlSyntax.sql
import com.github.plokhotnyuk.jsoniter_scala.core.{
  JsonReaderException,
  JsonValueCodec,
  readFromString
}
import smith.application.*
import smith.application.Calls.*
import smith.domain.*

import java.nio.charset.StandardCharsets.UTF_8
import java.security.MessageDigest
import java.time.{Duration, Instant}
import java.util.concurrent.Executors
import scala.concurrent.duration.DurationInt
import scala.concurrent.{ExecutionContext, Future}

// `at` and `began` are the venue's clock. They are taken as the interface has them, and what the
// service decides it decides by its own: of an utterance it uses only the time between the two.

final case class SeatBody(name: String, voucher: Option[String] = None)
final case class UtteranceBody(
    utterance: String,
    seat: String,
    at: Instant,
    words: String = "",
    unclear: Boolean = false,
    began: Option[Instant] = None
)
final case class VenueSeat(seat: String, name: String)
final case class VenueMeeting(id: String, ended: Option[Instant], seats: Vector[VenueSeat])

final case class WantedView(meeting: String, address: String, name: String, since: Instant)
final case class EdgeBody(edge: String)
final case class TookView(until: Instant, after: Int, returning: Boolean)
final case class HoldView(until: Instant)
final case class NoSeatBody(why: String)
final case class SeatsBody(edge: String, at: Instant, seats: Vector[SeatReport])
final case class SpokenBody(
    edge: String,
    state: String,
    characters: Int = 0,
    why: Option[String] = None,
    at: Instant
)

/**
 * What a venue calls, and what an edge does for a speech venue. It is trusted to say which seat
 * said what, and is told only what the smith says to the meeting or to one seat.
 */
final class VenueEndpoint(clients: EndpointClients, wiring: Wiring, key: String)
    extends HttpEndpoint("/venue"):

  import VenueEndpoint.given

  private val expected = s"Bearer $key".getBytes(UTF_8)

  val acl: Acl = Acl.AllowIf(
    _.header("authorization").exists(sent => MessageDigest.isEqual(sent.getBytes(UTF_8), expected))
  )

  private val client  = clients.componentClient
  private val library = Library(client, clients.viewClient)
  private def now     = wiring.clock.instant()

  get("/meetings/{id}") { (id: String) =>
    val meeting = client.meeting(id)
    VenueMeeting(id, meeting.ended, meeting.seatsHere.map(s => VenueSeat(s.id, s.name)))
  }

  /**
   * The body, which is JSON or nothing the smith takes: it is given words and never sound. It is
   * read here, because a route that takes a type refuses what it cannot read before it is asked.
   */
  private def json[A: JsonValueCodec](body: String): A =
    val kind = request.header("content-type").map(_.takeWhile(_ != ';').trim.toLowerCase)
    if !kind.contains("application/json") then
      throw HttpProblem(415, "only JSON is taken here, and never sound")
    try readFromString[A](body)
    catch
      case e: JsonReaderException =>
        throw HttpProblem.badRequest(s"malformed JSON: ${e.getMessage}")

  // ── The edge ───────────────────────────────────────────────────────────────

  private def hold(id: String)                   = client.forKeyValueEntity(EntityId(id))
  private def holding(edge: String, at: Instant) =
    Holding(edge, at, at.plusMillis(wiring.speech.edgeHold.toMillis))

  /** The meetings with no edge, waiting a while for one. It holds this call's own thread. */
  get("/wanted") { () =>
    val wait  = query.optional[Int]("wait").getOrElse(0).max(0).min(VenueEndpoint.LongestWait)
    val until = wait.seconds.fromNow
    Iterator
      .continually {
        val found = wanted()
        if found.isEmpty && until.hasTimeLeft() then Thread.sleep(200)
        found
      }
      .find(_.nonEmpty || until.isOverdue())
      .getOrElse(Vector.empty)
  }

  private def wanted(): Vector[WantedView] =
    clients.viewClient
      .forView(WantedRows)
      .where(sql"payload::jsonb->>'held' = 'false'", VenueEndpoint.MostWanted)
      .toVector
      .sortBy(_.since)
      // A row follows its meeting a moment later.
      .filter(row => client.meetingIfAny(row.meeting).exists(_.wanted))
      .map(row => WantedView(row.meeting, row.address, wiring.seatName, row.since))

  postBody("/meetings/{id}/edge") { (id: String, sent: String) =>
    val body   = json[EdgeBody](sent)
    val before = client.meeting(id)
    if body.edge.isBlank then throw HttpProblem.badRequest("an edge has an id")
    client.act(id, Act.EdgeTakes(body.edge, now)): Unit
    val held = holding(body.edge, now)
    hold(id).call(EdgeHold.take).invoke(held): Unit
    val after = client.meeting(id).edge.fold(before.said.size)(_.after)
    TookView(held.until, after, before.held)
  }

  put("/meetings/{id}/edge/{edge}") { (id: String, edge: String) =>
    if !client.meeting(id).edge.exists(_.id == edge) then
      throw HttpProblem.conflict("this edge does not hold the seat of the smith")
    val held = holding(edge, now)
    hold(id).call(EdgeHold.renew).invoke(held): Unit
    HoldView(held.until)
  }

  delete("/meetings/{id}/edge/{edge}") { (id: String, edge: String) =>
    query.optional[String]("why").getOrElse("stopping") match
      case "removed"            => client.act(id, Act.VenueRemoved(edge, now)): Unit
      case "stopping" | "ended" => client.act(id, Act.EdgeGone(edge, now)): Unit
      case other => throw HttpProblem.badRequest(s"\"$other\" is not why an edge gives a seat up")
  }

  postBody("/meetings/{id}/edge/{edge}/refused") { (id: String, edge: String, sent: String) =>
    val why = json[NoSeatBody](sent).why.linesIterator.nextOption().getOrElse("").trim.take(200)
    client.act(id, Act.EdgeNoSeat(edge, why, now)): Unit
  }

  // ── Seats ──────────────────────────────────────────────────────────────────

  putBody("/meetings/{id}/seats") { (id: String, sent: String) =>
    val body = json[SeatsBody](sent)
    client.act(id, Act.ReportSeats(body.edge, body.seats, now)): Unit
  }

  putBody("/meetings/{id}/seats/{seat}") { (id: String, seat: String, sent: String) =>
    val body = json[SeatBody](sent)
    client.act(id, Act.SeatJoins(seat, body.name, now, body.voucher)): Unit
  }

  delete("/meetings/{id}/seats/{seat}") { (id: String, seat: String) =>
    client.act(id, Act.SeatLeaves(seat, now)): Unit
  }

  // ── What is said ───────────────────────────────────────────────────────────

  postBody("/meetings/{id}/utterances") { (id: String, sent: String) =>
    val body = json[UtteranceBody](sent)
    if body.words.codePointCount(0, body.words.length) > VenueEndpoint.Most then
      throw HttpProblem.badRequest(s"an utterance has at most ${VenueEndpoint.Most} characters")
    if body.unclear && body.words.nonEmpty then
      throw HttpProblem.badRequest("what could not be made out has no words")
    if !isEcho(id, body) then hear(id, body)
    ankka.http.Respond(Heard_(body.utterance), 202)
  }

  private def hear(id: String, body: UtteranceBody): Unit =
    val said  = Said(body.utterance, body.seat, body.at, body.words, body.unclear)
    val heard = client.act(id, Act.Hear(said, wiring.manner, now)).utterance
    // The words of a claim code are kept nowhere, and what could not be made out has none.
    heard
      .filter(u => u.kind != UtteranceKind.ClaimCode && u.kind != UtteranceKind.Unclear)
      .foreach { utterance =>
        client
          .forKeyValueEntity(Numbered(id, utterance.number))
          .call(UtteranceWords.keep)
          .invoke(body.words): Unit
      }

  /**
   * Whether it is the smith's own speech, which nothing is kept of and which says yes to nothing.
   */
  private def isEcho(id: String, body: UtteranceBody): Boolean =
    val meeting = client.meeting(id)
    // A length is the same by the venue's clock and by the service's.
    val lasted = body.began.fold(Duration.ZERO)(Duration.between(_, body.at))
    meeting.inSpeech && Echo.is(
      body.words,
      Echo
        .spokenAt(meeting, now, lasted)
        .flatMap(n => client.forKeyValueEntity(Numbered(id, n)).call(SaidWords.get).invoke())
        .map(_.words),
      wiring.manner
    )

  sseEvents("/meetings/{id}/said") { (id: String) =>
    val from    = query.optional[Int]("after").getOrElse(0)
    val meeting = client.meeting(id)
    library
      .saying(id, from.max(meeting.silent))
      .mapAsync(1) { said =>
        // An answer that was the meeting's when it was said and no longer is, is not spoken.
        if !meeting.inSpeech || said.kind != Sayings.wire(SayingKind.Answer) then
          Future.successful(Some(said))
        else
          Future {
            Option.when(client.meetingIfAny(id).exists(_.speaks(said.number)))(said)
          }(using VenueEndpoint.threads)
      }
      .collect { case Some(said) => SseEvent.json("said", VenueEndpoint.event(said)) }
  }

  putBody("/meetings/{id}/said/{number}/spoken") { (id: String, number: Int, sent: String) =>
    val body  = json[SpokenBody](sent)
    val ended = VenueEndpoint.ended(body.state, body.why)
    client.act(id, Act.Spoken(body.edge, number, ended, body.characters, now)): Unit
    // As the meeting has it, which takes the first end it is told and no other.
    for
      speaking <- client.meeting(id).speaking.get(number)
      how      <- speaking.ended
    do
      client
        .forKeyValueEntity(Numbered(id, number))
        .call(SaidWords.spoke)
        .invoke(SpokenPart(speaking.characters, VenueEndpoint.wire(how.how))): Unit
  }

final case class Heard_(utterance: String)

object VenueEndpoint:
  /** The longest utterance, in characters. */
  val Most = 4000

  /** The longest a call for a wanted meeting is held, in seconds: a gateway gives up at 15. */
  private val LongestWait = 10
  private val MostWanted  = 100

  private val threads: ExecutionContext =
    ExecutionContext.fromExecutor(Executors.newVirtualThreadPerTaskExecutor())

  def wire(end: SpeakingEnd): String = end match
    case SpeakingEnd.Finished   => "finished"
    case SpeakingEnd.SeatSpoke  => "seat-spoke"
    case SpeakingEnd.SeatJoined => "seat-joined"
    case SpeakingEnd.Asked      => "asked"
    case SpeakingEnd.Left       => "left"
    case SpeakingEnd.Refused    => "refused"

  /** How the speech ended; none while it goes on. */
  private def ended(state: String, why: Option[String]): Option[SpeakingEnd] = state match
    case "began"    => None
    case "finished" => Some(SpeakingEnd.Finished)
    case "refused"  => Some(SpeakingEnd.Refused)
    case "stopped"  =>
      Some(
        Vector(SpeakingEnd.SeatSpoke, SpeakingEnd.SeatJoined, SpeakingEnd.Asked)
          .find(end => why.contains(wire(end)))
          .getOrElse(SpeakingEnd.Left)
      )
    case other => throw HttpProblem.badRequest(s"\"$other\" is not a state of speech")

  given JsonValueCodec[Vector[WantedView]] = Codecs.make[Vector[WantedView]]
  given JsonValueCodec[EdgeBody]           = Codecs.make[EdgeBody]
  given JsonValueCodec[TookView]           = Codecs.make[TookView]
  given JsonValueCodec[HoldView]           = Codecs.make[HoldView]
  given JsonValueCodec[NoSeatBody]         = Codecs.make[NoSeatBody]
  given JsonValueCodec[SeatsBody]          = Codecs.make[SeatsBody]
  given JsonValueCodec[SpokenBody]         = Codecs.make[SpokenBody]
  given JsonValueCodec[SeatBody]           = Codecs.make[SeatBody]
  given JsonValueCodec[UtteranceBody]      = Codecs.make[UtteranceBody]
  given JsonValueCodec[VenueMeeting]       = Codecs.make[VenueMeeting]
  given JsonValueCodec[Heard_]             = Codecs.make[Heard_]

  /** `to` is the meeting, or the one seat a venue shows it to. */
  def event(said: SmithWords): Json =
    val fields = Vector(
      "number" -> Json.num(said.number.toDouble),
      "to"     -> said.seat.fold(Json.str("meeting"))(s => Json.obj("seat" -> Json.str(s))),
      "kind"   -> Json.str(said.kind),
      "words"  -> Json.str(said.words),
      "at"     -> Json.str(said.at.toString),
      "marked" -> Json.str(said.marked.getOrElse(Marks.mark(said.words))),
      "speech" -> Json.str(s"${said.meeting}/${said.number}")
    ) ++ said.replyTo.map(r => "replyTo" -> Json.str(r))
    Json.obj(fields*)
