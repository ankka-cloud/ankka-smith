package smith.application

import ankka.core.*
import ankka.core.Serializers.given
import ankka.sdk.*
import smith.application.Calls.*
import smith.domain.*

import scala.concurrent.duration.DurationInt

final case class ToReturn(meeting: String)
final case class ReturningOn(on: Option[ToReturn] = None, ended: Boolean = false)

/**
 * What follows an edge that took the smith's seat after another had lost it, once the meeting was
 * told that nothing was heard: each answer that was not spoken to its end is given again, to whom
 * it may be given now, and then what else the smith had said is said again.
 */
final class Returning(context: WorkflowContext, wiring: Wiring, flows: ReturningFlows)
    extends Workflow[ReturningOn]:

  def emptyState: ReturningOn = ReturningOn()

  override def settings: WorkflowSettings =
    WorkflowSettings.builder
      .defaultStepTimeout(20.seconds)
      .defaultRecovery(RecoverStrategy.maxRetries(10))
      .build

  def start(returning: ToReturn): Effect[Done] =
    if currentState.on.isDefined then effects.reply(Done)
    else
      effects
        .updateState(ReturningOn(Some(returning)))
        .transitionTo(flows.answers.ref)
        .thenReply(Done)

  def ended: Effect[Boolean] = effects.reply(currentState.ended)

  /** One answer at a time, on the step's own thread: only there are its leaves good. */
  def answersStep(): StepEffect =
    val on     = currentState.on.get
    val client = context.componentClient
    val next   = for
      meeting  <- client.meetingIfAny(on.meeting).filter(_.attended)
      saying   <- meeting.said.find(s => meeting.again.contains(s.number) && isAnswer(s))
      question <- saying.about
    yield (saying.number, question)
    next match
      case None                     => stepEffects.thenTransitionTo(flows.notices.ref)
      case Some((number, question)) =>
        val reader = Reader(wiring.readings(context.leaves), wiring.clock)
        Disclosing(client, reader, wiring.askingsWithin).settle(on.meeting, question) {
          (_, audience, how) => Act.GiveAgain(number, audience, how, wiring.clock.instant())
        }
        stepEffects.thenTransitionTo(flows.answers.ref)

  private def isAnswer(saying: Saying) = saying.kind == SayingKind.Answer

  def noticesStep(): StepEffect =
    val on     = currentState.on.get
    val client = context.componentClient
    if client.meetingIfAny(on.meeting).isDefined then
      client.act(on.meeting, Act.SayAgain(wiring.clock.instant())): Unit
    stepEffects.updateState(currentState.copy(ended = true)).thenEnd

final class ReturningFlows(wiring: Wiring)
    extends Workflow.Companion[Returning, ReturningOn](
      ComponentId("returning"),
      Codecs.serializer[ReturningOn]("returning-on")
    ):
  given Serializer[ToReturn]           = Codecs.serializer[ToReturn]("to-return")
  def create(context: WorkflowContext) = new Returning(context, wiring, this)
  val answers                          = step("answers")(_.answersStep())
  val notices                          = step("notices")(_.noticesStep())
  val start                            = command("start")(_.start)
  val ended                            = command("ended")(_.ended)
