package smith

import ankka.auth.oidc.{Issuer, Oidc, OidcConfig}
import ankka.core.*
import ankka.core.Serializers.given
import ankka.http.{HttpEndpoint, HttpServer}
import ankka.runtime.{ProjectionRuntime, TimerRuntime}
import ankka.sdk.*
import ankka.surface.*
import ankka.testkit.{AnkkaTestKit, LogCapturing, ScriptedService}

import java.net.URI
import java.net.http.{HttpClient, HttpRequest, HttpResponse}
import java.time.Instant
import java.util.concurrent.atomic.AtomicInteger
import scala.concurrent.duration.DurationInt

/**
 * What the design takes from ankka and ankka-surface without having run it: research.md, "Verify at
 * implementation". It stays, so an upgrade that takes one of them away fails here, by its name.
 */
class VerifyFirstSuite extends munit.FunSuite with LogCapturing:

  import VerifyFirstSuite.*

  override val munitTimeout = 4.minutes

  private val other                 = ScriptedService.start()
  private val server                = HttpServer.at("127.0.0.1", 0)(_ => Route())
  private val timers                = TimerRuntime(250.millis)
  private var testKit: AnkkaTestKit = null
  private val http                  = HttpClient.newHttpClient()
  private var leaves: Leaves        = null

  override def beforeAll(): Unit =
    testKit = AnkkaTestKit.start(
      Seq(
        Note.descriptor,
        NoteRows.descriptor,
        TestSurfaces.descriptor,
        TestSurfaceRows.descriptor,
        Ticks.descriptor
      ),
      Seq(
        HttpServer.at("127.0.0.1", 0) { clients =>
          leaves = clients.leaves
          viewClient = clients.viewClient
          Route()
        },
        server,
        ProjectionRuntime(),
        timers
      ),
      localServices = Map("orders" -> other.address)
    )

  override def afterAll(): Unit =
    if testKit != null then testKit.stop()
    other.stop()

  private def send(method: String, path: String, as: (String, String)): (Int, String) =
    val request = HttpRequest
      .newBuilder(URI.create(s"http://127.0.0.1:${server.boundPort.get}$path"))
      .method(method, HttpRequest.BodyPublishers.noBody())
      .header(as._1, as._2)
      .build()
    val answer = http.send(request, HttpResponse.BodyHandlers.ofString())
    (answer.statusCode, answer.body)

  private def givenLeave(person: String): (String, LeavePerson) =
    val asked = leaves.ask(LeaveTerms(reference = "meeting m-1"))
    testKit.leaves.give(asked.code, person): Unit
    leaves.outcome(asked.code) match
      case LeaveOutcome.Given(leave, by, _) => (leave, by)
      case other                            => fail(s"the leave is not given: $other")

  test("1. the desk refuses a control plane read, so the kit cannot stand in for one") {
    val (leave, _) = givenLeave("carol")
    val refused    =
      try leaves.acting(leave).controlPlane.get("/projects").status / 100 != 2
      catch case _: LeaveRefused => true
    assert(refused)
  }

  test("2. HEAD under a leave is answered with its status and no body") {
    val (leave, _) = givenLeave("dev")
    other.answer(request =>
      ServiceResponse(if request.path == "/late" then 200 else 403, "", Array.empty, Vector.empty)
    )
    val orders = leaves.acting(leave).service("orders")
    assertEquals(orders.request("HEAD", "/late").status, 200)
    assertEquals(orders.request("HEAD", "/other").status, 403)
    assertEquals(other.requests.map(_.method).distinct, Vector("HEAD"))

    val acting = testKit.asActing("dev", "smith", "smith", "meeting-1")
    assertEquals(send("HEAD", "/verify/read", acting), (200, ""))
    assertEquals(send("HEAD", "/verify/own", acting), (403, ""))
  }

  test("3. ankka-surface runs on this ankka: a surface opens, moves and is read by its row") {
    val id      = EntityId("meeting-1")
    val surface = testKit.componentClient.forEventSourcedEntity(id)
    surface.call(TestSurfaces.open).invoke(Open("meeting", None, Instant.now())): Unit
    val moved = surface
      .call(TestSurfaces.move)
      .invoke(
        Move(shape = Some("estate"), anchor = Some(Anchor("project", "shop")), at = Instant.now())
      )
    assertEquals((moved.shape, moved.anchor), ("estate", Some(Anchor("project", "shop"))))
    testKit.eventually("the row follows", 5.seconds) {
      viewClient.forView(TestSurfaceRows).get("meeting-1").filter(_.shape == "estate")
    }: Unit
  }

  test("4. a view's row follows a key value entity's update, and its deletion, within 5 seconds") {
    val note = testKit.componentClient.forKeyValueEntity(EntityId("n-1"))
    val rows = viewClient.forView(NoteRows)
    note.call(Note.set).invoke("said"): Unit
    testKit.eventually("the row is there", 5.seconds)(
      rows.get("n-1").filter(_.words == "said")
    ): Unit
    note.call(Note.set).invoke(""): Unit
    testKit.eventually("the words are gone", 5.seconds)(
      rows.get("n-1").filter(_.words == "")
    ): Unit
    note.call(Note.remove).invoke(): Unit
    testKit.eventually("the row is gone", 5.seconds)(
      Option.when(rows.get("n-1").isEmpty)(())
    )
  }

  test("5. a given leave names the person who gave it, by the subject they are signed in with") {
    val (_, by) = givenLeave("carol")
    assertEquals(by.subject, "carol")
    assertEquals(send("GET", "/verify/who", testKit.asPerson("carol")), (200, "carol"))
  }

  test("6. a route that refuses acting services refuses one with 403") {
    val acting = testKit.asActing("carol", "other", "assistant", "chat-1")
    assertEquals(send("GET", "/verify/own", acting)._1, 403)
    assertEquals(send("GET", "/verify/own", testKit.asPerson("carol"))._1, 200)
  }

  // Of specs/002-meeting-in-speech/research.md.

  test("7. a route may hold a call for seconds, and a hundred held at once hold up no other") {
    val as      = testKit.asPerson("carol")
    val request = HttpRequest
      .newBuilder(URI.create(s"http://127.0.0.1:${server.boundPort.get}/verify/held"))
      .header(as._1, as._2)
      .build()
    val began = System.nanoTime()
    val held  = Vector.fill(100)(http.sendAsync(request, HttpResponse.BodyHandlers.ofString()))
    assertEquals(send("GET", "/verify/who", as)._1, 200)
    val other = (System.nanoTime() - began) / 1000000
    held.foreach(h => assertEquals(h.get(20, java.util.concurrent.TimeUnit.SECONDS).body, "held"))
    val all = (System.nanoTime() - began) / 1000000
    assert(other < 1500, s"another call took $other ms")
    assert(all >= 2000 && all < 6000, s"they took $all ms")
  }

  test("8. fifty timers of two seconds each are all run every two seconds") {
    ticks.set(0)
    (1 to 50).foreach { n =>
      timers.timerScheduler.createRecurringTimer(
        s"tick/$n",
        2.seconds,
        2.seconds,
        Ticks.tick.deferred
      )
    }
    Thread.sleep(7500)
    (1 to 50).foreach(n => timers.timerScheduler.delete(s"tick/$n"))
    val ran = ticks.get
    assert(ran >= 100 && ran <= 200, s"they ran $ran times in 7.5 seconds")
  }

  test("9. a body that is not JSON is seen as such by the route it is sent to") {
    val as      = testKit.asPerson("carol")
    val request = HttpRequest
      .newBuilder(URI.create(s"http://127.0.0.1:${server.boundPort.get}/verify/kind"))
      .header(as._1, as._2)
      .header("content-type", "audio/wav")
      .POST(HttpRequest.BodyPublishers.ofByteArray(Array[Byte](1, 2, 3)))
      .build()
    val answer = http.send(request, HttpResponse.BodyHandlers.ofString())
    assertEquals((answer.statusCode, answer.body), (200, "audio/wav"))
  }

  private var viewClient: ankka.runtime.ViewClient = null

object VerifyFirstSuite:

  final class Route extends HttpEndpoint("/verify"):
    val acl = Oidc.authenticate(
      OidcConfig(
        Vector(Issuer("installation", "https://id.test", "https://id.test/keys", "smith"))
      )
    )
    get("/who")(() => principal.subject)
    get("/read")(() => "read")
    get("/held") { () =>
      Thread.sleep(2000)
      "held"
    }
    postBody("/kind")((_: String) => request.header("content-type").getOrElse(""))
    refusingActingServices(get("/own")(() => "own"))

  private val ticks = AtomicInteger()

  final class Tick(@scala.annotation.unused context: TimedActionContext) extends TimedAction:
    def tick: Effect =
      ticks.incrementAndGet(): Unit
      effects.done()

  object Ticks extends TimedAction.Companion[Tick](ComponentId("verify-tick")):
    def create(context: TimedActionContext) = new Tick(context)
    val tick                                = handler("tick")(_.tick)

  final case class Words(words: String)

  final class Note(@scala.annotation.unused context: KeyValueEntityContext)
      extends KeyValueEntity[Words]:
    def emptyState                       = Words("")
    def set(words: String): Effect[Done] = effects.updateState(Words(words)).thenReply(_ => Done)
    def remove: Effect[Done]             = effects.deleteEntity().thenReply(_ => Done)

  object Note
      extends KeyValueEntity.Companion[Note, Words](
        ComponentId("verify-note"),
        Codecs.serializer[Words]("verify-words")
      ):
    def create(context: KeyValueEntityContext) = new Note(context)
    val set                                    = command("set")(_.set)
    val remove                                 = command("remove")(_.remove)

  final class NoteRowsView extends View[Words, Words]:
    def onChange(words: Words): Effect = effects.updateRow(words)

  object NoteRows
      extends View.Companion[NoteRowsView, Words, Words](
        ComponentId("verify-note-rows"),
        ChangeSource.stateOf(Note),
        Codecs.serializer[Words]("verify-row")
      ):
    def create(context: ViewComponentContext) = new NoteRowsView

  private val vocabulary = Vocabulary(Set("presence", "estate"), "presence", Set("project"))
  object TestSurfaces extends SurfaceCompanion(ComponentId("verify-surface"), vocabulary)
  object TestSurfaceRows
      extends SurfaceRowsCompanion(ComponentId("verify-surface-rows"), TestSurfaces)
