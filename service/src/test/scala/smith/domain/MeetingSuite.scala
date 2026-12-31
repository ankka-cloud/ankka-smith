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

  // ── In a speech venue ──────────────────────────────────────────────────────

  private def invited(): Play =
    val play = Play()
    play.does(_.invite("speech", "carol", Addressing.ByName, play.now, Some("ws://v/m-1")))
    play

  private def report(seats: (String, String)*) =
    seats.map((seat, voucher) => SeatReport(seat, seat, Some(voucher))).toVector

  /** Carol and Dev present in a meeting an edge holds. */
  private def spoken(): Play =
    val play = invited()
    play.does(_.edgeTakes("e-1", play.now))
    play.does(_.seatsReported("e-1", report("Carol" -> "c1", "Dev" -> "d1"), play.now))
    play.sits("carol", "Carol")
    play.sits("dev", "Dev")
    play

  private def returns(play: Play, edge: String, seats: Vector[SeatReport]): Vector[MeetingEvent] =
    play.does(_.edgeTakes(edge, play.now))
    play.does(_.seatsReported(edge, seats, play.now))

  /** An answer given to the meeting, and the number it is said under. */
  private def answered(play: Play): (String, Int) =
    val question = play.asks("Carol")
    play.give(question, Disclosure.ToMeeting)
    (question, play.meeting.said.last.number)

  private def kinds(events: Vector[MeetingEvent]) =
    events.collect { case MeetingEvent.SmithSaid(None, kind, _, _, _) => kind }

  test("a meeting in a speech venue is wanted until an edge has it, and one edge has it") {
    val play = invited()
    assert(play.meeting.wanted)
    assert(play.meeting.away.isDefined)
    play.does(_.edgeTakes("e-1", play.now))
    assert(!play.meeting.wanted)
    play.refused(_.edgeTakes("e-2", play.now)): Unit
    assertEquals(play.does(_.edgeTakes("e-1", play.now)), Vector.empty)
    play.does(_.edgeLost("e-2", play.now))
    assert(play.meeting.edge.isDefined, "an edge that has not the seat loses nothing")
    play.does(_.edgeLost("e-1", play.now))
    assert(play.meeting.wanted)
    held().refused(_.edgeTakes("e-1", play.now)): Unit
  }

  test("nothing is heard until an edge has told the seats") {
    val play = invited()
    def says = play.meeting.heard(Said("u-1", "Carol", play.now, "hello"), manner, play.now)
    assert(says.isLeft)
    play.does(_.edgeTakes("e-1", play.now))
    assert(play.meeting.away.isDefined, "it has no seat in the venue yet")
    play.refused(_.seatJoined("Carol", "Carol", play.now, Some("c1"))): Unit
    play.refused(_.seatsReported("e-2", report("Carol" -> "c1"), play.now)): Unit
    val events = play.does(_.seatsReported("e-1", report("Carol" -> "c1"), play.now))
    assertEquals(kinds(events), Vector(SayingKind.Arrival))
    assertEquals(play.meeting.away, None)
    assert(says.isRight)
  }

  test("a venue that gives no seat is known by why, and the meeting ends after the limit") {
    val play  = invited()
    val limit = Duration.ofMinutes(5)
    play.does(_.edgeTakes("e-1", play.now))
    play.does(_.edgeRefused("e-1", "nobody let the smith in", play.now))
    assertEquals(play.meeting.cannotSit.map(_.why), Some("nobody let the smith in"))
    play.wait_(200)
    assertEquals(play.does(_.noEdge(limit, play.now)), Vector.empty)
    // It is tried again, which does not start the limit again.
    play.does(_.edgeTakes("e-2", play.now))
    play.wait_(200)
    play.does(_.noEdge(limit, play.now))
    assertEquals(play.meeting.endedWhy, Some(EndedWhy.NoEdge))
  }

  test("a venue that removes the smith ends the meeting") {
    val play = spoken()
    play.does(_.removedByVenue("e-1", play.now))
    assertEquals(play.meeting.endedWhy, Some(EndedWhy.RemovedByVenue))
    assert(!play.meeting.wanted)
    assertEquals(play.meeting.toEnd.size, 2)
  }

  test("a seat the venue vouches for keeps its person, and no other does") {
    val play = spoken()
    play.sits("eve", "Eve")
    play.does(_.edgeLost("e-1", play.now))
    val seats = report("Carol" -> "c1", "Dev" -> "d2", "Sam" -> "s1") ++
      Vector(SeatReport("Eve", "Eve", None))
    returns(play, "e-2", seats)
    // Carol never left; Dev left and came back; Eve cannot be vouched for; Sam is new.
    assertEquals(play.meeting.presence.present, Set("carol"))
    assertEquals(play.meeting.unidentified.map(_.name), Vector("Dev", "Sam", "Eve"))
    // Whoever now claims Dev's seat has nothing that was said from the one before.
    val before = play.meeting.utterances.filter(_.subject.contains("dev")).map(_.id)
    play.sits("fay", "Dev")
    assertEquals(play.meeting.seat("Dev").flatMap(_.subject), Some("fay"))
    assertEquals(play.meeting.utterances.filter(_.subject.contains("dev")).map(_.id), before)
  }

  test("a seat that is not in the list has left, and a meeting with none left ends") {
    val play = spoken()
    play.does(_.edgeLost("e-1", play.now))
    returns(play, "e-2", report("Dev" -> "d1"))
    assertEquals(play.meeting.presence.present, Set("dev"))
    assertEquals(play.meeting.toEnd.size, 1)
    play.does(_.edgeLost("e-2", play.now))
    returns(play, "e-3", Vector.empty)
    assertEquals(play.meeting.endedWhy, Some(EndedWhy.LastSeatLeft))
  }

  test("a venue that was restarted makes everybody claim again, and the meeting goes on") {
    val play = spoken()
    play.does(_.edgeLost("e-1", play.now))
    returns(play, "e-2", report("a" -> "a", "b" -> "b"))
    assert(play.meeting.attended)
    assertEquals(play.meeting.unidentified.size, 2)
  }

  test("a seat joins with an id of its own, and one that comes back is somebody new") {
    val play = spoken()
    assertEquals(play.does(_.seatJoined("Dev", "Dev", play.now, Some("d1"))), Vector.empty)
    play.does(_.seatJoined("Dev", "Dev", play.now, Some("d2")))
    assertEquals(play.meeting.presence.present, Set("carol"))
    play.refused(_.seatJoined(Meeting.Unnamed, "x", play.now, Some("x"))): Unit
  }

  test("after an edge returns the smith says since when it heard nothing") {
    val play = spoken()
    val lost = play.now
    play.does(_.edgeLost("e-1", lost))
    play.wait_(30)
    val events = returns(play, "e-2", report("Carol" -> "c1", "Dev" -> "d1"))
    assertEquals(
      events.collect { case MeetingEvent.HeardNothing(from, _, _) => from },
      Vector(lost)
    )
    // The arrival and two claims were never said to be spoken here, so they are said again.
    assertEquals(kinds(events), Vector(SayingKind.HeardNothing))
    assertEquals(play.meeting.again.size, 3)
    play.does(_.sayAgain(play.now))
    assertEquals(play.meeting.again, Vector.empty)
    assertEquals(play.does(_.sayAgain(play.now)), Vector.empty)
  }

  private def speaks(play: Play, number: Int, how: SpeakingEnd, characters: Int) =
    play.does(_.spoken("e-1", number, None, 0, play.now))
    play.does(_.spoken("e-1", number, Some(how), characters, play.now))

  test("in speech a yes and nothing else is one, and more asks nothing") {
    val play   = spoken()
    val (_, n) = answered(play)
    speaks(play, n, SpeakingEnd.Finished, 40)
    play.does(_.seatJoined("Eve", "Eve", play.now, Some("e1")))
    play.sits("eve", "Eve")
    val asks = play.meeting.said.findLast(_.kind == SayingKind.MayRead).get.number
    play.does(_.spoken("e-1", asks, None, 0, play.now))
    val questions = play.meeting.questions.size
    // Its own question, with a word of it misheard, and then to somebody it did not ask.
    for seat <- Vector("Carol", "Dev") do
      play.says(seat, "Smith, yes or Smith, know")
      assertEquals(play.lastUtterance.kind, UtteranceKind.Said)
    assert(play.meeting.openAsk("carol").isDefined)
    assertEquals(play.meeting.questions.size, questions)
    play.does(_.spoken("e-1", asks, Some(SpeakingEnd.Finished), 90, play.now))
    // The question heard with what was said next, which is told long after the question ended.
    play.wait_(7)
    for words <- Vector("Smith, yes or Smith, no. orders is running", "Smith, yes please") do
      play.says("Carol", words)
      assertEquals(play.lastUtterance.kind, UtteranceKind.Said)
    assertEquals(play.meeting.questions.size, questions)
    assert(play.meeting.openAsk("carol").isDefined)
    play.says("Carol", "Smith, yes")
    assertEquals(play.lastUtterance.kind, UtteranceKind.Yes)
    // With nothing asked, the same words are a question.
    play.says("Carol", "Smith, yes, what runs?")
    assertEquals(play.meeting.questions.size, questions + 1)
  }

  test("in text a yes may have more words after it") {
    val play = withTwo()
    play.give(play.asks("Carol"), Disclosure.ToAskerAlone(Set("dev")))
    assert(play.meeting.openAsk("carol").isDefined)
    play.says("Carol", "Smith, yes please")
    assertEquals(play.lastUtterance.kind, UtteranceKind.Yes)
  }

  test("how much was heard of an answer given again on a yes is counted from then") {
    val play                                                         = spoken()
    val (question, n)                                                = answered(play)
    def cut(number: Int, seat: String, characters: Int): Option[Int] =
      play.does(_.spoken("e-1", number, None, 0, play.now))
      play.does(_.seatJoined(seat, seat, play.now, Some(seat)))
      play.does(_.spoken("e-1", number, Some(SpeakingEnd.SeatJoined), characters, play.now))
      play.meeting.answer(question).flatMap(_.withheld).flatMap(_.characters)
    assertEquals(cut(n, "Sam", 35), Some(35))
    val ask = play.meeting.openAsk("carol").get
    play.says("Carol", "Smith, yes")
    val asked = play.meeting.audience("carol")
    play.take(play.meeting.release(ask.id, asked, ask.couldNotRead, play.now).toOption.flatten.get)
    val again = play.meeting.said.last
    assertEquals(again.kind, SayingKind.Answer)
    assertEquals(cut(again.number, "Eve", 30), Some(30))
  }

  test(
    "how much was heard is not known of an answer an edge was lost in, though it is said again"
  ) {
    for stops <- Vector(false, true) do
      val play          = spoken()
      val (question, n) = answered(play)
      play.does(_.spoken("e-1", n, None, 0, play.now))
      play.does(_.edgeLost("e-1", play.now))
      returns(play, "e-2", report("Carol" -> "c1", "Dev" -> "d1"))
      val audience = play.meeting.audience("carol")
      play.take(
        play.meeting
          .giveAgain(n, audience, Disclosure.ToMeeting, play.now)
          .toOption
          .flatten
          .get
      )
      val again = play.meeting.said.last.number
      play.does(_.seatJoined("Sam", "Sam", play.now, Some("s1")))
      if stops then
        play.does(_.spoken("e-2", again, Some(SpeakingEnd.SeatJoined), 0, play.now)): Unit
      val kept = play.meeting.answer(question).flatMap(_.withheld)
      assertEquals(kept.map(_.characters), Some(None))
  }

  test("an answer that was not spoken to its end is given again, and one that was is not") {
    val play        = spoken()
    val (_, first)  = answered(play)
    val (_, cut)    = answered(play)
    val (_, second) = answered(play)
    speaks(play, first, SpeakingEnd.Finished, 40)
    speaks(play, cut, SpeakingEnd.SeatSpoke, 10)
    play.does(_.spoken("e-1", second, None, 0, play.now))
    // One that is asked before the edge is lost and ready after.
    val question = play.asks("Carol")
    play.does(_.edgeLost("e-1", play.now))
    play.give(question, Disclosure.ToMeeting)
    val ready = play.meeting.said.last.number
    returns(play, "e-2", report("Carol" -> "c1", "Dev" -> "d1"))
    val due = play.meeting.again.filter(n => play.meeting.said(n - 1).kind == SayingKind.Answer)
    assertEquals(due, Vector(second, ready))
    assert(!play.meeting.speaks(second), "it is not spoken under its old number")
    val audience = play.meeting.audience("carol")
    val given_   = play.meeting.giveAgain(second, audience, Disclosure.ToMeeting, play.now)
    play.take(given_.toOption.flatten.get)
    assert(play.meeting.speaks(play.meeting.said.last.number))
    assert(!play.meeting.again.contains(second))
    assertEquals(
      play.meeting.giveAgain(second, audience, Disclosure.ToMeeting, play.now),
      Right(Some(Vector.empty))
    )
  }

  test("an answer given again is decided with who is there then") {
    val play          = spoken()
    val (question, n) = answered(play)
    val before        = play.meeting.audience("carol")
    play.does(_.edgeLost("e-1", play.now))
    returns(play, "e-2", report("Carol" -> "c1", "Dev" -> "d1", "Sam" -> "s1"))
    assertEquals(
      play.meeting.giveAgain(n, before, Disclosure.ToMeeting, play.now),
      Right(None),
      "somebody came since"
    )
    val audience = play.meeting.audience("carol")
    val alone    = Disclosure.ToAskerAlone(Set.empty)
    val events   = play.take(
      play.meeting.giveAgain(n, audience, alone, play.now).toOption.flatten.get
    )
    assertEquals(kinds(events), Vector(SayingKind.AloneNotice))
    val kept = play.meeting.answer(question).get
    assertEquals(
      (kept.how, kept.withheld.map(w => (w.why, w.characters))),
      // The edge was lost, so nobody can say how much of it the meeting heard.
      (How.ToAskerAlone, Some((WithheldWhy.EdgeReturned, None)))
    )
    assertEquals(play.meeting.openAsk("carol").map(_.unidentified), Some(Set("Sam")))
  }

  test("an answer whose asker left while the edge was away is theirs alone, and nobody is told") {
    val play          = spoken()
    val (question, n) = answered(play)
    play.does(_.edgeLost("e-1", play.now))
    returns(play, "e-2", report("Dev" -> "d1"))
    val audience = play.meeting.audience("carol")
    val events   = play.take(
      play.meeting.giveAgain(n, audience, Disclosure.ToMeeting, play.now).toOption.flatten.get
    )
    assertEquals(kinds(events), Vector.empty)
    assertEquals(play.meeting.answer(question).map(_.how), Some(How.ToAskerAlone))
  }

  test("a seat that joins before an answer is spoken to its end keeps it from the meeting") {
    for began <- Vector(true, false) do
      val play          = spoken()
      val (question, n) = answered(play)
      if began then play.does(_.spoken("e-1", n, None, 0, play.now)): Unit
      val events = play.does(_.seatJoined("Sam", "Sam", play.now, Some("s1")))
      assertEquals(kinds(events), Vector(SayingKind.RestAlone))
      assert(!play.meeting.speaks(n))
      // None of what never began was spoken, and of what did nobody has said yet.
      val sofar = play.meeting.answer(question).flatMap(_.withheld).flatMap(_.characters)
      assertEquals(sofar, Option.when(!began)(0))
      // The venue says how much was spoken once it has stopped.
      play.does(_.spoken("e-1", n, Some(SpeakingEnd.SeatJoined), 12, play.now))
      val kept = play.meeting.answer(question).get
      assertEquals(kept.how, How.ToAskerAlone)
      assertEquals(
        kept.withheld.map(w => (w.why, w.characters)),
        Some((WithheldWhy.SeatJoined, Some(12)))
      )
      assert(play.meeting.openAsk("carol").isDefined)
      // Another who joins finds nothing left to keep from them.
      assertEquals(kinds(play.does(_.seatJoined("Eve", "Eve", play.now, Some("e1")))), Vector.empty)
  }

  test("a seat that joins after an answer was spoken changes nothing about it") {
    val play          = spoken()
    val (question, n) = answered(play)
    speaks(play, n, SpeakingEnd.Finished, 40)
    assertEquals(kinds(play.does(_.seatJoined("Sam", "Sam", play.now, Some("s1")))), Vector.empty)
    assertEquals(play.meeting.answer(question).map(_.how), Some(How.ToMeeting))
  }

  test("speech that could not be made out, or came from no seat, is nobody's question") {
    val play = spoken()
    play.does(_.heard(Said("x-1", "Dev", play.now, "", unclear = true), manner, play.now))
    assertEquals(play.lastUtterance.kind, UtteranceKind.Unclear)
    val from   = Said("x-2", Meeting.Unnamed, play.now, "Smith, what is running?")
    val events = play.does(_.heard(from, manner, play.now))
    assertEquals(kinds(events), Vector(SayingKind.HowToClaim))
    assertEquals((play.lastUtterance.seat, play.lastUtterance.subject), (Meeting.Unnamed, None))
    assertEquals(play.meeting.questions, Vector.empty)
    assert(!play.meeting.seatsHere.exists(_.id == Meeting.Unnamed))
    // Nor is it a claim: but everybody has heard the code.
    val (claim, code) = play.codeFor("eve")
    play.does(_.heard(Said("x-3", Meeting.Unnamed, play.now, code), manner, play.now))
    assertEquals(play.lastUtterance.kind, UtteranceKind.ClaimCode)
    assertEquals(play.meeting.claim(claim).map(_.state), Some(ClaimState.Refused))
  }

  test("a claim code is heard whole or claims nothing, and its seat is told how to claim") {
    val play = spoken()
    play.does(_.seatJoined("Sam", "Sam", play.now, Some("s1")))
    val (_, code) = play.codeFor("sam")
    val events    = play.says("Sam", code.split(' ').take(2).mkString(" "))
    assertEquals(kinds(events), Vector(SayingKind.HowToClaim))
    assertEquals(play.meeting.seat("Sam").flatMap(_.subject), None)
    val claimed = play.says("Sam", s"My code is ${code.toUpperCase.replace(" ", ", ")}.")
    assertEquals(kinds(claimed).head, SayingKind.Claimed)
    assertEquals(play.meeting.seat("Sam").flatMap(_.subject), Some("sam"))
  }

  test("a yes is heard by the ways the name is heard, and is whole") {
    val known    = manner.copy(heardAs = Vector("smyth"))
    val play     = spoken()
    val question = play.asks("Carol")
    play.give(question, Disclosure.ToAskerAlone(Set("dev")))
    def hears(words: String) =
      play.does(_.heard(Said(s"y-$words", "Carol", play.now, words), known, play.now)): Unit
    hears("Smyth, ye")
    hears("yes")
    assert(play.meeting.openAsk("carol").isDefined)
    hears("Smyth. Yes.")
    assertEquals(play.meeting.openAsk("carol"), None)
    assertEquals(play.lastUtterance.kind, UtteranceKind.Yes)
  }

  test("the smith says once that it is reading, and only while it is") {
    val play     = spoken()
    val question = play.asks("Carol")
    assertEquals(kinds(play.does(_.stillReading(question, play.now))), Vector(SayingKind.Reading))
    assertEquals(play.does(_.stillReading(question, play.now)), Vector.empty)
    val next = play.asks("Carol")
    play.give(next, Disclosure.ToMeeting)
    assertEquals(play.does(_.stillReading(next, play.now)), Vector.empty)
  }
