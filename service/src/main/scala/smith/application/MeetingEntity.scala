package smith.application

import ankka.core.*
import ankka.sdk.*
import smith.domain.*

import java.time.Instant

/** What a meeting is asked to do. The time is the caller's, so the rules hold no clock. */
enum Act:
  case Invite(
      venue: String,
      by: String,
      addressing: Addressing,
      at: Instant,
      address: Option[String]
  )
  case SetAddressing(by: String, addressing: Addressing, at: Instant)
  case End(by: String, at: Instant)
  case SeatJoins(seat: String, name: String, at: Instant, voucher: Option[String])
  case SeatLeaves(seat: String, at: Instant)
  case StartClaim(claim: String, subject: String, leaveCode: String, at: Instant)
  case GiveLeave(claim: String, leave: String, giver: String, hash: String, at: Instant)
  case LeaveNotGiven(claim: String, lapsed: Boolean, at: Instant)
  case Hear(said: Said, manner: Manner, at: Instant)
  case JudgedAsked(utterance: String, at: Instant)
  case Give(question: String, asked: Audience, disclosure: Disclosure, at: Instant)
  case Release(ask: String, asked: Audience, couldNotRead: Set[String], at: Instant)
  case NotReleased(ask: String, at: Instant)
  case Unanswered(question: String, why: Why, at: Instant)
  case LeaveEnded(leave: String, at: Instant)
  case Tidy(manner: Manner, at: Instant)

  // Of a meeting in a speech venue.
  case EdgeTakes(edge: String, at: Instant)
  case EdgeGone(edge: String, at: Instant)
  case EdgeNoSeat(edge: String, why: String, at: Instant)
  case VenueRemoved(edge: String, at: Instant)
  case NoEdge(limitMillis: Long, at: Instant)
  case ReportSeats(edge: String, seats: Vector[SeatReport], at: Instant)
  case Spoken(edge: String, number: Int, end: Option[SpeakingEnd], characters: Int, at: Instant)
  case GiveAgain(number: Int, asked: Audience, disclosure: Disclosure, at: Instant)
  case SayAgain(at: Instant)
  case StillReading(question: String, at: Instant)

/** `stale`: somebody came or went since the askings were made, so nothing was decided. */
final case class Acted(
    stale: Boolean = false,
    utterance: Option[Utterance] = None,
    claim: Option[Claim] = None
)

final case class Removal(by: String, at: Instant)

/** The rules are `Meeting`'s; this keeps what they decide. */
final class MeetingEntity(context: EventSourcedEntityContext)
    extends EventSourcedEntity[Meeting, MeetingEvent]:

  def emptyState: Meeting                      = Meeting(context.entityId)
  def applyEvent(event: MeetingEvent): Meeting = currentState.apply(event)

  def get: ReadOnlyEffect[Meeting] =
    if currentState.exists then effects.reply(currentState)
    else effects.error(Refusal.NoMeeting.words, ErrorCode.NotFound)

  def act(act: Act): Effect[Acted] =
    val meeting = currentState
    import Act.*
    act match
      case Invite(venue, by, way, at, address) =>
        decided(meeting.invite(venue, by, way, at, address))
      case SetAddressing(by, way, at)         => decided(meeting.setAddressing(by, way, at))
      case End(by, at)                        => decided(meeting.end(by, at))
      case SeatJoins(seat, name, at, voucher) =>
        decided(meeting.seatJoined(seat, name, at, voucher))
      case SeatLeaves(seat, at)                  => decided(meeting.seatLeft(seat, at))
      case StartClaim(id, subject, lc, at)       => decided(meeting.startClaim(id, subject, lc, at))
      case GiveLeave(id, leave, giver, hash, at) =>
        decided(meeting.leaveGiven(id, leave, giver, hash, at), _.claim(id).fold(Acted())(claimed))
      case LeaveNotGiven(id, lapsed, at) =>
        decided(meeting.leaveNotGiven(id, lapsed, at), _.claim(id).fold(Acted())(claimed))
      case Hear(said, manner, at) =>
        decided(
          meeting.heard(said, manner, at),
          m => Acted(utterance = m.utterance(said.utterance))
        )
      case JudgedAsked(utterance, at)        => decided(meeting.judgedAsked(utterance, at))
      case Give(question, asked, how, at)    => maybe(meeting.give(question, asked, how, at))
      case Release(ask, asked, couldNot, at) => maybe(meeting.release(ask, asked, couldNot, at))
      case NotReleased(ask, at)              => decided(meeting.notReleased(ask, at))
      case Unanswered(question, why, at)     => decided(meeting.unanswered(question, why, at))
      case LeaveEnded(leave, at)             => decided(meeting.leaveEnded(leave, at))
      case Tidy(manner, at)                  =>
        if meeting.exists then decided(Right(meeting.tidy(manner, at)))
        else refused(Refusal.NoMeeting)
      case EdgeTakes(edge, at)       => decided(meeting.edgeTakes(edge, at))
      case EdgeGone(edge, at)        => decided(meeting.edgeLost(edge, at))
      case EdgeNoSeat(edge, why, at) => decided(meeting.edgeRefused(edge, why, at))
      case VenueRemoved(edge, at)    => decided(meeting.removedByVenue(edge, at))
      case NoEdge(limit, at)         =>
        decided(meeting.noEdge(java.time.Duration.ofMillis(limit), at))
      case ReportSeats(edge, seats, at)         => decided(meeting.seatsReported(edge, seats, at))
      case Spoken(edge, number, end, count, at) =>
        decided(meeting.spoken(edge, number, end, count, at))
      case GiveAgain(number, asked, how, at) => maybe(meeting.giveAgain(number, asked, how, at))
      case SayAgain(at)                      => decided(meeting.sayAgain(at))
      case StillReading(question, at)        => decided(meeting.stillReading(question, at))

  /** The last thing that happens to it. What people and the smith said is removed before. */
  def remove(removal: Removal): Effect[Done] =
    currentState.remove(removal.by, removal.at) match
      case Left(refusal) => refused(refusal)
      case Right(events) => effects.persistAll(events).deleteEntity().thenReply(_ => Done)

  private def claimed(claim: Claim) = Acted(claim = Some(claim))

  private def maybe(decision: Either[Refusal, Option[Vector[MeetingEvent]]]): Effect[Acted] =
    decision match
      case Right(None)         => effects.reply(Acted(stale = true))
      case Right(Some(events)) => decided(Right(events))
      case Left(refusal)       => refused(refusal)

  private def decided(
      decision: Either[Refusal, Vector[MeetingEvent]],
      reply: Meeting => Acted = _ => Acted()
  ): Effect[Acted] = decision match
    case Left(refusal)                   => refused(refusal)
    case Right(events) if events.isEmpty => effects.reply(reply(currentState))
    case Right(events)                   => effects.persistAll(events).thenReply(reply)

  private def refused[R](refusal: Refusal): ReadOnlyEffect[R] =
    val code = refusal match
      case Refusal.NoMeeting     => ErrorCode.NotFound
      case _: Refusal.NotAllowed => ErrorCode.Forbidden
      case _: Refusal.NotNow     => ErrorCode.Conflict
    effects.error(refusal.words, code)

object MeetingEntity
    extends EventSourcedEntity.Companion[MeetingEntity, Meeting, MeetingEvent](
      componentId = ComponentId("meeting"),
      stateSerializer = Codecs.serializer[Meeting]("meeting"),
      eventSerializer = Codecs.serializer[MeetingEvent]("meeting-event")
    ):
  given Serializer[Meeting] = Codecs.serializer[Meeting]("meeting")
  given Serializer[Act]     = Codecs.serializer[Act]("meeting-act")
  given Serializer[Acted]   = Codecs.serializer[Acted]("meeting-acted")
  given Serializer[Removal] = Codecs.serializer[Removal]("meeting-removal")
  import ankka.core.Serializers.given

  def create(context: EventSourcedEntityContext) = new MeetingEntity(context)

  val get    = query("get")(_.get)
  val act    = command("act")(_.act)
  val remove = command("remove")(_.remove)
