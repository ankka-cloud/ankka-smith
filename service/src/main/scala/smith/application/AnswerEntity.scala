package smith.application

import ankka.core.*
import ankka.core.Serializers.given
import ankka.sdk.*
import smith.domain.*

/**
 * An answer: its text, the readings it rests on and what was asked about the people present. How it
 * was given, and to whom, is the meeting's. `context` is the answers its question was understood
 * from.
 */
final case class Answer(
    meeting: String = "",
    question: String = "",
    asker: String = "",
    begun: Boolean = false,
    text: Option[String] = None,
    basis: Basis = Basis(),
    askings: Vector[Asking] = Vector.empty,
    context: Vector[String] = Vector.empty
):
  def about: About = basis.about

final case class Begin(meeting: String, question: String, asker: String, context: Vector[String])

final class AnswerEntity(@scala.annotation.unused context: KeyValueEntityContext)
    extends KeyValueEntity[Answer]:
  def emptyState: Answer = Answer()

  /**
   * False when it was begun before: a question is worked on once, so that a restart in the middle
   * ends it rather than making its readings again.
   */
  def begin(begin: Begin): Effect[Boolean] =
    if currentState.begun then effects.reply(false)
    else
      effects
        .updateState(
          Answer(begin.meeting, begin.question, begin.asker, begun = true, context = begin.context)
        )
        .thenReply(_ => true)

  def read(reading: Reading): Effect[Done] =
    update(currentState.copy(basis = currentState.basis + reading))
  def write(text: String): Effect[Done]            = update(currentState.copy(text = Some(text)))
  def asked(askings: Vector[Asking]): Effect[Done] = update(currentState.copy(askings = askings))
  def get: ReadOnlyEffect[Answer]                  = effects.reply(currentState)
  def remove: Effect[Done]                         = effects.deleteEntity().thenReply(_ => Done)

  private def update(answer: Answer): Effect[Done] =
    if !currentState.begun then effects.error("this answer was not begun", ErrorCode.Conflict)
    else effects.updateState(answer).thenReply(_ => Done)

object AnswerEntity
    extends KeyValueEntity.Companion[AnswerEntity, Answer](
      ComponentId("answer"),
      Codecs.serializer[Answer]("answer")
    ):
  given Serializer[Answer]         = Codecs.serializer[Answer]("answer")
  given Serializer[Begin]          = Codecs.serializer[Begin]("answer-begin")
  given Serializer[Reading]        = Codecs.serializer[Reading]("answer-reading")
  given Serializer[Vector[Asking]] = Codecs.serializer[Vector[Asking]]("answer-askings")

  def create(context: KeyValueEntityContext)          = new AnswerEntity(context)
  def id(meeting: String, question: String): EntityId = EntityId(s"$meeting/$question")

  val begin  = command("begin")(_.begin)
  val read   = command("read")(_.read)
  val write  = command("write")(_.write)
  val asked  = command("asked")(_.asked)
  val get    = query("get")(_.get)
  val remove = command("remove")(_.remove)
