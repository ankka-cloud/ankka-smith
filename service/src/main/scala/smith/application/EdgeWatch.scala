package smith.application

import ankka.core.*
import ankka.sdk.*
import smith.application.Calls.*

import java.time.{Duration as JavaDuration, Instant}
import scala.concurrent.duration.{DurationInt, DurationLong}

final case class Watched(meeting: String)
final case class ReadingOn(meeting: String, question: String)

/**
 * What only time brings about in a speech venue: an edge that has stopped saying that it holds the
 * seat, a meeting no edge has come to, and a question that has had no answer yet. A timer is kept
 * where the meetings are, so a restart of the smith loses none.
 */
final class EdgeWatch(context: TimedActionContext, wiring: Wiring) extends TimedAction:

  private def client = context.componentClient
  private def now    = wiring.clock.instant()

  def look(watched: Watched): Effect =
    client.meetingIfAny(watched.meeting).filter(_.attended) match
      case None =>
        client.forKeyValueEntity(EntityId(watched.meeting)).call(EdgeHold.remove).invoke(): Unit
        context.timers.delete(context.timerName)
      case Some(meeting) =>
        val at = now
        meeting.edge.foreach { edge =>
          val hold = client.forKeyValueEntity(EntityId(meeting.id)).call(EdgeHold.get).invoke()
          // Its hold is written just after the meeting gives it the seat.
          val grace  = edge.since.plusMillis(wiring.speech.edgeHold.toMillis)
          val lapsed =
            if hold.edge.contains(edge.id) then hold.lapsed(at) else !at.isBefore(grace)
          if lapsed then client.act(meeting.id, Act.EdgeGone(edge.id, at)): Unit
        }
        client.act(meeting.id, Act.NoEdge(wiring.speech.edgeLimit.toMillis, at)): Unit
    effects.done()

  def reading(on: ReadingOn): Effect =
    if client.meetingIfAny(on.meeting).isDefined then
      client.act(on.meeting, Act.StillReading(on.question, now)): Unit
    effects.done()

final class EdgeWatches(wiring: Wiring)
    extends TimedAction.Companion[EdgeWatch](ComponentId("edge-watch")):
  given Serializer[Watched]   = Codecs.serializer[Watched]("edge-watched")
  given Serializer[ReadingOn] = Codecs.serializer[ReadingOn]("edge-reading-on")

  def create(context: TimedActionContext) = new EdgeWatch(context, wiring)

  private val look    = handler("look")(_.look)
  private val reading = handler("reading")(_.reading)

  /** Looks at a meeting in a speech venue until it has ended. */
  def watch(meeting: String): Unit =
    wiring
      .timers()
      .createRecurringTimer(
        s"edge/$meeting",
        EdgeWatches.Every,
        EdgeWatches.Every,
        look.deferred(Watched(meeting))
      )

  /** Says that the smith is reading, a while after a question was asked, if it still is then. */
  def readingOn(meeting: String, question: String, asked: Instant): Unit =
    val sofar = JavaDuration.between(asked, wiring.clock.instant()).toMillis.millis
    wiring
      .timers()
      .createSingleTimer(
        s"reading/$meeting/$question",
        (wiring.speech.readingAfter - sofar).max(1.milli),
        reading.deferred(ReadingOn(meeting, question))
      )

object EdgeWatches:
  private val Every = 2.seconds
