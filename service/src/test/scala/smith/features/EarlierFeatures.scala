package smith.features

import ankka.agent.Json
import smith.*
import smith.application.Calls.*
import smith.domain.*

class EarlierFeatures extends Features("answering/earlier.feature"):

  private var record = Vector.empty[Json]
  private var text   = ""

  Given("the smith gave the meeting an answer about the services of the project {string}") {
    (project: String) =>
      asksServices("Carol", project)
      assertEquals(howGiven(meeting, question), Some(How.ToMeeting))
      text = client.answer(meeting, question).text.get
  }
  When("{string} reads the meeting") { (name: String) =>
    record = as(name, "GET", s"/meetings/$meeting/record").ok.list("entries")
  }
  private def answers = record.flatMap(_("answer")).flatMap(_("text")).flatMap(_.asString)
  Then("{string} reads the answer")((_: String) => assertEquals(answers, Vector(text)))
  Then("{string} reads no answer") { (name: String) =>
    assertEquals(answers, Vector.empty)
    assertEquals(answerAs(name, meeting, question).status, 404)
    // They do read what is said while they are present.
    assert(record.nonEmpty)
  }

  When("{string} claims a seat in the meeting")((name: String) => present(name))
  Given("{string} has claimed a seat in the meeting")((name: String) => present(name))
  Then(
    "the smith tells the meeting that {string} was not present for an answer the meeting was given"
  ) { (name: String) =>
    val told = toMeeting(meeting).map(_.words)
    assert(told.contains(s"$name was not present for an answer the meeting was given."), told)
  }
  private def openAsk(name: String): Option[Ask] = client.meeting(meeting).openAsk(subject(name))
  private def asksWhether(name: String, other: String): Unit =
    val told = toMeeting(meeting).map(_.words).last
    assert(told.startsWith(s"$name, may $other read what the meeting was given"), told)
    openAsk(name).map(_.kind) match
      case Some(AskKind.ReadEarlier(person, _)) => assertEquals(person, subject(other))
      case other                                => fail(s"nothing is asked: $other")
  Then(
    "the smith asks {string} whether {string} may read what the meeting was given while {string} was not present"
  )((name: String, other: String, _: String) => asksWhether(name, other))
  Given(
    "the smith asked {string} whether {string} may read what the meeting was given while {string} was not present"
  )((name: String, other: String, _: String) => asksWhether(name, other))

  When("{string} says yes")((name: String) => says(meeting, seated(name), "Smith, yes")._2.ok: Unit)
  When("{string} says no")((name: String) => says(meeting, seated(name), "Smith, no")._2.ok: Unit)
  Then("the yes of {string} is kept with the meeting") { (name: String) =>
    val yes = client.meeting(meeting).earlier("eve").yes
    assertEquals(yes.map(_.by), Some(subject(name)))
  }

  Given("the smith gave {string} an answer to the asker alone") { (name: String) =>
    // What answers differently for each person stays with its asker, whoever else is present.
    val offered = Op("/mine", "my orders", """{"mine":2}""", answersForCaller = true)
    installation.offer("runs", offered)
    mind.on("what are my orders", "read" -> use("payroll", "runs", "my orders"))(_ =>
      ScriptedMind.answers("You have 2 orders.")
    )
    question = asks(meeting, seated(name), "Smith, what are my orders?")
    assertEquals(howGiven(meeting, question), Some(How.ToAskerAlone))
  }
  Given(
    "{string} has said yes to {string} reading what the meeting was given while {string} was not present"
  ) { (name: String, other: String, _: String) =>
    // The meeting was given no answer, so what came before is open without a question, which is what
    // a yes would open. The question that is open is about the answer given to her alone.
    says(meeting, seated(name), "Smith, no")._2.ok: Unit
    says(meeting, seated(name), "Smith, yes")._2.ok: Unit
    val now = client.meeting(meeting)
    assert(now.mayRead(subject(other), now.answer(question).get.at))
  }

  Then("the smith asks {string} nothing") { (name: String) =>
    assertEquals(client.meeting(meeting).asks, Vector.empty)
    assertEquals(openAsk(name), None)
    assertEquals(toMeeting(meeting).map(_.kind), Vector("arrival"))
  }
