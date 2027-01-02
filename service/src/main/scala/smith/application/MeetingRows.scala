package smith.application

import ankka.core.{Codecs, ComponentId}
import ankka.sdk.*
import smith.domain.MeetingEvent

import java.time.Instant

/** What was said in a meeting, by its number there. */
final class UtteranceRowsView extends View[Uttered, Uttered]:
  def onChange(uttered: Uttered): Effect = effects.updateRow(uttered)

object UtteranceRows
    extends View.Companion[UtteranceRowsView, Uttered, Uttered](
      ComponentId("utterance-rows"),
      ChangeSource.stateOf(UtteranceWords),
      Codecs.serializer[Uttered]("utterance-row")
    ):
  def create(context: ViewComponentContext) = new UtteranceRowsView

/** What the smith said in a meeting, in order: what a venue is given. */
final class SaidRowsView extends View[Option[SmithWords], SmithWords]:
  def onChange(words: Option[SmithWords]): Effect =
    words.fold(effects.ignore())(effects.updateRow)

object SaidRows
    extends View.Companion[SaidRowsView, Option[SmithWords], SmithWords](
      ComponentId("said-rows"),
      ChangeSource.stateOf(SaidWords),
      Codecs.serializer[SmithWords]("said-row")
    ):
  def create(context: ViewComponentContext) = new SaidRowsView

/** The answers of a meeting. */
final class AnswerRowsView extends View[Answer, Answer]:
  def onChange(answer: Answer): Effect = effects.updateRow(answer)

object AnswerRows
    extends View.Companion[AnswerRowsView, Answer, Answer](
      ComponentId("answer-rows"),
      ChangeSource.stateOf(AnswerEntity),
      Codecs.serializer[Answer]("answer-row")
    ):
  def create(context: ViewComponentContext) = new AnswerRowsView

/** A meeting in a speech venue that has not ended. `held` is whether an edge has its seat. */
final case class Wanted(meeting: String, address: String, since: Instant, held: Boolean)

/** What an edge with no meeting looks for. */
final class WantedRowsView extends View[MeetingEvent, Wanted]:
  import MeetingEvent.*
  def onChange(event: MeetingEvent): Effect = event match
    case Invited(id, _, _, _, at, Some(address)) =>
      effects.updateRow(Wanted(id, address, at, held = false))
    case _: EdgeTook                 => holds(true)
    case _: (EdgeLost | EdgeRefused) => holds(false)
    case _: (Ended | Removed)        => effects.deleteRow()
    case _                           => effects.ignore()

  private def holds(held: Boolean): Effect =
    rowState.fold(effects.ignore())(row => effects.updateRow(row.copy(held = held)))

object WantedRows
    extends View.Companion[WantedRowsView, MeetingEvent, Wanted](
      ComponentId("wanted-rows"),
      ChangeSource.eventsOf(MeetingEntity),
      Codecs.serializer[Wanted]("wanted-row")
    ):
  def create(context: ViewComponentContext) = new WantedRowsView
