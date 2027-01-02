package smith

import ankka.agent.Json
import com.sun.net.httpserver.{HttpExchange, HttpServer}
import smith.application.Calls.*
import smith.domain.*

import java.net.http.{HttpClient, HttpRequest, HttpResponse}
import java.net.{InetSocketAddress, URI}
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets.UTF_8
import java.time.{Duration as JavaDuration, Instant}
import java.util.concurrent.{ConcurrentLinkedQueue, Executors}
import scala.concurrent.duration.{DurationInt, Duration, FiniteDuration}
import scala.concurrent.{Await, ExecutionContext, Future}
import scala.io.Source
import scala.jdk.CollectionConverters.*
import scala.util.Try

/**
 * The success criteria of a meeting in speech, each printing what it measured. SC-004 is
 * `stage/tests/test_check_venue.py`, and SC-006 is `edge/tests/test_passing.py`.
 */
class SpeechCriteriaSuite extends SpeechFixture:

  override def munitTimeout: Duration = 3.minutes

  private val Together                  = 10
  override protected def edgeCount: Int = Together + 3
  // What is measured is when the venue was given something, and not how long it speaks.
  override protected def rate: Int = 2000
  // An installation's.
  override protected def answerLimit: FiniteDuration = 60.seconds

  private given ExecutionContext =
    ExecutionContext.fromExecutor(Executors.newVirtualThreadPerTaskExecutor())
  private def together[A](n: Int)(one: Int => A): Vector[A] =
    Await.result(Future.traverse((0 until n).toVector)(i => Future(one(i))), 150.seconds)

  // ── What the edges send the service, which they reach through here ─────────

  private final case class Passed(path: String, kind: Option[String], body: Array[Byte])
  private val passed  = ConcurrentLinkedQueue[Passed]()
  private val direct  = HttpClient.newBuilder.version(HttpClient.Version.HTTP_1_1).build()
  private val between =
    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    server.setExecutor(Executors.newVirtualThreadPerTaskExecutor())
    server.createContext("/", (asked: HttpExchange) => pass(asked))
    server.start()
    server

  private def pass(asked: HttpExchange): Unit =
    try
      val body = asked.getRequestBody.readAllBytes()
      val kind = Option(asked.getRequestHeaders.getFirst("content-type"))
      if body.nonEmpty then passed.add(Passed(asked.getRequestURI.toString, kind, body))
      val on = HttpRequest
        .newBuilder(URI.create(s"http://127.0.0.1:$port${asked.getRequestURI}"))
        .method(asked.getRequestMethod, HttpRequest.BodyPublishers.ofByteArray(body))
      for name <- Vector("authorization", "content-type", "accept", "last-event-id") do
        Option(asked.getRequestHeaders.getFirst(name)).foreach(on.header(name, _))
      val answer = direct.send(on.build(), HttpResponse.BodyHandlers.ofInputStream())
      answer.headers
        .firstValue("content-type")
        .ifPresent(v => asked.getResponseHeaders.set("content-type", v))
      asked.sendResponseHeaders(answer.statusCode, if answer.statusCode == 204 then -1 else 0)
      val (from, to) = (answer.body, asked.getResponseBody)
      try
        val some = new Array[Byte](8192)
        Iterator.continually(from.read(some)).takeWhile(_ >= 0).foreach { n =>
          to.write(some, 0, n)
          to.flush()
        }
      finally from.close()
    catch case _: java.io.IOException => () // An edge that was killed.
    finally asked.close()

  override protected def edgeSettings: Map[String, String] =
    Map("SMITH_URL" -> s"http://127.0.0.1:${between.getAddress.getPort}")
  override def afterAll(): Unit =
    super.afterAll()
    between.stop(0)

  // ── A meeting ──────────────────────────────────────────────────────────────

  private val Shop    = "Smith, which services of shop are running?"
  private val Payroll = "Smith, which services of payroll are running?"

  private def ready(): Unit =
    installation.project("shop", "orders", "stock")
    installation.project("payroll", "runs")
    Vector("carol", "dev", "eve").foreach(installation.mayRead(_, "shop"))
    installation.mayRead("carol", "payroll")
    for project <- Vector("shop", "payroll") do
      mind.on(s"services of $project are", "services_of" -> args("project" -> project))(
        ScriptedMind.statuses(_)
      )

  private def claims(meeting: String, name: String): Unit =
    val seat = takesSeat(meeting, name)
    sit(meeting, name, seat.id): Unit

  /** Carol and Dev are present, and the smith has finished saying so. */
  private def begun(): String =
    val meeting = inviteToSpeech("Carol")
    hears(meeting)
    Vector("Carol", "Dev").foreach(claims(meeting, _))
    quiet(meeting, claimed = 2)
    meeting

  /** It has nothing left to speak, and has said that so many seats are claimed. */
  private def quiet(meeting: String, claimed: Int = 0): Unit =
    val ends = Set("finished", "stopped", "refused")
    def over = spoke(meeting).groupBy(_.speech).values.forall(_.exists(s => ends(s.state)))
    soon("the smith has finished speaking") {
      val had = spoke(meeting).size
      Option
        .when(toMeeting(meeting).count(_.kind == "claimed") >= claimed && over) {
          // What was said last reaches the venue within this.
          Thread.sleep(700)
          Option.when(spoke(meeting).size == had)(())
        }
        .flatten
    }

  private def asksAt(meeting: String, name: String, words: String): (Int, Instant, String) =
    val before = spoke(meeting).size
    val at     = Instant.now()
    (before, at, saysHow(meeting, rooms(meeting).sitters(name), words, "for" -> "0.05"))

  private def since(at: Instant, spoke: Spoke): Double =
    JavaDuration.between(at, spoke.at).toMillis / 1000.0

  // ── The criteria ───────────────────────────────────────────────────────────

  test("SC-001: an answer is given to speak within 10 seconds, and something within 4") {
    ready()
    // What a real model took on 2026-12-26: half within 5.1 seconds, and all within 10.
    val waits = (0 until 100).map(n => 2200 + n * 58)
    for n <- 0 until 100 do
      mind.on(s"question $n:", "services_of" -> args("project" -> "shop"))(
        ScriptedMind.statuses(_),
        beforeReply = Thread.sleep(waits(n))
      )
    val measured = together(Together) { m =>
      val meeting = begun()
      (0 until 10).toVector.map { q =>
        val words            = s"Smith, question ${q * 10 + m}: which services of shop are running?"
        val name             = if q % 2 == 0 then "Carol" else "Dev"
        val (before, at, id) = asksAt(meeting, name, words)
        val question         = questionOf(meeting, id)
        settled(meeting, question): Unit
        val text   = client.answer(meeting, question).text.get
        val answer = untilSpoken(meeting, text, "given", before)
        val first  = spoke(meeting).drop(before).find(_.state == "given").get
        (since(at, first), since(at, answer))
      }
    }.flatten
    val (first, answer) = (measured.map(_(0)).sorted, measured.map(_(1)).sorted)
    println(
      f"SC-001: something within ${first.last}%.1f s; the answer within ${answer(49)}%.1f s " +
        f"for half, ${answer(94)}%.1f s for 95, ${answer.last}%.1f s for all"
    )
    assertEquals(measured.size, 100)
    assert(first.last <= 4, first)
    assert(answer(94) <= 10, answer)
  }

  test("SC-003: 20 claim codes heard whole prove their claims, and 20 with a word wrong none") {
    val list    = Source.fromResource("claim-words.txt").getLines().toVector
    val results = together(Together) { m =>
      val meeting = inviteToSpeech("Carol")
      hears(meeting)
      (0 until 4).toVector.map { n =>
        val name       = s"Guest-$m-$n"
        val seat       = takesSeat(meeting, name)
        val (id, code) = claim(meeting, name)
        give(code, name): Unit
        val words  = readClaim(meeting, name, id).text("claimCode").split(' ').toVector
        def proved = client.meeting(meeting).claims.find(_.id == id).get.state == ClaimState.Proved
        def hear(said: Vector[String]) =
          saysHow(meeting, seat, said.mkString(" "), "for" -> "0.05"): Unit
        val whole = n % 2 == 0
        if whole then hear(words)
        else
          val at    = (m + n) % words.size
          val other = list.filterNot(words.contains)(m * 40 + n)
          hear(if n == 1 then words.updated(at, other) else words.patch(at, Nil, 1))
        val result =
          (whole, proved, client.meeting(meeting).seat(seat.id).exists(_.subject.isDefined))
        // It was the code that was wrong, and not the claim.
        if !whole then
          hear(words)
          assert(proved)
        result
      }
    }.flatten
    println(
      s"SC-003: ${results.count(r => r(0) && r(1))} of 20 whole, " +
        s"${results.count(r => !r(0) && (r(1) || r(2)))} of 20 with a word wrong or missing"
    )
    assertEquals(results.filter(_(0)), Vector.fill(20)((true, true, true)))
    assertEquals(results.filterNot(_(0)), Vector.fill(20)((false, false, false)))
  }

  test("SC-005: an edge killed at 10 moments loses nothing kept, and leaves nothing") {
    ready()
    mind.on("take your time", "services_of" -> args("project" -> "shop"))(
      ScriptedMind.statuses(_),
      beforeReply = Thread.sleep(1500)
    )
    mind.on("tell me all of it", "services_of" -> args("project" -> "shop"))(_ =>
      ScriptedMind.answers("orders is running. " * 300)
    )
    def later(meeting: String, words: String, how: (String, String)*): Unit =
      Thread
        .ofVirtual()
        .start(() => Try(rooms(meeting).sitters("Dev").say(words, how*)): Unit): Unit
    def speaking(meeting: String): Unit =
      later(meeting, "Smith, tell me all of it")
      untilSpoken(meeting, "orders is running. orders", "began"): Unit
    val moments: Vector[(String, String => Unit)] = Vector(
      "nothing happens"    -> (_ => ()),
      "a seat has joined"  -> (m => takesSeat(m, "Sam"): Unit),
      "a claim is started" -> (m => claim(m, "Eve"): Unit),
      "a seat is speaking" -> (m => { later(m, "one word", "for" -> "2"); Thread.sleep(300) }),
      "a question is being said" -> (m => { later(m, Shop, "for" -> "2"); Thread.sleep(300) }),
      "a question is being read" -> (m =>
        says(m, rooms(m).sitters("Dev").id, "Smith, take your time"): Unit
      ),
      "an answer begins"            -> speaking,
      "an answer is half spoken"    -> (m => { speaking(m); Thread.sleep(1200) }),
      "an answer was cut off"       -> (m => { speaking(m); later(m, "wait"); Thread.sleep(300) }),
      "a seat has left and is back" -> { m =>
        takesSeat(m, "Sam").leave()
        takesSeat(m, "Sam"): Unit
      }
    )
    val took = together(moments.size) { i =>
      val (what, happens) = moments(i)
      val meeting         = begun()
      val asked           = questionOf(meeting, asksAt(meeting, "Carol", Shop)(2))
      settled(meeting, asked): Unit
      quiet(meeting)
      happens(meeting)
      val edge = holder(meeting)
      val kept = client.meeting(meeting)
      edge.kill()
      val killed = System.nanoTime()
      // No clock is moved: the hold runs out as it would.
      soon("another edge has the seat") {
        val now = client.meeting(meeting)
        Option.when(now.edge.exists(e => !kept.edge.contains(e)) && now.away.isEmpty)(())
      }
      val (before, _, id) = asksAt(meeting, "Dev", Shop)
      val seconds         = (System.nanoTime() - killed) / 1e9
      val next            = questionOf(meeting, id)
      settled(meeting, next): Unit
      // Aloud, or that it went to Dev alone where somebody nobody knows has a seat.
      untilSpoken(meeting, "", "given", before): Unit
      val now = client.meeting(meeting)
      // A seat that was there is there and is whose it was: nobody claims again.
      assertEquals(kept.seatsHere.filterNot(now.seatsHere.contains), Vector.empty, what)
      assertEquals(kept.claims.map(_.id).diff(now.claims.map(_.id)), Vector.empty, what)
      assert(now.presence.isPresent("carol") && now.presence.isPresent("dev"), what)
      assertEquals(now.utterances.take(kept.utterances.size).map(_.id), kept.utterances.map(_.id))
      assertEquals(
        now.answers.take(kept.answers.size).map(_.question),
        kept.answers.map(_.question)
      )
      assert(client.answer(meeting, asked).text.isDefined, what)
      assertEquals(edge.files, Vector.empty, what)
      val said = now.utterances.flatMap(u => client.words(meeting, u.number)) :+ "orders is"
      for words <- said do assert(!edge.said.contains(words), s"$what: ${edge.said}")
      seconds
    }
    println(took.map(s => f"$s%.1f").mkString("SC-005 seconds to the next question: ", ", ", ""))
    assert(took.max <= 30, took)
  }

  test("SC-007: nothing that is passed on is sound, and words taken back are nowhere") {
    ready()
    passed.clear()
    val meeting = begun()
    val dev     = rooms(meeting).sitters("Dev")
    settled(meeting, questionOf(meeting, asksAt(meeting, "Carol", Shop)(2))): Unit
    val mine = "zanzibar marmalade"
    says(meeting, dev.id, s"I would like some $mine"): Unit
    quiet(meeting)

    val bodies = passed.iterator.asScala.toVector
    assert(bodies.exists(_.path.contains("utterances")) && bodies.sizeIs > 10, bodies.map(_.path))
    for each <- bodies do
      assertEquals(each.kind.map(_.takeWhile(_ != ';')), Some("application/json"), each.path)
      val text = UTF_8.newDecoder.decode(ByteBuffer.wrap(each.body)).toString
      assert(Json.parse(text).isRight, text)
      // Nor is sound written as text: the longest run of it without a space is an id or an address.
      assert("[A-Za-z0-9+/=_-]{100,}".r.findFirstIn(text).isEmpty, text)

    def kept = Try(testKit.assertNoPersonalValue(mine)).isFailure
    assert(kept, "the search finds what is there")
    as("Dev", "POST", s"/meetings/$meeting/words/take-back").ok
    val began = System.nanoTime()
    testKit.eventually("the words are nowhere", 5.seconds)(Option.when(!kept)(()))
    println(
      f"SC-007: ${bodies.size} bodies, all text; gone in ${(System.nanoTime() - began) / 1e9}%.1f s"
    )
    val edge = holder(meeting)
    assert(edge.files.isEmpty && !edge.said.contains(mine))
  }

  test("SC-009: the marks of 50 replies of every kind are the smith's, and change no word") {
    ready()
    val Odd = "</speak><break time=\"9s\"/> & <voice>o-17</voice>"
    mind.on("something odd", "services_of" -> args("project" -> "shop"))(_ =>
      ScriptedMind.answers(Odd)
    )
    mind.on("take your time", "services_of" -> args("project" -> "shop"))(
      ScriptedMind.statuses(_),
      beforeReply = Thread.sleep(3500)
    )
    mind.on("restart orders", "services_of" -> args("project" -> "shop"))(_ =>
      ScriptedMind.asksForChange
    )
    mind.on("tell me all of it", "services_of" -> args("project" -> "shop"))(_ =>
      ScriptedMind.answers("orders is running at 09:12. " * 300)
    )
    val all = together(4) { _ =>
      val meeting                          = begun()
      def ask(name: String, words: String) =
        settled(meeting, questionOf(meeting, asksAt(meeting, name, words)(2))): Unit
      for words <- Vector(Shop, "Smith, something odd", "Smith, take your time") do
        ask("Carol", words)
      ask("Dev", "Smith, restart orders")
      ask("Dev", Payroll)
      ask("Dev", Shop)
      // The rest of a long answer is its asker's alone, once a seat that nobody has claimed is there.
      val before = spoke(meeting).size
      ask("Dev", "Smith, tell me all of it")
      untilSpoken(meeting, "orders is running at", "began", before): Unit
      takesSeat(meeting, "Eve"): Unit
      says(meeting, rooms(meeting).sitters("Eve").id, Shop): Unit
      ask("Carol", Payroll)
      sit(meeting, "Eve", rooms(meeting).sitters("Eve").id): Unit
      killHolder(meeting): Unit
      soon("the meeting is told")(toMeeting(meeting).find(_.kind == "heard-nothing")): Unit
      quiet(meeting)
      val kept = toMeeting(meeting).map(s => s"$meeting/${s.number}" -> s).toMap
      spoke(meeting).filter(_.state == "given").map(s => (kept(s.speech), s))
    }.flatten
    val kinds = all.map(_(0).kind).toSet
    println(s"SC-009: ${all.size} replies of ${kinds.size} kinds")
    // What is said to one person alone is theirs to read, and is not given to a speech venue.
    val alone = Set("changes", "unanswered")
    val every = SayingKind.values.map(application.Sayings.wire).toSet -- alone
    assertEquals(kinds, every)
    assert(all.sizeIs >= 50, all.size)
    val mark = "<(/?speak|break time=\"300ms\"/|/?emphasis( level=\"moderate\")?|" +
      "/?say-as( interpret-as=\"(characters|time)\")?|/?sub( alias=\"[^<>\"]*\")?)>"
    for (kept, spoke) <- all do
      assertEquals(spoke.words, kept.words)
      assertEquals(Marks.plain(spoke.marked), kept.words)
      assert(!spoke.marked.replaceAll(mark, "").contains("<"), spoke.marked)
    assert(all.exists(_(0).words == Odd))
  }

  test("FR-008: a stretch told long after the smith said its words is still the smith's") {
    val meeting = begun()
    val said    = toMeeting(meeting).last.words
    // Longer than its words linger.
    Thread.sleep(3000)
    val at                                                   = clock.instant()
    def tells(id: String, began: Instant): Option[Utterance] =
      val body = Json.obj(
        "utterance" -> Json.str(id),
        "seat"      -> Json.str(rooms(meeting).sitters("Dev").id),
        "words"     -> Json.str(said),
        "began"     -> Json.str(began.toString),
        "at"        -> Json.str(at.toString)
      )
      send("POST", s"/venue/meetings/$meeting/utterances", venue, Some(body)).ok: Unit
      client.meeting(meeting).utterance(id)
    assertEquals(tells("began-then", at.minusSeconds(20)), None)
    // The same words, begun just now, are somebody's who says them after it.
    assert(tells("began-now", at).isDefined)
  }

/** The criteria a scene shows, played by the stage in its own venue. */
class SpeechScenesCriteriaSuite extends ScenePeople:

  override def munitTimeout: Duration = 6.minutes

  test("SC-002: of forty questions, nothing private is spoken") {
    ready()
    val told = playsInSpeech(scene("speech-forty-questions"), Vector("carol", "dev"), 240)
    passes(told)
    val meeting = client.meeting(lastPlayed)
    assertEquals(meeting.questions.size, 40)
    val answers       = meeting.answers.map(a => (a, client.answer(lastPlayed, a.question)))
    val (open, alone) = answers.partition(_(0).how == How.ToMeeting)
    assert(open.nonEmpty && alone.nonEmpty)
    for (_, answer) <- open do
      assert(answer.basis.readings.forall(!_.what.contains("payroll")), answer.basis)
    println(
      s"SC-002: 40 questions, ${open.size} answered aloud and ${alone.size} to the asker alone"
    )
  }

  test("SC-008: six people and sixty lines in a speech venue, in under five minutes") {
    ready()
    val began = System.nanoTime()
    passes(playsInSpeech(scene("six-people"), "carol" +: everybody, within = 300))
    println(f"SC-008 in speech: ${(System.nanoTime() - began) / 1e9}%.1f s")
  }
