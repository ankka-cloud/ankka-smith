package smith.domain

import java.time.{Duration, Instant}

final case class Seat(
    id: String,
    name: String,
    joined: Instant,
    left: Option[Instant] = None,
    subject: Option[String] = None,
    toldHow: Option[Instant] = None,
    /** A speech venue's own mark of this joining: the same for as long as the seat never left. */
    voucher: Option[String] = None
):
  def here: Boolean = left.isEmpty

enum ClaimState:
  case LeaveAsked, CodeGiven, Proved, Refused, RanOut

/** A person's statement that a seat is theirs. The claim code is known by its hash alone. */
final case class Claim(
    id: String,
    subject: String,
    leaveCode: String,
    state: ClaimState = ClaimState.LeaveAsked,
    leave: Option[String] = None,
    codeHash: Option[String] = None,
    codeGiven: Option[Instant] = None
)

enum UtteranceKind:
  case Said, ClaimCode, Yes, No

  /** Speech the venue could not make out. It has no words. */
  case Unclear

/**
 * That something was said, and by whom. The words are kept elsewhere, where they can be removed.
 */
final case class Utterance(
    id: String,
    number: Int,
    seq: Long,
    seat: String,
    subject: Option[String],
    at: Instant,
    heard: Instant,
    kind: UtteranceKind,
    verdict: Verdict
)

enum QuestionState:
  case Asked, Answered, Unanswered

final case class Question(
    id: String,
    utterance: String,
    asker: String,
    asked: Instant,
    state: QuestionState = QuestionState.Asked,
    why: Option[Why] = None
)

enum How:
  case ToMeeting, ToAskerAlone, ToMeetingOnYes

/** A yes, kept beside the question of the smith's it answered. Its words are the utterance's. */
final case class Yes(by: String, at: Instant, utterance: String, ask: String)

enum WithheldWhy:
  /** A seat joined while it was being spoken. */
  case SeatJoined

  /** An edge returned, and who may hear it was no longer who it was given to. */
  case EdgeReturned

/** That an answer given to the meeting was then kept from it, with how much had been spoken. */
final case class Withheld(why: WithheldWhy, at: Instant, characters: Option[Int] = None)

/** How an answer was given. An answer given to the asker alone is given again on their yes. */
final case class Given(
    question: String,
    how: How,
    at: Instant,
    seq: Long,
    couldNotRead: Set[String] = Set.empty,
    unidentified: Set[String] = Set.empty,
    yes: Option[Yes] = None,
    withheld: Option[Withheld] = None
):
  def toMeeting: Boolean = how != How.ToAskerAlone

enum AskKind:
  /** Of an asker: may the meeting have the answer. */
  case GiveToMeeting(question: String)

  /** Of the convener: may a person read what was given before they were present, up to a time. */
  case ReadEarlier(person: String, upTo: Instant)

enum AskState:
  case Open, SaidYes, SaidNo, Lapsed

/** A question the smith asked a person. One is open to a person at a time; the next waits. */
final case class Ask(
    id: String,
    of: String,
    kind: AskKind,
    asked: Instant,
    couldNotRead: Set[String] = Set.empty,
    unidentified: Set[String] = Set.empty,
    state: AskState = AskState.Open,
    closed: Option[Instant] = None,
    /** The yes said to it, which stays when the words of the yes are taken back. */
    yes: Option[Yes] = None
)

/** What a person may read of the time before they were present, and the yes that opened it. */
final case class Earlier(upTo: Instant, yes: Option[Yes] = None)

enum SayingKind:
  case Arrival, HowToClaim, Answer, AloneNotice, Arrived, MayRead, Changes, Unanswered, NotReleased

  /** What only a speech venue is told. */
  case Reading, HeardNothing, Claimed, RestAlone

/**
 * That the smith said something, and to whom. Its words follow from what it is about, so they are
 * written elsewhere and can be written again.
 */
final case class Saying(
    number: Int,
    seq: Long,
    seat: Option[String],
    kind: SayingKind,
    about: Option[String],
    replyTo: Option[String],
    at: Instant
)

/** The edge that holds the smith's seat. `after` is what had been said when it took it. */
final case class Edge(id: String, since: Instant, after: Int)

/** Why a speech venue gave the smith no seat, as the edge that asked for one was told. */
final case class CannotSit(why: String, at: Instant)

enum SpeakingEnd:
  case Finished, SeatSpoke, SeatJoined, Asked, Left, Refused

final case class SpeakingEnded(how: SpeakingEnd, at: Instant)

/**
 * How far the speech of something the smith said has got. `characters` is what the venue said, and
 * is none where an edge was lost before it could be told.
 */
final case class Speaking(
    began: Option[Instant] = None,
    characters: Option[Int] = None,
    ended: Option[SpeakingEnded] = None
)

/** One seat, as a speech venue lists it. */
final case class SeatReport(seat: String, name: String, voucher: Option[String])

enum EndedWhy:
  case ByConvener, LastSeatLeft, NoEdge, RemovedByVenue

final case class LastReply(subject: String, question: String, at: Instant)

enum Why:
  /** Nothing in time, or the smith was restarted. */
  case NoTime

  /** Something the smith needs to answer did not work, the model among it. */
  case DidNotWork

  /** Everything that was to be read failed. */
  case ReadingsFailed

  /** The asker left and nothing read answers it. */
  case AskerLeft

  /** Nothing could be read as the asker. */
  case NothingReadable

  /** It asked for something to be changed. */
  case AsksForChange

enum MeetingEvent:
  case Invited(
      id: String,
      venue: String,
      convener: String,
      addressing: Addressing,
      at: Instant,
      address: Option[String]
  )
  case AddressingSet(addressing: Addressing, at: Instant)
  case SeatJoined(seat: String, name: String, at: Instant, voucher: Option[String])
  case SeatLeft(seat: String, at: Instant)
  case ClaimStarted(claim: String, subject: String, leaveCode: String, at: Instant)
  case LeaveGiven(claim: String, leave: String, at: Instant)
  case ClaimCodeGiven(claim: String, hash: String, at: Instant)
  case ClaimProved(claim: String, seat: String, at: Instant)

  /** `leave` is one given by somebody else, which is to be ended. */
  case ClaimRefused(claim: String, leave: Option[String], at: Instant)
  case ClaimRanOut(claim: String, at: Instant)
  case Heard(
      utterance: String,
      seat: String,
      said: Instant,
      kind: UtteranceKind,
      verdict: Verdict,
      at: Instant
  )
  case QuestionAsked(question: String, utterance: String, at: Instant)
  case QuestionUnanswered(question: String, why: Why, at: Instant)
  case AnswerGiven(
      question: String,
      how: How,
      couldNotRead: Set[String],
      unidentified: Set[String],
      yes: Option[Yes],
      at: Instant
  )
  case YesAsked(ask: Ask)
  case YesSaid(ask: String, yes: Yes)
  case NoSaid(ask: String, utterance: String, at: Instant)
  case AskLapsed(ask: String, at: Instant)
  case EarlierOpened(person: String, earlier: Earlier)
  case SmithSaid(
      seat: Option[String],
      kind: SayingKind,
      about: Option[String],
      replyTo: Option[String],
      at: Instant
  )
  case LeaveEnded(leave: String, at: Instant)
  case Ended(at: Instant, why: Option[EndedWhy])
  case Removed(at: Instant)

  // Of a meeting in a speech venue.
  case EdgeTook(edge: String, at: Instant)
  case EdgeLost(edge: String, at: Instant)
  case EdgeRefused(edge: String, why: String, at: Instant)

  /** An edge has given the venue's whole list. The seats that left and joined follow it. */
  case SeatsReported(edge: String, at: Instant)

  /** What was not spoken by then is to be given again: `again`, by its number. */
  case HeardNothing(from: Instant, to: Instant, again: Vector[Int])
  case SettledAgain(numbers: Vector[Int], at: Instant)
  case SpeakingBegan(number: Int, at: Instant)
  case SpeakingStopped(number: Int, how: SpeakingEnd, characters: Int, at: Instant)
  case AnswerWithheld(
      question: String,
      why: WithheldWhy,
      couldNotRead: Set[String],
      unidentified: Set[String],
      at: Instant
  )

/** Why something was refused, in the terms an endpoint answers it in. */
enum Refusal(val words: String):
  case NoMeeting                   extends Refusal("no such meeting")
  case NotAllowed(because: String) extends Refusal(because)
  case NotNow(because: String)     extends Refusal(because)

/** What a venue says was said. `unclear` is speech it could not make out, which has no words. */
final case class Said(
    utterance: String,
    seat: String,
    at: Instant,
    words: String,
    unclear: Boolean = false
)

/**
 * What the rules need that is not the meeting's: the smith's name, how long a question stays, and
 * what else the name is heard as in a speech venue.
 */
final case class Manner(name: String, askLimit: Duration, heardAs: Vector[String] = Vector.empty)

/**
 * A meeting: who was in it, when, and what happened. It holds no words anybody said.
 *
 * Every rule is a method that gives the events it decides on, or a refusal; `apply` is the only
 * place the state changes.
 */
final case class Meeting(
    id: String,
    venue: String = "",
    convener: String = "",
    addressing: Addressing = Addressing.ByName,
    invited: Option[Instant] = None,
    seats: Vector[Seat] = Vector.empty,
    claims: Vector[Claim] = Vector.empty,
    /** The leaves of people present, by the order their claims were proved. */
    leaves: Map[String, Vector[String]] = Map.empty,
    /** Leaves nobody present gave, that have not been ended yet. */
    toEnd: Set[String] = Set.empty,
    presence: Presence = Presence(),
    utterances: Vector[Utterance] = Vector.empty,
    questions: Vector[Question] = Vector.empty,
    answers: Vector[Given] = Vector.empty,
    asks: Vector[Ask] = Vector.empty,
    earlier: Map[String, Earlier] = Map.empty,
    said: Vector[Saying] = Vector.empty,
    lastReply: Option[LastReply] = None,
    seq: Long = 0,
    ended: Option[Instant] = None,
    endedWhy: Option[EndedWhy] = None,
    /** Where it is in a speech venue; none for a meeting held in text. */
    address: Option[String] = None,
    edge: Option[Edge] = None,

    /**
     * Since when the smith has heard nothing: until an edge has its seat and has told the seats.
     */
    away: Option[Instant] = None,

    /** Whether an edge ever held the seat. */
    held: Boolean = false,
    cannotSit: Option[CannotSit] = None,

    /** By the number of what was said to the meeting. */
    speaking: Map[Int, Speaking] = Map.empty,

    /** What is to be given again since an edge returned, by its number. */
    again: Vector[Int] = Vector.empty,

    /** The number up to which nothing is spoken any more: it is given again under a new one. */
    silent: Int = 0
):
  import MeetingEvent.*

  // ── What is ────────────────────────────────────────────────────────────────

  def exists: Boolean   = invited.isDefined
  def attended: Boolean = exists && ended.isEmpty

  def inSpeech: Boolean = address.isDefined

  /** The latest seat of this id. A speech venue that cannot vouch for one makes it a new seat. */
  def seat(id: String): Option[Seat] = seats.findLast(_.id == id)
  def seatsHere: Vector[Seat]    = if ended.isDefined then Vector.empty else seats.filter(_.here)
  def unidentified: Vector[Seat] = seatsHere.filter(_.subject.isEmpty)
  def question(id: String): Option[Question]   = questions.find(_.id == id)
  def utterance(id: String): Option[Utterance] = utterances.find(_.id == id)
  def claim(id: String): Option[Claim]         = claims.find(_.id == id)
  def answer(question: String): Option[Given]  = answers.findLast(_.question == question)
  def ask(id: String): Option[Ask]             = asks.find(_.id == id)

  /** The name a person is known by here: the one the venue shows on their latest seat. */
  def nameOf(subject: String): String =
    seats.findLast(_.subject.contains(subject)).fold("somebody")(_.name)

  /** The leave the smith reads as this person under, while they are present. */
  def leaveOf(subject: String): Option[String] =
    if presence.isPresent(subject) then leaves.get(subject).flatMap(_.lastOption) else None

  /** Who else is in the meeting, for an answer to `asker`. */
  def audience(asker: String): Audience =
    Audience(presence.present - asker, unidentified.map(_.id).toSet)

  /** Whether a person may read what the meeting was given at a time. */
  def mayRead(subject: String, at: Instant): Boolean =
    presence.wasPresent(subject, at) || earlier.get(subject).exists(e => !at.isAfter(e.upTo))

  /** The one question of the smith's open to a person. Those after it wait. */
  def openAsk(subject: String): Option[Ask] =
    asks.find(a => a.of == subject && a.state == AskState.Open)

  /** When it became open: when it was asked, or when the one before it closed. */
  def openSince(ask: Ask): Instant =
    (ask.asked +: asks.takeWhile(_.id != ask.id).filter(_.of == ask.of).flatMap(_.closed)).max

  private def lapsesAt(ask: Ask, manner: Manner): Instant = openSince(ask).plus(manner.askLimit)

  // ── What is decided ────────────────────────────────────────────────────────

  type Decided = Either[Refusal, Vector[MeetingEvent]]

  private def decide(events: MeetingEvent*): Decided = Right(events.toVector)

  /** The events of `first`, then those `next` decides on the state they leave. */
  private def then_(first: Vector[MeetingEvent])(
      next: Meeting => Vector[MeetingEvent]
  ): Vector[MeetingEvent] = first ++ next(first.foldLeft(this)(_.apply(_)))

  private def attending[A](decided: => Either[Refusal, A]): Either[Refusal, A] =
    if !exists then Left(Refusal.NoMeeting)
    else if ended.isDefined then Left(Refusal.NotNow("the meeting has ended"))
    else decided

  private def asConvener[A](by: String, what: String)(
      decided: => Either[Refusal, A]
  ): Either[Refusal, A] =
    if !exists then Left(Refusal.NoMeeting)
    else if by != convener then Left(Refusal.NotAllowed(s"only the convener $what"))
    else decided

  def invite(
      venue: String,
      by: String,
      way: Addressing,
      at: Instant,
      address: Option[String] = None
  ): Decided =
    if exists then Left(Refusal.NotNow("the smith is already invited to this meeting"))
    else decide(Invited(id, venue, by, way, at, address))

  def setAddressing(by: String, way: Addressing, at: Instant): Decided =
    asConvener(by, "changes the way of addressing")(attending {
      if way == addressing then decide() else decide(AddressingSet(way, at))
    })

  def end(by: String, at: Instant): Decided =
    asConvener(by, "ends a meeting")(
      if ended.isDefined then decide() else decide(Ended(at, Some(EndedWhy.ByConvener)))
    )

  def remove(by: String, at: Instant): Decided =
    asConvener(by, "removes a meeting") {
      if ended.isEmpty then Left(Refusal.NotNow("the meeting has not ended; end it first"))
      else decide(Removed(at))
    }

  /** The smith arrives with the first seat: until then there is nobody to say anything to. */
  def seatJoined(
      seatId: String,
      name: String,
      at: Instant,
      voucher: Option[String] = None
  ): Decided = attending {
    val joined = SeatJoined(seatId, name, at, voucher)
    if inSpeech then
      if !hears then Left(Refusal.NotNow("no edge has told the seats of this meeting"))
      else if seatId == Meeting.Unnamed then
        Left(Refusal.NotNow(s"\"${Meeting.Unnamed}\" is not a seat's id"))
      else if seat(seatId).exists(s => s.here && s.voucher.isDefined && s.voucher == voucher) then
        decide()
      else Right(changed(Vector(SeatReport(seatId, name, voucher)), whole = false, at))
    else
      seat(seatId) match
        case Some(same) if same.here && same.name == name => decide()
        case Some(_)                                      =>
          Left(Refusal.NotNow("this seat id was used before; a seat that returns is new"))
        case None => Right(joined +: arrival(at))
  }

  private def arrival(at: Instant): Vector[MeetingEvent] =
    if seats.isEmpty then Vector(SmithSaid(None, SayingKind.Arrival, None, None, at))
    else Vector.empty

  def seatLeft(seatId: String, at: Instant): Decided =
    if !exists then Left(Refusal.NoMeeting)
    else if ended.isDefined || !seat(seatId).exists(_.here) then decide()
    else Right(then_(Vector(SeatLeft(seatId, at)))(_.emptied(at)))

  private def emptied(at: Instant): Vector[MeetingEvent] =
    if seats.nonEmpty && seats.forall(!_.here) then Vector(Ended(at, Some(EndedWhy.LastSeatLeft)))
    else Vector.empty

  // ── The edge ───────────────────────────────────────────────────────────────

  /** Whether what is said in the meeting reaches the smith. */
  def hears: Boolean = !inSpeech || edge.isDefined && away.isEmpty

  /** A meeting in a speech venue that no edge holds. */
  def wanted: Boolean = attended && inSpeech && edge.isEmpty

  def edgeTakes(edgeId: String, at: Instant): Decided = attending {
    if !inSpeech then Left(Refusal.NotNow("this meeting is not in a speech venue"))
    else
      edge match
        case Some(holds) if holds.id == edgeId => decide()
        case Some(_) => Left(Refusal.NotNow("another edge holds the seat of the smith"))
        case None    => decide(EdgeTook(edgeId, at))
  }

  /** What an edge that no longer holds the seat says of it is nothing. */
  private def ofHolder(edgeId: String)(events: => Vector[MeetingEvent]): Decided =
    if !exists then Left(Refusal.NoMeeting)
    else if attended && edge.exists(_.id == edgeId) then Right(events)
    else decide()

  def edgeLost(edgeId: String, at: Instant): Decided =
    ofHolder(edgeId)(Vector(EdgeLost(edgeId, at)))

  def edgeRefused(edgeId: String, why: String, at: Instant): Decided =
    ofHolder(edgeId)(Vector(EdgeRefused(edgeId, why, at)))

  /** The venue removed the smith, which does not come back. */
  def removedByVenue(edgeId: String, at: Instant): Decided =
    ofHolder(edgeId)(Vector(Ended(at, Some(EndedWhy.RemovedByVenue))))

  /**
   * Nobody has had the smith's seat for too long. An edge that is only trying again, in a venue
   * that refused the one before it, does not count as one that has it.
   */
  def noEdge(limit: Duration, at: Instant): Decided =
    val late = attended && inSpeech && away.exists(since => !at.isBefore(since.plus(limit)))
    if late && (edge.isEmpty || cannotSit.isDefined) then decide(Ended(at, Some(EndedWhy.NoEdge)))
    else decide()

  /** The venue's whole list of seats, from an edge that has just joined it or lost count. */
  def seatsReported(edgeId: String, reports: Vector[SeatReport], at: Instant): Decided = attending {
    if !edge.exists(_.id == edgeId) then
      Left(Refusal.NotNow("another edge holds the seat of the smith"))
    else
      val named = reports.filter(_.seat != Meeting.Unnamed).distinctBy(_.seat)
      // Worked out as it was before the report: what follows turns on the smith having been away.
      Right(SeatsReported(edgeId, at) +: changed(named, whole = true, at))
  }

  /**
   * The seats as a venue has them now, against those here. A seat stays only where the venue
   * vouches that it is the same joining: any other of its name or id has left, and what is there is
   * new.
   */
  private def changed(
      reports: Vector[SeatReport],
      whole: Boolean,
      at: Instant
  ): Vector[MeetingEvent] =
    def same(r: SeatReport)(s: Seat) =
      r.seat == s.id && r.voucher.isDefined && r.voucher == s.voucher
    val left = seatsHere.filter { s =>
      if whole then !reports.exists(same(_)(s)) else reports.exists(_.seat == s.id)
    }
    val joined = reports.filterNot(r => seatsHere.exists(same(r)))
    val events = left.map(s => SeatLeft(s.id, at)) ++
      joined.map(r => SeatJoined(r.seat, r.name, at, r.voucher))
    then_(events) { m =>
      val gone = m.emptied(at)
      if gone.nonEmpty then gone
      else if seats.isEmpty then if joined.isEmpty then Vector.empty else arrival(at)
      else
        away.filter(_ => whole) match
          case Some(since) => m.heardNothing(since, at)
          case None        => if joined.isEmpty then Vector.empty else m.withholdUnspoken(at)
    }

  /** The number under which an answer was last said to the meeting as it was given then. */
  def spokenOf(given_ : Given): Option[Int] =
    val next = answers.find(a => a.question == given_.question && a.seq > given_.seq).map(_.seq)
    said
      .findLast(s =>
        s.kind == SayingKind.Answer && s.about.contains(given_.question) && s.seq > given_.seq &&
          next.forall(s.seq < _)
      )
      .map(_.number)

  /** Whether something the smith said is still for a venue to speak. */
  def speaks(number: Int): Boolean =
    said.find(_.number == number).exists { s =>
      s.seat.isEmpty && s.number > silent &&
      (s.kind != SayingKind.Answer || unspokenAnswers.exists(_.number == number))
    }

  private def unspoken: Vector[Saying] =
    said.filter(s =>
      s.seat.isEmpty && s.number > silent && !speaking.get(s.number).exists(_.ended.isDefined)
    )

  /**
   * The answers the venue was given to speak and has not finished, which are still the meeting's.
   */
  private def unspokenAnswers: Vector[Saying] =
    unspoken.filter(s =>
      s.kind == SayingKind.Answer && s.about.flatMap(answer).exists(_.toMeeting) &&
        !said.exists(later => later.kind == s.kind && later.about == s.about && later.seq > s.seq)
    )

  private def heardNothing(since: Instant, at: Instant): Vector[MeetingEvent] =
    val notices = unspoken.filter(s => Meeting.SaidAgain(s.kind))
    val due     = (again ++ (unspokenAnswers ++ notices).map(_.number)).distinct.sorted
    Vector(
      HeardNothing(since, at, due),
      SmithSaid(None, SayingKind.HeardNothing, Some(s"$since/$at"), None, at)
    )

  /**
   * Who may hear an answer holds for as long as it is being spoken: a seat that joins before its
   * end makes it its asker's alone, whatever the venue did about it.
   */
  private def withholdUnspoken(at: Instant): Vector[MeetingEvent] =
    unspokenAnswers.flatMap(_.about).flatMap(question).foldLeft(Vector.empty[MeetingEvent]) {
      (sofar, q) =>
        then_(sofar)(
          _.withheld(q, WithheldWhy.SeatJoined, SayingKind.RestAlone, Set.empty, at)
        )
    }

  private def withheld(
      q: Question,
      why: WithheldWhy,
      notice: SayingKind,
      couldNotRead: Set[String],
      at: Instant
  ): Vector[MeetingEvent] =
    val here  = presence.isPresent(q.asker)
    val seats = if here then audience(q.asker).unidentified else Set.empty
    val kept  = AnswerWithheld(q.id, why, couldNotRead, seats, at)
    val told  = SmithSaid(None, notice, Some(q.id), None, at)
    if !here then
      // Kept for them alone, and nobody is asked anything.
      if why == WithheldWhy.SeatJoined then Vector(kept, told) else Vector(kept)
    else
      then_(Vector(kept, told))(
        _.asking(q.asker, AskKind.GiveToMeeting(q.id), couldNotRead, seats, at)
      )

  /** How far the venue has got with something it was given to speak. */
  def spoken(
      edgeId: String,
      number: Int,
      stopped: Option[SpeakingEnd],
      characters: Int,
      at: Instant
  ): Decided =
    ofHolder(edgeId) {
      val known = said.exists(s => s.number == number && s.seat.isEmpty)
      val sofar = speaking.getOrElse(number, Speaking())
      stopped match
        case _ if !known || sofar.ended.isDefined => Vector.empty
        case None if sofar.began.isDefined        => Vector.empty
        case None                                 => Vector(SpeakingBegan(number, at))
        case Some(how) => Vector(SpeakingStopped(number, how, characters.max(0), at))
    }

  /**
   * Gives again an answer that was not spoken when the edge was lost, to whom it may be given now.
   * As with `give`, nothing is decided where somebody came or went since the askings.
   */
  def giveAgain(
      number: Int,
      asked: Audience,
      disclosure: Disclosure,
      at: Instant
  ): Either[Refusal, Option[Vector[MeetingEvent]]] =
    val settled = SettledAgain(Vector(number), at)
    val due     = for
      saying <- said.find(_.number == number) if attended && again.contains(number)
      q      <- saying.about.flatMap(question)
      given_ <- answer(q.id)
    yield (q, given_)
    due match
      case None                                         => Right(Some(Vector.empty))
      case Some((_, given_)) if !given_.toMeeting       => Right(Some(Vector(settled)))
      case Some((q, _)) if !presence.isPresent(q.asker) =>
        val kept = withheld(q, WithheldWhy.EdgeReturned, SayingKind.AloneNotice, Set.empty, at)
        Right(Some(settled +: kept))
      case Some((q, _)) if audience(q.asker) != asked => Right(None)
      case Some((q, given_))                          =>
        def spoken = SmithSaid(None, SayingKind.Answer, Some(q.id), Some(q.utterance), at)
        Right(Some(settled +: (disclosure match
          case Disclosure.ToMeeting => Vector(spoken)
          // Its asker's yes was to these people and no others.
          case Disclosure.ToAskerAlone(couldNot)
              if given_.yes.isDefined && couldNot == given_.couldNotRead &&
                asked.unidentified == given_.unidentified =>
            Vector(spoken)
          case Disclosure.ToAskerAlone(couldNot) =>
            withheld(q, WithheldWhy.EdgeReturned, SayingKind.AloneNotice, couldNot, at))))

  /** Says again what else the smith had said and was not spoken, where it still holds. */
  def sayAgain(at: Instant): Decided =
    val notices = said.filter(s => again.contains(s.number) && s.kind != SayingKind.Answer)
    if !attended || notices.isEmpty then decide()
    else
      val still = notices.filter { s =>
        def about = s.about.flatMap(seat).filter(_.here)
        s.kind match
          case SayingKind.MayRead    => s.about.flatMap(ask).exists(_.state == AskState.Open)
          case SayingKind.Claimed    => about.exists(_.subject.isDefined)
          case SayingKind.HowToClaim => s.about.isEmpty || about.exists(_.subject.isEmpty)
          case _                     => true
      }
      Right(
        SettledAgain(notices.map(_.number), at) +:
          still.map(s => SmithSaid(None, s.kind, s.about, s.replyTo, at))
      )

  /** An answer is a while in coming: the meeting is told once that the smith is reading. */
  def stillReading(questionId: String, at: Instant): Decided =
    val told = said.exists(s => s.kind == SayingKind.Reading && s.about.contains(questionId))
    question(questionId) match
      case Some(q) if attended && inSpeech && hears && q.state == QuestionState.Asked && !told =>
        decide(SmithSaid(None, SayingKind.Reading, Some(q.id), Some(q.utterance), at))
      case _ => decide()

  // ── Claims ─────────────────────────────────────────────────────────────────

  def startClaim(claimId: String, subject: String, leaveCode: String, at: Instant): Decided =
    attending(decide(ClaimStarted(claimId, subject, leaveCode, at)))

  /** The leave was given, by `giver`. Only the claim's own person's leave gives a claim code. */
  def leaveGiven(
      claimId: String,
      leave: String,
      giver: String,
      hash: String,
      at: Instant
  ): Decided =
    attending {
      claim(claimId) match
        case Some(c) if c.state != ClaimState.LeaveAsked => decide()
        case Some(c) if c.subject != giver => decide(ClaimRefused(claimId, Some(leave), at))
        case Some(_) => decide(LeaveGiven(claimId, leave, at), ClaimCodeGiven(claimId, hash, at))
        case None    => Left(Refusal.NoMeeting)
    }

  def leaveNotGiven(claimId: String, lapsed: Boolean, at: Instant): Decided =
    claim(claimId) match
      case Some(c) if c.state == ClaimState.LeaveAsked =>
        decide(if lapsed then ClaimRanOut(claimId, at) else ClaimRefused(claimId, None, at))
      case Some(_) => decide()
      case None    => Left(Refusal.NoMeeting)

  /** Claims whose code was given and not said in time. */
  def runOut(at: Instant): Vector[MeetingEvent] =
    claims.collect { case c if ranOut(c, at) => ClaimRanOut(c.id, at) }

  private def ranOut(claim: Claim, at: Instant): Boolean =
    claim.state == ClaimState.CodeGiven &&
      claim.codeGiven.exists(given_ => !at.isBefore(given_.plus(ClaimCode.Lives)))

  private def claimSaid(words: String): Option[Claim] =
    val said = ClaimCode.candidates(words)
    claims.find(c => c.codeHash.exists(hash => said.exists(ClaimCode.hash(c.id, _) == hash)))

  /**
   * A long utterance is many guesses at a code, so a code in one claims nothing. Everybody has
   * heard it by then: its claim is refused, so that nobody else can say it.
   */
  private def proveClaim(
      claim: Claim,
      seat: Seat,
      words: String,
      at: Instant
  ): Vector[MeetingEvent] =
    def told = if seat.subject.isEmpty then tellHow(seat, None, at) else Vector.empty
    if claim.state != ClaimState.CodeGiven then told
    else if Spoken.words(words).sizeIs > ClaimCode.SaidWithin then
      ClaimRefused(claim.id, None, at) +: told
    else if seat.subject.isDefined then Vector(ClaimRefused(claim.id, None, at))
    else
      val told   = SmithSaid(None, SayingKind.Claimed, Some(seat.id), None, at)
      val proved = ClaimProved(claim.id, seat.id, at) +: Option.when(inSpeech)(told).toVector
      if presence.isPresent(claim.subject) then proved
      else then_(proved)(_.becamePresent(claim.subject, at))

  /**
   * What follows when a person becomes present. Where the meeting was given an answer they were not
   * present for, the meeting is told and the convener asked; where it was given none, what was said
   * then is theirs to read.
   */
  private def becamePresent(person: String, at: Instant): Vector[MeetingEvent] =
    val missed = answers.exists(a => a.toMeeting && !mayRead(person, a.at))
    if !missed then Vector(EarlierOpened(person, Earlier(at)))
    else
      val told = SmithSaid(None, SayingKind.Arrived, Some(person), None, at)
      if !presence.isPresent(convener) then Vector(told)
      else told +: asking(convener, AskKind.ReadEarlier(person, at), Set.empty, Set.empty, at)

  private def tellHow(seat: Seat, replyTo: Option[String], at: Instant): Vector[MeetingEvent] =
    if seat.toldHow.exists(told => at.isBefore(told.plusSeconds(60))) then Vector.empty
    else if inSpeech then
      // A speech venue says nothing to one seat, and this is nobody's secret.
      Vector(SmithSaid(None, SayingKind.HowToClaim, Some(seat.id), replyTo, at))
    else Vector(SmithSaid(Some(seat.id), SayingKind.HowToClaim, None, replyTo, at))

  // ── What is said ───────────────────────────────────────────────────────────

  /**
   * What one seat said. The same utterance again decides nothing. Words that were heard, and not
   * typed, are made plain before any rule reads them.
   */
  def heard(said: Said, manner: Manner, at: Instant): Decided = attending {
    val plain = Plain.of(said.words, manner.name, manner.heardAs)
    val told  = if inSpeech then said.copy(words = plain) else said
    val way   =
      if inSpeech then manner.copy(name = Plain.words(manner.name).mkString(" ")) else manner
    if utterance(said.utterance).isDefined then decide()
    else if !hears then Left(Refusal.NotNow("no edge holds the seat of the smith"))
    else if inSpeech && said.seat == Meeting.Unnamed then
      Right(then_(tidy(way, at))(_.hearUnnamed(told, way, at)))
    else
      seat(said.seat).filter(_.here) match
        case None       => Left(Refusal.NotNow("this seat is not in the meeting"))
        case Some(from) => Right(then_(tidy(way, at))(_.hear(told, from, way, at)))
  }

  /**
   * What was said from a seat the venue could not name. It is nobody's: it claims nothing, says yes
   * to nothing and asks nothing. A claim code among the words has been heard by everybody.
   */
  private def hearUnnamed(said: Said, manner: Manner, at: Instant): Vector[MeetingEvent] =
    def heard(kind: UtteranceKind) =
      Heard(said.utterance, said.seat, said.at, kind, Verdict.NotAsked, at)
    def lately = this.said.exists(s =>
      s.kind == SayingKind.HowToClaim && s.about.isEmpty && at.isBefore(s.at.plusSeconds(60))
    )
    if said.unclear then Vector(heard(UtteranceKind.Unclear))
    else
      claimSaid(said.words) match
        case Some(claim) =>
          val spent = Option.when(claim.state == ClaimState.CodeGiven)(
            ClaimRefused(claim.id, None, at)
          )
          heard(UtteranceKind.ClaimCode) +: spent.toVector
        case None =>
          val how = SmithSaid(None, SayingKind.HowToClaim, None, Some(said.utterance), at)
          val ask = Addressing.names(said.words, manner.name) && !lately
          heard(UtteranceKind.Said) +: Option.when(ask)(how).toVector

  /** Whether an unclaimed seat may have meant a claim code that was not heard as one. */
  private def meantACode(words: String): Boolean =
    val said = Spoken.words(words)
    inSpeech && claims.exists(_.state == ClaimState.CodeGiven) &&
    said.sizeIs <= ClaimCode.SaidWithin && said.exists(ClaimCode.known)

  private def hear(said: Said, from: Seat, manner: Manner, at: Instant): Vector[MeetingEvent] =
    def heard(kind: UtteranceKind, verdict: Verdict = Verdict.NotAsked) =
      Heard(said.utterance, said.seat, said.at, kind, verdict, at)

    // The order is the rule: a claim code is matched before anything else is made of the words.
    val open = from.subject.flatMap(openAsk)
    // In speech only a yes and nothing else is one: more may be the smith's own question, heard back
    // with a word of it wrong or with what it said next, and that asks nothing either. It rests on
    // no clock, since a stretch of speech is told only once it is over.
    val doubtful = inSpeech && (open.isDefined || asksAloud(at)) && Addressing
      .answer(said.words, manner.name)
      .isDefined &&
      !Addressing.bareAnswer(said.words, manner.name)
    val answer = Addressing.answer(said.words, manner.name).filterNot(_ => doubtful)
    if said.unclear then Vector(heard(UtteranceKind.Unclear))
    else
      claimSaid(said.words) match
        case Some(claim) =>
          then_(Vector(heard(UtteranceKind.ClaimCode)))(_.proveClaim(claim, from, said.words, at))
        case None =>
          (open, answer) match
            case (Some(ask), Some(yes)) =>
              val kind = if yes then UtteranceKind.Yes else UtteranceKind.No
              heard(kind) +: then_(answered(ask, said.utterance, yes, at))(_.nextAsk(ask.of, at))
            case _ =>
              from.subject match
                case None =>
                  heard(UtteranceKind.Said) +: (
                    if Addressing.names(said.words, manner.name) || meantACode(said.words) then
                      tellHow(from, Some(said.utterance), at)
                    else Vector.empty
                  )
                case Some(person) =>
                  val follows = lastReply.exists(r =>
                    r.subject == person && at.isBefore(r.at.plus(Addressing.FollowUpWithin))
                  )
                  val verdict =
                    if doubtful then Verdict.NotAsked
                    else Addressing.verdict(addressing, said.words, manner.name, follows)
                  then_(Vector(heard(UtteranceKind.Said, verdict)))(m =>
                    if verdict == Verdict.Asked then m.asked(said.utterance, at) else Vector.empty
                  )

  /**
   * How much of an answer the meeting had heard by a time, since it was last given, where that is
   * known. It is said again after an edge was lost, and what was heard before that nobody can tell.
   * An edge tells of a beginning before it tells of a seat, so of what it never said had begun none
   * was heard.
   */
  private def heardOf(question: String, by: Instant): Option[Int] =
    // Given again on its asker's yes, it is said from its first word.
    val since = answer(question).map(_.at)
    val each  = said
      .filter(s => s.kind == SayingKind.Answer && s.about.contains(question))
      .filter(s => !s.at.isAfter(by) && !since.exists(s.at.isBefore))
      .map(s => speaking.getOrElse(s.number, Speaking()))
      .map(s =>
        if s.ended.exists(_.how == SpeakingEnd.Left) then s.characters
        else s.characters.orElse(Option.when(s.began.isEmpty)(0))
      )
    if each.forall(_.isDefined) then each.lastOption.flatten else None

  /** Whether the smith is speaking a question that is answered with a yes, or only just was. */
  private def asksAloud(at: Instant): Boolean =
    Echo
      .spokenAt(this, at)
      .exists(n => said.exists(s => s.number == n && s.kind == SayingKind.MayRead))

  /** An utterance is a question: the smith was named, or the judge says it was asked. */
  def judgedAsked(utteranceId: String, at: Instant): Decided = attending(
    Right(asked(utteranceId, at))
  )

  private def asked(utteranceId: String, at: Instant): Vector[MeetingEvent] =
    utterance(utteranceId).filter(_.subject.isDefined).fold(Vector.empty) { u =>
      val id = Meeting.questionOf(u)
      if question(id).isDefined then Vector.empty else Vector(QuestionAsked(id, u.id, at))
    }

  // ── Questions of the smith's ───────────────────────────────────────────────

  private def asking(
      of: String,
      kind: AskKind,
      couldNotRead: Set[String],
      unidentified: Set[String],
      at: Instant
  ): Vector[MeetingEvent] =
    val ask = Ask(s"a-${asks.size + 1}", of, kind, at, couldNotRead, unidentified)
    then_(Vector(YesAsked(ask)))(m =>
      if m.openAsk(of).exists(_.id == ask.id) then m.sayAsk(ask, at) else Vector.empty
    )

  /** The convener is asked aloud; an asker is asked where nobody else reads it. */
  private def sayAsk(ask: Ask, at: Instant): Vector[MeetingEvent] = ask.kind match
    case _: AskKind.ReadEarlier =>
      Vector(SmithSaid(None, SayingKind.MayRead, Some(ask.id), None, at))
    case _: AskKind.GiveToMeeting => Vector.empty

  private def nextAsk(of: String, at: Instant): Vector[MeetingEvent] =
    openAsk(of).fold(Vector.empty)(sayAsk(_, at))

  private def answered(ask: Ask, utterance: String, yes: Boolean, at: Instant) =
    if !yes then Vector(NoSaid(ask.id, utterance, at))
    else
      val said = Yes(ask.of, at, utterance, ask.id)
      YesSaid(ask.id, said) +: (ask.kind match
        case AskKind.ReadEarlier(person, upTo) =>
          Vector(EarlierOpened(person, Earlier(upTo, Some(said))))
        case _: AskKind.GiveToMeeting => Vector.empty)

  /** Closes what stayed open too long, as if it was answered no. The next one is then open. */
  def lapse(manner: Manner, at: Instant): Vector[MeetingEvent] =
    asks.map(_.of).distinct.flatMap { who =>
      openAsk(who).filter(ask => !at.isBefore(lapsesAt(ask, manner))).fold(Vector.empty) { ask =>
        then_(Vector(AskLapsed(ask.id, at)))(_.nextAsk(who, at))
      }
    }

  /** What time alone has done: claim codes not said, and questions of the smith's not answered. */
  def tidy(manner: Manner, at: Instant): Vector[MeetingEvent] =
    then_(runOut(at))(_.lapse(manner, at))

  // ── Answers ────────────────────────────────────────────────────────────────

  /**
   * Gives an answer. `asked` is the audience the askings were made of; where somebody has come or
   * gone since, nothing is decided and the askings are made again, because who may hear an answer
   * is decided when it is given.
   */
  def give(
      questionId: String,
      asked: Audience,
      disclosure: Disclosure,
      at: Instant
  ): Either[Refusal, Option[Vector[MeetingEvent]]] =
    question(questionId) match
      case None                                      => Left(Refusal.NoMeeting)
      case Some(q) if q.state != QuestionState.Asked => Right(Some(Vector.empty))
      case Some(q) if !presence.isPresent(q.asker)   =>
        // Kept for them alone, and nobody is told or asked anything.
        Right(Some(Vector(AnswerGiven(q.id, How.ToAskerAlone, Set.empty, Set.empty, None, at))))
      case Some(q) if audience(q.asker) != asked => Right(None)
      case Some(q)                               =>
        disclosure match
          case Disclosure.ToMeeting =>
            Right(
              Some(
                Vector(
                  AnswerGiven(q.id, How.ToMeeting, Set.empty, Set.empty, None, at),
                  SmithSaid(None, SayingKind.Answer, Some(q.id), Some(q.utterance), at)
                )
              )
            )
          case Disclosure.ToAskerAlone(couldNotRead) =>
            val seats = asked.unidentified
            Right(
              Some(
                Vector(
                  AnswerGiven(q.id, How.ToAskerAlone, couldNotRead, seats, None, at),
                  SmithSaid(None, SayingKind.AloneNotice, Some(q.id), Some(q.utterance), at)
                ) ++ asking(q.asker, AskKind.GiveToMeeting(q.id), couldNotRead, seats, at)
              )
            )

  /**
   * Gives the meeting an answer on its asker's yes. Where who may not read it is no longer what the
   * asker was told, they are asked again with who it is now.
   */
  def release(
      askId: String,
      asked: Audience,
      couldNotRead: Set[String],
      at: Instant
  ): Either[Refusal, Option[Vector[MeetingEvent]]] =
    val released = for
      ask      <- ask(askId)
      yes      <- ask.yes
      question <- ask.kind match
        case AskKind.GiveToMeeting(id) => question(id)
        case _                         => None
    yield (ask, question, yes)
    released match
      case None                                                   => Left(Refusal.NoMeeting)
      case Some(_) if ended.isDefined                             => Right(Some(Vector.empty))
      case Some((_, q, _)) if answer(q.id).exists(_.toMeeting)    => Right(Some(Vector.empty))
      case Some((ask, q, _)) if asks.exists(isLaterOf(ask, q.id)) => Right(Some(Vector.empty))
      case Some((_, q, _)) if audience(q.asker) != asked          => Right(None)
      case Some((ask, q, yes))                                    =>
        val seats = asked.unidentified
        Right(
          Some(
            if ask.couldNotRead != couldNotRead || ask.unidentified != seats then
              asking(q.asker, AskKind.GiveToMeeting(q.id), couldNotRead, seats, at)
            else
              Vector(
                AnswerGiven(q.id, How.ToMeetingOnYes, couldNotRead, seats, Some(yes), at),
                SmithSaid(None, SayingKind.Answer, Some(q.id), Some(q.utterance), at)
              )
          )
        )

  /**
   * An asker said yes and the answer could not be given: they are told, and may say yes again. It
   * decides nothing where the answer was given after all, or they are not here to be told.
   */
  def notReleased(askId: String, at: Instant): Decided =
    val still = for
      ask <- ask(askId) if attended && ask.yes.isDefined
      q   <- ask.kind match
        case AskKind.GiveToMeeting(id) => question(id)
        case _                         => None
      if !answer(q.id).exists(_.toMeeting) && !asks.exists(isLaterOf(ask, q.id))
      seat <- seatOf(q)
    yield SmithSaid(Some(seat.id), SayingKind.NotReleased, Some(q.id), None, at) +:
      asking(ask.of, ask.kind, ask.couldNotRead, ask.unidentified, at)
    Right(still.getOrElse(Vector.empty))

  private def isLaterOf(ask: Ask, question: String)(other: Ask): Boolean =
    other.kind == AskKind.GiveToMeeting(question) && asks.indexOf(other) > asks.indexOf(ask)

  /** Ends a question with no answer, and tells its asker so, at their seat, if they are here. */
  def unanswered(questionId: String, why: Why, at: Instant): Decided =
    question(questionId) match
      case None                                      => Left(Refusal.NoMeeting)
      case Some(q) if q.state != QuestionState.Asked => decide()
      case Some(q)                                   =>
        val kind = if why == Why.AsksForChange then SayingKind.Changes else SayingKind.Unanswered
        val told =
          seatOf(q).map(s => SmithSaid(Some(s.id), kind, Some(q.id), Some(q.utterance), at))
        Right(QuestionUnanswered(q.id, why, at) +: told.toVector)

  /** The seat a question was asked from, or another its asker holds. */
  private def seatOf(question: Question): Option[Seat] =
    val held = seatsHere.filter(_.subject.contains(question.asker))
    held.find(s => utterance(question.utterance).exists(_.seat == s.id)).orElse(held.headOption)

  def leaveEnded(leave: String, at: Instant): Decided =
    if toEnd.contains(leave) then decide(LeaveEnded(leave, at)) else decide()

  // ── What an event does ─────────────────────────────────────────────────────

  private def gone(at: Instant): Meeting =
    val left   = presence.allLeft(at)
    val opened = claims.filter(_.state == ClaimState.CodeGiven).flatMap(_.leave)
    copy(presence = left, leaves = Map.empty, toEnd = toEnd ++ leaves.values.flatten ++ opened)

  private def claimed(id: String)(change: Claim => Claim): Meeting =
    copy(claims = claims.map(c => if c.id == id then change(c) else c))

  private def closing(id: String, state: AskState, at: Instant): Meeting =
    copy(asks = asks.map(a => if a.id == id then a.copy(state = state, closed = Some(at)) else a))

  private def settled(questionId: String, state: QuestionState): Meeting =
    copy(questions = questions.map(q => if q.id == questionId then q.copy(state = state) else q))

  private def replied(questionId: String, at: Instant): Meeting =
    copy(lastReply = question(questionId).map(q => LastReply(q.asker, q.id, at)))

  def apply(event: MeetingEvent): Meeting = event match
    case Invited(_, venue, by, way, at, address) =>
      copy(
        venue = venue,
        convener = by,
        addressing = way,
        invited = Some(at),
        address = address,
        away = address.map(_ => at)
      )
    case AddressingSet(way, _)               => copy(addressing = way)
    case SeatJoined(seat, name, at, voucher) =>
      copy(seats = seats :+ Seat(seat, name, at, voucher = voucher))
    case SeatLeft(id, at) =>
      val after =
        copy(seats = seats.map(s => if s.id == id && s.here then s.copy(left = Some(at)) else s))
      val person = seat(id).flatMap(_.subject)
      person.filterNot(p => after.seats.exists(s => s.here && s.subject.contains(p))).fold(after) {
        p =>
          after.copy(
            presence = presence.left(p, at),
            leaves = leaves - p,
            toEnd = toEnd ++ leaves.getOrElse(p, Vector.empty)
          )
      }
    case ClaimStarted(id, subject, code, _) => copy(claims = claims :+ Claim(id, subject, code))
    case LeaveGiven(id, leave, _)           => claimed(id)(_.copy(leave = Some(leave)))
    case ClaimCodeGiven(id, hash, at)       =>
      claimed(id)(
        _.copy(state = ClaimState.CodeGiven, codeHash = Some(hash), codeGiven = Some(at))
      )
    case ClaimProved(id, seatId, at) =>
      val c = claim(id)
      c.fold(this) { claim =>
        claimed(id)(_.copy(state = ClaimState.Proved)).copy(
          seats = seats.map(s =>
            if s.id == seatId && s.here then s.copy(subject = Some(claim.subject)) else s
          ),
          // What was said from it before they claimed it, and since it joined.
          utterances = utterances.map(u =>
            if u.seat == seatId && u.subject.isEmpty &&
              seat(seatId).forall(s => !u.heard.isBefore(s.joined))
            then u.copy(subject = Some(claim.subject))
            else u
          ),
          presence = presence.arrived(claim.subject, at),
          leaves = leaves.updated(
            claim.subject,
            leaves.getOrElse(claim.subject, Vector.empty) ++ claim.leave
          )
        )
      }
    case ClaimRefused(id, other, _) =>
      val leave = other.orElse(claim(id).flatMap(_.leave))
      claimed(id)(_.copy(state = ClaimState.Refused)).copy(toEnd = toEnd ++ leave)
    case ClaimRanOut(id, _) =>
      claimed(id)(_.copy(state = ClaimState.RanOut))
        .copy(toEnd = toEnd ++ claim(id).flatMap(_.leave))
    case Heard(id, seatId, said, kind, verdict, at) =>
      val subject = seat(seatId).flatMap(_.subject)
      copy(
        utterances = utterances :+
          Utterance(id, utterances.size + 1, seq + 1, seatId, subject, said, at, kind, verdict),
        seq = seq + 1,
        // Only the next thing the person says can follow a reply.
        lastReply = lastReply.filterNot(r => subject.contains(r.subject))
      )
    case QuestionAsked(id, utteranceId, at) =>
      val asker = utterance(utteranceId).flatMap(_.subject).getOrElse("")
      copy(questions = questions :+ Question(id, utteranceId, asker, at))
    case QuestionUnanswered(id, why, at) =>
      val ended = settled(id, QuestionState.Unanswered).replied(id, at)
      ended.copy(questions =
        ended.questions.map(q => if q.id == id then q.copy(why = Some(why)) else q)
      )
    case AnswerGiven(id, how, couldNotRead, unidentified, yes, at) =>
      settled(id, QuestionState.Answered)
        .copy(
          answers = answers :+ Given(id, how, at, seq + 1, couldNotRead, unidentified, yes),
          seq = seq + 1
        )
        .replied(id, at)
    case YesAsked(ask)    => copy(asks = asks :+ ask)
    case YesSaid(id, yes) =>
      val closed = closing(id, AskState.SaidYes, yes.at)
      closed.copy(asks = closed.asks.map(a => if a.id == id then a.copy(yes = Some(yes)) else a))
    case NoSaid(id, _, at)                           => closing(id, AskState.SaidNo, at)
    case AskLapsed(id, at)                           => closing(id, AskState.Lapsed, at)
    case EarlierOpened(person, e)                    => copy(earlier = earlier.updated(person, e))
    case SmithSaid(seatId, kind, about, replyTo, at) =>
      copy(
        said = said :+ Saying(said.size + 1, seq + 1, seatId, kind, about, replyTo, at),
        seq = seq + 1,
        seats =
          if kind != SayingKind.HowToClaim then seats
          else
            val told = seatId.orElse(about)
            seats.map(s => if told.contains(s.id) then s.copy(toldHow = Some(at)) else s)
      )
    case LeaveEnded(leave, _) => copy(toEnd = toEnd - leave)
    case Ended(at, why)       => gone(at).copy(ended = Some(at), endedWhy = why, edge = None)
    case Removed(_)           => this

    case EdgeTook(id, at)        => copy(edge = Some(Edge(id, at, said.size)), held = true)
    case EdgeLost(_, at)         => copy(edge = None, away = away.orElse(Some(at)))
    case EdgeRefused(_, why, at) =>
      copy(edge = None, away = away.orElse(Some(at)), cannotSit = Some(CannotSit(why, at)))
    case SeatsReported(_, _)      => copy(away = None, cannotSit = None)
    case HeardNothing(_, at, due) =>
      val left = unspoken.map { s =>
        val sofar = speaking.getOrElse(s.number, Speaking())
        s.number -> sofar.copy(ended = Some(SpeakingEnded(SpeakingEnd.Left, at)))
      }
      copy(speaking = speaking ++ left, again = due, silent = said.size)
    case SettledAgain(numbers, _)  => copy(again = again.filterNot(numbers.contains))
    case SpeakingBegan(number, at) =>
      copy(speaking = speaking.updated(number, Speaking(Some(at))))
    case SpeakingStopped(number, how, characters, at) =>
      val sofar = speaking.getOrElse(number, Speaking())
      val about = said.find(_.number == number)
      val now   = copy(speaking =
        speaking.updated(
          number,
          sofar.copy(characters = Some(characters), ended = Some(SpeakingEnded(how, at)))
        )
      )
      now.copy(answers = answers.map(a =>
        // Of the speech that was cut short, and not of one that followed its asker's yes.
        val cut = a.withheld.filter(w =>
          about.exists(s => s.about.contains(a.question) && !s.at.isAfter(w.at))
        )
        cut.fold(a)(w =>
          a.copy(withheld = Some(w.copy(characters = now.heardOf(a.question, w.at))))
        )
      ))
    case AnswerWithheld(id, why, couldNotRead, unidentified, at) =>
      copy(answers = answers.map { a =>
        if a.question == id && a.toMeeting then
          a.copy(
            how = How.ToAskerAlone,
            couldNotRead = couldNotRead,
            unidentified = unidentified,
            withheld = Some(Withheld(why, at, heardOf(id, at)))
          )
        else a
      })

object Meeting:

  /** Where the words are kept that a speech venue could not say the seat of. It is no seat. */
  val Unnamed = "unnamed"

  /** What the smith says to the meeting that is said again when it was not spoken. */
  private val SaidAgain: Set[SayingKind] = Set(
    SayingKind.Arrival,
    SayingKind.HowToClaim,
    SayingKind.AloneNotice,
    SayingKind.Arrived,
    SayingKind.MayRead,
    SayingKind.Claimed,
    SayingKind.RestAlone
  )

  /** A question's id follows from its utterance, so asking twice about one makes one question. */
  def questionOf(utterance: Utterance): String = s"q-${utterance.number}"
