package smith.features

import ankka.agent.Json
import smith.Answered
import smith.application.Calls.*
import smith.domain.EndedWhy

import java.nio.file.Files
import scala.concurrent.duration.DurationInt

class AttendingFeatures extends SpeechFeatures("meeting/attending.feature"):

  private var said_ : Answered = null
  private var refusal          = 401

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
  Then("the invitation is refused")(() => assertEquals(answered.status, refusal))
  Then("the smith attends no meeting")(() => assertEquals(answered.text("id"), ""))

  Then("the smith attends the meeting")(() => assert(client.meeting(meeting).attended))
  Then("{string} is the convener of the meeting") { (name: String) =>
    assertEquals(as(name, "GET", s"/meetings/$meeting").ok.text("convener"), subject(name))
  }

  When("the smith arrives at the meeting") { () =>
    // In a speech venue Carol is there first, so that nothing stops what it says as it arrives.
    if inSpeech then hears(meeting) else seatNamed("Carol"): Unit
  }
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

  // ── In a speech venue ──────────────────────────────────────────────────────

  When("{string} invites the smith to a meeting in a speech venue")((name: String) =>
    attendsInSpeech(name)
  )
  Then("the smith holds a seat in the speech venue") { () =>
    assert(speechVenue.hasSmith(rooms(meeting).name))
  }
  Then("the name of that seat says that it is the smith") { () =>
    val told = Files.readString(speechVenue.log)
    assert(told.contains(s"The smith has a seat in ${rooms(meeting).name}"), told)
  }

  When("{string} invites the smith to a meeting in a speech venue the installation does not list") {
    (name: String) =>
      refusal = 400
      answered = askToSpeech(name, "wss://calls.example.test/meetings/m-1")
      assert(answered.body.contains(speechVenue.host), answered.body)
  }

  private var room: Room = null
  Given("a speech venue that gives the smith no seat") { () =>
    room = newRoom()
    speechVenue.ask("PUT", s"${room.name}/door", """{"open":false}"""): Unit
  }
  When("{string} invites the smith to a meeting in that speech venue") { (name: String) =>
    meeting = inviteToSpeech(name, room)
  }
  Then("the smith tells {string} why it holds no seat") { (name: String) =>
    val why = soon("the convener is told why") {
      as(name, "GET", s"/meetings/$meeting").ok.json("cannotSit").flatMap(_("why"))
    }
    assertEquals(why.asString, Some("nobody let the smith in"))
  }
  Then("the meeting has ended within {string} minutes") { (minutes: String) =>
    assert(client.meeting(meeting).attended)
    clock.pass(minutes.toInt.minutes)
    soonest("the meeting has ended")(client.meeting(meeting).endedWhy.contains(EndedWhy.NoEdge))
    val seen = as("Carol", "GET", s"/meetings/$meeting").ok.json("ended").get
    assertEquals(seen("why").flatMap(_.asString), Some("no-edge"))
  }

  Then("the smith holds no seat in the speech venue") { () =>
    soonest("the smith has left")(!speechVenue.hasSmith(rooms(meeting).name))
  }
  When("the speech venue removes the seat of the smith") { () =>
    speechVenue.ask("POST", s"${rooms(meeting).name}/remove-smith"): Unit
    soonest("the meeting has ended")(client.meeting(meeting).ended.isDefined)
    assertEquals(client.meeting(meeting).endedWhy, Some(EndedWhy.RemovedByVenue))
  }

  Given("{string} has invited the smith to a meeting in a speech venue") { (name: String) =>
    val room = newRoom()
    room.sits(name): Unit
    meeting = inviteToSpeech(name, room)
  }
  Then("the smith tells the meeting that it keeps the words it hears") { () =>
    assert(arrival.contains("I keep the words I hear"), arrival)
  }
  Then("the smith tells the meeting how a person takes back their words") { () =>
    assert(arrival.contains("sign in and take back your words"), arrival)
  }
  Then("everything the smith tells the meeting is spoken") { () =>
    for told <- toMeeting(meeting) do untilSpoken(meeting, told.words, "finished"): Unit
  }
