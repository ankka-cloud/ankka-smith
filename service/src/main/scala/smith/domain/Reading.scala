package smith.domain

import java.time.Instant

/** What a reading was made of: what the platform reports, or an operation of a service. */
enum ReadingKind:
  case Platform, Operation

/**
 * How a reading ended. `Refused` is one the installation refused its person, or an operation that
 * is not a reading operation and so was never sent. `Failed` is one nothing answered.
 */
enum ReadingOutcome:
  case Answered, Refused, Failed

/** How the installation can be asked whether another person may make a reading. */
enum AskBy:
  /** Of the platform, about that person, as the asker. */
  case Readers

  /** Of the platform, about that person and each project the reading listed, as the asker. */
  case EachListed

  /** Of the service, by a `HEAD` on the same path under that person's own leave. */
  case Head

  /** It cannot be asked. */
  case Nobody

/**
 * One thing read for a question. It says what was read, and nothing of what the reading held.
 *
 * `what` is how a person reads it: `GET /services/shop`, or `shop/orders GET /late` for an
 * operation. `path` is the path as it was sent, which is what an asking repeats.
 */
final case class Reading(
    kind: ReadingKind,
    what: String,
    as: String,
    leave: String,
    at: Instant,
    outcome: ReadingOutcome,
    path: String,
    askBy: AskBy,
    project: Option[String] = None,
    service: Option[String] = None,
    operation: Option[String] = None,
    /** The ids of the projects it listed, for the asking and for nothing else. */
    listed: Vector[String] = Vector.empty
):
  def answered: Boolean = outcome == ReadingOutcome.Answered

/** Whether another person present may make a reading. */
enum MayRead:
  case Yes, No, CannotSay

/** One asking: about whom, of which reading, under whose leave, and what came back. */
final case class Asking(
    about: String,
    of: String,
    how: AskBy,
    under: Option[String],
    mayRead: MayRead,
    at: Instant
)

/** The readings an answer rests on, in the order they were made. */
final case class Basis(readings: Vector[Reading] = Vector.empty):
  def +(reading: Reading): Basis = Basis(readings :+ reading)
  def answered: Vector[Reading]  = readings.filter(_.answered)
  def failed: Vector[Reading]    = readings.filter(_.outcome == ReadingOutcome.Failed)

  /** The names of what was read: its projects, services and operations. */
  def names: Set[String] =
    answered.flatMap(r => r.project.toVector ++ r.service ++ r.operation ++ r.listed).toSet

  /** True when nothing read answers anything: there is nothing for an answer to rest on. */
  def isEmpty: Boolean = answered.isEmpty

  /** What an answer resting on this is about, which is what a surface is steered to. */
  def about: About =
    val services = answered.flatMap(r => r.service.map(s => (r.project.getOrElse(""), s))).distinct
    if answered.exists(_.kind == ReadingKind.Operation) then About.TheAnswer
    else if services.sizeIs == 1 then About.Service(services.head._1, services.head._2)
    else
      answered.flatMap(_.project).distinct match
        case Vector(project) => About.Project(project)
        case _               => About.TheAnswer

/** What an answer is about. */
enum About:
  case Project(id: String)
  case Service(project: String, name: String)
  case TheAnswer
