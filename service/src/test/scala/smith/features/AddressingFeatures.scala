package smith.features

import ankka.agent.Json
import smith.application.Calls.*
import smith.domain.*

class AddressingFeatures extends Features("meeting/addressing.feature"):

  private var spoken = ""
  private val ToHer  = "Carol, what do you think of it?"

  private def way: String = as("Carol", "GET", s"/meetings/$meeting").ok.text("addressing")

  private def sets(name: String, to: String): Unit =
    val body = Json.obj("addressing" -> Json.str(to))
    answered = as(name, "PUT", s"/meetings/$meeting/addressing", Some(body))

  Then("the way of addressing of the meeting is {string}") { (expected: String) =>
    assertEquals(way, expected)
  }
  Given("the way of addressing of the meeting was set to {string}") { (to: String) =>
    sets("Carol", to)
    answered.ok: Unit
  }
  When("{string} sets the way of addressing of the meeting to {string}") {
    (name: String, to: String) => sets(name, to)
  }
  When(
    "{string} invites the smith to a meeting in a text venue with the way of addressing {string}"
  )((name: String, to: String) => meeting = invite(name, Some(to)))
  Then("the way of addressing of that meeting is {string}") { (expected: String) =>
    assertEquals(way, expected)
  }
  Then("{string} is refused")((_: String) => assertEquals(answered.status, 403))

  /** The smith replies to a person, so that what they say next could follow it. */
  private def afterReply(name: String): Unit =
    asks(meeting, seated(name), "Smith, what runs?"): Unit

  private def say(name: String, words: String): Unit =
    // Only what is asked of it is, so a judge that is asked of anything else is seen to be.
    mind.judges = said => said.contains("since when") || said.contains("anybody know")
    spoken = says(meeting, seated(name), words)._1

  When("{string} says a question that names the smith") { (name: String) =>
    say(name, "Smith, what runs?")
  }
  When("{string} says a follow-up that does not name the smith") { (name: String) =>
    afterReply(name)
    say(name, "and since when?")
  }
  When("{string} says a question to {string}") { (name: String, _: String) =>
    afterReply(name)
    say(name, ToHer)
  }
  When("{string} says a question the smith judges is asked of it, without its name") {
    (name: String) => say(name, "does anybody know what runs?")
  }

  private def replies = said(meeting).filter(_.replyTo.contains(spoken))
  Then("the smith replies")(() => soonest("the smith replies")(replies.nonEmpty))
  Then("the smith replies nothing") { () =>
    val heard = client.meeting(meeting).utterance(spoken).get
    // Where the judge was asked, it has answered before this looks.
    if heard.verdict.isInstanceOf[Verdict.Judge] then soonest("it is judged")(mind.judged > 0)
    Thread.sleep(800)
    assertEquals(replies, Vector.empty)
    assert(!client.meeting(meeting).questions.exists(_.utterance == spoken))
  }
  Then("the utterance is kept") { () =>
    val number = client.meeting(meeting).utterance(spoken).get.number
    assertEquals(client.words(meeting, number), Some(ToHer))
  }
