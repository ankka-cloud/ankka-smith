package smith.application

import ankka.core.{Codecs, ComponentId}
import ankka.sdk.*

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
