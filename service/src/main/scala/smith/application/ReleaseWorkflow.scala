package smith.application

import ankka.core.*
import ankka.core.Serializers.given
import ankka.sdk.*
import smith.application.Calls.*
import smith.domain.*

import scala.concurrent.duration.DurationInt

final case class ToRelease(meeting: String, ask: String, question: String)
final case class Releasing(on: Option[ToRelease] = None, ended: Boolean = false)

/**
 * What follows an asker's yes: who may not read the answer is asked again, and then it is given.
 */
final class ReleaseWorkflow(context: WorkflowContext, wiring: Wiring, flows: ReleaseFlows)
    extends Workflow[Releasing]:

  def emptyState: Releasing = Releasing()

  override def settings: WorkflowSettings =
    WorkflowSettings.builder
      .defaultStepTimeout(20.seconds)
      .defaultRecovery(RecoverStrategy.maxRetries(2).failoverTo(flows.notReleased))
      .stepRecovery(flows.notReleased, RecoverStrategy.maxRetries(10))
      .build

  def start(release: ToRelease): Effect[Done] =
    if currentState.on.isDefined then effects.reply(Done)
    else
      effects.updateState(Releasing(Some(release))).transitionTo(flows.release.ref).thenReply(Done)

  def ended: Effect[Boolean] = effects.reply(currentState.ended)

  def releaseStep(): StepEffect =
    val on     = currentState.on.get
    val client = context.componentClient
    val reader = Reader(wiring.readings(context.leaves), wiring.clock)
    Disclosing(client, reader, wiring.askingsWithin).settle(on.meeting, on.question) {
      (_, audience, how) =>
        val couldNot = how match
          case Disclosure.ToMeeting              => Set.empty[String]
          case Disclosure.ToAskerAlone(couldNot) => couldNot
        Act.Release(on.ask, audience, couldNot, wiring.clock.instant())
    }
    end

  /** The asker said yes and hears that it came to nothing. */
  def notReleasedStep(): StepEffect =
    val on     = currentState.on.get
    val client = context.componentClient
    if client.meetingIfAny(on.meeting).isDefined then
      client.act(on.meeting, Act.NotReleased(on.ask, wiring.clock.instant())): Unit
    end

  private def end: StepEffect = stepEffects.updateState(currentState.copy(ended = true)).thenEnd

final class ReleaseFlows(wiring: Wiring)
    extends Workflow.Companion[ReleaseWorkflow, Releasing](
      ComponentId("release"),
      Codecs.serializer[Releasing]("release-state")
    ):
  given Serializer[ToRelease]          = Codecs.serializer[ToRelease]("to-release")
  def create(context: WorkflowContext) = new ReleaseWorkflow(context, wiring, this)
  val release                          = step("release")(_.releaseStep())
  val notReleased                      = step("not-released")(_.notReleasedStep())
  val start                            = command("start")(_.start)
  val ended                            = command("ended")(_.ended)
