package smith.application

import smith.domain.*

import java.time.{Clock, Instant, ZoneOffset}
import scala.collection.mutable.ArrayBuffer

/** What is sent to the installation and what is not, with nothing running. */
class ReaderSuite extends munit.FunSuite:

  private final class Recording(answer: String => Reached) extends Readings:
    val sent                                  = ArrayBuffer.empty[String]
    private def to(what: String): Reached     = { sent += what; answer(what) }
    def platform(leave: String, path: String) = to(s"$leave GET $path")
    def service(l: String, p: String, n: String, m: String, path: String, body: Option[String]) =
      to(s"$l $m $p/$n$path${body.fold("")(" " + _)}")

  private val clock               = Clock.fixed(Instant.EPOCH, ZoneOffset.UTC)
  private def ok(body: String)    = Reached.Answered(200, body)
  private def reader(r: Readings) = Reader(r, clock)
  private val document            =
    """{"paths":{
      |"/late":{"get":{"operationId":"get_late","summary":"late orders"}},
      |"/orders/{id}":{"get":{"operationId":"get_order","parameters":[{"name":"id"}]}},
      |"/search":{"post":{"operationId":"post_search","x-ankka-reads":true}},
      |"/cancel":{"post":{"operationId":"post_cancel"}},
      |"/mine":{"get":{"operationId":"get_mine","x-ankka-answers-for-caller":true}},
      |"@elsewhere.test/":{"get":{"operationId":"away"}}}}""".stripMargin
  private val listed = Reader.operations(document)

  private def read(name: String, parameters: (String, String)*) =
    val to   = Recording(_ => ok("{}"))
    val made = reader(to).read("carol", "l-1", "shop", "orders", listed, name, parameters.toMap)
    (to.sent.toVector, made.reading)

  test("a path that is not the service's own is no operation") {
    assert(!listed.exists(_.id == "away"))
    assertEquals(listed.size, 5)
  }

  test("only a reading operation that is described is sent") {
    for name <- Vector("post_cancel", "POST /cancel", "get_secrets", "GET /_ankka/logs") do
      val (sent, reading) = read(name)
      assertEquals(sent, Vector.empty, name)
      assertEquals(reading.outcome, ReadingOutcome.Refused)
  }

  test("an operation is found by its id, its method and path, or its summary") {
    for name <- Vector("get_late", "GET /late", "Late orders") do
      assertEquals(read(name)._1, Vector("l-1 GET shop/orders/late"))
  }

  test("parameters go in the path, encoded, then in the query or the body") {
    assertEquals(
      read("get_order", "id" -> "../a b", "full" -> "x&y")._1,
      Vector("l-1 GET shop/orders/orders/..%2Fa%20b?full=x%26y")
    )
    assertEquals(
      read("post_search", "text" -> "q")._1,
      Vector("""l-1 POST shop/orders/search {"text":"q"}""")
    )
    assertEquals(read("get_order")._1, Vector.empty, "a path is not sent with a hole in it")
  }

  test("a parameter cannot make the path another one") {
    for value <- Vector(".", "..", "") do
      val (sent, reading) = read("get_order", "id" -> value)
      assertEquals(sent, Vector.empty, value)
      assertEquals(reading.outcome, ReadingOutcome.Refused)
  }

  test("who else may read is asked as the contract says, or cannot be said") {
    def how(name: String) = read(name)._2.askBy
    assertEquals(how("get_late"), AskBy.Head)
    assertEquals(how("get_mine"), AskBy.Nobody)
    assertEquals(how("post_search"), AskBy.Nobody)
    val to = Recording(_ => ok("[]"))
    assertEquals(reader(to).projects("carol", "l-1").reading.askBy, AskBy.Nobody)
    assertEquals(reader(to).servicesOf("carol", "l-1", "shop").reading.askBy, AskBy.Readers)
  }

  test("a list of projects is asked about project by project, all of it, or not at all") {
    def listing(r: Reached) = reader(Recording(_ => r)).projects("carol", "l-1").reading
    val long                = "x" * 20000
    val reading = listing(ok(s"""[{"id":"shop","name":"$long"},{"id":"payroll","name":"P"}]"""))
    val asks    = reader(Recording(_ => ok(""))).asks(reading)
    assertEquals(asks.flatMap(_.project), Vector("shop", "payroll"))
    assertEquals(asks.map(_.what).distinct, Vector("GET /projects"))
    assertEquals(
      asks.map(a => asked(a, None)(ok("""{"mayRead":true}"""))._2.head),
      Vector("l-1 GET /projects/shop/readers/dev", "l-1 GET /projects/payroll/readers/dev")
    )
    for r <- Vector(ok("""[{"id":"shop"},{"name":"x"}]"""), ok("[]"), Reached.NoAnswer("")) do
      assertEquals(listing(r).askBy, AskBy.Nobody)
  }

  private def asked(of: Reading, theirs: Option[String])(answer: Reached) =
    val to = Recording(_ => answer)
    (reader(to).ask(of, "l-1", "dev", theirs).mayRead, to.sent.toVector)

  test("a project's readers are asked as the asker, and only a plain answer counts") {
    val reading = reader(Recording(_ => ok("[]"))).servicesOf("carol", "l-1", "shop").reading
    val sent    = Vector("l-1 GET /projects/shop/readers/dev")
    assertEquals(asked(reading, None)(ok("""{"mayRead":true}""")), (MayRead.Yes, sent))
    assertEquals(asked(reading, None)(ok("""{"mayRead":false}""")), (MayRead.No, sent))
    assertEquals(asked(reading, None)(ok("""{"mayRead":"true"}""")), (MayRead.CannotSay, sent))
    assertEquals(asked(reading, None)(Reached.Answered(404, "")), (MayRead.CannotSay, sent))
    assertEquals(asked(reading, None)(Reached.NoAnswer("")), (MayRead.CannotSay, sent))
  }

  test("a service is asked under the other person's own leave, and never read as them") {
    val reading = read("get_late")._2
    val sent    = Vector("l-2 HEAD shop/orders/late")
    assertEquals(asked(reading, Some("l-2"))(Reached.Answered(204, "")), (MayRead.Yes, sent))
    for status <- Vector(401, 403, 404) do
      assertEquals(asked(reading, Some("l-2"))(Reached.Answered(status, "")), (MayRead.No, sent))
    for other <- Vector(
        Reached.Answered(500, ""),
        Reached.LeaveRefused("ended"),
        Reached.NoAnswer("")
      )
    do assertEquals(asked(reading, Some("l-2"))(other), (MayRead.CannotSay, sent))
    assertEquals(asked(reading, None)(ok("")), (MayRead.CannotSay, Vector.empty))
  }

  test("what is given to the model is cut, and says so") {
    val long = reader(Recording(_ => ok("x" * 20000))).projects("carol", "l-1").content
    assert(long.length < 16500)
    assert(long.endsWith("[cut: the rest was not given]"))
  }

  test("a refusal and a failure are told apart, and hold nothing of what was answered") {
    def made(r: Reached) = reader(Recording(_ => r)).servicesOf("carol", "l-1", "shop")
    assertEquals(made(Reached.Answered(404, "secret")).reading.outcome, ReadingOutcome.Refused)
    assertEquals(made(Reached.LeaveRefused("ended")).reading.outcome, ReadingOutcome.Refused)
    assertEquals(made(Reached.Answered(503, "secret")).reading.outcome, ReadingOutcome.Failed)
    assert(!made(Reached.Answered(404, "secret")).content.contains("secret"))
  }

  test("a reply is read whatever is around it, and one that is no object still needs a basis") {
    import SmithAgent.parse
    assertEquals(
      parse("```json\n{\"kind\":\"answers\",\"text\":\"Two.\"}\n```"),
      Reply(ReplyKind.Answers, "Two.")
    )
    assertEquals(parse("""{"kind":"does-not-know","text":"I guess"}""").kind, ReplyKind.DoesNotKnow)
    assertEquals(parse("""{"kind":"answers","text":" "}""").kind, ReplyKind.DoesNotKnow)
    assertEquals(parse("Two."), Reply(ReplyKind.Answers, "Two."))
    assertEquals(parse("").kind, ReplyKind.DoesNotKnow)
  }
