package smith.features

import ankka.agent.Json
import smith.*
import smith.application.{MeetingSurface, SurfaceSteerer}
import smith.application.Calls.*
import smith.domain.How

class ShowingFeatures extends Features("showing/showing.feature"):

  private def surface(path: String): Option[(String, Option[(String, String)])] =
    val seen = as("Carol", "GET", s"/meetings/$meeting/$path")
    Option.when(seen.status == 200) {
      val anchor =
        for
          a  <- seen.json("anchor"); kind <- a("kind").flatMap(_.asString)
          id <- a("id").flatMap(_.asString)
        yield (kind, id)
      (seen.text("shape"), anchor)
    }

  private def shows(path: String, shape: String, anchor: Option[(String, String)]): Unit =
    soonest(s"$path shows $shape $anchor, not ${surface(path)}") {
      surface(path).contains((shape, anchor))
    }

  Then("the surface of the meeting has the shape {string}") { (shape: String) =>
    if client.meeting(meeting).ended.isEmpty then shows("surface", shape, None)
    else
      // Nobody is present to read it once the meeting has ended.
      soonest("the surface has returned") {
        SurfaceSteerer.read(client, meeting).exists(s => s.shape == shape && s.anchor.isEmpty)
      }
  }

  private def asksOf(words: String, call: (String, Json)): Unit =
    mind.on(words, call)(_ => ScriptedMind.answers("It is so."))
    question = asks(meeting, seated("Carol"), s"Smith, $words")

  private def toTheMeeting(words: String, call: (String, Json)): Unit =
    asksOf(words, call)
    assertEquals(howGiven(meeting, question), Some(How.ToMeeting))

  private def aboutProject(project: String): Unit =
    toTheMeeting(s"what runs in $project", "services_of" -> args("project" -> project))

  When("the smith gives the meeting an answer about the services of the project {string}") {
    (project: String) => aboutProject(project)
  }
  When("the smith gives the meeting an answer about the service {string}") { (service: String) =>
    toTheMeeting(s"how is $service", "service" -> args("project" -> "shop", "name" -> service))
  }
  When("the smith gives the meeting an answer about what the service {string} holds") {
    (service: String) =>
      installation.offer(service, Op("/late", "late orders", """{"late":3}"""))
      toTheMeeting("how many are late", "read" -> use("shop", service, "late orders"))
  }
  Then("the surface of the meeting has the shape {string} about the project {string}") {
    (shape: String, project: String) =>
      if question.isEmpty then aboutProject(project)
      Thread.sleep(500)
      shows("surface", shape, Some("project" -> project))
  }
  Then("the surface of the meeting has the shape {string} about the service {string}") {
    (shape: String, service: String) => shows("surface", shape, Some("service" -> s"shop/$service"))
  }
  Then("the surface of the meeting has the shape {string} about the answer") { (shape: String) =>
    shows("surface", shape, Some("answer" -> s"$meeting/$question"))
  }

  When("the smith gives {string} an answer to the asker alone") { (_: String) =>
    // Somebody nobody knows is listening.
    seatNamed("Sam"): Unit
    asksOf("how is stock", "service" -> args("project" -> "shop", "name" -> "stock"))
    assertEquals(howGiven(meeting, question), Some(How.ToAskerAlone))
    shows("surface/mine", "answer", Some("answer" -> s"$meeting/$question"))
  }
  Then("the surface of {string} has the shape {string} about the answer") {
    (_: String, shape: String) =>
      shows("surface/mine", shape, Some("answer" -> s"$meeting/$question"))
      val own = SurfaceSteerer.read(client, MeetingSurface.ofPerson("carol")).get
      assertEquals(own.pending.map(_.kind), Some("give-to-meeting"))
  }

  When(
    "{string} steers the surface of the meeting to the shape {string} about the service {string}"
  ) { (name: String, shape: String, service: String) =>
    val move = Json.obj(
      "shape"  -> Json.str(shape),
      "anchor" -> Json.obj("kind" -> Json.str("service"), "id" -> Json.str(s"shop/$service"))
    )
    answered = as(name, "POST", s"/surfaces/$meeting/moves", Some(move))
  }
  Then("{string} is refused")((_: String) => assertEquals(answered.status, 403))

  When("{string} ends the meeting") { (name: String) =>
    as(name, "POST", s"/meetings/$meeting/end").ok: Unit
  }
