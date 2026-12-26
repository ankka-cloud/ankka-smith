package smith

import ankka.agent.Json
import ankka.sdk.{Leaves, ServiceResponse}
import ankka.testkit.ScriptedService
import smith.application.{LeaveReadings, Reached, Readings}

import java.nio.charset.StandardCharsets.UTF_8
import java.util.Base64
import java.util.concurrent.ConcurrentLinkedQueue
import scala.collection.concurrent.TrieMap
import scala.jdk.CollectionConverters.*

/** An operation of a scripted service. */
final case class Op(
    path: String,
    summary: String,
    gives: String = "{}",
    method: String = "GET",
    reads: Boolean = false,
    answersForCaller: Boolean = false,
    parameters: Vector[String] = Vector.empty
)

/** One thing the smith sent: under whose leave, to what. Nobody's leave is the empty person. */
final case class Sent(person: String, method: String, target: String)

/**
 * The installation of a scenario. It stands in for the control plane alone, which nothing answers
 * on one machine: persons, projects and who may read which, refused as the control plane refuses. A
 * service is a real one over HTTP, reached by the code the service runs with.
 */
final class StandInInstallation:

  private val reads    = TrieMap.empty[String, Set[String]]
  private val running  = TrieMap.empty[String, Vector[String]]
  private val leaves   = TrieMap.empty[String, String]
  private val down     = TrieMap.empty[String, Boolean]
  private val waiting  = TrieMap.empty[String, () => Unit]
  private val sent     = ConcurrentLinkedQueue[Sent]()
  private val offers   = TrieMap.empty[String, Vector[Op]]
  private val projects = TrieMap.empty[String, String]

  /** True when a service answers a `HEAD` with nothing that says who may read. */
  @volatile var cannotSay = false

  /** The scripted services there are, by name. */
  val services: Map[String, ScriptedService] =
    Vector("orders", "stock", "runs").map(_ -> ScriptedService.start()).toMap

  services.foreach((name, service) => service.answer(answer(name, _)))

  def clear(): Unit =
    Vector(reads, running, down, waiting, offers, projects).foreach(_.clear())
    sent.clear()
    cannotSay = false

  def project(id: String, names: String*): Unit =
    running.put(id, names.toVector): Unit
    names.foreach(projects.put(_, id))

  def mayRead(person: String, project: String): Unit =
    reads.updateWith(project)(all => Some(all.getOrElse(Set.empty) + person)): Unit

  def offer(service: String, op: Op): Unit =
    offers.updateWith(service)(all => Some(all.getOrElse(Vector.empty) :+ op)): Unit

  def doesNotAnswer(service: String): Unit = down.put(service, true): Unit

  /** Runs before a path is answered: a test holds a reading with it. */
  def before(path: String)(wait_ : => Unit): Unit = waiting.put(path, () => wait_): Unit

  def leaveIs(leave: String, person: String): Unit = leaves.put(leave, person): Unit

  /** Everything the smith sent, in order. */
  def requests: Vector[Sent] = sent.asScala.toVector

  /** What was read as a person: every request under their leave but those that ask who may read. */
  def readAs(person: String): Vector[Sent] =
    requests.filter(r =>
      r.person == person && r.method != "HEAD" && !r.target.contains("/readers/")
    )

  def stop(): Unit = services.values.foreach(_.stop())

  def readings(standing: () => Vector[String])(given_ : Leaves): Readings =
    new LeaveReadings(given_):
      override def platform(leave: String, path: String): Reached =
        // ankka refuses a leave used off its step's thread, and so does this.
        given_.acting(leave): Unit
        // Under no leave that anybody gave: the smith's own identity, or somebody else's.
        if !leaves.contains(leave) then sent.add(Sent("", "GET", path)): Unit
        leaves.get(leave).filter(_ => standing().contains(leave)) match
          case None         => Reached.LeaveRefused("the leave was ended")
          case Some(person) =>
            sent.add(Sent(person, "GET", path)): Unit
            waiting.get(path).foreach(_())
            controlPlane(person, path)

  private def controlPlane(person: String, path: String): Reached =
    def may(who: String, project: String) = reads.get(project).exists(_.contains(who))
    val refused                           = Reached.Answered(404, """{"error":"no such project"}""")
    path.split('/').toVector.drop(1) match
      case Vector("projects") =>
        val mine = running.keys.toVector.sorted.filter(may(person, _))
        Reached.Answered(200, Json.arr(mine.map(p => Json.obj("id" -> Json.str(p)))*).render)
      case Vector("projects", project, "readers", who) =>
        if !may(person, project) then refused
        else
          val answer =
            Json.obj("subject" -> Json.str(who), "mayRead" -> Json.bool(may(who, project)))
          Reached.Answered(200, answer.render)
      case Vector("services", project) =>
        if !may(person, project) then refused
        else Reached.Answered(200, Json.arr(running(project).map(status(project, _))*).render)
      case Vector("services", project, name) =>
        if !may(person, project) || !running(project).contains(name) then refused
        else if down.contains(name) then Reached.NoAnswer("no answer within 5 seconds")
        else Reached.Answered(200, status(project, name).render)
      case _ => Reached.Answered(404, "{}")

  private def status(project: String, name: String): Json = Json.obj(
    "name"             -> Json.str(name),
    "projectId"        -> Json.str(project),
    "lifecycle"        -> Json.str("running"),
    "since"            -> Json.str("2026-01-01T09:12:00Z"),
    "readyInstances"   -> Json.num(1),
    "desiredInstances" -> Json.num(1)
  )

  private def answer(name: String, request: ScriptedService.Request): ServiceResponse =
    val person                           = StandInInstallation.subject(request.headers)
    val path                             = request.path.takeWhile(_ != '?')
    def reply(status: Int, body: String) =
      ServiceResponse(status, "application/json", body.getBytes(UTF_8), Vector.empty)
    sent.add(Sent(person, request.method, s"$name${request.path}")): Unit
    waiting.get(s"$name$path").foreach(_())
    val project = projects.getOrElse(name, "")
    if request.method == "HEAD" && cannotSay then reply(500, "")
    else if !reads.get(project).exists(_.contains(person)) then reply(403, "{}")
    else if path == "/_ankka/openapi.json" then reply(200, document(name))
    else
      offers
        .getOrElse(name, Vector.empty)
        .find(op =>
          matches(op.path, path) && (op.method == request.method || request.method == "HEAD")
        )
        .fold(reply(404, "{}"))(op => reply(200, op.gives))

  private def matches(template: String, path: String): Boolean =
    val (t, p) = (template.split('/'), path.split('/'))
    t.length == p.length && t.zip(p).forall((a, b) => a == b || a.startsWith("{"))

  private def document(name: String): String =
    val paths = offers.getOrElse(name, Vector.empty).groupBy(_.path).map { (path, ops) =>
      path -> Json.Obj(ops.map { op =>
        op.method.toLowerCase -> Json.obj(
          "operationId"   -> Json.str(op.summary.replace(' ', '_')),
          "summary"       -> Json.str(op.summary),
          "parameters"    -> Json.arr(op.parameters.map(p => Json.obj("name" -> Json.str(p)))*),
          "x-ankka-reads" -> Json.bool(op.reads),
          "x-ankka-answers-for-caller" -> Json.bool(op.answersForCaller)
        )
      }.toMap)
    }
    Json.obj("openapi" -> Json.str("3.1.0"), "paths" -> Json.Obj(paths)).render

object StandInInstallation:

  /** Who a request is made as: the subject of the token ankka put on it. */
  def subject(headers: Seq[(String, String)]): String =
    headers
      .collectFirst { case (name, value) if name.equalsIgnoreCase("authorization") => value }
      .map(_.stripPrefix("Bearer ").split('.'))
      .filter(_.length == 3)
      .flatMap(parts => Json.parse(String(Base64.getUrlDecoder.decode(parts(1)), UTF_8)).toOption)
      .flatMap(_("sub"))
      .flatMap(_.asString)
      .getOrElse("")
