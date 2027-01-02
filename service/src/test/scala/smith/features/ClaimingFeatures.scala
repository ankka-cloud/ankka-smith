package smith.features

import smith.application.Calls.*
import smith.domain.ClaimState

import scala.concurrent.duration.DurationInt

class ClaimingFeatures extends SpeechFeatures("meeting/claiming.feature"):

  private var claims  = Map.empty[String, (String, String)]
  private var codes   = Map.empty[String, String]
  private var given_  = Map.empty[String, String]
  private var last    = ""
  private var uttered = ""

  override def beforeEach(context: BeforeEach): Unit =
    super.beforeEach(context)
    claims = Map.empty
    codes = Map.empty
    given_ = Map.empty
    last = ""

  /** The claim code of a person's claim, which they give the leave for. */
  private def codeOf(name: String): String =
    if !codes.contains(name) then
      val (id, leaveCode) = claims(name)
      given_ += name -> give(leaveCode, name)
      codes += name  -> readClaim(meeting, name, id).text("claimCode")
    codes(name)

  private def saysCode(name: String, seat: String): Unit =
    last = seat
    says(meeting, seated(seat), codeOf(name))._2.ok: Unit

  private def holderOf(seat: String) = client.meeting(meeting).seat(seated(seat)).get.subject

  Given("the seats named {string}, {string} and {string} in the meeting") {
    (one: String, two: String, three: String) => Vector(one, two, three).foreach(seatNamed)
  }
  Given("{string} has started a claim in the meeting") { (name: String) =>
    claims += name -> claim(meeting, name)
    codes -= name
  }
  When("the claim code of {string} is said from the seat named {string}") {
    (name: String, seat: String) => saysCode(name, seat)
  }
  Given("the claim code of {string} has been said from the seat named {string}") {
    (name: String, seat: String) =>
      saysCode(name, seat)
      assertEquals(holderOf(seat), Some(subject(name)))
  }
  Then("the seat named {string} is the seat of {string}") { (seat: String, name: String) =>
    // Before anything was said from a seat this is how the scenario begins, and it is made so.
    if holderOf(seat).isEmpty && last.isEmpty then present(name)
    assertEquals(holderOf(seat), Some(subject(name)))
  }
  override protected def isPresent(name: String): Unit =
    assert(client.meeting(meeting).presence.isPresent(subject(name)))
  Then("no utterance holds the claim code") { () =>
    val code   = codes("Dev")
    val kept   = client.meeting(meeting)
    val record = as("Dev", "GET", s"/meetings/$meeting/record").ok.body
    assert(kept.utterances.nonEmpty)
    assertEquals(kept.utterances.flatMap(u => client.words(meeting, u.number)), Vector.empty)
    assert(!record.contains(code), record)
    assert(!kept.toString.contains(code))
  }

  When("{string} gives the smith leave")((name: String) => codeOf(name): Unit)
  Then("{string} is given the claim code of the claim") { (name: String) =>
    assertEquals(codes(name).split(' ').length, 4)
    val again = readClaim(meeting, name, claims(name)._1)
    assertEquals((again.text("state"), again.text("claimCode")), ("code-given", ""))
  }
  When("{string} gives the smith leave under the claim of {string}") {
    (other: String, name: String) =>
      given_ += other -> give(claims(name)._2, other)
      answered = readClaim(meeting, name, claims(name)._1)
  }
  Then("{string} is given no claim code") { (_: String) =>
    assertEquals(answered.text("claimCode"), "")
    soonest("the leave somebody else gave is ended") {
      given_.values.forall(leave => !testKit.leaves.standing.contains(leave))
    }
  }
  Then("the claim of {string} is refused") { (name: String) =>
    val id = claims(name)._1
    assertEquals(readClaim(meeting, name, id).text("state"), "refused")
    assertEquals(client.meeting(meeting).claim(id).map(_.state), Some(ClaimState.Refused))
  }

  Given("nobody has claimed the seat named {string}") { (seat: String) =>
    assertEquals(holderOf(seat), None)
  }
  When("the seat named {string} says {string}") { (seat: String, words: String) =>
    last = seat
    says(meeting, seated(seat), words)._2.ok: Unit
  }
  Then("the smith makes no reading")(() => assertEquals(installation.requests, Vector.empty))
  Then("the smith tells the seat how a person claims a seat") { () =>
    // A speech venue has no way to say something to one seat: it is said to the meeting there.
    val told = said(meeting).filter(s =>
      if inSpeech then s.seat.isEmpty && s.replyTo.isDefined else s.seat.contains(seated(last))
    )
    assertEquals(told.map(_.kind), Vector("how-to-claim"))
    if inSpeech then assert(told.head.words.contains(s"The seat named \"$last\""), told.head.words)
    assert(told.head.words.contains("say the claim code from your seat"))
  }
  When("the seat named {string} ends the meeting") { (_: String) =>
    // A seat proves nothing, and neither does the venue it is in.
    answered = send("POST", s"/meetings/$meeting/end", venue)
  }
  Then("the seat is refused")(() => assertEquals(answered.status, 401))
  Then("the smith attends the meeting")(() => assert(client.meeting(meeting).attended))
  Then("the seat named {string} is an unidentified seat") { (seat: String) =>
    assertEquals(holderOf(seat), None)
  }
  Given("{string} minutes have passed") { (minutes: String) =>
    claims.keys.foreach(codeOf)
    clock.pass(minutes.toInt.minutes)
  }

  When("the seat named {string} leaves the meeting") { (seat: String) =>
    given_ += seat -> client.meeting(meeting).leaveOf(holderOf(seat).get).get
    assert(testKit.leaves.standing.contains(given_(seat)))
    leaves(meeting, seated(seat)).ok: Unit
  }
  Then("{string} is not present") { (name: String) =>
    assert(!client.meeting(meeting).presence.isPresent(subject(name)))
  }
  Then("the smith makes no reading as {string}") { (name: String) =>
    assertEquals(client.meeting(meeting).leaveOf(subject(name)), None)
    assertEquals(installation.readAs(subject(name)), Vector.empty)
  }
  Then("the smith ends the leave {string} gave it") { (name: String) =>
    soonest("the leave is ended")(!testKit.leaves.standing.contains(given_(name)))
  }
  Given("the seat named {string} was the seat of {string} and has left the meeting") {
    (seat: String, name: String) =>
      present(name)
      leaves(meeting, seated(seat)).ok: Unit
  }
  When("a seat named {string} joins the meeting")((seat: String) => seatNamed(seat): Unit)

  When("the whole claim code of {string} is heard from the seat named {string}") {
    (name: String, seat: String) => saysCode(name, seat)
  }
  When("part of the claim code of {string} is heard from the seat named {string}") {
    (name: String, seat: String) =>
      last = seat
      // Three of its four words, which is as near as part of a code can be.
      saysHow(meeting, sitter(seat), codeOf(name), "part" -> "0.75"): Unit
  }
  Then(
    "the smith tells the meeting that whatever is said from the seat named {string} is said by {string}"
  ) { (seat: String, name: String) =>
    val told = toMeeting(meeting).filter(_.kind == "claimed").map(_.words)
    assertEquals(told.size, 1)
    assert(told.head.contains(s"The seat named \"$seat\""), told.head)
    assert(told.head.contains(s"Whatever is said from it is said by $name"), told.head)
    untilSpoken(meeting, told.head, "began"): Unit
  }
  When("someone who is not {string} says {string} from the seat named {string}") {
    (_: String, words: String, seat: String) =>
      // The venue knows the seat and not the voice, and so does the smith.
      uttered = says(meeting, seated(seat), words)._1
  }
  Then("that utterance is an utterance of {string}") { (name: String) =>
    assertEquals(client.meeting(meeting).utterance(uttered).get.subject, Some(subject(name)))
  }
