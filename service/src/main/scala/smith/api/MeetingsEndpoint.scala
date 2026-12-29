package smith.api

import ankka.core.shape.ShapeOf
import ankka.core.{Codecs, CommandError, Done, ErrorCode}
import ankka.http.{Acl, EndpointClients, HttpEndpoint, HttpProblem, Respond, asSse}
import ankka.sdk.{LeaveOutcome, LeaveTerms, LeavesUnavailable, WatchEvent}
import ankka.surface.Surface
import com.github.plokhotnyuk.jsoniter_scala.core.JsonValueCodec
import org.apache.pekko.stream.scaladsl.Source
import smith.application.*
import smith.application.Calls.*
import smith.domain.*

import java.time.Instant
import java.util.UUID
import java.util.concurrent.Executors
import scala.concurrent.duration.DurationInt
import scala.concurrent.{ExecutionContext, Future}

final case class InviteBody(
    venue: String,
    addressing: Option[String] = None,
    at: Option[String] = None
)
final case class AddressingBody(addressing: String)
final case class InvitedView(id: String, convener: String, addressing: String)
final case class SeatView(seat: String, name: String, claimed: Boolean, yours: Boolean)
final case class VenueView(kind: String, at: Option[String] = None)
final case class AwayView(since: Instant, until: Instant)

/** Of a meeting in a speech venue: whether an edge has the smith's seat, or since when none has. */
final case class EdgeView(holds: Option[Boolean] = None, away: Option[AwayView] = None)
final case class CannotSitView(why: String, at: Instant)
final case class EndedView(at: Instant, why: Option[String])
final case class MeetingView(
    id: String,
    convener: String,
    addressing: String,
    ended: Option[EndedView],
    seats: Vector[SeatView],
    venue: VenueView,
    edge: Option[EdgeView],
    cannotSit: Option[CannotSitView]
)
final case class ClaimStartedView(
    claim: String,
    leaveCode: String,
    leaveAddress: Option[String],
    openUntil: Instant
)
final case class ClaimView(
    state: String,
    claimCode: Option[String] = None,
    codeUntil: Option[Instant] = None
)
final case class ReadingView(kind: String, what: String, as: String, at: Instant, outcome: String)
final case class AskingView(about: String, of: String, how: String, mayRead: String, at: Instant)
final case class YesView(by: String, at: Instant, couldNotRead: Vector[String])
final case class AskView(
    words: String,
    couldNotRead: Vector[String],
    unidentified: Vector[String],
    open: Boolean
)
final case class WithheldView(why: String, at: Instant, spokenCharacters: Option[Int])
final case class SpokenView(characters: Option[Int], ended: String)
final case class AnswerView(
    answer: String,
    question: String,
    asker: String,
    text: String,
    `given`: String,
    at: Instant,
    basis: Vector[ReadingView],
    askings: Vector[AskingView],
    yes: Option[YesView] = None,
    ask: Option[AskView] = None,
    withheld: Option[WithheldView] = None
)

/** One thing in the record: what a seat said, an answer, or what else the smith said. */
final case class EntryView(
    number: Long,
    kind: String,
    at: Instant,
    utterance: Option[String] = None,
    seat: Option[String] = None,
    name: Option[String] = None,
    person: Option[String] = None,
    words: Option[String] = None,
    answer: Option[AnswerView] = None,
    unclear: Option[Boolean] = None,
    spoken: Option[SpokenView] = None
)
final case class RecordView(entries: Vector[EntryView])
final case class AnswersView(answers: Vector[AnswerView])

/**
 * What a signed-in person calls. The caller is the token's subject, always a person: a service that
 * acts for one is refused everywhere here, so a leave never convenes, claims or takes back.
 */
final class MeetingsEndpoint(clients: EndpointClients, wiring: Wiring, val acl: Acl)
    extends HttpEndpoint("/meetings"):

  import MeetingsEndpoint.{*, given}

  override def refusesActing: Boolean = true

  private val client  = clients.componentClient
  private val library = Library(client, clients.viewClient)
  private def now     = wiring.clock.instant()
  private def me      = principal.subject

  private def notFound = HttpProblem.notFound("no such meeting")

  /** The meeting, for a person who is or was in it. Nobody else learns that it exists. */
  private def attended(id: String): Meeting =
    val meeting = client.meeting(id)
    if meeting.presence.everPresent(me) then meeting else throw notFound

  private def addressing(text: String): Addressing =
    Addressing.parse(text).getOrElse {
      val known = Addressing.values.map(w => s"\"${Addressing.wire(w)}\"").mkString(", ")
      throw HttpProblem.badRequest(s"\"$text\" is not a way of addressing; use one of $known")
    }

  // ── The meeting ────────────────────────────────────────────────────────────

  postBody("/") { (body: InviteBody) =>
    val address = body.venue match
      case "text"   => None
      case "speech" => Some(inAVenue(body.at))
      case other    =>
        throw HttpProblem.badRequest(s"\"$other\" is not a venue here; use \"text\" or \"speech\"")
    val way = body.addressing.fold(Addressing.ByName)(addressing)
    val id  = UUID.randomUUID.toString
    client.act(id, Act.Invite(body.venue, me, way, now, address)): Unit
    Respond(InvitedView(id, me, Addressing.wire(way)), 201)
  }

  /** The address of a meeting in a speech venue the operator has listed. */
  private def inAVenue(at: Option[String]): String =
    at.map(_.trim).filter(SpeechVenues.lists(wiring.speech.venues, _)).getOrElse {
      val known = wiring.speech.venues.map(v => s"\"$v\"").mkString(", ")
      throw HttpProblem.badRequest(
        if known.isEmpty then "this installation lists no speech venue"
        else s"\"at\" must be a meeting's address in one of $known"
      )
    }

  get("/{id}") { (id: String) =>
    val meeting = client.meeting(id)
    if meeting.convener != me && !meeting.presence.everPresent(me) then throw notFound
    MeetingView(
      id,
      meeting.convener,
      Addressing.wire(meeting.addressing),
      meeting.ended.map(at => EndedView(at, meeting.endedWhy.map(why))),
      meeting.seatsHere.map(s =>
        SeatView(s.id, s.name, s.subject.isDefined, s.subject.contains(me))
      ),
      VenueView(if meeting.inSpeech then "speech" else "text", meeting.address),
      Option.when(meeting.inSpeech && meeting.attended)(edge(meeting)),
      meeting.cannotSit.map(c => CannotSitView(c.why, c.at))
    )
  }

  private def edge(meeting: Meeting): EdgeView = meeting.away match
    case None        => EdgeView(holds = Some(true))
    case Some(since) =>
      val until = since.plusMillis(wiring.speech.edgeLimit.toMillis)
      EdgeView(away = Some(AwayView(since, until)))

  putBody("/{id}/addressing") { (id: String, body: AddressingBody) =>
    client.act(id, Act.SetAddressing(me, addressing(body.addressing), now)): Unit
  }

  post("/{id}/end")((id: String) => client.act(id, Act.End(me, now)): Unit)

  delete("/{id}") { (id: String) =>
    val meeting = client.meeting(id)
    // Asked of the rules before anything goes, so a refusal removes nothing.
    meeting.remove(me, now) match
      case Left(Refusal.NotAllowed(why)) => throw HttpProblem.forbidden(why)
      case Left(refusal)                 => throw HttpProblem.conflict(refusal.words)
      case Right(_) => library.remove(meeting, me, clients.leaves, now, wiring.clock): Unit
  }

  // ── Claims ─────────────────────────────────────────────────────────────────

  post("/{id}/claims") { (id: String) =>
    if client.meeting(id).ended.isDefined then throw HttpProblem.conflict("the meeting has ended")
    val asked =
      try clients.leaves.ask(LeaveTerms(reference = s"meeting $id"))
      catch
        case away: LeavesUnavailable         => throw HttpProblem(503, away.reason)
        case refused: ankka.sdk.LeaveRefused => throw HttpProblem(503, refused.reason)
    val claim = UUID.randomUUID.toString
    client.act(id, Act.StartClaim(claim, me, asked.code, now)): Unit
    Respond(ClaimStartedView(claim, asked.code, asked.address, asked.openUntil), 201)
  }

  get("/{id}/claims/{claim}") { (id: String, claimId: String) =>
    client.act(id, Act.Tidy(wiring.manner, now)): Unit
    val claim = client
      .meeting(id)
      .claim(claimId)
      .filter(_.subject == me)
      .getOrElse(throw HttpProblem.notFound("no such claim"))
    if claim.state == ClaimState.LeaveAsked then answered(id, claim)
    else ClaimView(state(claim))
  }

  /** What became of the leave a claim asked for. The code is given here, once, and kept nowhere. */
  private def answered(meeting: String, claim: Claim): ClaimView =
    clients.leaves.outcome(claim.leaveCode) match
      case LeaveOutcome.Given(leave, person, _) =>
        val code  = ClaimCode.draw()
        val hash  = ClaimCode.hash(claim.id, code)
        val after =
          try client.act(meeting, Act.GiveLeave(claim.id, leave, person.subject, hash, now)).claim
          catch
            case ended: CommandError if ended.code == ErrorCode.Conflict =>
              LeaveEnder.endOne(leave, clients.leaves)
              throw ended
        if person.subject != me then LeaveEnder.endOne(leave, clients.leaves)
        after.filter(_.codeHash.contains(hash)) match
          case Some(c) =>
            ClaimView(state(c), Some(code), c.codeGiven.map(_.plus(ClaimCode.Lives)))
          case None => ClaimView(after.fold("refused")(state))
      case LeaveOutcome.Open     => ClaimView(state(claim))
      case LeaveOutcome.Declined => notGiven(meeting, claim, lapsed = false)
      case LeaveOutcome.Lapsed   => notGiven(meeting, claim, lapsed = true)

  private def notGiven(meeting: String, claim: Claim, lapsed: Boolean): ClaimView =
    val after = client.act(meeting, Act.LeaveNotGiven(claim.id, lapsed, now)).claim
    ClaimView(state(after.getOrElse(claim)))

  // ── What was said and answered ─────────────────────────────────────────────

  get("/{id}/record") { (id: String) =>
    val meeting = attended(id)
    val entries = Record.of(meeting, me, query.optional[Long]("after").getOrElse(0L))
    val words   = library.words(meeting)
    val answers = library.answers(meeting)
    val said    = library.said(meeting)
    // Where it was spoken to its end there is nothing to say of it.
    def partly(number: Int) = for
      speaking <- meeting.speaking.get(number)
      ended    <- speaking.ended if ended.how != SpeakingEnd.Finished
    yield SpokenView(speaking.characters, VenueEndpoint.wire(ended.how))
    RecordView(entries.map {
      case e @ Entry.Spoken(u) =>
        EntryView(
          e.seq,
          "utterance",
          u.at,
          utterance = Some(u.id),
          seat = Some(u.seat),
          name = meeting.seat(u.seat).map(_.name),
          person = u.subject,
          words = words.getOrElse(u.number, None),
          unclear = Option.when(u.kind == UtteranceKind.Unclear)(true)
        )
      case e @ Entry.Answered(how) =>
        EntryView(
          e.seq,
          "answer",
          how.at,
          answer = Some(view(meeting, answers(how.question), how)),
          spoken = meeting.spokenOf(how).flatMap(partly)
        )
      case e @ Entry.Told(saying) =>
        EntryView(
          e.seq,
          "said",
          saying.at,
          words = Some(said(saying.number)),
          spoken = partly(saying.number)
        )
    })
  }

  post("/{id}/words/take-back") { (id: String) =>
    val meeting = attended(id)
    meeting.utterances
      .filter(u => u.subject.contains(me) && u.kind != UtteranceKind.ClaimCode)
      .foreach { u =>
        client
          .forKeyValueEntity(Numbered(id, u.number))
          .call(UtteranceWords.takeBack)
          .invoke(): Done
      }
  }

  get("/{id}/answers/mine") { (id: String) =>
    val _ = attended(id)
    client.act(id, Act.Tidy(wiring.manner, now)): Unit
    val meeting = client.meeting(id)
    val mine    =
      for
        q   <- meeting.questions if q.asker == me
        how <- meeting.answer(q.id) if !how.toMeeting
      yield view(meeting, client.answer(id, q.id), how, asked(meeting, q.id))
    AnswersView(mine)
  }

  get("/{id}/answers/{answer}") { (id: String, question: String) =>
    val meeting = attended(id)
    val how     = meeting
      .answer(question)
      .filter(_ => Record.mayReadAnswer(meeting, question, me))
      .getOrElse(throw HttpProblem.notFound("no such answer"))
    val mine = meeting.question(question).exists(_.asker == me)
    view(
      meeting,
      client.answer(id, question),
      how,
      if mine then asked(meeting, question) else None
    )
  }

  /** The smith's last question to its asker about an answer that is still theirs alone. */
  private def asked(meeting: Meeting, question: String): Option[AskView] =
    meeting.asks.findLast(_.kind == AskKind.GiveToMeeting(question)).map { ask =>
      AskView(
        Sayings.giveToMeeting(meeting, ask, wiring.name),
        ask.couldNotRead.toVector.map(meeting.nameOf).sorted,
        ask.unidentified.toVector.flatMap(meeting.seat).map(_.name).sorted,
        meeting.openAsk(ask.of).exists(_.id == ask.id)
      )
    }

  // ── What is shown ──────────────────────────────────────────────────────────

  private def shown(id: String): Surface =
    SurfaceSteerer.read(client, id).getOrElse(throw HttpProblem.notFound("nothing is shown yet"))

  private def present(id: String): String =
    if attended(id).presence.isPresent(me) then id else throw notFound

  private def own(id: String): String =
    val _ = attended(id)
    MeetingSurface.ofPerson(me)

  get("/{id}/surface") { (id: String) =>
    val all = shown(present(id))
    // The meeting is read after its surface, so it has every answer the surface could show.
    SurfaceSteerer.seenBy(client, client.meeting(id), me)(all)
  }
  get("/{id}/surface/mine")((id: String) => shown(own(id)))
  sseEvents("/{id}/surface/stream")((id: String) => meetingStream(present(id)))
  sseEvents("/{id}/surface/mine/stream")((id: String) => stream(own(id)))

  /**
   * The meeting's surface as this person may see it, for as long as they are present. What they may
   * see can change with no change of the surface, so it is looked at again every second.
   */
  private def meetingStream(id: String) =
    val after  = query.optional[Long]("after").getOrElse(-1L)
    val viewer = me
    val _      = shown(id)
    clients.viewClient
      .forView(MeetingSurfaceRows)
      .watchRow(id)
      .collect { case WatchEvent.Row(_, row) => Option(row) }
      .merge(Source.tick(1.second, 1.second, None), eagerComplete = true)
      .scan(Option.empty[Surface])((last, next) => next.orElse(last))
      .mapAsync(1) { last =>
        Future {
          val meeting = client.meeting(id)
          Option.when(meeting.presence.isPresent(viewer))(
            last.map(SurfaceSteerer.seenBy(client, meeting, viewer))
          )
        }(using threads)
      }
      .takeWhile(_.isDefined)
      .mapConcat(_.flatten)
      .filter(_.version > after)
      .statefulMap(() => Option.empty[Surface])(
        (sent, next) => (Some(next), Option.when(!sent.contains(next))(next)),
        _ => None
      )
      .mapConcat(identity)
      .map(row => WatchEvent.Row(id, row): WatchEvent[Surface])
      .asSse

  private def stream(surface: String) =
    val after = query.optional[Long]("after").getOrElse(-1L)
    val _     = shown(surface)
    clients.viewClient
      .forView(MeetingSurfaceRows)
      .watchRow(surface)
      .filter {
        case WatchEvent.Row(_, row) => row.version > after
        case _                      => true
      }
      .asSse

object MeetingsEndpoint:
  private val threads: ExecutionContext =
    ExecutionContext.fromExecutor(Executors.newVirtualThreadPerTaskExecutor())

  // Each once, here: worked out at every route that uses it, they are more than one method holds.
  given ShapeOf[AnswerView]  = ShapeOf.derived
  given ShapeOf[EntryView]   = ShapeOf.derived
  given ShapeOf[RecordView]  = ShapeOf.derived
  given ShapeOf[MeetingView] = ShapeOf.derived
  given ShapeOf[Surface]     = ShapeOf.derived

  given JsonValueCodec[InviteBody]       = Codecs.make[InviteBody]
  given JsonValueCodec[AddressingBody]   = Codecs.make[AddressingBody]
  given JsonValueCodec[InvitedView]      = Codecs.make[InvitedView]
  given JsonValueCodec[MeetingView]      = Codecs.make[MeetingView]
  given JsonValueCodec[ClaimStartedView] = Codecs.make[ClaimStartedView]
  given JsonValueCodec[ClaimView]        = Codecs.make[ClaimView]
  given JsonValueCodec[AnswerView]       = Codecs.make[AnswerView]
  given JsonValueCodec[AnswersView]      = Codecs.make[AnswersView]
  given JsonValueCodec[RecordView]       = Codecs.make[RecordView]
  given JsonValueCodec[Surface]          = Codecs.make[Surface]

  private def state(claim: Claim): String = claim.state match
    case ClaimState.LeaveAsked => "leave-asked"
    case ClaimState.CodeGiven  => "code-given"
    case ClaimState.Proved     => "proved"
    case ClaimState.Refused    => "refused"
    case ClaimState.RanOut     => "ran-out"

  private def why(why: EndedWhy): String = why match
    case EndedWhy.ByConvener     => "by-convener"
    case EndedWhy.LastSeatLeft   => "last-seat-left"
    case EndedWhy.NoEdge         => "no-edge"
    case EndedWhy.RemovedByVenue => "removed-by-venue"

  private def how(how: How): String = how match
    case How.ToMeeting      => "to-the-meeting"
    case How.ToAskerAlone   => "to-the-asker-alone"
    case How.ToMeetingOnYes => "to-the-meeting-on-yes"

  def view(
      meeting: Meeting,
      answer: Answer,
      given_ : Given,
      ask: Option[AskView] = None
  ): AnswerView =
    val question = meeting.question(given_.question)
    AnswerView(
      given_.question,
      question.fold("")(_.utterance),
      question.fold("")(_.asker),
      answer.text.getOrElse(""),
      how(given_.how),
      given_.at,
      answer.basis.readings.map(r =>
        ReadingView(
          r.kind.toString.toLowerCase,
          r.what,
          r.as,
          r.at,
          r.outcome.toString.toLowerCase
        )
      ),
      answer.askings.map { a =>
        val may = a.mayRead match
          case MayRead.Yes       => "yes"
          case MayRead.No        => "no"
          case MayRead.CannotSay => "cannot-say"
        AskingView(a.about, a.of, a.how.toString.toLowerCase, may, a.at)
      },
      given_.yes.map(y => YesView(y.by, y.at, given_.couldNotRead.toVector.sorted)),
      ask,
      given_.withheld.map { w =>
        val why = w.why match
          case WithheldWhy.SeatJoined   => "seat-joined"
          case WithheldWhy.EdgeReturned => "edge-returned"
        WithheldView(why, w.at, w.characters)
      }
    )
