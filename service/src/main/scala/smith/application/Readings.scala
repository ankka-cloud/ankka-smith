package smith.application

import ankka.agent.Json
import smith.domain.*

import java.net.URLEncoder
import java.nio.charset.StandardCharsets.UTF_8
import java.time.Clock

/** What came back from the installation. */
enum Reached:
  case Answered(status: Int, body: String)

  /** The leave no longer reads anything: it was ended, ran out or was refused. */
  case LeaveRefused(why: String)
  case NoAnswer(why: String)

/**
 * The only way the smith reaches the installation, always under a leave a person gave for this
 * meeting. `LeaveReadings` is the only implementation the service runs with.
 */
trait Readings:
  def platform(leave: String, path: String): Reached
  def service(
      leave: String,
      project: String,
      name: String,
      method: String,
      path: String,
      body: Option[String] = None
  ): Reached

/** An operation a service describes. */
final case class Operation(
    id: String,
    method: String,
    path: String,
    summary: Option[String],
    parameters: Vector[String],
    reads: Boolean,
    answersForCaller: Boolean
):
  def named(name: String): Boolean =
    Vector(id, s"$method $path").contains(name) || summary.exists(_.equalsIgnoreCase(name))

/**
 * A reading that was made, and what it held. What it held is given to the model and kept nowhere.
 */
final case class Made(reading: Reading, content: String)

/** Makes readings and askings, as contracts/readings.md lists them, and no others. */
final class Reader(readings: Readings, clock: Clock):

  import Reader.*

  def projects(as: String, leave: String): Made =
    val reached = readings.platform(leave, "/projects")
    val made    = platform(as, leave, "/projects", AskBy.Nobody, None, None, reached)
    // Taken from the whole list: what the model is given of it may be cut.
    val listed = reached match
      case Reached.Answered(200, body) => Reader.ids(body)
      case _                           => Vector.empty
    if listed.isEmpty then made
    else made.copy(reading = made.reading.copy(askBy = AskBy.EachListed, listed = listed))

  def servicesOf(as: String, leave: String, project: String): Made =
    val path = s"/services/${part(project)}"
    platform(as, leave, path, AskBy.Readers, Some(project), None, readings.platform(leave, path))

  def service(as: String, leave: String, project: String, name: String): Made =
    val path    = s"/services/${part(project)}/${part(name)}"
    val reached = readings.platform(leave, path)
    platform(as, leave, path, AskBy.Readers, Some(project), Some(name), reached)

  /** The reading operations a service describes, with those that are not left out. */
  def operationsOf(
      as: String,
      leave: String,
      project: String,
      service: String
  ): (Made, Vector[Operation]) =
    val reached = readings.service(leave, project, service, "GET", Description)
    val listed  = reached match
      case Reached.Answered(200, body) => Reader.operations(body)
      case _                           => Vector.empty
    val made = operation(as, leave, project, service, "GET", Description, Description, reached)
    val text = listed.filter(_.reads).map { o =>
      val takes = if o.parameters.isEmpty then "" else o.parameters.mkString(" takes ", ", ", "")
      s"${o.method} ${o.path}${o.summary.fold("")(s => s" ($s)")}$takes"
    }
    if made.reading.answered then (made.copy(content = cut(text.mkString("\n"))), listed)
    else (made, listed)

  private def unsent(
      as: String,
      leave: String,
      project: String,
      service: String,
      what: String,
      why: String
  ): Made = Made(
    Reading(
      ReadingKind.Operation,
      s"$project/$service $what",
      as,
      leave,
      clock.instant(),
      ReadingOutcome.Refused,
      "",
      AskBy.Nobody,
      Some(project),
      Some(service),
      Some(what)
    ),
    why
  )

  /**
   * Uses one operation. One that is not a reading operation is refused here, and nothing is sent.
   */
  def read(
      as: String,
      leave: String,
      project: String,
      service: String,
      listed: Vector[Operation],
      name: String,
      parameters: Map[String, String]
  ): Made =
    listed.find(_.named(name)) match
      case Some(op) if op.reads =>
        val (path, rest) = filled(op, parameters)
        val what         = s"${op.method} ${op.path}"
        if parameters.exists((k, v) => op.path.contains(s"{$k}") && Reader.climbs(v)) then
          unsent(as, leave, project, service, what, s"$what does not take that parameter.")
        else if path.contains('{') then
          unsent(as, leave, project, service, what, s"$what needs every parameter in its path.")
        else
          val isGet = op.method == "GET"
          val query =
            if !isGet || rest.isEmpty then ""
            else rest.toVector.sorted.map((k, v) => s"${part(k)}=${part(v)}").mkString("?", "&", "")
          val body =
            Option.when(!isGet)(Json.obj(rest.toVector.map((k, v) => k -> Json.str(v))*).render)
          val reached = readings.service(leave, project, service, op.method, path + query, body)
          val askBy   = if isGet && !op.answersForCaller then AskBy.Head else AskBy.Nobody
          operation(as, leave, project, service, op.method, op.path, path + query, reached, askBy)
      case found =>
        val what = found.fold(name)(op => s"${op.method} ${op.path}")
        val why  = "This is not a reading operation, so it was not used. The smith only reads."
        unsent(as, leave, project, service, what, why)

  /**
   * What must be asked for a reading, one after another: one asking, or one for each project it
   * listed. Every one of them must be a yes, so what follows another answer need not be asked.
   */
  def asks(of: Reading): Vector[Reading] = of.askBy match
    case AskBy.EachListed =>
      of.listed.map(id => of.copy(askBy = AskBy.Readers, project = Some(id), listed = Vector.empty))
    case _ => Vector(of)

  /** Whether a person may make a reading somebody else made. It reads nothing as them. */
  def ask(of: Reading, askerLeave: String, about: String, theirs: Option[String]): Asking =
    val (under, may) = (of.askBy, of.project, of.service) match
      case (AskBy.Readers, Some(project), _) =>
        val path = s"/projects/${part(project)}/readers/${part(about)}"
        val said = readings.platform(askerLeave, path) match
          case Reached.Answered(200, body) =>
            Json.parse(body).toOption.flatMap(_("mayRead")).flatMap(_.asBoolean) match
              case Some(true)  => MayRead.Yes
              case Some(false) => MayRead.No
              case None        => MayRead.CannotSay
          case _ => MayRead.CannotSay
        (Some(askerLeave), said)
      case (AskBy.Head, Some(project), Some(service)) if theirs.isDefined =>
        val said = readings.service(theirs.get, project, service, "HEAD", of.path) match
          case Reached.Answered(status, _) if status / 100 == 2                   => MayRead.Yes
          case Reached.Answered(status, _) if Set(401, 403, 404).contains(status) => MayRead.No
          case _ => MayRead.CannotSay
        (theirs, said)
      case _ => (None, MayRead.CannotSay)
    Asking(about, of.what, of.askBy, under, may, clock.instant())

  /** An asking that did not come back. */
  def unasked(of: Reading, about: String): Asking =
    Asking(about, of.what, of.askBy, None, MayRead.CannotSay, clock.instant())

  private def platform(
      as: String,
      leave: String,
      path: String,
      askBy: AskBy,
      project: Option[String],
      service: Option[String],
      reached: Reached
  ): Made =
    made(reached) { outcome =>
      Reading(
        ReadingKind.Platform,
        s"GET $path",
        as,
        leave,
        clock.instant(),
        outcome,
        path,
        askBy,
        project,
        service
      )
    }

  private def operation(
      as: String,
      leave: String,
      project: String,
      service: String,
      method: String,
      template: String,
      path: String,
      reached: Reached,
      askBy: AskBy = AskBy.Head
  ): Made = made(reached) { outcome =>
    Reading(
      ReadingKind.Operation,
      s"$project/$service $method $template",
      as,
      leave,
      clock.instant(),
      outcome,
      path,
      askBy,
      Some(project),
      Some(service),
      Some(s"$method $template")
    )
  }

  private def made(reached: Reached)(reading: ReadingOutcome => Reading): Made = reached match
    case Reached.Answered(status, body) if status / 100 == 2 =>
      Made(reading(ReadingOutcome.Answered), cut(body))
    case Reached.Answered(status, _) if status / 100 == 4 =>
      Made(reading(ReadingOutcome.Refused), s"The installation refused this reading ($status).")
    case Reached.Answered(status, _) =>
      Made(reading(ReadingOutcome.Failed), s"This could not be read: it answered $status.")
    case Reached.LeaveRefused(why) =>
      Made(reading(ReadingOutcome.Refused), s"Nothing can be read as this person: $why")
    case Reached.NoAnswer(why) =>
      Made(reading(ReadingOutcome.Failed), s"This could not be read: $why")

object Reader:

  val Description = "/_ankka/openapi.json"

  /** The most of one reading that is given to the model. */
  val Most = 16 * 1024

  private def cut(content: String): String =
    if content.length <= Most then content
    else content.take(Most) + "\n[cut: the rest was not given]"

  /** Whether a value in a path would name another path: one of dots, which stay, or of nothing. */
  private def climbs(value: String): Boolean = Set("", ".", "..").contains(value)

  private def part(text: String): String = URLEncoder.encode(text, UTF_8).replace("+", "%20")

  /** The path with its parameters in it, and those that are left. */
  private def filled(op: Operation, given_ : Map[String, String]): (String, Map[String, String]) =
    given_.foldLeft((op.path, Map.empty[String, String])) { case ((path, rest), (name, value)) =>
      if path.contains(s"{$name}") then (path.replace(s"{$name}", part(value)), rest)
      else (path, rest.updated(name, value))
    }

  /** The ids in a list of projects. One without an id makes the list one nobody can be asked of. */
  private def ids(list: String): Vector[String] =
    val found = Json.parse(list).toOption.flatMap(_.asArray).getOrElse(Vector.empty)
    val ids   = found.flatMap(_("id")).flatMap(_.asString)
    if ids.sizeIs == found.size then ids else Vector.empty

  /** The operations of an OpenAPI document. One that cannot be read describes none. */
  def operations(document: String): Vector[Operation] =
    def fields(json: Option[Json]): Vector[(String, Json)] = json match
      case Some(Json.Obj(found)) => found.toVector.sortBy(_._1)
      case _                     => Vector.empty
    val methods = Set("get", "post", "put", "patch", "delete")
    for
      // Anything but a path of the service's own could be made to name another host.
      (path, item) <- fields(Json.parse(document).toOption.flatMap(_("paths")))
      if path.startsWith("/")
      (method, op) <- fields(Some(item)) if methods.contains(method)
    yield
      def flag(name: String) = op(name).flatMap(_.asBoolean).contains(true)
      Operation(
        op("operationId").flatMap(_.asString).getOrElse(s"${method}_$path"),
        method.toUpperCase,
        path,
        op("summary").flatMap(_.asString),
        op("parameters").flatMap(_.asArray).toVector.flatten.flatMap(_("name")).flatMap(_.asString),
        method == "get" || flag("x-ankka-reads"),
        flag("x-ankka-answers-for-caller")
      )
