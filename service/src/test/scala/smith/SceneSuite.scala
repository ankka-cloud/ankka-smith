package smith

import ankka.agent.Json
import smith.application.Calls.*
import smith.domain.*
import smith.features.Features

import java.nio.file.Files
import java.time.{Duration as JavaDuration, Instant}

/** The stage as people run it, a process of its own, against the service the kit started. */
class SceneSuite extends Features("stage/scene.feature") with StageInSpeech:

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
  private def played              = playings.last
  private def heard: Meeting      = client.meeting(played.meeting)
  private def heardOf(id: String) = heard.utterances.find(u => wordsOf(u).contains(saidBy(id))).get
  private def saidBy(id: String)  = Read.text(played.line(id), "says")
  private def wordsOf(u: Utterance) = client.words(played.meeting, u.number)
  private def answerTo(id: String)  = heard.answers
    .find(a => heard.question(a.question).exists(_.utterance == heardOf(id).id))
    .get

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
    // JSON is YAML.
    val file = Files.writeString(directory.resolve("scene.yaml"), scene.render)
    val told = plays(file, Vector("carol", "dev"))
    playings :+= Played(told.exit, told.report, lastPlayed)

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
    everyLineFromItsSeat()
  }
  private def everyLineFromItsSeat(): Unit =
    val lines = heard.utterances.filter(_.kind != UtteranceKind.ClaimCode)
    val said  = lines.map(u => (heard.seat(u.seat).get.name, wordsOf(u).get))
    assertEquals(said, Vector("carol" -> Running, "dev" -> "thank you both"))
    assertEquals(lines.map(_.subject), Vector(Some("carol"), Some("dev")))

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
  Then("the claim code is said from the seat of the staged participant")(() => codeFromItsSeat())
  private def codeFromItsSeat(): Unit =
    val first = heard.utterances.head
    assertEquals(first.kind, UtteranceKind.ClaimCode)
    assertEquals(heard.seat(first.seat).map(_.name), Some("carol"))
    assertEquals(heard.seat(first.seat).flatMap(_.subject), Some("carol"))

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
    assertEquals(StageProcess.timeless(one.report), StageProcess.timeless(two.report))
    assertEquals(Read.text(one.report, "result"), "passed")
  }

  // ── In speech ──────────────────────────────────────────────────────────────

  private def playInSpeech(): Unit =
    scripted()
    val file = Files.writeString(directory.resolve("scene.yaml"), scene.render)
    val told = playsInSpeech(file, Vector("carol", "dev"))
    playings :+= Played(told.exit, told.report, lastPlayed)

  When("the stage plays the scene in a speech venue")(() => playInSpeech())
  Then("every line of the scene is heard from the seat of its staged participant") { () =>
    assertEquals(heard.address.map(_.startsWith("ws://")), Some(true))
    everyLineFromItsSeat()
  }
  Then("the claim code is heard from the seat of the staged participant") { () =>
    assertEquals(heard.address.map(_.startsWith("ws://")), Some(true))
    codeFromItsSeat()
  }

  Given("a scene that expects the smith to speak {string} after the first line") {
    (words: String) =>
      cued = "never"
      of(carol)(
        line("l1", "carol", start, s"Smith, how is $words?", "spoke" -> Json.str(words)),
        // No other has the seat before the scene ends.
        Json.obj("id" -> Json.str("e1"), "edge" -> Json.str("stop"), "cue" -> after(0.2))
      )
      mind.on(s"how is $words", "service" -> args("project" -> "shop", "name" -> "orders"))(
        _ => ScriptedMind.answers(s"$words is running."),
        beforeReply = Thread.sleep(800)
      )
  }
  private def after(seconds: Double) = on("after", Json.num(seconds))
  Given("the stage hears the smith speak nothing after the first line")(() => ())
  Then("the report names the line, what was expected and what the stage heard") { () =>
    val failure = played.report("failure").get
    assertEquals(Read.text(failure, "line"), "l1")
    assertEquals(Read.text(failure, "expected"), "spoke: payroll")
    // The smith did say it, and no venue spoke it.
    assert(heard.said.exists(_.kind == SayingKind.Answer))
    val spoke = played.expectations("l1").find(Read.text(_, "expect") == "spoke").get
    assertEquals(spoke("met").flatMap(_.asBoolean), Some(false))
    assertEquals(spoke("got").filter(_ != Json.Null), None)
  }

  Given(
    "a scene that stops the edge and starts another when the smith finishes its reply to the first line"
  ) { () =>
    of(carol)(
      line("l1", "carol", start, HowIs, names("orders")),
      Json.obj(
        "id"     -> Json.str("e1"),
        "edge"   -> Json.str("stop"),
        "cue"    -> on("spoken", Json.str("l1")),
        "expect" -> Json.obj("claims-again" -> Json.bool(false))
      )
    )
  }
  Then(
    "the edge is stopped and another is started after the reply to the first line and not before"
  ) { () =>
    val stopped = Instant.parse(iso(Read.text(played.line("e1"), "at")))
    val spoke   = played.answer("l1")("spoke").get
    assertEquals(
      spoke("characters").flatMap(_.asDouble).map(_.toInt),
      Some(Read.text(spoke, "words").length)
    )
    assert(answerTo("l1").at.isBefore(stopped))
    assertEquals(heard.said.count(_.kind == SayingKind.HeardNothing), 1)
  }

  Given("a scene that ends as passed in a text venue") { () =>
    of(carol, dev)(
      line("l1", "carol", start, Running, names("orders", "stock")),
      line("l2", "dev", reply, "thank you both", "replies"          -> Json.bool(false)),
      line("l3", "carol", on("after", Json.num(0.2)), HowIs, "says" -> Json.str("orders"))
    )
    play()
    assertEquals(played.exit, 0, played.report)
  }
  Then("the report holds the same lines, replies and results") { () =>
    def without(json: Json): Json = StageProcess.timeless(json) match
      case Json.Obj(fields) => Json.Obj((fields - "spoke").map((n, v) => n -> without(v)))
      case Json.Arr(items)  => Json.Arr(items.map(without))
      case other            => other
    val Vector(inText, inSpeech) = playings.map(_.report)
    assertEquals(without(inSpeech), without(inText))
    // And it was spoken, which the text venue did not.
    val notice = played.replies("l1").find(Read.text(_, "kind") == "alone-notice").get
    assert(notice("spoke").isDefined && played.answer("l1")("spoke").isEmpty, played.report)
    assert(played.answer("l3")("given").isDefined, played.report)
  }

  private var broken                               = ""
  private var checked                              = Vector.empty[String]
  private var standIn: Option[StandInVenue]        = None
  override def afterEach(context: AfterEach): Unit =
    standIn.foreach(_.stop())
    standIn = None
    super.afterEach(context)
  Given("a speech venue that keeps every rule of the interface but one") { () =>
    broken = "V-09"
    standIn =
      Some(StandInVenue(Files.createTempDirectory(directory, "venue"), 200, "--break", broken))
  }
  When("the stage checks the speech venue against the interface") { () =>
    val it    = standIn.get
    val log   = directory.resolve("check.log")
    val check = Programs.run("stage", "smith-stage", directory, log, Map.empty)(
      Vector("check-venue", "--address", it.address("a-check"), "--key", it.key) ++
        Vector("--seats", s"http://127.0.0.1:${it.port}")*
    )
    assert(check.waitFor(60, java.util.concurrent.TimeUnit.SECONDS), "the check did not end")
    checked = Files.readString(log).linesIterator.toVector
    assertEquals(check.exitValue, 1, checked)
  }
  Then("the report names that rule as broken") { () =>
    assertEquals(checked.filter(_.contains("broken")).map(_.take(4)), Vector(broken), checked)
  }
  Then("the report names every other rule as kept") { () =>
    val rules = (1 to 17).map(n => f"V-$n%02d").filter(_ != broken).toVector
    assertEquals(checked.filter(_.contains("kept")).map(_.take(4)), rules, checked)
  }
