package smith.domain

import java.time.{Duration, Instant}

final case class Seat(
    id: String,
    name: String,
    joined: Instant,
    left: Option[Instant] = None,
    subject: Option[String] = None,
    toldHow: Option[Instant] = None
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

/** How an answer was given. An answer given to the asker alone is given again on their yes. */
final case class Given(
    question: String,
    how: How,
    at: Instant,
    seq: Long,
    couldNotRead: Set[String] = Set.empty,
    unidentified: Set[String] = Set.empty,
    yes: Option[Yes] = None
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
  case Invited(id: String, venue: String, convener: String, addressing: Addressing, at: Instant)
  case AddressingSet(addressing: Addressing, at: Instant)
  case SeatJoined(seat: String, name: String, at: Instant)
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
  case Ended(at: Instant)
  case Removed(at: Instant)

/** Why something was refused, in the terms an endpoint answers it in. */
enum Refusal(val words: String):
  case NoMeeting                   extends Refusal("no such meeting")
  case NotAllowed(because: String) extends Refusal(because)
  case NotNow(because: String)     extends Refusal(because)

/** What a venue says was said. */
final case class Said(utterance: String, seat: String, at: Instant, words: String)

/**
 * What the rules need that is not the meeting's: the smith's name, and how long a question stays.
 */
final case class Manner(name: String, askLimit: Duration)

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
    ended: Option[Instant] = None
):
  import MeetingEvent.*

  // ── What is ────────────────────────────────────────────────────────────────

  def exists: Boolean   = invited.isDefined
  def attended: Boolean = exists && ended.isEmpty

  def seat(id: String): Option[Seat] = seats.find(_.id == id)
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

  def invite(venue: String, by: String, way: Addressing, at: Instant): Decided =
    if exists then Left(Refusal.NotNow("the smith is already invited to this meeting"))
    else decide(Invited(id, venue, by, way, at))

  def setAddressing(by: String, way: Addressing, at: Instant): Decided =
    asConvener(by, "changes the way of addressing")(attending {
      if way == addressing then decide() else decide(AddressingSet(way, at))
    })

  def end(by: String, at: Instant): Decided =
    asConvener(by, "ends a meeting")(if ended.isDefined then decide() else decide(Ended(at)))

  def remove(by: String, at: Instant): Decided =
    asConvener(by, "removes a meeting") {
      if ended.isEmpty then Left(Refusal.NotNow("the meeting has not ended; end it first"))
      else decide(Removed(at))
    }

  /** The smith arrives with the first seat: until then there is nobody to say anything to. */
  def seatJoined(seatId: String, name: String, at: Instant): Decided = attending {
    seat(seatId) match
      case Some(same) if same.here && same.name == name => decide()
      case Some(_)                                      =>
        Left(Refusal.NotNow("this seat id was used before; a seat that returns is new"))
      case None =>
        val joined = Vector(SeatJoined(seatId, name, at))
        Right(
          if seats.isEmpty then joined :+ SmithSaid(None, SayingKind.Arrival, None, None, at)
          else joined
        )
  }

  def seatLeft(seatId: String, at: Instant): Decided =
    if !exists then Left(Refusal.NoMeeting)
    else if ended.isDefined || !seat(seatId).exists(_.here) then decide()
    else
      Right(
        then_(Vector(SeatLeft(seatId, at)))(m =>
          if m.seats.forall(!_.here) then Vector(Ended(at)) else Vector.empty
        )
      )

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
      val proved = Vector(ClaimProved(claim.id, seat.id, at))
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
    else Vector(SmithSaid(Some(seat.id), SayingKind.HowToClaim, None, replyTo, at))

  // ── What is said ───────────────────────────────────────────────────────────

  /** What one seat said. The same utterance again decides nothing. */
  def heard(said: Said, manner: Manner, at: Instant): Decided = attending {
    seat(said.seat).filter(_.here) match
      case _ if utterance(said.utterance).isDefined => decide()
      case None       => Left(Refusal.NotNow("this seat is not in the meeting"))
      case Some(from) => Right(then_(tidy(manner, at))(_.hear(said, from, manner, at)))
  }

  private def hear(said: Said, from: Seat, manner: Manner, at: Instant): Vector[MeetingEvent] =
    def heard(kind: UtteranceKind, verdict: Verdict = Verdict.NotAsked) =
      Heard(said.utterance, said.seat, said.at, kind, verdict, at)

    // The order is the rule: a claim code is matched before anything else is made of the words.
    val open   = from.subject.flatMap(openAsk)
    val answer = Addressing.answer(said.words, manner.name)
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
                  if Addressing.names(said.words, manner.name) then
                    tellHow(from, Some(said.utterance), at)
                  else Vector.empty
                )
              case Some(person) =>
                val follows = lastReply.exists(r =>
                  r.subject == person && at.isBefore(r.at.plus(Addressing.FollowUpWithin))
                )
                val verdict = Addressing.verdict(addressing, said.words, manner.name, follows)
                then_(Vector(heard(UtteranceKind.Said, verdict)))(m =>
                  if verdict == Verdict.Asked then m.asked(said.utterance, at) else Vector.empty
                )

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
    case Invited(_, venue, by, way, at) =>
      copy(venue = venue, convener = by, addressing = way, invited = Some(at))
    case AddressingSet(way, _)      => copy(addressing = way)
    case SeatJoined(seat, name, at) => copy(seats = seats :+ Seat(seat, name, at))
    case SeatLeft(id, at)           =>
      val after  = copy(seats = seats.map(s => if s.id == id then s.copy(left = Some(at)) else s))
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
          seats =
            seats.map(s => if s.id == seatId then s.copy(subject = Some(claim.subject)) else s),
          utterances = utterances.map(u =>
            if u.seat == seatId then u.copy(subject = Some(claim.subject)) else u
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
          else seats.map(s => if seatId.contains(s.id) then s.copy(toldHow = Some(at)) else s)
      )
    case LeaveEnded(leave, _) => copy(toEnd = toEnd - leave)
    case Ended(at)            => gone(at).copy(ended = Some(at))
    case Removed(_)           => this

object Meeting:

  /** A question's id follows from its utterance, so asking twice about one makes one question. */
  def questionOf(utterance: Utterance): String = s"q-${utterance.number}"
