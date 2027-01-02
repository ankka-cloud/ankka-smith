package smith.application

import ankka.core.*
import ankka.sdk.*

import java.time.Instant
import scala.concurrent.duration.DurationInt

/** A piece of work to look at until it has ended, or until it can no longer be under way. */
final case class Wake(work: String, release: Boolean, until: Instant, returning: Boolean = false)

/**
 * Calls the work that is under way. A workflow whose process stopped goes on from where it was only
 * when something calls it, and after a restart nothing else would: its asker would never be told
 * that there was no answer.
 */
final class Waker(
    context: TimedActionContext,
    questions: QuestionFlows,
    releases: ReleaseFlows,
    returning: ReturningFlows
) extends TimedAction:

  def wake(wake: Wake): Effect =
    val flow  = context.componentClient.forWorkflow(EntityId(wake.work))
    val ended =
      if wake.returning then flow.call(returning.ended).invoke()
      else if wake.release then flow.call(releases.ended).invoke()
      else flow.call(questions.ended).invoke()
    if ended || context.dueTime.isAfter(wake.until) then context.timers.delete(context.timerName)
    effects.done()

final class Wakers(
    wiring: Wiring,
    questions: QuestionFlows,
    releases: ReleaseFlows,
    returning: ReturningFlows
) extends TimedAction.Companion[Waker](ComponentId("waker")):
  given Serializer[Wake] = Codecs.serializer[Wake]("wake")

  def create(context: TimedActionContext) =
    new Waker(context, questions, releases, returning)

  private val wake = handler("wake")(_.wake)

  /** Set before the work begins, so that no work is under way without it. */
  def watch(work: String, release: Boolean, returning: Boolean = false): Unit =
    val until = Instant.now().plusMillis((wiring.answerLimit + 10.minutes).toMillis)
    wiring
      .timers()
      .createRecurringTimer(
        s"wake/$work",
        Wakers.Every,
        Wakers.Every,
        wake.deferred(Wake(work, release, until, returning))
      )

object Wakers:
  private val Every = 5.seconds
