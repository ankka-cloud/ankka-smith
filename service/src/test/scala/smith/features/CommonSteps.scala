package smith.features

import ankka.testkit.GherkinSuite
import smith.application.Calls.*
import smith.{ScriptedMind, SmithFixture}

/** A feature file, with the steps its Background shares with the others. */
abstract class Features(file: String) extends GherkinSuite(s"../features/$file") with SmithFixture:

  /** The meeting of the scenario. */
  protected var meeting: String = ""

  /** The last question somebody asked in it. */
  protected var question: String = ""

  /** What the last call by a person was answered. */
  protected var answered: smith.Answered = null

  override def beforeEach(context: BeforeEach): Unit =
    super.beforeEach(context)
    meeting = ""
    question = ""
    answered = null
    seated = Map.empty

  /** The seat a person holds, or the seat a name is shown on. */
  protected var seated: Map[String, String] = Map.empty
  private var seats                         = 0

  protected def seatNamed(name: String): String =
    seats += 1
    val id = s"s-$seats"
    join(meeting, id, name).ok: Unit
    seated += name -> id
    id

  protected def present(name: String): Unit =
    sit(meeting, name, seated.getOrElse(name, seatNamed(name))): Unit

  /** Scripts the usual question about what runs in a project, and says it. */
  protected def whichServices(project: String): String =
    s"Smith, which services of $project are running?"

  protected def scriptServices(project: String): Unit =
    mind.on(whichServices(project), "services_of" -> args("project" -> project))(
      ScriptedMind.statuses(_)
    )

  protected def asksServices(name: String, project: String): Unit =
    scriptServices(project)
    question = asks(meeting, seated(name), whichServices(project))

  protected def soonest[A](what: String)(is: => Boolean): Unit = soon(what)(Option.when(is)(()))

  Given("an installation with a person {string}")((_: String) => ())
  Given("an installation with the person {string}")((_: String) => ())
  Given("an installation with the persons {string} and {string}")((_: String, _: String) => ())
  Given("an installation with the persons {string}, {string} and {string}") {
    (_: String, _: String, _: String) => ()
  }

  Given("a project {string} with the services {string} and {string}, both running") {
    (project: String, one: String, other: String) => installation.project(project, one, other)
  }
  Given("a project {string} with a running service") { (project: String) =>
    installation.project(project, "runs")
  }
  Given("the projects {string} and {string}, each with a running service") {
    (one: String, other: String) =>
      installation.project(one, "orders")
      installation.project(other, "runs")
  }

  Given("{string} may read the project {string}") { (name: String, project: String) =>
    installation.mayRead(subject(name), project)
  }
  Given("{string} may read the projects {string} and {string}") {
    (name: String, one: String, other: String) =>
      Vector(one, other).foreach(installation.mayRead(subject(name), _))
  }
  Given("{string} and {string} may read the project {string}") {
    (one: String, other: String, project: String) =>
      Vector(one, other).foreach(name => installation.mayRead(subject(name), project))
  }
  // Nobody may read what nobody was let read.
  Given("{string} may not read the project {string}")((_: String, _: String) => ())

  Given("a meeting the smith attends, convened by {string}") { (name: String) =>
    meeting = invite(name)
    assert(client.meeting(meeting).attended)
  }

  /** Makes a person present. A suite whose scenarios end with this holds it instead. */
  protected def isPresent(name: String): Unit = present(name)
  Given("{string} is present")((name: String) => isPresent(name))
  Given("{string} and {string} are present") { (one: String, other: String) =>
    present(one)
    present(other)
  }

  /** The meeting is one the convener invited the smith to; a suite may move it to another venue. */
  protected def present_ : Vector[String] =
    val seats = client.meeting(meeting).seatsHere
    seated.toVector.sortBy(_(1)).collect {
      case (name, id) if seats.exists(s => s.id == id && s.subject.isDefined) => name
    }
