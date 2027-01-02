package smith.features

import ankka.agent.Json
import smith.*
import smith.application.Calls.*
import smith.domain.*

import java.util.concurrent.{CountDownLatch, TimeUnit}

class DisclosureFeatures extends SpeechFeatures("answering/disclosure.feature"):

  private var calls = CountDownLatch(0)
  private var reply = CountDownLatch(0)

  override def beforeEach(context: BeforeEach): Unit =
    super.beforeEach(context)
    stopping = false
    calls = CountDownLatch(1)
    reply = CountDownLatch(1)

  override def afterEach(context: AfterEach): Unit =
    Vector(calls, reply).foreach(_.countDown())
    super.afterEach(context)

  private def mine(name: String): Vector[Json] =
    as(name, "GET", s"/meetings/$meeting/answers/mine").ok.list("answers")

  private def ask(name: String): Json =
    mine(name).find(_("answer").flatMap(_.asString).contains(question)).flatMap(_("ask")).get
  private def asked(name: String): String   = ask(name)("words").flatMap(_.asString).get
  private def isOpen(name: String): Boolean = ask(name)("open").flatMap(_.asBoolean).get

  /** What the smith told the meeting in reply to the question. */
  private def notice: String =
    val utterance = client.meeting(meeting).question(question).get.utterance
    toMeeting(meeting).filter(_.replyTo.contains(utterance)).map(_.words).mkString(" ")

  private def privately(name: String): Unit =
    asksServices(name, "payroll")
    assertEquals(howGiven(meeting, question), Some(How.ToAskerAlone))

  When("{string} asks the smith which services of {string} are running") {
    (name: String, project: String) => asksServices(name, project)
  }
  When("{string} asks the smith which projects there are") { (name: String) =>
    mind.on("which projects are there", "projects" -> args())(results =>
      ScriptedMind.answers(s"There are these: ${results.map(ScriptedMind.content).mkString}")
    )
    question = asks(meeting, seated(name), "Smith, which projects are there?")
  }
  Then("the answer is given to the meeting") { () =>
    soonest("the answer is given to the meeting") {
      settled(meeting, question)
      client.meeting(meeting).answer(question).exists(_.toMeeting)
    }
    val text = client.answer(meeting, question).text.get
    soonest("the meeting is told the answer")(toMeeting(meeting).exists(_.words == text))
  }
  Then("the answer is given to the asker alone") { () =>
    // What would give it to the meeting has had its time.
    Thread.sleep(800)
    assertEquals(howGiven(meeting, question), Some(How.ToAskerAlone))
    val text = client.answer(meeting, question).text.get
    // Said once where a seat came while it was being spoken, which was not to its end.
    val told = said(meeting).filter(_.words.contains(text)).map(_.number)
    if stopping then assertEquals(told.size, 1) else assertEquals(told, Vector.empty)
    if inSpeech then
      for s <- spoke(meeting).filter(_.words.contains(text)) do
        assert(s.state != "finished" && s.characters < text.length, s)
    assert(mine("Carol").flatMap(_("text")).flatMap(_.asString).contains(text))
  }
  Then("the smith tells the meeting that it gave {string} an answer not everyone present may read") {
    (name: String) =>
      assert(notice.contains(s"I gave $name an answer that not everyone present may read"), notice)
  }
  Then("what the smith tells the meeting names nothing the answer holds") { () =>
    for word <- Vector("runs", "payroll", "running") do assert(!notice.contains(word), notice)
  }
  Then("the smith makes no reading as {string}") { (name: String) =>
    assertEquals(installation.readAs(subject(name)), Vector.empty)
    // It was asked about them instead, as the asker.
    assert(
      installation.requests.contains(
        Sent("carol", "GET", s"/projects/payroll/readers/${subject(name)}")
      )
    )
  }
  Then("the smith tells {string} that {string} may not read the answer") {
    (name: String, other: String) =>
      assert(asked(name).contains(s"\"$other\" may not read this answer"), asked(name))
  }
  Then("the smith asks {string} whether to give the answer to the meeting") { (name: String) =>
    assert(asked(name).contains("Should I give it to the meeting? Say \"Smith, yes\""), asked(name))
    assert(isOpen(name))
  }

  Given("the smith gave {string} an answer to the asker alone")((name: String) => privately(name))
  When("{string} asks for that answer") { (name: String) =>
    answered = answerAs(name, meeting, question)
    assertEquals(mine(name), Vector.empty)
    val record = as(name, "GET", s"/meetings/$meeting/record").ok.body
    assert(!record.contains(client.answer(meeting, question).text.get), record)
  }
  Then("{string} is refused")((_: String) => assertEquals(answered.status, 404))

  Given("an unidentified seat named {string} in the meeting")((n: String) => seatNamed(n): Unit)
  Then("the smith tells the meeting that the seat named {string} is an unidentified seat") {
    (name: String) =>
      assert(notice.contains(s"The seat named \"$name\" is an unidentified seat"), notice)
  }
  Then("the smith tells the meeting how a person claims a seat") { () =>
    assert(notice.contains("say the claim code from your seat"), notice)
  }
  Given("the seat named {string} has left the meeting") { (name: String) =>
    leaves(meeting, seated(name)).ok: Unit
  }

  Given("{string} has asked the smith which services of {string} are running") {
    (name: String, project: String) =>
      mind.on(whichServices(project), "services_of" -> args("project" -> project))(
        ScriptedMind.statuses(_),
        beforeReply = reply.await(20, TimeUnit.SECONDS): Unit
      )
      question = questionOf(meeting, says(meeting, seated(name), whichServices(project))._1)
  }
  Given("{string} is the only other person present") { (name: String) =>
    assertEquals(client.meeting(meeting).audience("carol").others, Set(subject(name)))
  }
  When("the seat of {string} leaves the meeting before the answer is given") { (name: String) =>
    leaves(meeting, seated(name)).ok: Unit
    reply.countDown()
  }

  Given(
    "a service of {string} has a reading operation {string} that answers for the person who reads it"
  ) { (_: String, name: String) =>
    installation.offer("orders", Op("/mine", name, """{"mine":2}""", answersForCaller = true))
    mind.on("what are my orders", "read" -> use("shop", "orders", name))(_ =>
      ScriptedMind.answers("You have 2 orders.")
    )
    // Dev may read the project, so it is the operation that keeps the answer from the meeting.
  }
  When("{string} asks the smith what her orders are") { (name: String) =>
    question = asks(meeting, seated(name), "Smith, what are my orders?")
  }

  Given("the smith asked {string} whether to give the answer to the meeting") { (name: String) =>
    assert(isOpen(name))
  }
  When("{string} says yes")((name: String) => says(meeting, seated(name), "Smith, yes")._2.ok: Unit)
  When("{string} says no")((name: String) => says(meeting, seated(name), "Smith, no")._2.ok: Unit)
  When("{string} says yes without the name of the smith") { (name: String) =>
    says(meeting, seated(name), "yes")._2.ok: Unit
  }
  Then("the yes of {string} is kept with the answer") { (name: String) =>
    val answer = answerAs("Dev", meeting, question).ok
    assertEquals(answer.text("given"), "to-the-meeting-on-yes")
    val yes = answer.json("yes").get
    assertEquals(yes("by").flatMap(_.asString), Some(subject(name)))
    assertEquals(yes("couldNotRead").flatMap(_.asArray), Some(Vector(Json.str("dev"))))
  }

  Given(
    "the installation cannot say whether {string} may make a reading of {string} of a service of {string}"
  ) { (_: String, name: String, _: String) =>
    installation.offer("orders", Op("/late", name, """{"late":3}"""))
    installation.cannotSay = true
  }
  When("{string} asks the smith how many orders are late") { (name: String) =>
    mind.on("how many orders are late", "read" -> use("shop", "orders", "late orders"))(_ =>
      ScriptedMind.answers("3 orders are late.")
    )
    question = asks(meeting, seated(name), "Smith, how many orders are late?")
  }

  Given("the smith gave {string} an answer about the services of {string} to the asker alone") {
    (name: String, _: String) => privately(name)
  }
  When("{string} asks the smith which of those services of {string} are running") {
    (name: String, project: String) =>
      mind.on("which of those", "services_of" -> args("project" -> project))(
        ScriptedMind.statuses(_)
      )
      question =
        asks(meeting, seated(name), s"Smith, which of those services of $project are running?")
      // Everybody may make the reading: only what was in front of the model keeps it private.
      val askings = client.answer(meeting, question).askings
      assertEquals(askings.map(_.mayRead), Vector(MayRead.Yes))
  }

  When("part of a yes is heard from the seat of {string}") { (name: String) =>
    saysHow(meeting, sitter(name), "Smith, yes", "part" -> "0.5"): Unit
    assert(isOpen(name))
  }
  When("{string} says {string}") { (name: String, words: String) =>
    says(meeting, seated(name), words): Unit
    assert(isOpen(name))
  }
  private var stopping = false
  When("a seat named {string} joins the meeting") { (name: String) =>
    stopping = true
    seatNamed(name): Unit
  }
  Then("the smith tells the meeting that the rest of the answer went to the asker alone") { () =>
    val told = soon("the meeting is told")(toMeeting(meeting).find(_.kind == "rest-alone"))
    assert(told.words.contains("the rest of the answer to Carol alone"), told.words)
  }
