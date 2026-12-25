package smith.application

import ankka.core.*
import ankka.sdk.*
import smith.application.Calls.*
import smith.domain.*

/**
 * Does what the meeting decided: writes what the smith says, and starts the work on a question. A
 * change is delivered until it is handled, so a restart loses none of it.
 */
final class MeetingFollower(
    context: ConsumerContext,
    wiring: Wiring,
    questions: QuestionFlows,
    releases: ReleaseFlows,
    waker: Wakers
) extends Consumer[MeetingEvent, Nothing]:

  private def client = context.componentClient

  def onMessage(event: MeetingEvent): Effect =
    val id = messageContext.subject
    event match
      case said: MeetingEvent.SmithSaid => client.meetingIfAny(id).foreach(say(_, said))
      case heard: MeetingEvent.Heard    => client.meetingIfAny(id).foreach(work(_, heard))
      case yes: MeetingEvent.YesSaid    => client.meetingIfAny(id).foreach(release(_, yes))
      case _                            => ()
    effects.done()

  private def say(meeting: Meeting, event: MeetingEvent.SmithSaid): Unit =
    // Two that are the same in everything but their number are said in the same words.
    for
      saying <- meeting.said
      if saying.at == event.at && saying.kind == event.kind && saying.seat == event.seat &&
        saying.about == event.about
    do
      val words = Sayings.words(
        meeting,
        saying,
        wiring.name,
        saying.about.flatMap(client.answer(meeting.id, _).text)
      )
      client
        .forKeyValueEntity(Numbered(meeting.id, saying.number))
        .call(SaidWords.put)
        .invoke(
          SmithWords(
            meeting.id,
            saying.number,
            saying.seat,
            Sayings.wire(saying.kind),
            words,
            saying.replyTo,
            saying.at
          )
        ): Unit

  private def work(meeting: Meeting, event: MeetingEvent.Heard): Unit =
    val judge = event.verdict match
      case Verdict.Asked           => Some(Judging.No)
      case Verdict.Judge(followUp) => Some(if followUp then Judging.AsFollowUp else Judging.AsAny)
      case Verdict.NotAsked        => None
    for
      how       <- judge
      utterance <- meeting.utterance(event.utterance)
    do
      // Its words are kept just after it is heard. Until they are, this is delivered again.
      val kept = client
        .forKeyValueEntity(Numbered(meeting.id, utterance.number))
        .call(UtteranceWords.get)
        .invoke()
      if kept.words.isEmpty && !kept.takenBack then
        throw IllegalStateException("the words of this utterance are not kept yet")
      val question = Meeting.questionOf(utterance)
      waker.watch(s"${meeting.id}/$question", release = false)
      client
        .forWorkflow(EntityId(s"${meeting.id}/$question"))
        .call(questions.start)
        .invoke(ToWorkOn(meeting.id, utterance.id, question, how)): Unit

  private def release(meeting: Meeting, event: MeetingEvent.YesSaid): Unit =
    meeting.ask(event.ask).map(_.kind) match
      case Some(AskKind.GiveToMeeting(question)) =>
        waker.watch(s"${meeting.id}/${event.ask}", release = true)
        client
          .forWorkflow(EntityId(s"${meeting.id}/${event.ask}"))
          .call(releases.start)
          .invoke(ToRelease(meeting.id, event.ask, question)): Unit
      case _ => ()

final class MeetingFollowers(
    wiring: Wiring,
    questions: QuestionFlows,
    releases: ReleaseFlows,
    waker: Wakers
) extends Consumer.Companion[MeetingFollower, MeetingEvent, Nothing](
      componentId = ComponentId("meeting-follower"),
      source = ChangeSource.eventsOf(MeetingEntity)
    ):
  def create(context: ConsumerContext) =
    new MeetingFollower(context, wiring, questions, releases, waker)
