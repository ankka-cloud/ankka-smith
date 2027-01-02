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
    returning: ReturningFlows,
    waker: Wakers,
    watch: EdgeWatches
) extends Consumer[MeetingEvent, Nothing]:

  private def client = context.componentClient

  def onMessage(event: MeetingEvent): Effect =
    val id = messageContext.subject
    event match
      case said: MeetingEvent.SmithSaid => client.meetingIfAny(id).foreach(say(_, said))
      case heard: MeetingEvent.Heard    => client.meetingIfAny(id).foreach(work(_, heard))
      case yes: MeetingEvent.YesSaid    => client.meetingIfAny(id).foreach(release(_, yes))
      case invited: MeetingEvent.Invited if invited.address.isDefined => watch.watch(id)
      case asked: MeetingEvent.QuestionAsked                          =>
        client.meetingIfAny(id).filter(_.inSpeech).foreach { _ =>
          watch.readingOn(id, asked.question, asked.at)
        }
      case nothing: MeetingEvent.HeardNothing if nothing.again.nonEmpty =>
        val work = s"$id/r-${nothing.to.toEpochMilli}"
        waker.watch(work, release = false, returning = true)
        client.forWorkflow(EntityId(work)).call(returning.start).invoke(ToReturn(id)): Unit
      case _ => ()
    effects.done()

  private def say(meeting: Meeting, event: MeetingEvent.SmithSaid): Unit =
    // Two that are the same in everything but their number are said in the same words.
    for
      saying <- meeting.said
      if saying.at == event.at && saying.kind == event.kind && saying.seat == event.seat &&
        saying.about == event.about
    do
      val answer = saying.about.map(client.answer(meeting.id, _))
      val words  = Sayings.words(meeting, saying, wiring.name, answer)
      val isAn   = saying.kind == SayingKind.Answer
      // Of an answer, only the names in its basis are stressed; its text is never read for marks.
      val names = if isAn then answer.fold(Set.empty)(_.basis.names) else Set.empty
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
            saying.at,
            Some(Marks.mark(words, names, times = !isAn))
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
      // Its words are kept just after it is heard. The work waits for them, and not this, which
      // would hold up every meeting read with this one.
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
    returning: ReturningFlows,
    waker: Wakers,
    watch: EdgeWatches
) extends Consumer.Companion[MeetingFollower, MeetingEvent, Nothing](
      componentId = ComponentId("meeting-follower"),
      source = ChangeSource.eventsOf(MeetingEntity)
    ):
  def create(context: ConsumerContext) =
    new MeetingFollower(context, wiring, questions, releases, returning, waker, watch)
