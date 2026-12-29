package smith

import smith.application.Calls.*
import smith.application.MeetingEntity
import smith.domain.*

import java.util.concurrent.{CountDownLatch, TimeUnit}
import scala.concurrent.duration.DurationInt

/** The smith killed in the middle: what a meeting holds is not in the process that stops. */
class RestartSuite extends SmithFixture:

  /**
   * `journal-001.jsonl` is what the service wrote before a meeting could be held in speech: two
   * people, an answer to the meeting, one given on a yes, and the end.
   */
  test("a meeting kept before there were speech venues is read as it was") {
    val lines   = scala.io.Source.fromResource("journal-001.jsonl").getLines().toVector
    val events  = lines.map(line => MeetingEntity.eventSerializer.fromBytes(line.getBytes("UTF-8")))
    val meeting = events.foldLeft(Meeting("m-1"))(_.apply(_))
    assertEquals(events.size, 37)
    assertEquals((meeting.venue, meeting.inSpeech, meeting.away), ("text", false, None))
    assert(meeting.ended.isDefined)
    assertEquals(meeting.endedWhy, None)
    assertEquals(meeting.seats.map(_.subject), Vector(Some("carol"), None, Some("dev")))
    assertEquals(
      meeting.answers.map(_.how),
      Vector(How.ToMeeting, How.ToAskerAlone, How.ToMeetingOnYes)
    )
    assertEquals(meeting.toEnd, Set.empty)
    // And a state it had kept, with none of what is new in it.
    val state = MeetingEntity.stateSerializer.fromBytes(
      """{"id":"m-1","venue":"text","convener":"carol","invited":"2026-12-29T08:56:00Z","seats":[{"id":"carol","name":"Carol","joined":"2026-12-29T08:56:00Z","subject":"carol"}],"seq":3}"""
        .getBytes("UTF-8")
    )
    assertEquals((state.seats.map(_.voucher), state.speaking), (Vector(None), Map.empty))
  }

  test("SC-009: a restart loses no seat, claim, utterance or answer, and ends the open question") {
    installation.project("shop", "orders", "stock")
    Vector("carol", "dev").foreach(installation.mayRead(_, "shop"))
    val meeting = invite("Carol")
    val leave   = sit(meeting, "Carol", "carol")
    sit(meeting, "Dev", "dev"): Unit

    val runs = "Smith, what runs in shop?"
    mind.on(runs, "services_of" -> args("project" -> "shop"))(ScriptedMind.statuses(_))
    val first = asks(meeting, "carol", runs)
    assertEquals(howGiven(meeting, first), Some(How.ToMeeting))

    val hold = CountDownLatch(1)
    val long = "Smith, and what of stock?"
    mind.on(long, "service" -> args("project" -> "shop", "name" -> "stock"))(
      ScriptedMind.statuses(_),
      beforeReply = hold.await(30, TimeUnit.SECONDS): Unit
    )
    val open = questionOf(meeting, says(meeting, "dev", long)._1)
    soon("it is being worked on") {
      Option.when(client.answer(meeting, open).basis.answered.nonEmpty)(())
    }
    val before = client.meeting(meeting)

    // It is let go only once the service that was waiting on it has stopped.
    testKit.restartService(downFor = 1.second, whileStopped = hold.countDown())

    settled(meeting, open): Unit
    val after = client.meeting(meeting)
    assertEquals(after.question(open).map(_.state), Some(QuestionState.Unanswered))
    assertEquals(client.answer(meeting, open).basis.readings.size, 1, "it was not read again")
    val told = said(meeting).last
    assertEquals((told.seat, told.words), (Some("dev"), "There was no answer in time."))

    assertEquals(after.seats, before.seats)
    assertEquals(after.claims, before.claims)
    assertEquals(after.presence, before.presence)
    assertEquals(after.utterances, before.utterances)
    assertEquals(after.answers, before.answers)
    assertEquals(client.words(meeting, before.utterances.last.number), Some(long))
    assert(testKit.leaves.standing.contains(leave))
    assert(answerAs("Dev", meeting, first).ok.text("text").contains("orders is running"))

    val next = asks(meeting, "carol", runs)
    assertEquals(howGiven(meeting, next), Some(How.ToMeeting))
  }
