package smith.domain

import java.time.{Duration, Instant}

/** The rules of a meeting, with nothing running. A `Play` is a meeting and the time in it. */
class MeetingSuite extends munit.FunSuite:

  private val manner = Manner("smith", Duration.ofMinutes(5))

  private final class Play:
    var meeting                    = Meeting("m-1")
    var now                        = Instant.parse("2026-01-01T09:00:00Z")
    var events                     = Vector.empty[MeetingEvent]
    private var count              = 0
    def wait_(seconds: Long): Unit = now = now.plusSeconds(seconds)
    def take(decided: Vector[MeetingEvent]): Vector[MeetingEvent] =
      events ++= decided
      meeting = decided.foldLeft(meeting)(_.apply(_))
      now = now.plusSeconds(1)
      decided
    def does(decided: Meeting => Either[Refusal, Vector[MeetingEvent]]): Vector[MeetingEvent] =
      take(decided(meeting).fold(r => fail(r.words), identity))
    def refused(decided: Meeting => Either[Refusal, ?]): Refusal =
      decided(meeting).swap.getOrElse(fail("it was not refused"))
    def says(seat: String, words: String): Vector[MeetingEvent] =
      count += 1
      val events = does(_.heard(Said(s"u-$count", seat, now, words), manner, now))
      // An event is kept for good, and what was said can be taken back: none of them holds it.
      assert(!events.exists(_.toString.contains(words)), events)
      events
    def lastUtterance: Utterance = meeting.utterances.last

    /** A claim as far as its code, which is what this answers. */
    def codeFor(person: String): (String, String) =
      val claim = s"c-${meeting.claims.size + 1}"
      val code  = ClaimCode.draw()
      does(_.startClaim(claim, person, "BCDF", now))
      does(_.leaveGiven(claim, s"leave-$claim", person, ClaimCode.hash(claim, code), now))
      (claim, code)
    def join(seat: String): Unit                 = does(_.seatJoined(seat, seat, now)): Unit
    def sits(person: String, seat: String): Unit =
      if meeting.seat(seat).isEmpty then join(seat)
      says(seat, codeFor(person)._2): Unit
    def asks(seat: String): String =
      says(seat, "Smith, what is running?"): Unit
      meeting.questions.last.id
    def give(question: String, disclosure: Disclosure): Vector[MeetingEvent] =
      val asker = meeting.question(question).get.asker
      take(meeting.give(question, meeting.audience(asker), disclosure, now).toOption.flatten.get)

  private def held(way: Addressing = Addressing.ByName): Play =
    val play = Play()
    play.does(_.invite("text", "carol", way, play.now))
    play

  private def withTwo(way: Addressing = Addressing.ByName): Play =
    val play = held(way)
    play.sits("carol", "Carol")
    play.sits("dev", "Dev")
    play

  test("no event holds a word anybody said") {
    val play        = withTwo()
    val (_, unused) = play.codeFor("eve")
    val said        = Vector("Smith, xylophone zeppelin?", "quixotic", s"my code is $unused")
    said.foreach(play.says("Dev", _))
    play.give(play.asks("Dev"), Disclosure.ToAskerAlone(Set("carol")))
    play.says("Dev", "Smith, yes, zeppelin")
    val written = play.events.mkString("\n").toLowerCase
    for word <- Vector("xylophone", "zeppelin", "quixotic") ++ Vector(unused) do
      assert(!written.contains(word), s"$word is in an event")
  }

  test("a meeting is invited to once, by its convener, by name unless said otherwise") {
    val play = held()
    assertEquals(play.meeting.addressing, Addressing.ByName)
    play.refused(_.invite("text", "dev", Addressing.ByName, play.now)): Unit
    assertEquals(play.meeting.convener, "carol")
  }

  test("only the convener ends it, sets its addressing and removes it, and it is ended first") {
    val play = withTwo()
    play.refused(_.end("dev", play.now)) match
      case _: Refusal.NotAllowed => ()
      case other                 => fail(other.toString)
    play.refused(_.setAddressing("dev", Addressing.ByJudgement, play.now)): Unit
    play.refused(_.remove("carol", play.now)): Unit
    play.does(_.end("carol", play.now))
    play.refused(_.remove("dev", play.now)): Unit
    assertEquals(play.does(_.remove("carol", play.now)).size, 1)
    assertEquals(play.does(_.end("carol", play.now)), Vector.empty)
  }

  test("a meeting ends when its last seat leaves, and hears nothing after") {
    val play = withTwo()
    play.does(_.seatLeft("Dev", play.now))
    assert(play.meeting.attended)
    play.does(_.seatLeft("Carol", play.now))
    assert(play.meeting.ended.isDefined)
    play.refused(_.heard(Said("u-late", "Carol", play.now, "hello"), manner, play.now)): Unit
    assertEquals(play.meeting.presence.present, Set.empty)
  }

  test("the smith says what it is once, to the first seat") {
    val play = held()
    play.join("a")
    play.join("b")
    assertEquals(play.meeting.said.map(_.kind), Vector(SayingKind.Arrival))
  }

  test("a seat id is used once") {
    val play = held()
    play.join("a")
    play.join("b")
    play.does(_.seatLeft("a", play.now))
    play.refused(_.seatJoined("a", "a", play.now)): Unit
  }

  test("a code is said once, from an unclaimed seat, within five minutes") {
    val play = held()
    Vector("a", "b", "c").foreach(play.join)
    val (_, code) = play.codeFor("dev")
    play.says("a", s"it is $code")
    assertEquals(play.meeting.seat("a").get.subject, Some("dev"))
    assertEquals(play.lastUtterance.kind, UtteranceKind.ClaimCode)
    play.says("b", code)
    assertEquals(play.meeting.seat("b").get.subject, None)
    assertEquals(play.lastUtterance.kind, UtteranceKind.ClaimCode)

    val (late, lateCode) = play.codeFor("eve")
    play.wait_(300)
    play.says("c", lateCode)
    assertEquals(play.meeting.seat("c").get.subject, None)
    assertEquals(play.meeting.claim(late).get.state, ClaimState.RanOut)
    assert(play.meeting.toEnd.contains(s"leave-$late"))
  }

  test("a claimed seat is not claimed again, and the leave behind the attempt is ended") {
    val play          = withTwo()
    val (claim, code) = play.codeFor("eve")
    play.says("Dev", code)
    assertEquals(play.meeting.seat("Dev").get.subject, Some("dev"))
    assertEquals(play.meeting.claim(claim).get.state, ClaimState.Refused)
    assertEquals(play.meeting.toEnd, Set(s"leave-$claim"))
  }

  test("a leave given by somebody else refuses the claim, gives no code, and is ended") {
    val play = held()
    play.join("a")
    play.does(_.startClaim("c-9", "dev", "BCDF", play.now))
    play.does(_.leaveGiven("c-9", "leave-x", "carol", "hash", play.now))
    val claim = play.meeting.claim("c-9").get
    assertEquals((claim.state, claim.codeHash), (ClaimState.Refused, None))
    assertEquals(play.meeting.toEnd, Set("leave-x"))
  }

  test("what a seat said before it was claimed becomes its person's") {
    val play = held()
    play.join("a")
    play.says("a", "we should ask about stock")
    play.sits("dev", "a")
    assertEquals(play.meeting.utterances.map(_.subject), Vector(Some("dev"), Some("dev")))
  }

  test("a person is present until their last seat leaves, and then their leaves are to be ended") {
    val play = withTwo()
    play.sits("dev", "Second")
    play.does(_.seatLeft("Dev", play.now))
    assert(play.meeting.presence.isPresent("dev"))
    assertEquals(play.meeting.toEnd, Set.empty)
    play.does(_.seatLeft("Second", play.now))
    assert(!play.meeting.presence.isPresent("dev"))
    assertEquals(play.meeting.toEnd, Set("leave-c-2", "leave-c-3"))
    assertEquals(play.meeting.leaveOf("dev"), None)
    play.does(_.leaveEnded("leave-c-2", play.now))
    assertEquals(play.meeting.toEnd, Set("leave-c-3"))
  }

  test("a seat nobody claimed is told how to claim, at most once a minute, and asks nothing") {
    val play = withTwo()
    play.join("Sam")
    def told = play.meeting.said.count(_.kind == SayingKind.HowToClaim)
    play.says("Sam", "Smith, what is running?")
    play.says("Sam", "Smith?")
    assertEquals(told, 1)
    play.wait_(60)
    play.says("Sam", "Smith?")
    assertEquals(told, 2)
    play.says("Sam", "nobody asked")
    assertEquals(told, 2)
    assertEquals(play.meeting.questions, Vector.empty)
  }

  test("the same utterance sent again changes nothing") {
    val play = withTwo()
    val said = Said("again", "Dev", play.now, "Smith, what is running?")
    play.does(_.heard(said, manner, play.now))
    val before = play.meeting
    assertEquals(play.does(_.heard(said, manner, play.now)), Vector.empty)
    assertEquals(play.meeting, before)
  }

  test("only the next words of the person replied to, within a minute, may follow a reply") {
    val play                    = withTwo(Addressing.ByNameAndFollowUps)
    def verdictOf(seat: String) =
      play.says(seat, "and since when?")
      play.lastUtterance.verdict
    play.give(play.asks("Dev"), Disclosure.ToMeeting)
    assertEquals(verdictOf("Carol"), Verdict.NotAsked)
    assertEquals(verdictOf("Dev"), Verdict.Judge(followUp = true))
    assertEquals(verdictOf("Dev"), Verdict.NotAsked)
    play.give(play.asks("Dev"), Disclosure.ToMeeting)
    play.wait_(60)
    assertEquals(verdictOf("Dev"), Verdict.NotAsked)
  }

  test("an answer is given to those the askings were about, or not yet") {
    val play     = withTwo()
    val question = play.asks("Carol")
    val before   = play.meeting.audience("carol")
    play.join("Sam")
    assertEquals(play.meeting.give(question, before, Disclosure.ToMeeting, play.now), Right(None))
    assertEquals(play.meeting.question(question).get.state, QuestionState.Asked)
  }

  test("an answer to an asker who has left is theirs alone, and nothing is said or asked") {
    val play     = withTwo()
    val question = play.asks("Dev")
    play.does(_.seatLeft("Dev", play.now))
    val outcome = play.give(question, Disclosure.ToMeeting)
    assertEquals(outcome.size, 1)
    assertEquals(play.meeting.answer(question).get.how, How.ToAskerAlone)
  }

  private def privately(play: Play): String =
    val question = play.asks("Carol")
    play.give(question, Disclosure.ToAskerAlone(Set("dev")))
    question

  test("only a yes of the asker's that names the smith is a yes") {
    val play = withTwo()
    privately(play): Unit
    def open = play.meeting.openAsk("carol").isDefined
    play.says("Carol", "yes")
    play.says("Dev", "Smith, yes")
    assert(open)
    play.says("Carol", "Smith, yes")
    assert(!open)
    assertEquals(play.meeting.asks.head.yes.map(_.by), Some("carol"))
  }

  test("on the asker's yes the meeting has the answer, with the yes and who could not read it") {
    val play     = withTwo()
    val question = privately(play)
    play.says("Carol", "Smith, yes")
    val asked = play.meeting.audience("carol")
    play.take(play.meeting.release("a-1", asked, Set("dev"), play.now).toOption.flatten.get)
    val outcome = play.meeting.answer(question).get
    assertEquals((outcome.how, outcome.couldNotRead), (How.ToMeetingOnYes, Set("dev")))
    assertEquals(outcome.yes.map(_.by), Some("carol"))
    // Doing it again, as after a restart, says nothing twice.
    assertEquals(
      play.meeting.release("a-1", asked, Set("dev"), play.now),
      Right(Some(Vector.empty))
    )
  }

  test("a yes said when somebody else may not read it either is asked again") {
    val play     = withTwo()
    val question = privately(play)
    play.sits("eve", "Eve")
    play.says("Carol", "Smith, yes")
    val asked = play.meeting.audience("carol")
    play.take(play.meeting.release("a-1", asked, Set("dev", "eve"), play.now).toOption.flatten.get)
    assertEquals(play.meeting.answer(question).get.how, How.ToAskerAlone)
    assertEquals(play.meeting.openAsk("carol").map(_.couldNotRead), Some(Set("dev", "eve")))
  }

  test("a question of the smith's lapses after its limit, and the next is then open") {
    val play = withTwo()
    privately(play): Unit
    val second = privately(play)
    assertEquals(play.meeting.openAsk("carol").map(_.id), Some("a-1"))
    play.wait_(300)
    play.take(play.meeting.lapse(manner, play.now))
    assertEquals(play.meeting.asks.head.state, AskState.Lapsed)
    assertEquals(
      play.meeting.openAsk("carol").map(_.kind),
      Some(AskKind.GiveToMeeting(second))
    )
    play.wait_(100)
    assertEquals(play.meeting.lapse(manner, play.now), Vector.empty)
  }

  test("a person who comes after an answer reads it only on the convener's yes") {
    val play     = withTwo()
    val question = play.asks("Dev")
    play.give(question, Disclosure.ToMeeting)
    val outcome = play.meeting.answer(question).get.at
    play.sits("eve", "Eve")
    assertEquals(
      play.meeting.said.takeRight(2).map(_.kind),
      Vector(SayingKind.Arrived, SayingKind.MayRead)
    )
    assert(!play.meeting.mayRead("eve", outcome))
    play.says("Dev", "Smith, yes")
    assert(!play.meeting.mayRead("eve", outcome))
    play.says("Carol", "Smith, yes")
    assert(play.meeting.mayRead("eve", outcome))
    assertEquals(play.meeting.earlier("eve").yes.map(_.by), Some("carol"))
  }

  test("a person who comes when no answer was given is asked about to nobody, and reads the rest") {
    val play = withTwo()
    play.says("Dev", "good morning")
    val said = play.lastUtterance.heard
    privately(play): Unit
    play.sits("eve", "Eve")
    assertEquals(play.meeting.asks.count(_.kind.isInstanceOf[AskKind.ReadEarlier]), 0)
    assert(play.meeting.mayRead("eve", said))
  }

  test("with the convener gone nobody is asked, and a later arrival reads only what follows") {
    val play     = withTwo()
    val question = play.asks("Dev")
    play.give(question, Disclosure.ToMeeting)
    play.does(_.seatLeft("Carol", play.now))
    play.sits("eve", "Eve")
    assertEquals(play.meeting.asks, Vector.empty)
    assertEquals(play.meeting.said.last.kind, SayingKind.Arrived)
    assert(!play.meeting.mayRead("eve", play.meeting.answer(question).get.at))
  }

  test("a question ends once") {
    val play     = withTwo()
    val question = play.asks("Dev")
    play.does(_.unanswered(question, Why.NoTime, play.now))
    assertEquals(play.meeting.said.last.seat, Some("Dev"))
    assertEquals(play.give(question, Disclosure.ToMeeting), Vector.empty)
    assertEquals(play.does(_.unanswered(question, Why.NoTime, play.now)), Vector.empty)
  }

  test("a claim code said in a long utterance claims nothing, and is good for nobody after it") {
    val play = held()
    play.join("Eve")
    play.join("Mallory")
    val (claim, code) = play.codeFor("eve")
    play.says("Eve", s"Hi everyone, this is Eve here, and my claim code is $code")
    assertEquals(play.lastUtterance.kind, UtteranceKind.ClaimCode, "its words are not kept")
    assertEquals(play.meeting.claim(claim).map(_.state), Some(ClaimState.Refused))
    assert(play.meeting.toEnd.contains(s"leave-$claim"), "its leave is ended")
    play.says("Mallory", code)
    play.says("Eve", code)
    assertEquals(play.meeting.seats.flatMap(_.subject), Vector.empty)
    // The next claim is said as a claim is.
    play.says("Eve", s"my code is ${play.codeFor("eve")._2}")
    assertEquals(play.meeting.seat("Eve").flatMap(_.subject), Some("eve"))
  }

  test("an asker whose yes came to nothing is told, and can say yes again") {
    val play     = withTwo()
    val question = play.asks("Dev")
    play.give(question, Disclosure.ToAskerAlone(Set("carol")))
    play.says("Dev", "Smith, yes")
    val first = play.meeting.asks.last
    play.does(_.notReleased(first.id, play.now))
    val told = play.meeting.said.last
    assertEquals((told.seat, told.kind), (Some("Dev"), SayingKind.NotReleased))
    assertEquals(play.meeting.openAsk("dev").map(_.kind), Some(first.kind))
    // The first is followed by another, so telling again about it decides nothing.
    assertEquals(play.does(_.notReleased(first.id, play.now)), Vector.empty)
    play.says("Dev", "Smith, yes")
    assertEquals(play.meeting.asks.last.state, AskState.SaidYes)
  }
