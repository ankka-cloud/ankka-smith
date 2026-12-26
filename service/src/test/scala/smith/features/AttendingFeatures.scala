package smith.features

import ankka.agent.Json
import smith.Answered
import smith.application.Calls.*

class AttendingFeatures extends Features("meeting/attending.feature"):

  private var said_ : Answered = null

  When("{string} invites the smith to a meeting in a text venue") { (name: String) =>
    meeting = invite(name)
  }
  Given("{string} has invited the smith to a meeting in a text venue") { (name: String) =>
    meeting = invite(name)
  }
  When(
    "someone who is not a person of the installation invites the smith to a meeting in a text venue"
  ) { () =>
    answered = send("POST", "/meetings", None, Some(Json.obj("venue" -> Json.str("text"))))
  }
  Then("the invitation is refused")(() => assertEquals(answered.status, 401))
  Then("the smith attends no meeting")(() => assertEquals(answered.text("id"), ""))

  Then("the smith attends the meeting")(() => assert(client.meeting(meeting).attended))
  Then("{string} is the convener of the meeting") { (name: String) =>
    assertEquals(as(name, "GET", s"/meetings/$meeting").ok.text("convener"), subject(name))
  }

  When("the smith arrives at the meeting")(() => seatNamed("Carol"): Unit)
  private def arrival = toMeeting(meeting).head.words
  Then("the smith tells the meeting that it is the smith") { () =>
    assert(arrival.startsWith("I am the smith"), arrival)
  }
  Then("the smith tells the meeting that it answers only a person who has claimed a seat") { () =>
    assert(arrival.contains("only for a person who has claimed a seat"), arrival)
  }
  Then("the smith tells the meeting how a person claims a seat") { () =>
    assert(arrival.contains(s"start a claim in the meeting $meeting"), arrival)
  }

  When("{string} ends the meeting") { (name: String) =>
    answered = as(name, "POST", s"/meetings/$meeting/end")
  }
  Then("the meeting has ended") { () =>
    val seen = send("GET", s"/venue/meetings/$meeting", venue).ok
    assert(seen.text("ended").nonEmpty, seen.body)
  }
  Then("the smith no longer attends the meeting") { () =>
    assertEquals(join(meeting, "late", "Late").status, 409)
  }
  When("the last seat leaves the meeting") { () =>
    val seat = seatNamed("Carol")
    leaves(meeting, seat).ok: Unit
  }

  Given("a person {string} who is present")((name: String) => present(name))
  Then("{string} is refused")((_: String) => assertEquals(answered.status, 403))

  Given("a meeting convened by {string} that has ended") { (name: String) =>
    meeting = invite(name)
    seatNamed("Sam"): Unit
    as(name, "POST", s"/meetings/$meeting/end").ok: Unit
  }
  When("a seat says {string}") { (words: String) =>
    said_ = says(meeting, seated("Sam"), words)._2
  }
  Then("no utterance is kept") { () =>
    assertEquals(said_.status, 409)
    assertEquals(client.meeting(meeting).utterances, Vector.empty)
  }
  Then("the smith replies nothing") { () =>
    assertEquals(said(meeting).map(_.kind), Vector("arrival"))
  }
