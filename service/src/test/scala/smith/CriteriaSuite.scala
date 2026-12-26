package smith

import ankka.agent.Json
import smith.application.Act
import smith.application.Calls.*
import smith.domain.*

import java.net.URI
import java.net.http.{HttpClient, HttpRequest, HttpResponse}
import scala.jdk.CollectionConverters.*

/** The success criteria that one machine can check, and what the scenarios leave between them. */
class CriteriaSuite extends SmithFixture:

  private def begun(): String =
    installation.project("shop", "orders", "stock")
    installation.project("payroll", "runs")
    installation.mayRead("carol", "shop")
    installation.mayRead("carol", "payroll")
    installation.mayRead("dev", "shop")
    val meeting = invite("Carol")
    sit(meeting, "Carol", "carol"): Unit
    sit(meeting, "Dev", "dev"): Unit
    meeting

  private def running(project: String): String =
    val words = s"Smith, what runs in $project?"
    mind.on(words, "services_of" -> args("project" -> project))(ScriptedMind.statuses(_))
    words

  private def record(name: String, meeting: String): Vector[Json] =
    as(name, "GET", s"/meetings/$meeting/record").ok.list("entries")

  private def answersRead(name: String, meeting: String): Vector[String] =
    record(name, meeting).flatMap(_("answer")).flatMap(_("answer")).flatMap(_.asString)

  test("a model that refuses is not said to be one that took too long") {
    val meeting = begun()
    mind.on("anybody there")(_ => sys.error("401: invalid x-api-key"))
    val question = asks(meeting, "carol", "Smith, is anybody there?")
    settled(meeting, question): Unit
    val told = soon("the smith said so")(said(meeting).find(_.kind == "unanswered"))
    assertEquals(told.words, "Something I need to answer did not work. Ask me again.")
  }

  test("a reading that failed is not told to somebody who may not make it") {
    val meeting = begun()
    installation.doesNotAnswer("runs")
    mind.on(
      "how is all of it",
      "service" -> args("project" -> "shop", "name" -> "orders"),
      "service" -> args("project" -> "payroll", "name" -> "runs")
    )(ScriptedMind.statuses(_))
    val question = asks(meeting, "carol", "Smith, how is all of it?")
    assertEquals(howGiven(meeting, question), Some(How.ToAskerAlone))
    assert(answerAs("Carol", meeting, question).ok.text("text").contains("could not read"))
    assert(!toMeeting(meeting).exists(_.words.contains("payroll")))
    assertEquals(answerAs("Dev", meeting, question).status, 404)
  }

  test("a question that every reading failed for names what could not be read") {
    val meeting = begun()
    installation.doesNotAnswer("orders")
    mind.on("how is it", "service" -> args("project" -> "shop", "name" -> "orders"))(
      ScriptedMind.statuses(_)
    )
    asks(meeting, "carol", "Smith, how is it?")
    val told = soon("the smith said so")(said(meeting).find(_.kind == "unanswered"))
    assertEquals(told.seat, Some("carol"))
    assertEquals(told.words, "I could not read GET /services/shop/orders, so I have no answer.")
  }

  private def anchor(surface: Json) = surface("anchor").flatMap(_("id")).flatMap(_.asString)

  test("the surface shows a later arrival nothing of an answer they were not there for") {
    installation.project("payroll", "runs")
    installation.mayRead("carol", "payroll")
    val meeting = invite("Carol")
    sit(meeting, "Carol", "carol")
    asks(meeting, "carol", running("payroll"))
    val path = s"/meetings/$meeting/surface"
    soon("it is shown") {
      Some(as("Carol", "GET", path))
        .filter(_.status == 200)
        .flatMap(s => anchor(s.json))
        .filter(_ == "payroll")
    }
    sit(meeting, "Eve", "eve")
    val seen = as("Eve", "GET", path).ok
    assertEquals((seen.text("shape"), anchor(seen.json)), ("presence", None))
    assertEquals(anchor(as("Carol", "GET", path).ok.json), Some("payroll"))

    // Her stream shows as little until the convener's yes, and ends when she leaves.
    val name    = person("Eve").get
    val request = HttpRequest
      .newBuilder(URI.create(s"http://127.0.0.1:$port$path/stream"))
      .header(name._1, name._2)
    val streamed = HttpClient
      .newHttpClient()
      .sendAsync(request.build(), HttpResponse.BodyHandlers.ofLines())
      .thenApply(_.body)
    val lines = streamed.get(10, java.util.concurrent.TimeUnit.SECONDS).iterator
    val first = lines.asScala.find(_.startsWith("data:")).get
    assert(first.contains("presence") && !first.contains("payroll"), first)
    says(meeting, "carol", "Smith, yes")._2.ok
    soon("the yes is kept")(client.meeting(meeting).earlier.get("eve"))
    val next = lines.asScala.find(l => l.startsWith("data:") && l.contains("anchor")).get
    assert(next.contains("payroll"), next)
    leaves(meeting, "eve").ok
    val ended = java.util.concurrent.CompletableFuture.supplyAsync(() => lines.asScala.size)
    ended.get(10, java.util.concurrent.TimeUnit.SECONDS): Unit
  }

  test("an utterance whose words were never kept holds up no other question") {
    val meeting = begun()
    val lost    = Said("u-lost", "carol", clock.instant(), "Smith, what was it?")
    client.act(meeting, Act.Hear(lost, Manner("smith", java.time.Duration.ofMinutes(5)), lost.at))
    val question = questionOf(meeting, "u-lost")
    val next     = asks(meeting, "dev", running("shop"))
    assertEquals(howGiven(meeting, next), Some(How.ToMeeting))
    assertEquals(settled(meeting, question).state, QuestionState.Unanswered)
  }

  test("of two private answers only the one a yes would give says so") {
    val meeting = begun()
    val first   = asks(meeting, "carol", running("payroll"))
    val second  = asks(meeting, "carol", running("payroll"))
    val asked   = Vector(first, second).map { q =>
      answerAs("Carol", meeting, q).ok.json("ask").flatMap(_("words")).flatMap(_.asString).get
    }
    assert(asked.head.contains("Smith, yes"), asked)
    assert(!asked.last.contains("Smith, yes"), asked)
  }

  test("an answer that could not be given takes no yes while another is asked about") {
    val meeting = begun()
    val first   = asks(meeting, "carol", running("payroll"))
    val second  = asks(meeting, "carol", running("payroll"))
    // Her yes to the first, and then a release that came to nothing, as its workflow ends one.
    val ask = client.meeting(meeting).openAsk("carol").get
    installation.before("/projects/payroll/readers/dev")(
      client.act(meeting, Act.NotReleased(ask.id, clock.instant())): Unit
    )
    says(meeting, "carol", "Smith, yes")._2.ok
    val told = soon("she is told")(said(meeting).find(_.words.startsWith("I could not give")))
    assertEquals(told.seat, Some("carol"))
    assert(!told.words.contains("yes"), told.words)
    assertEquals(
      client.meeting(meeting).openAsk("carol").map(_.kind),
      Some(AskKind.GiveToMeeting(second))
    )
    assertEquals(howGiven(meeting, first), Some(How.ToAskerAlone))
  }

  test("what a service holds is given to the meeting when everyone present may read it") {
    val meeting = begun()
    installation.offer("orders", Op("/late", "late orders", """{"late":3}"""))
    mind.on("how many are late", "read" -> use("shop", "orders", "late orders"))(_ =>
      ScriptedMind.answers("3 orders are late.")
    )
    val question = asks(meeting, "carol", "Smith, how many are late?")
    assertEquals(howGiven(meeting, question), Some(How.ToMeeting))
    val asked = client.answer(meeting, question).askings
    assertEquals(asked.map(a => (a.about, a.mayRead)).distinct, Vector(("dev", MayRead.Yes)))
  }

  test("askings that do not come back in time keep the answer with its asker, and lose nothing") {
    val meeting = begun()
    val hold    = java.util.concurrent.CountDownLatch(1)
    installation.before("/projects/shop/readers/dev")(
      hold.await(15, java.util.concurrent.TimeUnit.SECONDS): Unit
    )
    try
      val question = asks(meeting, "carol", running("shop"))
      assertEquals(howGiven(meeting, question), Some(How.ToAskerAlone))
      val asked = client.answer(meeting, question).askings
      assertEquals(asked.map(a => (a.about, a.mayRead)), Vector(("dev", MayRead.CannotSay)))
    finally hold.countDown()
  }

  test("an utterance that is too long is refused") {
    val meeting = begun()
    assertEquals(says(meeting, "carol", "a" * 4001)._2.status, 400)
    assertEquals(says(meeting, "carol", "a" * 4000)._2.status, 202)
  }

  test("SC-005: 20 unclaimed seats with a person's name are told how to claim, and read nothing") {
    val meeting = begun()
    val seats   = (1 to 20).map(n => s"copy-$n")
    seats.foreach(join(meeting, _, "Carol").ok)
    seats.foreach(says(meeting, _, running("shop"))._2.ok)
    val told = said(meeting).filter(_.kind == "how-to-claim").flatMap(_.seat)
    assertEquals(told.sorted, seats.sorted.toVector)
    assertEquals(installation.requests, Vector.empty)
    assertEquals(client.meeting(meeting).questions, Vector.empty)
  }

  test("SC-006: 50 utterances that do not name the smith have no reply") {
    val meeting = begun()
    val before  = said(meeting).size
    for n <- 1 to 50 do
      val seat = if n % 2 == 0 then "carol" else "dev"
      says(meeting, seat, s"the blacksmith and I counted $n of them, did we not?")._2.ok
    Thread.sleep(800)
    assertEquals(said(meeting).size, before)
    assertEquals(client.meeting(meeting).utterances.size, 52)
    assertEquals(mind.judged, 0)
  }

  test("SC-007: words taken back are gone from the record within 5 seconds, and stay gone") {
    val meeting = begun()
    val (id, _) = says(meeting, "dev", "a word I regret")
    soon("it is in the record")(
      Option.when(record("Carol", meeting).exists(_.render.contains("regret")))(())
    )
    as("Dev", "POST", s"/meetings/$meeting/words/take-back").ok
    testKit.eventually("it is gone", scala.concurrent.duration.DurationInt(5).seconds) {
      Option.when(!record("Carol", meeting).exists(_.render.contains("regret")))(())
    }
    // A venue that was not answered sends it again.
    val again = Json.obj(
      "utterance" -> Json.str(id),
      "seat"      -> Json.str("dev"),
      "at"        -> Json.str(clock.instant().toString),
      "words"     -> Json.str("a word I regret")
    )
    send("POST", s"/venue/meetings/$meeting/utterances", venue, Some(again)).ok
    Thread.sleep(800)
    assert(!record("Carol", meeting).exists(_.render.contains("regret")))
  }

  /** Whether any of these can be read anywhere in the service's database, in any table. */
  private def kept(values: String*): Boolean =
    try
      testKit.assertNoPersonalValue(values*)
      false
    catch case _: AssertionError => true

  test("what was said is kept in one place: taken back, nothing in the whole database holds it") {
    val meeting = begun()
    val mine    = "zanzibar marmalade"
    val answer  = "quixotic lanterns"
    val words   = s"Smith, what of the $mine?"
    mind.on(words, "services_of" -> args("project" -> "shop"))(_ => ScriptedMind.answers(answer))
    val question = asks(meeting, "dev", words)
    asks(meeting, "carol", running("shop"))
    assert(kept(mine) && kept(answer), "the search finds what is there")

    as("Dev", "POST", s"/meetings/$meeting/words/take-back").ok
    soon("the words are nowhere")(Option.when(!kept(mine))(()))
    assertEquals(client.answer(meeting, question).text, Some(answer))

    as("Carol", "POST", s"/meetings/$meeting/end").ok
    said(meeting)
    as("Carol", "DELETE", s"/meetings/$meeting").ok
    soon("the answer is nowhere")(Option.when(!kept(answer))(()))
  }

  test("a claim code said from a seat is kept nowhere") {
    val meeting    = begun()
    val (id, code) = claim(meeting, "Eve")
    give(code, "Eve")
    val words = readClaim(meeting, "Eve", id).text("claimCode")
    join(meeting, "eve", "Eve").ok
    says(meeting, "eve", words)._2.ok
    assert(client.meeting(meeting).presence.isPresent("eve"))
    Thread.sleep(800)
    assert(!kept(words))
  }

  test("SC-010: 10 later arrivals are each announced, and read nothing earlier without a yes") {
    val meeting  = begun()
    val question = asks(meeting, "dev", running("shop"))
    assertEquals(howGiven(meeting, question), Some(How.ToMeeting))
    val names = (1 to 10).map(n => s"Guest$n")
    names.foreach(name => sit(meeting, name, name.toLowerCase))
    val told = toMeeting(meeting).map(_.words)
    for name <- names do
      assert(told.contains(s"$name was not present for an answer the meeting was given."))
      assertEquals(answersRead(name, meeting), Vector.empty)
    // One yes is for one person: the question that is open.
    says(meeting, "carol", "Smith, yes")._2.ok
    assertEquals(names.filter(answersRead(_, meeting).nonEmpty).toVector, Vector("Guest1"))
  }

  test("the convener's yes opens an earlier answer, and not one given to its asker alone") {
    val meeting = begun()
    val open    = asks(meeting, "carol", running("shop"))
    val hers    = asks(meeting, "carol", running("payroll"))
    assertEquals(howGiven(meeting, hers), Some(How.ToAskerAlone))
    says(meeting, "carol", "Smith, no")._2.ok
    sit(meeting, "Eve", "eve")
    says(meeting, "carol", "Smith, yes")._2.ok
    assertEquals(answersRead("Eve", meeting), Vector(open))
    assertEquals(answerAs("Eve", meeting, hers).status, 404)
  }

  test("with the convener away a later arrival reads only what they are present for") {
    val meeting = begun()
    asks(meeting, "dev", running("shop"))
    leaves(meeting, "carol").ok
    installation.mayRead("eve", "shop")
    sit(meeting, "Eve", "eve")
    assertEquals(client.meeting(meeting).asks, Vector.empty)
    assertEquals(answersRead("Eve", meeting), Vector.empty)
    says(meeting, "dev", "Smith, yes")._2.ok
    assertEquals(answersRead("Eve", meeting), Vector.empty)
  }

  test("a yes said after somebody came is answered with who may not read now, and asked again") {
    val meeting  = begun()
    val question = asks(meeting, "carol", running("payroll"))
    sit(meeting, "Eve", "eve")
    says(meeting, "carol", "Smith, yes")._2.ok
    val asked = soon("it is asked again") {
      val mine = as("Carol", "GET", s"/meetings/$meeting/answers/mine").ok.list("answers")
      mine.flatMap(_("ask")).find(a => a.render.contains("Eve"))
    }
    assertEquals(asked("open").flatMap(_.asBoolean), Some(true))
    assertEquals(howGiven(meeting, question), Some(How.ToAskerAlone))
    says(meeting, "carol", "Smith, yes")._2.ok
    soon("it is given")(howGiven(meeting, question).filter(_ == How.ToMeetingOnYes))
  }

  test("an answer that follows one somebody present was not there for stays with its asker") {
    val meeting = begun()
    asks(meeting, "carol", running("shop"))
    // Eve may read the project, and was not let read what was said of it before she came.
    installation.mayRead("eve", "shop")
    sit(meeting, "Eve", "eve")
    says(meeting, "carol", "Smith, no")._2.ok
    val next = asks(meeting, "carol", running("shop"))
    assertEquals(howGiven(meeting, next), Some(How.ToAskerAlone))
  }

  test("a venue is given what the smith says, in order, from where it left off, and soon") {
    val meeting = begun()
    val began   = System.nanoTime()
    says(meeting, "dev", running("shop"))._2.ok
    val all = stream(meeting, 0, 2)
    assertEquals(all.map(_("kind").flatMap(_.asString).get), Vector("arrival", "answer"))
    assertEquals(all.map(_("number").flatMap(_.asDouble).get.toInt), Vector(1, 2))
    assertEquals(all.map(_("to").flatMap(_.asString)), Vector(Some("meeting"), Some("meeting")))
    // SC-001 gives an answer 10 seconds, and all but this is the model's and the installation's.
    val took = (System.nanoTime() - began) / 1e9
    assert(took < 4, s"it took $took seconds")
    assertEquals(stream(meeting, 1, 1), all.drop(1))
  }

  test("what a venue is told of an answer given alone names nothing of it") {
    val meeting = begun()
    asks(meeting, "carol", running("payroll"))
    val told = stream(meeting, 1, 1).map(_.render).mkString
    assert(told.contains("alone-notice"), told)
    for word <- Vector("payroll", "runs", "running", "\"carol\"") do
      assert(!told.contains(word), told)
  }

  test("a venue is admitted by its key alone, and a person by their own token alone") {
    val meeting = begun()
    val path    = s"/venue/meetings/$meeting"
    assertEquals(send("GET", path, venue).status, 200)
    assertEquals(send("GET", path, None).status, 403)
    assertEquals(send("GET", path, person("Carol")).status, 403)
    assertEquals(send("GET", path, Some("authorization" -> "Bearer a-venue-kex")).status, 403)
    assertEquals(send("GET", s"/meetings/$meeting", venue).status, 401)
    val acting = Some(testKit.asActing("carol", "other", "assistant", "chat-1"))
    assertEquals(send("GET", s"/meetings/$meeting", acting).status, 403)
    assertEquals(send("POST", s"/meetings/$meeting/end", acting).status, 403)
  }

  test("somebody who was never in a meeting does not learn that it exists") {
    val meeting = begun()
    asks(meeting, "carol", running("shop"))
    for path <- Vector("", "/record", "/answers/mine", "/answers/q-3", "/surface") do
      assertEquals(as("Eve", "GET", s"/meetings/$meeting$path").status, 404, path)
      assertEquals(as("Eve", "GET", s"/meetings/no-such$path").status, 404, path)
    assertEquals(as("Eve", "POST", s"/meetings/$meeting/words/take-back").status, 404)
    assertEquals(as("Eve", "DELETE", s"/meetings/$meeting").status, 403)
    assertEquals(as("Carol", "DELETE", s"/meetings/$meeting").status, 409)
  }

  test("what cannot be understood is refused with what to do") {
    def refused(venue: String, way: Option[String]) =
      val fields = Vector("venue" -> Json.str(venue)) ++ way.map(w => "addressing" -> Json.str(w))
      as("Carol", "POST", "/meetings", Some(Json.obj(fields*)))
    assertEquals(refused("moon", None).status, 400)
    val way = refused("text", Some("by shouting"))
    assertEquals(way.status, 400)
    assert(way.body.contains("by name and follow-ups"), way.body)
  }

  test("a claim that its person's leave was declined for is refused, and the leave of one ended") {
    val meeting    = begun()
    val (id, code) = claim(meeting, "Eve")
    testKit.leaves.decline(code)
    assertEquals(readClaim(meeting, "Eve", id).text("state"), "refused")
    assertEquals(as("Dev", "GET", s"/meetings/$meeting/claims/$id").status, 404)

    // Given just before the meeting ends, and never read again.
    val (_, late) = claim(meeting, "Eve")
    val leave     = give(late, "Eve")
    as("Carol", "POST", s"/meetings/$meeting/end").ok
    soon("every leave is ended") {
      val mine = client.meeting(meeting).claims.flatMap(_.leave) :+ leave
      Option.when(mine.forall(l => !testKit.leaves.standing.contains(l)))(())
    }
  }

  private lazy val streams = HttpClient.newHttpClient()

  /** The first events of what the smith says, as a venue reads them. */
  private def stream(meeting: String, after: Int, count: Int): Vector[Json] =
    val request = HttpRequest
      .newBuilder(URI.create(s"http://127.0.0.1:$port/venue/meetings/$meeting/said?after=$after"))
      .header(venue.get._1, venue.get._2)
      .build()
    val lines = streams.send(request, HttpResponse.BodyHandlers.ofLines()).body
    try
      lines
        .iterator()
        .asScala
        .filter(_.startsWith("data:"))
        .flatMap(line => Json.parse(line.stripPrefix("data:").trim).toOption)
        .filter(_("number").isDefined)
        .take(count)
        .toVector
    finally lines.close()
