package smith.application

import smith.domain.*

import java.time.format.DateTimeFormatter
import java.time.{Instant, ZoneOffset}

/** What the smith says, word for word, for everything but an answer. */
object Sayings:

  def wire(kind: SayingKind): String = kind match
    case SayingKind.Arrival     => "arrival"
    case SayingKind.HowToClaim  => "how-to-claim"
    case SayingKind.Answer      => "answer"
    case SayingKind.AloneNotice => "alone-notice"
    // The question to the convener is part of telling the meeting that somebody arrived.
    case SayingKind.Arrived | SayingKind.MayRead        => "arrived"
    case SayingKind.Changes                             => "changes"
    case SayingKind.Unanswered | SayingKind.NotReleased => "unanswered"
    case SayingKind.Reading                             => "reading"
    case SayingKind.HeardNothing                        => "heard-nothing"
    case SayingKind.Claimed                             => "claimed"
    case SayingKind.RestAlone                           => "rest-alone"

  /** A time as it is said, which `Marks` has read as one. */
  private def clock(at: Instant): String =
    DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneOffset.UTC).format(at)

  private def howToClaim(meeting: Meeting): String =
    // Read aloud, an id is no help; whoever is in the meeting has where it is.
    if meeting.inSpeech then
      "To claim a seat, sign in to the installation and start a claim in this meeting. Give the " +
        "smith leave, and then say the claim code from your seat."
    else
      s"To claim a seat, sign in to the installation and start a claim in the meeting ${meeting.id}, " +
        "give the smith leave, and then say the claim code from your seat."

  private def unidentified(meeting: Meeting, seats: Set[String]): Vector[String] =
    seats.toVector.sorted.flatMap(meeting.seat).map(_.name)

  private def quoted(names: Vector[String]): String =
    names.map(n => s"\"$n\"").mkString(", ")

  def words(meeting: Meeting, saying: Saying, name: String, answer: => Option[Answer]): String =
    val about = saying.about.getOrElse("")
    saying.kind match
      case SayingKind.Arrival if meeting.inSpeech =>
        s"I am the smith, ${name.capitalize}. I answer questions about what is running here. I " +
          "answer only a person who has claimed a seat, and only with what that person may read. " +
          s"${howToClaim(meeting)} I keep the words I hear. To take yours back, sign in and take " +
          "back your words in this meeting."
      case SayingKind.Arrival =>
        s"I am the smith, ${name.capitalize}. I answer questions about what is running here, only " +
          s"for a person who has claimed a seat, and only with what that person may read. " +
          howToClaim(meeting)
      case SayingKind.HowToClaim if meeting.inSpeech =>
        val seat =
          meeting.seat(about).fold("The seat that spoke")(s => s"The seat named \"${s.name}\"")
        s"$seat is an unidentified seat, so I read nothing for it. ${howToClaim(meeting)}"
      case SayingKind.Reading      => "I am reading."
      case SayingKind.HeardNothing =>
        val times = about.split('/').map(at => Sayings.clock(Instant.parse(at)))
        s"I heard nothing from ${times.head} to ${times.last}, UTC. If you asked me something then, " +
          "ask me again."
      case SayingKind.Claimed =>
        val seat = meeting.seat(about).fold("")(_.name)
        s"The seat named \"$seat\" is claimed. Whatever is said from it is said by $seat."
      case SayingKind.RestAlone =>
        val asker = meeting.question(about).fold("the asker")(q => meeting.nameOf(q.asker))
        s"A seat joined while I was answering, so I gave the rest of the answer to $asker alone."
      case SayingKind.HowToClaim =>
        "Nobody has claimed this seat, so I read nothing for it. " + howToClaim(meeting)
      case SayingKind.Answer => answer.flatMap(_.text).getOrElse("The answer has been removed.")
      case SayingKind.AloneNotice =>
        val asker  = meeting.question(about).fold("the asker")(q => meeting.nameOf(q.asker))
        val alone  = meeting.answer(about)
        val seats  = unidentified(meeting, alone.fold(Set.empty)(_.unidentified))
        val notice =
          s"I gave $asker an answer that not everyone present may read, so I gave it to them alone."
        if seats.isEmpty then notice
        else if seats.sizeIs == 1 then
          s"$notice The seat named ${quoted(seats)} is an unidentified seat. ${howToClaim(meeting)}"
        else
          s"$notice The seats named ${quoted(seats)} are unidentified seats. ${howToClaim(meeting)}"
      case SayingKind.Arrived =>
        s"${meeting.nameOf(about)} was not present for an answer the meeting was given."
      case SayingKind.MayRead =>
        meeting.ask(about).map(a => (a.of, a.kind)) match
          case Some((convener, AskKind.ReadEarlier(person, _))) =>
            val who = meeting.nameOf(person)
            s"${meeting.nameOf(convener)}, may $who read what the meeting was given while $who was " +
              s"not present? Some of it $who may not be allowed to ask for. " + sayYes(name)
          case _ => ""
      case SayingKind.Changes    => "I change nothing. I only read, and answer from what I read."
      case SayingKind.Unanswered =>
        meeting.question(about).flatMap(_.why) match
          case Some(Why.NothingReadable) =>
            val who = meeting.question(about).fold("you")(q => meeting.nameOf(q.asker))
            s"I can read nothing as $who that answers the question."
          case Some(Why.ReadingsFailed) =>
            val failed = answer.fold(Vector.empty)(_.basis.failed.map(_.what).distinct)
            s"I could not read ${failed.mkString(", ")}, so I have no answer."
          case Some(Why.DidNotWork) => "Something I need to answer did not work. Ask me again."
          case _                    => "There was no answer in time."

      case SayingKind.NotReleased =>
        // Whether it is asked now or waits: a yes said now is to the question that is open.
        val next  = meeting.asks.findLast(_.kind == AskKind.GiveToMeeting(about))
        val then_ = next.flatMap(mayGive(meeting, _, name))
        ("I could not give the meeting your answer." +: then_.toVector).mkString(" ")

  private def sayYes(name: String): String =
    s"Say \"${name.capitalize}, yes\" or \"${name.capitalize}, no\"."

  /** The smith's question to an asker, which only they read. */
  def giveToMeeting(meeting: Meeting, ask: Ask, name: String): String =
    val people = ask.couldNotRead.toVector.sorted.map(meeting.nameOf)
    val seats  = unidentified(meeting, ask.unidentified)
    val who    =
      if people.isEmpty then None
      else Some(s"${quoted(people)} may not read this answer.")
    val unknown = Option.when(seats.nonEmpty)(
      s"Nobody has claimed the seat named ${seats.map(n => s"\"$n\"").mkString(" or ")}."
    )
    val followed = Option.when(people.isEmpty && seats.isEmpty)(
      "This answer follows one that not everyone present may read."
    )
    Vector(who, unknown, followed, mayGive(meeting, ask, name)).flatten.mkString(" ")

  /** A yes is to the open question alone, so no other says how to say one. */
  private def mayGive(meeting: Meeting, ask: Ask, name: String): Option[String] = ask.state match
    case AskState.Open if meeting.openAsk(ask.of).exists(_.id == ask.id) =>
      Some(s"Should I give it to the meeting? ${sayYes(name)}")
    case AskState.Open =>
      Some("I ask whether to give it to the meeting once my question before it is answered.")
    case _ => None
