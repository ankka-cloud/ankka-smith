package smith.application

import ankka.core.*
import ankka.core.Serializers.given
import ankka.sdk.*

import java.time.Instant

/** Which edge holds a meeting's seat, and until when it does if it does not say so again. */
final case class Hold(edge: Option[String] = None, until: Option[Instant] = None):
  def lapsed(at: Instant): Boolean = until.forall(!at.isBefore(_))

final case class Holding(edge: String, at: Instant, until: Instant)

/**
 * The hold of a meeting's seat, which its edge renews every other second. It is kept apart from the
 * meeting so that a renewal is not an event of it: who holds the seat is the meeting's to decide.
 */
final class EdgeHold(@scala.annotation.unused context: KeyValueEntityContext)
    extends KeyValueEntity[Hold]:
  def emptyState: Hold = Hold()

  /** For the edge the meeting has just given its seat. */
  def take(by: Holding): Effect[Done] =
    effects.updateState(Hold(Some(by.edge), Some(by.until))).thenReply(_ => Done)

  def renew(by: Holding): Effect[Done] =
    if !currentState.edge.contains(by.edge) then
      effects.error("another edge holds the seat of the smith", ErrorCode.Conflict)
    else if currentState.lapsed(by.at) then
      effects.error("the hold of this edge ran out", ErrorCode.Conflict)
    else take(by)

  def get: ReadOnlyEffect[Hold] = effects.reply(currentState)
  def remove: Effect[Done]      = effects.deleteEntity().thenReply(_ => Done)

object EdgeHold
    extends KeyValueEntity.Companion[EdgeHold, Hold](
      ComponentId("edge-hold"),
      Codecs.serializer[Hold]("edge-hold")
    ):
  given Serializer[Hold]                     = Codecs.serializer[Hold]("edge-hold")
  given Serializer[Holding]                  = Codecs.serializer[Holding]("edge-holding")
  def create(context: KeyValueEntityContext) = new EdgeHold(context)
  val take                                   = command("take")(_.take)
  val renew                                  = command("renew")(_.renew)
  val get                                    = query("get")(_.get)
  val remove                                 = command("remove")(_.remove)
