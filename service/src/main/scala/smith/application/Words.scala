package smith.application

import ankka.core.*
import ankka.core.Serializers.given
import ankka.sdk.*

/**
 * What was said in one utterance. Kept apart from the meeting's events so that it can be removed.
 *
 * `takenBack` stays when the words go: a venue that sends the utterance again does not put them
 * back.
 */
final case class Uttered(
    meeting: String,
    number: Int,
    words: Option[String],
    takenBack: Boolean = false
)

final class UtteranceWords(context: KeyValueEntityContext) extends KeyValueEntity[Uttered]:

  def emptyState: Uttered =
    val (meeting, number) = Numbered.parse(context.entityId)
    Uttered(meeting, number, None)

  def keep(words: String): Effect[Done] =
    if currentState.takenBack || currentState.words.isDefined then effects.reply(Done)
    else effects.updateState(currentState.copy(words = Some(words))).thenReply(_ => Done)

  def takeBack: Effect[Done] =
    effects.updateState(currentState.copy(words = None, takenBack = true)).thenReply(_ => Done)

  def get: ReadOnlyEffect[Uttered] = effects.reply(currentState)
  def remove: Effect[Done]         = effects.deleteEntity().thenReply(_ => Done)

object UtteranceWords
    extends KeyValueEntity.Companion[UtteranceWords, Uttered](
      ComponentId("utterance-words"),
      Codecs.serializer[Uttered]("uttered")
    ):
  given Serializer[Uttered]                  = Codecs.serializer[Uttered]("uttered")
  def create(context: KeyValueEntityContext) = new UtteranceWords(context)
  val keep                                   = command("keep")(_.keep)
  val takeBack                               = command("take-back")(_.takeBack)
  val get                                    = query("get")(_.get)
  val remove                                 = command("remove")(_.remove)

/** What the smith said, as a venue is given it. `seat` is the one it is for, when it is for one. */
final case class SmithWords(
    meeting: String,
    number: Int,
    seat: Option[String],
    kind: String,
    words: String,
    replyTo: Option[String],
    at: java.time.Instant,
    /** The words with the smith's marks, for a venue that speaks them. */
    marked: Option[String] = None,
    /** How much of it a speech venue spoke, where that has ended. */
    spoken: Option[SpokenPart] = None
)

final case class SpokenPart(characters: Option[Int], ended: String)

final class SaidWords(@scala.annotation.unused context: KeyValueEntityContext)
    extends KeyValueEntity[Option[SmithWords]]:
  def emptyState: Option[SmithWords]       = None
  def put(words: SmithWords): Effect[Done] =
    // Written again when its event is delivered again, which knows nothing of how it was spoken.
    val spoken = words.spoken.orElse(currentState.flatMap(_.spoken))
    effects.updateState(Some(words.copy(spoken = spoken))).thenReply(_ => Done)

  def spoke(part: SpokenPart): Effect[Done] = currentState match
    case None        => effects.reply(Done)
    case Some(words) =>
      effects.updateState(Some(words.copy(spoken = Some(part)))).thenReply(_ => Done)
  def get: ReadOnlyEffect[Option[SmithWords]] = effects.reply(currentState)
  def remove: Effect[Done]                    = effects.deleteEntity().thenReply(_ => Done)

object SaidWords
    extends KeyValueEntity.Companion[SaidWords, Option[SmithWords]](
      ComponentId("said-words"),
      Codecs.serializer[Option[SmithWords]]("said-words")
    ):
  given Serializer[SpokenPart]               = Codecs.serializer[SpokenPart]("spoken-part")
  given Serializer[SmithWords]               = Codecs.serializer[SmithWords]("smith-words")
  given Serializer[Option[SmithWords]]       = Codecs.serializer[Option[SmithWords]]("said-words")
  def create(context: KeyValueEntityContext) = new SaidWords(context)
  val put                                    = command("put")(_.put)
  val spoke                                  = command("spoke")(_.spoke)
  val get                                    = query("get")(_.get)
  val remove                                 = command("remove")(_.remove)

/** The id of a numbered thing of a meeting. A venue's own ids never become ids here. */
object Numbered:
  def apply(meeting: String, number: Int): EntityId = EntityId(s"$meeting/$number")
  def parse(id: String): (String, Int)              =
    val at = id.lastIndexOf('/')
    (id.take(at), id.drop(at + 1).toIntOption.getOrElse(0))
