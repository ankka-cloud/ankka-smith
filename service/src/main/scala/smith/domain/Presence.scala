package smith.domain

import java.time.Instant

/** A time a person was present, from claiming a seat until their last seat left. */
final case class Interval(from: Instant, to: Option[Instant] = None):
  def holds(at: Instant): Boolean = !at.isBefore(from) && to.forall(at.isBefore)

/** When each person was present in a meeting. */
final case class Presence(by: Map[String, Vector[Interval]] = Map.empty):

  def present: Set[String] = by.collect {
    case (who, times) if times.exists(_.to.isEmpty) => who
  }.toSet

  def isPresent(subject: String): Boolean = present.contains(subject)

  /** Whether they are present now or were at some time. */
  def everPresent(subject: String): Boolean = by.contains(subject)

  def wasPresent(subject: String, at: Instant): Boolean =
    by.getOrElse(subject, Vector.empty).exists(_.holds(at))

  /** Present from `at`. Somebody already present, who claims a second seat, stays as they were. */
  def arrived(subject: String, at: Instant): Presence =
    if isPresent(subject) then this
    else Presence(by.updated(subject, by.getOrElse(subject, Vector.empty) :+ Interval(at)))

  def left(subject: String, at: Instant): Presence =
    by.get(subject).fold(this) { times =>
      Presence(
        by.updated(subject, times.map(t => if t.to.isEmpty then t.copy(to = Some(at)) else t))
      )
    }

  def allLeft(at: Instant): Presence = present.foldLeft(this)((all, who) => all.left(who, at))
