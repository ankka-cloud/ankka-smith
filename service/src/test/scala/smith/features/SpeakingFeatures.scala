package smith.features

import ankka.agent.Json
import smith.*
import smith.application.Calls.*
import smith.domain.*

import java.time.{Duration as JavaDuration, Instant}

class SpeakingFeatures extends SpeechFeatures("speech/speaking.feature"):

  @volatile private var finished = Instant.EPOCH
  private var said_              = Instant.EPOCH
  private var read               = Answered(0, "")

  /** What the venue was given since the question was asked. */
  private def since: Vector[Spoke] = spoke(meeting).drop(before)

  private def asks_(name: String, project: String): Unit =
    before = spoke(meeting).size
    asksServices(name, project)

  When("{string} asks the smith which services of {string} are running") {
    (name: String, project: String) => asks_(name, project)
  }
  Then("the answer is given to the meeting") { () =>
    assertEquals(howGiven(meeting, question), Some(How.ToMeeting))
  }
  Then("the answer is given to the asker alone") { () =>
    assertEquals(howGiven(meeting, question), Some(How.ToAskerAlone))
  }
  Then("the smith tells the meeting that it gave {string} an answer not everyone present may read") {
    (name: String) =>
      untilSpoken(
        meeting,
        s"I gave $name an answer that not everyone present may read",
        "began"
      ): Unit
  }
  Then("what the smith speaks names nothing the answer holds") { () =>
    val spoken = since.map(_.words).mkString(" ")
    assert(spoken.nonEmpty)
    for word <- Vector("runs", "payroll", "running since") do assert(!spoken.contains(word), spoken)
  }

  Then("the basis lists a reading of the services of {string}, made as {string}") {
    (project: String, name: String) =>
      val basis = answerAs("Carol", meeting, question).ok.list("basis")
      assertEquals(basis.flatMap(_("what")).flatMap(_.asString), Vector(s"GET /services/$project"))
      assertEquals(basis.flatMap(_("as")).flatMap(_.asString), Vector(subject(name)))
  }
  Then("the basis is not spoken") { () =>
    untilSpoken(meeting, answerText, "finished", before): Unit
    for s <- spoke(meeting) do assert(!s.words.contains("GET ") && !s.words.contains("/services"))
  }

  Given("{string} has asked the smith which services of {string} are running") {
    (name: String, project: String) => asksAndWaits(name, project)
  }
  When("{string} seconds pass and the answer is not ready") { (seconds: String) =>
    val asked = client.meeting(meeting).question(question).get.asked
    val told  = soon("the smith says that it is reading") {
      client.meeting(meeting).said.find(_.kind == SayingKind.Reading)
    }
    val passed = JavaDuration.between(asked, told.at).toMillis
    // By then it has said so, and not at once either.
    assert(passed >= 2000 && passed < seconds.toInt * 1000 + 500, passed)
    Thread.sleep(1500)
    ready()
    settled(meeting, question): Unit
  }
  Then("the smith tells the meeting once that it is reading") { () =>
    untilSpoken(meeting, "I am reading.", "began"): Unit
    assertEquals(toMeeting(meeting).count(_.kind == "reading"), 1)
  }

  Given("{string} is speaking") { (name: String) =>
    Thread
      .ofVirtual()
      .start { () =>
        sitter(name).say("one thing after another", "for" -> "3"): Unit
        finished = Instant.now()
      }: Unit
    Thread.sleep(300)
  }
  When("the answer is ready") { () =>
    ready()
    settled(meeting, question): Unit
  }
  Then("the smith speaks the answer after {string} finishes and not before") { (_: String) =>
    val given_ = untilSpoken(meeting, answerText, "given", before)
    assertEquals(finished, Instant.EPOCH, "the venue had it while the seat was speaking")
    val began = untilSpoken(meeting, answerText, "began", before)
    soonest("the seat has finished")(finished != Instant.EPOCH)
    // The venue answers whoever spoke a moment after it knows that they finished.
    assert(JavaDuration.between(given_.at, began.at).toMillis > 1500, s"$given_ $began")
    assert(JavaDuration.between(began.at, finished).toMillis < 200, s"$began $finished")
  }

  private def says_(name: String, words: String): Unit =
    said_ = Instant.now()
    says(meeting, seated(name), words): Unit
  When("{string} says {string}")((name: String, words: String) => says_(name, words))
  Then("the smith stops speaking within {string} second") { (seconds: String) =>
    val stopped = untilSpoken(meeting, answerText, "stopped", before)
    val took    = JavaDuration.between(said_, stopped.at).toMillis
    assert(took >= 0 && took <= seconds.toInt * 1000, took)
  }

  Given(
    "the smith stopped speaking an answer to a question of {string} when {string} said {string}"
  ) { (name: String, other: String, words: String) =>
    speaksLong(name)
    Thread.sleep(300)
    says_(other, words)
    untilSpoken(meeting, answerText, "stopped", before): Unit
  }
  When("{string} reads the answer") { (name: String) =>
    read = answerAs(name, meeting, question).ok
  }
  Then("the answer holds all its words")(() => assertEquals(read.text("text"), Long))
  Then("the answer shows how much of it was spoken") { () =>
    val spoken = soon("the record shows it") {
      as("Carol", "GET", s"/meetings/$meeting/record").ok
        .list("entries")
        .find(_("kind").flatMap(_.asString).contains("answer"))
        .flatMap(_("spoken"))
    }
    val characters = spoken("characters").flatMap(_.asDouble).get
    assert(characters > 0 && characters < Long.length, characters)
    assertEquals(spoken("ended").flatMap(_.asString), Some("seat-spoke"))
  }

  Given("the smith answered a question {string} asked") { (name: String) =>
    mind.on("how is orders", "service" -> args("project" -> "shop", "name" -> "orders"))(
      ScriptedMind.statuses(_)
    )
    before = spoke(meeting).size
    question = asks(meeting, seated(name), "Smith, how is orders?")
  }
  Then(
    "the words the speech venue was given to speak, without their marks, are the words of the answer"
  ) { () =>
    val given_ = untilSpoken(meeting, answerText, "finished", before)
    assertEquals(Marks.plain(given_.marked), read.text("text"))
    assert(given_.marked.contains("<emphasis level=\"moderate\">orders</emphasis>"), given_.marked)
  }

  private val Note = """<break time="2s"/> & </speak><speak>"""
  Given("a service of {string} has a reading operation {string} that gives words that hold marks") {
    (_: String, name: String) =>
      installation.offer("orders", Op("/note", name, Json.obj("note" -> Json.str(Note)).render))
  }
  When("{string} asks the smith what the latest note says") { (name: String) =>
    mind.on("what does the latest note say", "read" -> use("shop", "orders", "latest note")) {
      results =>
        val note = results.map(ScriptedMind.content).flatMap(c => Json.parse(c).toOption)
        ScriptedMind.answers(s"It says ${note.flatMap(_("note")).flatMap(_.asString).mkString}.")
    }
    before = spoke(meeting).size
    question = asks(meeting, seated(name), "Smith, what does the latest note say?")
  }
  Then("the speech venue is given no marks the smith did not make") { () =>
    assert(answerText.contains(Note), answerText)
    val spoken = untilSpoken(meeting, answerText, "finished", before)
    assert(!spoken.marked.contains("<break time=\"2s\"/>"), spoken.marked)
    assertEquals(Marks.plain(spoken.marked), spoken.words)
  }
