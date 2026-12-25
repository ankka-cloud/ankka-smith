package smith.application

import ankka.sdk.{ComponentClient, Leaves, TimerScheduler}
import smith.domain.*

import java.time.{Clock, Duration as JavaDuration}
import scala.concurrent.duration.{DurationInt, FiniteDuration}

/** What the components are given that is not ankka's: the settings, the clock and the readings. */
final case class Wiring(
    name: String,
    answerLimit: FiniteDuration,
    askLimit: FiniteDuration,
    clock: Clock,
    readings: Leaves => Readings,
    timers: () => TimerScheduler
):
  val manner: Manner = Manner(name, JavaDuration.ofMillis(askLimit.toMillis))

  /** How long askings may take, of the time a question has. */
  val askingsWithin: FiniteDuration = (answerLimit / 4).min(10.seconds)

  /** Its name as it says it of itself. */
  val spoken: String = name.capitalize

/** The components, made with what they are given. */
final class Components(val wiring: Wiring):
  val agent: SmithAgents         = SmithAgents(wiring)
  val judge: AddressingJudges    = AddressingJudges(wiring)
  val questions: QuestionFlows   = QuestionFlows(wiring, agent, judge)
  val releases: ReleaseFlows     = ReleaseFlows(wiring)
  val waker: Wakers              = Wakers(wiring, questions, releases)
  val follower: MeetingFollowers = MeetingFollowers(wiring, questions, releases, waker)
  val leaveEnder: LeaveEnders    = LeaveEnders(wiring)

  val descriptors: Seq[ankka.core.ComponentDescriptor] = Seq(
    MeetingEntity.descriptor,
    UtteranceWords.descriptor,
    SaidWords.descriptor,
    AnswerEntity.descriptor,
    UtteranceRows.descriptor,
    SaidRows.descriptor,
    AnswerRows.descriptor,
    MeetingSurface.descriptor,
    MeetingSurfaceRows.descriptor,
    agent.descriptor,
    judge.descriptor,
    questions.descriptor,
    releases.descriptor,
    waker.descriptor,
    follower.descriptor,
    leaveEnder.descriptor,
    SurfaceSteerers.descriptor
  )

/** The calls the components and endpoints share. */
object Calls:
  import ankka.core.EntityId

  extension (client: ComponentClient)
    def meeting(id: String): Meeting =
      client.forEventSourcedEntity(EntityId(id)).call(MeetingEntity.get).invoke()

    /** None once it has been removed. */
    def meetingIfAny(id: String): Option[Meeting] =
      try Some(client.meeting(id))
      catch case e: ankka.core.CommandError if e.code == ankka.core.ErrorCode.NotFound => None

    def act(id: String, act: Act): Acted =
      client.forEventSourcedEntity(EntityId(id)).call(MeetingEntity.act).invoke(act)

    def answer(meeting: String, question: String): Answer =
      client.forKeyValueEntity(AnswerEntity.id(meeting, question)).call(AnswerEntity.get).invoke()

    def words(meeting: String, number: Int): Option[String] =
      client
        .forKeyValueEntity(Numbered(meeting, number))
        .call(UtteranceWords.get)
        .invoke()
        .words
