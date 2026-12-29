package smith

import ankka.agent.{AgentRuntime, Json}
import ankka.auth.oidc.{Issuer, Oidc, OidcConfig}
import ankka.http.{Acl, AuthDecision, HttpServer, RequestContext, TokenAuthenticator}
import ankka.runtime.{ProjectionRuntime, TimerRuntime}
import ankka.sdk.ComponentClient
import ankka.testkit.{AnkkaTestKit, LogCapturing}
import smith.application.*
import smith.application.Calls.*
import smith.domain.*

import java.net.URI
import java.net.http.{HttpClient, HttpRequest, HttpResponse}
import java.time.{Clock, Duration as JavaDuration, Instant, ZoneId}
import scala.concurrent.duration.*

/** The time of a test, which it can move. It still runs, so that things have an order. */
final class MovableClock extends Clock:
  @volatile private var ahead                = JavaDuration.ZERO
  def pass(time: FiniteDuration): Unit       = ahead = ahead.plusMillis(time.toMillis)
  def instant(): Instant                     = Instant.now().plus(ahead)
  def getZone: ZoneId                        = ZoneId.of("UTC")
  override def withZone(zone: ZoneId): Clock = this

/** What an HTTP call was answered. */
final case class Answered(status: Int, body: String):
  lazy val json: Json             = Json.parse(body).fold(e => sys.error(s"$e: $body"), identity)
  def text(field: String): String = json(field).flatMap(_.asString).getOrElse("")
  def list(field: String): Vector[Json] = json(field).flatMap(_.asArray).getOrElse(Vector.empty)
  def ok: Answered                      =
    if status / 100 == 2 then this else sys.error(s"it was refused: $status $body")

/**
 * The whole service, as `run` starts it but for the model, the control plane and the clock. People
 * and the venue reach it over HTTP, as they do in service.
 */
trait SmithFixture extends munit.FunSuite with LogCapturing:

  override def munitTimeout: Duration = 2.minutes

  protected def answerLimit: FiniteDuration = 10.seconds
  protected val venueKey                    = "a-venue-key"

  protected val clock        = MovableClock()
  protected val mind         = ScriptedMind()
  protected val installation = StandInInstallation()
  private val http           = HttpClient.newHttpClient()

  protected var testKit: AnkkaTestKit = null

  private val timers      = TimerRuntime(Wiring.TimersEvery)
  private lazy val wiring = Wiring(
    "smith",
    answerLimit,
    5.minutes,
    clock,
    installation.readings(() => testKit.leaves.standing),
    () => timers.timerScheduler,
    speech
  )

  /** The speech venues a convener may name, and the limits of a meeting in one. */
  protected def speech: Speech = Speech()

  /**
   * The issuer the kit signs people in with, whose address there is only once the kit has started:
   * a token of `testKit.leaves.personToken` is verified as any person's is.
   */
  private object people extends TokenAuthenticator:
    private lazy val issuer =
      val (url, keys) = (testKit.leaves.issuer, s"${testKit.leaves.issuer}/.well-known/jwks.json")
      Oidc.authenticate(OidcConfig(Vector(Issuer("ankka", url, keys, "local")))) match
        case Acl.Authenticate(tokens: TokenAuthenticator) => tokens
        case other => throw IllegalStateException(s"not an issuer: $other")
    def authorizationServers: Vector[String]         = issuer.authorizationServers
    def apply(context: RequestContext): AuthDecision = issuer(context)

  private lazy val server = HttpServer.at("127.0.0.1", 0)(
    Service.endpoints(
      wiring,
      venueKey,
      Acl.Authenticate(people)
    )*
  )

  override def beforeAll(): Unit =
    super.beforeAll()
    testKit = AnkkaTestKit.start(
      Components(wiring).descriptors ++ AgentRuntime.descriptors,
      Seq(AgentRuntime.withDefaultModel(mind.provider), ProjectionRuntime(), timers, server),
      localServices = installation.services.map((name, service) => name -> service.address)
    )

  override def afterAll(): Unit =
    if testKit != null then testKit.stop()
    installation.stop()
    super.afterAll()

  override def beforeEach(context: BeforeEach): Unit =
    super.beforeEach(context)
    mind.clear()
    installation.clear()

  /** Of every test: nothing at all was sent to the installation but under a person's leave. */
  override def afterEach(context: AfterEach): Unit =
    super.afterEach(context)
    assertEquals(installation.requests.filter(_.person.isEmpty), Vector.empty)

  protected def client: ComponentClient = testKit.componentClient
  protected def port: Int               = server.boundPort.get

  // ── People and the venue ───────────────────────────────────────────────────

  protected def subject(name: String): String = name.toLowerCase

  protected def send(
      method: String,
      path: String,
      as: Option[(String, String)],
      body: Option[Json] = None
  ): Answered =
    val request = HttpRequest
      .newBuilder(URI.create(s"http://127.0.0.1:$port$path"))
      .method(
        method,
        body.fold(HttpRequest.BodyPublishers.noBody())(b =>
          HttpRequest.BodyPublishers.ofString(b.render)
        )
      )
      .header("content-type", "application/json")
    as.foreach((name, value) => request.header(name, value))
    val answer = http.send(request.build(), HttpResponse.BodyHandlers.ofString())
    Answered(answer.statusCode, answer.body)

  protected def person(name: String): Option[(String, String)] =
    Some("authorization" -> s"Bearer ${testKit.leaves.personToken(subject(name))}")

  protected def as(
      name: String,
      method: String,
      path: String,
      body: Option[Json] = None
  ): Answered =
    send(method, path, person(name), body)

  protected val venue: Option[(String, String)] = Some("authorization" -> s"Bearer $venueKey")

  protected def invite(name: String, addressing: Option[String] = None): String =
    val fields =
      Vector("venue" -> Json.str("text")) ++ addressing.map(a => "addressing" -> Json.str(a))
    as(name, "POST", "/meetings", Some(Json.obj(fields*))).ok.text("id")

  protected def join(meeting: String, seat: String, name: String): Answered =
    val body = Json.obj("name" -> Json.str(name))
    send("PUT", s"/venue/meetings/$meeting/seats/$seat", venue, Some(body))

  protected def leaves(meeting: String, seat: String): Answered =
    send("DELETE", s"/venue/meetings/$meeting/seats/$seat", venue)

  private val uttered = java.util.concurrent.atomic.AtomicInteger()

  /** Says something from a seat, and answers the venue's id of it. */
  protected def says(meeting: String, seat: String, words: String): (String, Answered) =
    val id   = s"u-${uttered.incrementAndGet()}"
    val body = Json.obj(
      "utterance" -> Json.str(id),
      "seat"      -> Json.str(seat),
      "at"        -> Json.str(clock.instant().toString),
      "words"     -> Json.str(words)
    )
    (id, send("POST", s"/venue/meetings/$meeting/utterances", venue, Some(body)))

  /** Starts a claim: its id, and the code of the leave it asks for. */
  protected def claim(meeting: String, name: String): (String, String) =
    val started = as(name, "POST", s"/meetings/$meeting/claims").ok
    (started.text("claim"), started.text("leaveCode"))

  protected def give(code: String, name: String): String =
    val leave = testKit.leaves.give(code, subject(name))
    installation.leaveIs(leave, subject(name))
    leave

  protected def readClaim(meeting: String, name: String, id: String): Answered =
    as(name, "GET", s"/meetings/$meeting/claims/$id").ok

  /**
   * Everything a person does to be present: a claim, the leave, and the code said from the seat.
   */
  protected def sit(meeting: String, name: String, seat: String): String =
    if !client.meeting(meeting).seat(seat).exists(_.here) then join(meeting, seat, name).ok: Unit
    val (id, code) = claim(meeting, name)
    val leave      = give(code, name)
    says(meeting, seat, readClaim(meeting, name, id).text("claimCode"))._2.ok: Unit
    assert(client.meeting(meeting).presence.isPresent(subject(name)), s"$name is not present")
    leave

  // ── What the smith did ─────────────────────────────────────────────────────

  protected def soon[A](what: String)(found: => Option[A]): A =
    testKit.eventually(what, 20.seconds)(found)

  /** Everything the smith has said in a meeting, once the words of all of it are written. */
  protected def said(meeting: String): Vector[SmithWords] = soon("the smith's words") {
    val sayings = client.meeting(meeting).said
    val words   = sayings.flatMap(s =>
      client
        .forKeyValueEntity(Numbered(meeting, s.number))
        .call(SaidWords.get)
        .invoke()
    )
    Option.when(words.size == sayings.size)(words)
  }

  protected def toMeeting(meeting: String): Vector[SmithWords] =
    said(meeting).filter(_.seat.isEmpty)

  /** The last question asked in a meeting, once it has ended one way or the other. */
  protected def settled(meeting: String, question: String): Question =
    soon(s"$question has ended") {
      client.meeting(meeting).question(question).filter(_.state != QuestionState.Asked)
    }

  /** The question an utterance became. */
  protected def questionOf(meeting: String, utterance: String): String =
    soon("a question is asked") {
      client.meeting(meeting).questions.find(_.utterance == utterance).map(_.id)
    }

  /** Says a question from a seat and waits until it has ended. */
  protected def asks(meeting: String, seat: String, words: String): String =
    val question = questionOf(meeting, says(meeting, seat, words)._1)
    settled(meeting, question): Unit
    question

  protected def answerAs(name: String, meeting: String, question: String): Answered =
    as(name, "GET", s"/meetings/$meeting/answers/$question")

  protected def howGiven(meeting: String, question: String): Option[How] =
    client.meeting(meeting).answer(question).map(_.how)

  protected def args(fields: (String, String)*): Json =
    Json.obj(fields.map((k, v) => k -> Json.str(v))*)

  /** The arguments of the tool `read`. */
  protected def use(
      project: String,
      service: String,
      op: String,
      fields: (String, String)*
  ): Json =
    Json.obj(
      "project"   -> Json.str(project),
      "service"   -> Json.str(service),
      "operation" -> Json.obj("operation" -> Json.str(op), "parameters" -> args(fields*))
    )
