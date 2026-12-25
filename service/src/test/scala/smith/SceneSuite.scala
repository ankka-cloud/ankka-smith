package smith

import ankka.agent.Json
import com.sun.net.httpserver.{HttpExchange, HttpServer}
import smith.application.Calls.*
import smith.domain.*
import smith.features.Features

import java.net.{InetSocketAddress, URLDecoder}
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.Files
import java.time.{Duration as JavaDuration, Instant}
import java.util.concurrent.TimeUnit

/** The stage as people run it, a process of its own, against the service the kit started. */
class SceneSuite extends Features("stage/scene.feature"):

  private final case class Played(exit: Int, report: Json, meeting: String):
    def lines: Vector[Json]                    = Read.list(report, "lines")
    def line(id: String): Json                 = lines.find(Read.text(_, "id") == id).get
    def replies(id: String): Vector[Json]      = Read.list(line(id), "replies")
    def expectations(id: String): Vector[Json] = Read.list(line(id), "expectations")
    def answer(id: String): Json               = replies(id).find(_("given").isDefined).get

  private object Read:
    def text(json: Json, name: String): String       = json(name).flatMap(_.asString).getOrElse("")
    def list(json: Json, name: String): Vector[Json] =
      json(name).flatMap(_.asArray).fold(Vector.empty)(_.toVector)
    def strings(json: Json, name: String): Vector[String] = list(json, name).flatMap(_.asString)

  private var scene: Json         = Json.obj()
  private var playings            = Vector.empty[Played]
  private var cued                = ""
  private val directory           = Files.createTempDirectory("scene")
  private def played              = playings.last
  private def heard: Meeting      = client.meeting(played.meeting)
  private def heardOf(id: String) = heard.utterances.find(u => wordsOf(u).contains(saidBy(id))).get
  private def saidBy(id: String)  = Read.text(played.line(id), "says")
  private def wordsOf(u: Utterance) = client.words(played.meeting, u.number)
  private def answerTo(id: String)  = heard.answers
    .find(a => heard.question(a.question).exists(_.utterance == heardOf(id).id))
    .get

  // ── Who gives a leave, for a person the stage plays ────────────────────────

  private val leaves = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
  leaves.createContext("/give", (asked: HttpExchange) => answerLeave(asked))
  leaves.start()

  private def answerLeave(asked: HttpExchange): Unit =
    val query = asked.getRequestURI.getRawQuery
      .split('&')
      .map(_.split("=", 2))
      .collect { case Array(name, value) =>
        name -> URLDecoder.decode(value, UTF_8)
      }
      .toMap
    // A leave is asked for with the meeting it is for, which is how a test learns which it was.
    val wanted = Iterator.continually(testKit.leaves.next()).find(_.code == query("code")).get
    meeting = wanted.reference.stripPrefix("meeting ")
    give(query("code"), query("as")): Unit
    asked.sendResponseHeaders(204, -1)
    asked.close()

  override def afterAll(): Unit =
    leaves.stop(0)
    super.afterAll()

  override def beforeEach(context: BeforeEach): Unit =
    super.beforeEach(context)
    playings = Vector.empty
    cued = ""

  // ── A scene ────────────────────────────────────────────────────────────────

  private val Running = "Smith, which services of shop are running?"
  private val HowIs   = "Smith, how is orders?"

  private def participant(plays: String, convenes: Boolean = false) =
    Json.obj("plays" -> Json.str(plays), "convenes" -> Json.bool(convenes))
  private val carol  = "carol" -> participant("carol", convenes = true)
  private val dev    = "dev"   -> participant("dev")
  private val nobody = "sam"   -> Json.obj()

  private def line(id: String, from: String, cue: Json, says: String, expect: (String, Json)*) =
    Json.obj(
      "id"     -> Json.str(id),
      "from"   -> Json.str(from),
      "cue"    -> cue,
      "says"   -> Json.str(says),
      "expect" -> Json.obj(expect*)
    )
  private val start                      = Json.str("start")
  private val reply                      = Json.str("reply")
  private def on(kind: String, of: Json) = Json.obj(kind -> of)
  private def names(words: String*)      = "names" -> Json.arr(words.map(Json.str)*)

  private def of(participants: (String, Json)*)(lines: Json*): Unit =
    scene = Json.obj(
      "scene"        -> Json.str("a scene"),
      "limit"        -> Json.num(if cued == "never" then 4 else 40),
      "participants" -> Json.obj(participants*),
      "lines"        -> Json.arr(lines*)
    )

  /** What a model would do with what the scenes ask, half a second after it is asked. */
  private def scripted(): Unit =
    mind.on(Running, "services_of" -> args("project" -> "shop"))(
      ScriptedMind.statuses(_),
      beforeReply = Thread.sleep(500)
    )
    mind.on(HowIs, "service" -> args("project" -> "shop", "name" -> "orders"))(
      ScriptedMind.statuses(_),
      beforeReply = Thread.sleep(500)
    )

  private def play(): Unit =
    scripted()
    val (file, people) = (directory.resolve("scene.yaml"), directory.resolve("people.yaml"))
    val report         = directory.resolve(s"report-${playings.size}.json")
    val address        = s"http://127.0.0.1:${leaves.getAddress.getPort}"
    // JSON is YAML.
    Files.writeString(file, scene.render): Unit
    Files.writeString(
      people,
      Json
        .obj(
          "smith"     -> Json.str(s"http://127.0.0.1:$port"),
          "venue-key" -> Json.str(venueKey),
          "kit"       -> Json.str(address),
          "people"    -> Json.obj(Vector("Carol", "Dev").map { name =>
            val token = testKit.leaves.personToken(subject(name))
            subject(name) -> Json.obj("token" -> Json.str(token), "leave" -> Json.str("kit"))
          }*)
        )
        .render
    ): Unit
    val command = Vector("uv", "run", "--project", "../stage", "smith-stage", "play") ++
      Vector(file.toString, "--people", people.toString, "--report", report.toString)
    val log     = directory.resolve("log")
    val process = ProcessBuilder(command*).redirectErrorStream(true).redirectOutput(log.toFile)
    val running = process.start()
    try
      assert(running.waitFor(60, TimeUnit.SECONDS), "the stage did not end")
      val exit = running.exitValue
      assert(exit == 0 || exit == 1, s"exit $exit: ${Files.readString(log)}")
      val read = Json.parse(Files.readString(report)).fold(e => fail(e.toString), identity)
      playings :+= Played(exit, read, meeting)
    finally running.destroyForcibly(): Unit

  When("the stage plays the scene")(() => play())
  When("the stage plays the scene twice") { () =>
    play()
    play()
  }

  Then("the scene ends as passed") { () =>
    assertEquals((Read.text(played.report, "result"), played.exit), ("passed", 0), played.report)
  }
  Then("the scene ends as failed") { () =>
    assertEquals((Read.text(played.report, "result"), played.exit), ("failed", 1), played.report)
  }

  // ── From its first line to its last ────────────────────────────────────────

  Given("a scene with staged participants that play {string} and {string}") {
    (_: String, _: String) =>
      of(carol, dev)(
        // Dev may not read shop, so the answer is Carol's alone.
        line(
          "l1",
          "carol",
          start,
          Running,
          names("orders", "stock"),
          "given"                 -> Json.str("to-the-asker-alone"),
          "basis"                 -> Json.arr(Json.str("GET /services/shop")),
          "meeting-names-none-of" -> Json.arr(Json.str("orders"), Json.str("shop"))
        ),
        line("l2", "dev", reply, "thank you both", "replies" -> Json.bool(false))
      )
  }
  Then("every line of the scene is said from the seat of its staged participant") { () =>
    val lines = heard.utterances.filter(_.kind != UtteranceKind.ClaimCode)
    val said  = lines.map(u => (heard.seat(u.seat).get.name, wordsOf(u).get))
    assertEquals(said, Vector("carol" -> Running, "dev" -> "thank you both"))
    assertEquals(lines.map(_.subject), Vector(Some("carol"), Some("dev")))
  }
  Then(
    "the report lists every line, every reply of the smith, every answer with its basis and every expectation with its result"
  ) { () =>
    assertEquals(played.lines.map(Read.text(_, "id")), Vector("l1", "l2"))
    assertEquals(played.replies("l1").map(Read.text(_, "kind")), Vector("alone-notice", "answer"))
    assertEquals(played.replies("l2"), Vector.empty)
    val answer = played.answer("l1")
    val kept   = client.answer(played.meeting, answerTo("l1").question)
    assertEquals(Some(Read.text(answer, "words")), kept.text)
    assertEquals(Read.strings(answer, "basis"), kept.basis.readings.map(_.what))
    assertEquals(
      played.lines.flatMap(l => Read.list(l, "expectations")).map(_("met").flatMap(_.asBoolean)),
      Vector.fill(5)(Some(true))
    )
  }

  // ── Claims ─────────────────────────────────────────────────────────────────

  Given("a scene with a staged participant that plays {string}") { (_: String) =>
    of(carol)(line("l1", "carol", start, "good morning"))
  }
  Then("the staged participant starts a claim as {string}") { (name: String) =>
    assertEquals(
      heard.claims.map(c => (c.subject, c.state)),
      Vector((subject(name), ClaimState.Proved))
    )
  }
  Then("the claim code is said from the seat of the staged participant") { () =>
    val first = heard.utterances.head
    assertEquals(first.kind, UtteranceKind.ClaimCode)
    assertEquals(heard.seat(first.seat).map(_.name), Some("carol"))
    assertEquals(heard.seat(first.seat).flatMap(_.subject), Some("carol"))
  }

  Given("a scene with a staged participant that plays no person") { () =>
    of(carol, nobody)(
      line("l1", "sam", start, Running, "says" -> Json.str("claimed"), names("claim code"))
    )
  }
  Then("the seat of that staged participant is an unidentified seat") { () =>
    val seats = heard.seats.filter(_.name == "sam")
    assertEquals(seats.map(_.subject), Vector(None))
    assertEquals(heard.claims.map(_.subject), Vector("carol"))
    assertEquals(played.replies("l1").map(Read.text(_, "kind")), Vector("how-to-claim"))
    assertEquals(installation.requests, Vector.empty)
  }

  // ── Cues ───────────────────────────────────────────────────────────────────

  private def cuedBy(kind: String, cue: Json): Unit =
    cued = kind
    of(carol)(
      line("l1", "carol", start, HowIs),
      line("l2", "carol", cue, "and here is my line")
    )

  Given("a scene with a line whose cue is the meeting starts") { () =>
    cued = "start"
    of(carol)(line("l2", "carol", start, "and here is my line"))
  }
  Given("a scene with a line whose cue is the smith finishes a reply") { () =>
    cuedBy("reply", reply)
  }
  Given("a scene with a line whose cue is the surface of the meeting takes the shape {string}") {
    (shape: String) => cuedBy("surface", on("surface", Json.str(shape)))
  }
  Given("a scene with a line whose cue is {string} seconds pass after the line before it") {
    (seconds: String) => cuedBy("after", on("after", Json.num(seconds.toInt)))
  }

  /** The line is there, and after what the meeting's own order says came first. */
  private def saidAfter(first: Meeting => Long): Unit =
    assertEquals(Read.text(played.report, "result"), "passed", played.report)
    assert(heardOf("l2").seq > first(heard), s"${heardOf("l2")} in $heard")

  Then("the line is said after the meeting starts and not before") { () =>
    // Its speaker has their seat by then, and it is the first thing said that is not a claim.
    saidAfter(_.utterances.find(_.kind == UtteranceKind.ClaimCode).get.seq)
    assertEquals(heard.utterances.map(_.kind), Vector(UtteranceKind.ClaimCode, UtteranceKind.Said))
  }
  Then("the line is said after the smith finishes a reply and not before") { () =>
    saidAfter(_ => answerTo("l1").seq)
  }
  Then("the line is said after the surface of the meeting takes the shape {string} and not before") {
    (_: String) => saidAfter(_ => answerTo("l1").seq)
  }
  Then("the line is said after {string} seconds pass after the line before it and not before") {
    (seconds: String) =>
      saidAfter(_ => heardOf("l1").seq)
      val Vector(one, two) = played.lines.map(l => Instant.parse(iso(Read.text(l, "at"))))
      val passed           = JavaDuration.between(one, two).toMillis
      assert(passed >= seconds.toInt * 1000 && passed < seconds.toInt * 1000 + 2500, passed)
  }
  private def iso(at: String): String = at.replace("+00:00", "Z")

  Given("a scene whose second line is a question asked before the first line is answered") { () =>
    cued = "reply-to"
  }
  Given("a third line whose cue is the smith finishes its reply to the first line") { () =>
    of(carol)(
      line("l1", "carol", start, "Smith, take your time: how is stock?", names("stock")),
      line("l2", "carol", on("after", Json.num(0.1)), HowIs, names("orders")),
      line("l3", "carol", on("reply-to", Json.str("l1")), "and here is my line")
    )
    mind.on("take your time", "service" -> args("project" -> "shop", "name" -> "stock"))(
      ScriptedMind.statuses(_),
      beforeReply = Thread.sleep(2500)
    )
  }
  Then("the third line is said after the reply to the first line and not before") { () =>
    val (one, two) = (answerTo("l1"), answerTo("l2"))
    assert(two.seq < one.seq, "the second is answered first")
    assert(heardOf("l3").seq > one.seq)
  }
  Then("the report lists each reply with the line it replies to") { () =>
    assertEquals(Read.text(played.report, "result"), "passed", played.report)
    for (id, about) <- Vector("l1" -> "stock", "l2" -> "orders") do
      val words = played.replies(id).map(Read.text(_, "words"))
      assertEquals(words.size, 1)
      assert(words.head.startsWith(s"$about is running"), words)
  }

  // ── Failing ────────────────────────────────────────────────────────────────

  Given("a scene that expects the answer to the first line to name {string}") { (word: String) =>
    of(carol)(line("l1", "carol", start, Running, names(word)))
  }
  Then("the report names the line, what was expected and what the smith did") { () =>
    val failure = played.report("failure").get
    assertEquals(Read.text(failure, "line"), "l1")
    assertEquals(Read.text(failure, "expected"), "names: payroll")
    assertEquals(Read.text(failure, "happened"), "names: nothing")
    assert(Read.text(played.answer("l1"), "words").contains("orders is running"))
  }

  Given("the smith never moves the surface to the shape {string}") { (shape: String) =>
    cued = "never"
    of(carol)(
      line("l1", "carol", start, Running),
      line("l2", "carol", on("surface", Json.str(shape)), "and here is my line")
    )
  }
  Then("the scene ends as failed within the limit of the scene") { () =>
    assertEquals((Read.text(played.report, "result"), played.exit), ("failed", 1), played.report)
    assertEquals(client.meeting(played.meeting).ended.isDefined, true)
  }
  Then("the report names the cue that did not happen") { () =>
    val failure = played.report("failure").get
    assertEquals(Read.text(failure, "line"), "l2")
    assertEquals(Read.text(failure, "expected"), "cue: surface: service")
    assertEquals(
      Read.text(failure, "happened"),
      "it did not happen within the 4 seconds of the scene"
    )
    assert(!heard.utterances.exists(u => wordsOf(u).exists(_.contains("here is my line"))))
  }

  // ── The same rules ─────────────────────────────────────────────────────────

  Given(
    "a scene in which the staged participant that plays {string} asks the smith which services of {string} are running"
  ) { (_: String, _: String) =>
    of(carol, dev)(line("l1", "dev", start, Running, "replies" -> Json.bool(true)))
  }
  Then("the smith makes no reading as {string}") { (name: String) =>
    val asked = heard.questions.find(_.asker == subject(name)).get
    val basis = client.answer(played.meeting, asked.id).basis
    assertEquals(basis.readings.map(_.outcome), Vector(ReadingOutcome.Refused))
    assertEquals(asked.state, QuestionState.Unanswered)
  }
  Then("the answer names no service") { () =>
    val words = played.replies("l1").map(Read.text(_, "words")).mkString(" ")
    assert(words.contains("I can read nothing as dev"), words)
    for name <- Vector("orders", "stock") do assert(!words.contains(name), words)
  }

  Given("the smith answers from a scripted model")(() => scripted())
  Then("both reports hold the same lines, replies and results") { () =>
    val Vector(one, two) = playings
    assertNotEquals(one.meeting, two.meeting)
    assertNotEquals(one.report, two.report, "their times differ")
    assertEquals(timeless(one.report), timeless(two.report))
    assertEquals(Read.text(one.report, "result"), "passed")
  }
  private def timeless(json: Json): Json = json match
    case Json.Obj(fields) => Json.Obj((fields - "at").map((name, v) => name -> timeless(v)))
    case Json.Arr(items)  => Json.Arr(items.map(timeless))
    case other            => other
