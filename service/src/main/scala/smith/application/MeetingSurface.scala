package smith.application

import ankka.core.*
import ankka.sdk.*
import ankka.surface.*
import smith.application.Calls.*
import smith.domain.*

import java.time.Instant

/** The surfaces the smith steers: a meeting's, by the meeting's id, and one for each person. */
object MeetingSurface
    extends SurfaceCompanion(
      ComponentId("surface"),
      Vocabulary(
        shapes = Set("presence", "estate", "service", "answer"),
        homeShape = "presence",
        anchorKinds = Set("project", "service", "answer"),
        pendingKinds = Set("give-to-meeting")
      )
    ):
  def ofPerson(subject: String): String = s"person/$subject"

object MeetingSurfaceRows extends SurfaceRowsCompanion(ComponentId("surface-rows"), MeetingSurface)

/** Moves the surfaces to what an answer is about, by the rule for who may hear it. */
final class SurfaceSteerer(context: ConsumerContext) extends Consumer[MeetingEvent, Nothing]:

  import MeetingEvent.*

  private def client = context.componentClient

  def onMessage(event: MeetingEvent): Effect =
    val id = messageContext.subject
    event match
      case invited: Invited     => open(id, id, invited.at)
      case given_ : AnswerGiven =>
        client.meetingIfAny(id).foreach { meeting =>
          if given_.how == How.ToAskerAlone then own(meeting, given_.question, given_.at)
          else
            val about = client.answer(id, given_.question).about
            open(id, id, given_.at)
            move(id, shown(id, given_.question, about, given_.at))
            settled(meeting, given_.question, given_.at)
        }
      case YesAsked(ask) =>
        for meeting <- client.meetingIfAny(id); question <- questionOf(ask) do
          own(meeting, question, ask.asked)
      case NoSaid(ask, _, at) => closed(id, ask, at)
      case AskLapsed(ask, at) => closed(id, ask, at)
      case YesSaid(ask, yes)  => closed(id, ask, yes.at)
      case Ended(at)          =>
        if client.meetingIfAny(id).isDefined then
          open(id, id, at)
          move(id, Move(shape = Some("presence"), clearAnchor = true, at = at))
      case _ => ()
    effects.done()

  private def questionOf(ask: Ask): Option[String] = ask.kind match
    case AskKind.GiveToMeeting(question) => Some(question)
    case _                               => None

  private def closed(meeting: String, ask: String, at: Instant): Unit =
    for
      m        <- client.meetingIfAny(meeting)
      question <- m.ask(ask).flatMap(questionOf)
    do settled(m, question, at)

  /**
   * The asker's own surface, on their answer, with the smith's question about it if one is open.
   */
  private def own(meeting: Meeting, question: String, at: Instant): Unit =
    meeting.question(question).foreach { q =>
      val surface = MeetingSurface.ofPerson(q.asker)
      val anchor  = SurfaceSteerer.anchor(meeting.id, question)
      val asked   = meeting.openAsk(q.asker).filter(questionOf(_).contains(question))
      open(surface, surface, at)
      move(
        surface,
        Move(
          shape = Some("answer"),
          anchor = Some(anchor),
          pending =
            asked.map(a => Pending("give-to-meeting", Map("answer" -> anchor.id, "ask" -> a.id))),
          clearPending = asked.isEmpty,
          at = at
        )
      )
    }

  private def settled(meeting: Meeting, question: String, at: Instant): Unit =
    meeting.question(question).foreach { q =>
      val surface = client.forEventSourcedEntity(EntityId(MeetingSurface.ofPerson(q.asker)))
      val about   = SurfaceSteerer.anchor(meeting.id, question).id
      if SurfaceSteerer
          .read(client, MeetingSurface.ofPerson(q.asker))
          .flatMap(_.pending)
          .exists(_.fields.get("answer").contains(about))
      then surface.call(MeetingSurface.move).invoke(Move(clearPending = true, at = at)): Unit
    }

  private def shown(meeting: String, question: String, about: About, at: Instant): Move =
    val (shape, anchor) = SurfaceSteerer.shows(meeting, question, about)
    Move(shape = Some(shape), anchor = Some(anchor), at = at)

  private def open(id: String, owner: String, at: Instant): Unit =
    if SurfaceSteerer.read(client, id).isEmpty then
      try
        client
          .forEventSourcedEntity(EntityId(id))
          .call(MeetingSurface.open)
          .invoke(Open(owner, None, at)): Unit
      catch case e: CommandError if e.code == ErrorCode.Conflict => ()

  private def move(id: String, move: Move): Unit =
    client.forEventSourcedEntity(EntityId(id)).call(MeetingSurface.move).invoke(move): Unit

object SurfaceSteerer:

  def anchor(meeting: String, question: String): Anchor = Anchor("answer", s"$meeting/$question")

  /** The shape and the anchor an answer is shown by. */
  def shows(meeting: String, question: String, about: About): (String, Anchor) = about match
    case About.Project(project)    => ("estate", Anchor("project", project))
    case About.Service(project, s) => ("service", Anchor("service", s"$project/$s"))
    case About.TheAnswer           => ("answer", anchor(meeting, question))

  /**
   * A meeting's surface as one person may see it: at rest where what it is about comes only from
   * answers they were not present for and have not been let read. It then has the version before,
   * so that what it hides is newer than it once they may see it.
   */
  def seenBy(client: ComponentClient, meeting: Meeting, subject: String)(all: Surface): Surface =
    def showsWhatTheyRead = meeting.answers.reverseIterator
      .filter(a => a.toMeeting && meeting.mayRead(subject, a.at))
      .exists { a =>
        val about = client.answer(meeting.id, a.question).about
        all.anchor.contains(shows(meeting.id, a.question, about)._2)
      }
    if all.anchor.isEmpty || showsWhatTheyRead then all
    else
      all.copy(
        shape = "presence",
        anchor = None,
        modifiers = Map.empty,
        pending = None,
        rail = Nil,
        version = all.version - 1
      )

  def read(client: ComponentClient, id: String): Option[Surface] =
    try Some(client.forEventSourcedEntity(EntityId(id)).call(MeetingSurface.get).invoke())
    catch case e: CommandError if e.code == ErrorCode.NotFound => None

object SurfaceSteerers
    extends Consumer.Companion[SurfaceSteerer, MeetingEvent, Nothing](
      componentId = ComponentId("surface-steerer"),
      source = ChangeSource.eventsOf(MeetingEntity)
    ):
  def create(context: ConsumerContext) = new SurfaceSteerer(context)
