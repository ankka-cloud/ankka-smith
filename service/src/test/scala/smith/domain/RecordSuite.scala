package smith.domain

import java.time.{Duration, Instant}

/** What a person may read of a meeting, with nothing running. */
class RecordSuite extends munit.FunSuite:

  private val start      = Instant.parse("2026-01-01T09:00:00Z")
  private def at(s: Int) = start.plusSeconds(s.toLong)
  private val said       = Verdict.NotAsked

  private def spoken(n: Int, who: String, when: Int) =
    Utterance(
      s"u-$n",
      n,
      n * 10L,
      s"s-$who",
      Some(who),
      at(when),
      at(when),
      UtteranceKind.Said,
      said
    )
  private def answered(question: String, when: Int, seq: Long, how: How) =
    Given(question, how, at(when), seq)

  /** Carol is there throughout, and Eve comes at 100. Two answers before that, one hers alone. */
  private val meeting = Meeting(
    "m-1",
    convener = "carol",
    invited = Some(start),
    presence = Presence().arrived("carol", start).arrived("eve", at(100)),
    utterances = Vector(spoken(1, "carol", 10), spoken(2, "carol", 30), spoken(3, "carol", 110)),
    questions = Vector(
      Question("q-1", "u-1", "carol", at(10), QuestionState.Answered),
      Question("q-2", "u-2", "carol", at(30), QuestionState.Answered),
      Question("q-3", "u-3", "carol", at(110))
    ),
    answers = Vector(
      answered("q-1", 20, 15, How.ToMeeting),
      answered("q-2", 40, 25, How.ToAskerAlone)
    )
  )

  private def answers(who: String, m: Meeting = meeting) =
    Record.of(m, who).collect { case Entry.Answered(a) => a.question }

  test("the record holds no answer given to an asker alone, for its asker either") {
    assertEquals(answers("carol"), Vector("q-1"))
  }

  test("a person reads only what was given while they were present") {
    assertEquals(Record.of(meeting, "eve").map(_.seq), Vector(30L))
    assertEquals(Record.of(meeting, "nobody"), Vector.empty)
  }

  test("the convener's yes opens what the meeting was given, and never an answer given alone") {
    val opened = meeting.copy(earlier = Map("eve" -> Earlier(at(100))))
    assertEquals(answers("eve", opened), Vector("q-1"))
    assert(Record.mayReadAnswer(opened, "q-1", "eve"))
    assert(!Record.mayReadAnswer(opened, "q-2", "eve"))
    assert(Record.mayReadAnswer(opened, "q-2", "carol"))
  }

  test("a later part of the record starts after the number it is asked from") {
    assertEquals(Record.of(meeting, "carol", after = 10).map(_.seq), Vector(15L, 20L, 30L))
  }

  test("a question is understood from what its asker may read, and their own answers") {
    val context = Record.context(meeting, "q-3")
    assertEquals(
      context.map((u, a) => (u.id, a)),
      Vector(("u-1", Some("q-1")), ("u-2", Some("q-2")))
    )
  }

  test("a question is understood from no more than the last 20 utterances before it") {
    val many = (1 to 30).map(n => spoken(n, "carol", n)).toVector
    val long = meeting.copy(
      utterances = many,
      questions = Vector(Question("q-29", "u-29", "carol", at(29))),
      answers = Vector.empty
    )
    assertEquals(Record.context(long, "q-29").map(_._1.number), (9 to 28).toVector)
  }

  test("an answer holds what is private when it was given alone, or somebody came after it") {
    def holds(answer: String, others: String*) =
      Record.holdsPrivate(meeting, Vector(answer), Audience(others.toSet, Set.empty))
    assert(holds("q-2"))
    assert(!holds("q-1"))
    assert(holds("q-1", "eve"), "Eve came after it was given and was not let read it")
    val opened = meeting.copy(earlier = Map("eve" -> Earlier(at(100))))
    assert(!Record.holdsPrivate(opened, Vector("q-1"), Audience(Set("eve"), Set.empty)))
  }

  test("time alone runs out a claim's code and lapses a question") {
    val manner = Manner("smith", Duration.ofMinutes(5))
    val open   = Meeting("m-1", invited = Some(start)).copy(
      claims = Vector(
        Claim("c-1", "dev", "BCDF", ClaimState.CodeGiven, Some("l-1"), Some("h"), Some(start))
      ),
      asks = Vector(Ask("a-1", "carol", AskKind.GiveToMeeting("q-1"), start))
    )
    assertEquals(open.tidy(manner, at(299)), Vector.empty)
    assertEquals(
      open.tidy(manner, at(300)),
      Vector(MeetingEvent.ClaimRanOut("c-1", at(300)), MeetingEvent.AskLapsed("a-1", at(300)))
    )
  }

  test("a question is not understood from an answer given after it was asked") {
    // u-2 was asked before the answer to q-1 was given, and u-3 after it.
    val late = meeting.copy(answers = Vector(answered("q-1", 35, 25, How.ToMeeting)))
    val last =
      late.copy(utterances = late.utterances.init :+ spoken(4, "carol", 110).copy(id = "u-3"))
    def seen(q: String) = Record.context(last, q).flatMap(_._2)
    assertEquals(seen("q-2"), Vector.empty)
    assertEquals(seen("q-3"), Vector("q-1"))
  }
