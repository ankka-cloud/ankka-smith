package smith.features

import smith.*
import smith.application.Calls.*
import smith.domain.*

import scala.concurrent.duration.DurationInt

class EdgeFeatures extends SpeechFeatures("speech/edge.feature"):

  private var then_ : Meeting      = null
  private var stopped: EdgeProcess = null
  private var leave                = ""

  private def stops(): Unit =
    then_ = client.meeting(meeting)
    stopped = killHolder(meeting)
  private def isPresent_(name: String) =
    client.meeting(meeting).presence.isPresent(subject(name))

  Given("the smith answered a question {string} asked") { (name: String) =>
    asksServices(name, "shop")
    assertEquals(howGiven(meeting, question), Some(How.ToMeeting))
    untilSpoken(meeting, answerText, "finished"): Unit
  }
  When("the edge is stopped and another is started")(() => stops())
  Then("the smith attends the meeting")(() => assert(client.meeting(meeting).attended))
  Then("every seat, claim, utterance and answer of the meeting is kept") { () =>
    val now = client.meeting(meeting)
    assertEquals(now.seatsHere, then_.seatsHere)
    assertEquals(now.claims, then_.claims)
    assertEquals(now.utterances, then_.utterances)
    assertEquals(now.answers, then_.answers)
    assert(now.utterances.flatMap(u => client.words(meeting, u.number)).nonEmpty)
    // It goes on: the next is heard and answered through the edge that is there now.
    asksServices("Carol", "shop")
    assertEquals(howGiven(meeting, question), Some(How.ToMeeting))
  }

  When("the edge is stopped")(() => stops())
  Then("the edge holds no utterance, claim code, answer or basis of the meeting") { () =>
    assertEquals(stopped.files, Vector.empty)
    val words = client.meeting(meeting).utterances.flatMap(u => client.words(meeting, u.number))
    assert(words.nonEmpty && stopped.said.nonEmpty)
    for word <- words ++ Vector(answerText, "running", "/services") do
      assert(!stopped.said.contains(word), stopped.said)
  }

  Given("the speech venue reports that the seat of {string} never left the meeting") {
    (name: String) => assertEquals(sitter(name).id, seated(name))
  }
  override protected def isPresent(name: String): Unit = assert(isPresent_(name))
  Then("{string} is not present")((name: String) => assert(!isPresent_(name)))

  Given("the seat of {string} left the meeting while the edge was away") { (name: String) =>
    leave = client.meeting(meeting).leaveOf(subject(name)).get
    leaves(meeting, seated(name)).ok: Unit
    assert(isPresent_(name), "nobody has told the smith yet")
  }
  Then("the smith ends the leave {string} gave it") { (_: String) =>
    soonest("the leave is ended")(!testKit.leaves.standing.contains(leave))
  }
  Given("a seat named {string} joined the meeting while the edge was away") { (name: String) =>
    seatNamed(name): Unit
  }
  Then("the seat named {string} is an unidentified seat") { (name: String) =>
    assertEquals(client.meeting(meeting).unidentified.map(_.name).count(_ == name), 1)
  }
  Given("the speech venue cannot say whether the seat of {string} left the meeting") {
    (name: String) =>
      speechVenue.ask("POST", s"${rooms(meeting).name}/restart"): Unit
      soonest("every seat has another id")(sitter(name).id != seated(name))
  }

  private var unheard = ""
  Given("{string} said {string} while the edge was away") { (name: String, words: String) =>
    unheard = sitter(name).say(words)
  }
  Then("the smith tells the meeting that it heard nothing while the edge was away") { () =>
    val told = soon("the meeting is told")(toMeeting(meeting).find(_.kind == "heard-nothing"))
    assert(told.words.startsWith("I heard nothing from "), told.words)
    untilSpoken(meeting, told.words, "began", before): Unit
  }
  Then("no utterance holds the words {string}") { (words: String) =>
    val now = client.meeting(meeting)
    assertEquals(now.utterance(unheard), None)
    assert(!now.utterances.flatMap(u => client.words(meeting, u.number)).contains(words))
  }

  Given("the smith was speaking an answer to the meeting when the edge stopped") { () =>
    speaksLong("Carol")
    edgesGo(meeting)
  }

  Given("{string} has asked the smith which services of {string} are running") {
    (name: String, project: String) => asksAndWaits(name, project)
  }
  Given("the answer was ready while the edge was away") { () =>
    edgesGo(meeting)
    ready()
    settled(meeting, question): Unit
    assertEquals(howGiven(meeting, question), Some(How.ToMeeting))
  }
  Then("the answer is given to the asker alone") { () =>
    soonest("it is given again")(howGiven(meeting, question).contains(How.ToAskerAlone))
    // After the notice there is nothing more to come of it.
    untilSpoken(meeting, "not everyone present may read", "finished", before): Unit
    assert(!spoke(meeting).exists(_.words.contains(answerText)))
  }
  Then("the smith tells the meeting that the seat named {string} is an unidentified seat") {
    (name: String) =>
      untilSpoken(meeting, s"The seat named \"$name\" is an unidentified seat", "began"): Unit
  }

  When("{string} minutes pass and no edge returns") { (minutes: String) =>
    leave = client.meeting(meeting).leaveOf("dev").get
    clock.pass(minutes.toInt.minutes)
  }
  Then("the meeting has ended") { () =>
    soonest("the meeting has ended")(client.meeting(meeting).ended.isDefined)
    assertEquals(client.meeting(meeting).endedWhy, Some(EndedWhy.NoEdge))
  }

  When("the edge stops")(() => stops())
  Then("another edge holds the seat of the smith") { () =>
    assert(!stopped.alive)
    assert(holder(meeting).alive)
    assertNotEquals(client.meeting(meeting).edge.map(_.id), then_.edge.map(_.id))
  }
  Then("the smith holds one seat in the speech venue") { () =>
    assert(speechVenue.hasSmith(rooms(meeting).name))
    assertEquals(edges.count(_.hasSeatIn(meeting)), 1)
  }
  Given("the edge holds the seat of the smith")(() => stopped = holder(meeting))
  When("a second edge is started") { () =>
    // It has asked for a meeting, and has been told of none, for longer than one asking lasts.
    assert(edges.count(_.alive) > 1)
    Thread.sleep(2000)
  }
  Then("the second edge holds no seat") { () =>
    assertEquals(edges.filter(_.hasSeatIn(meeting)), Vector(stopped))
    assert(edges.exists(e => e.alive && e != stopped && !e.said.contains("has the seat")))
  }
