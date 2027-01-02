package smith

import ankka.agent.{AgentRuntime, AnthropicProvider, ModelProvider}
import ankka.auth.oidc.Oidc
import ankka.http.{Acl, EndpointClients, HttpEndpoint, HttpServer}
import ankka.runtime.{Ankka, ProjectionRuntime, TimerRuntime}
import ankka.surface.{Interpretation, Interpreter, Surface, SurfaceEndpoint}
import smith.api.{MeetingsEndpoint, VenueEndpoint}
import smith.application.*

import java.time.Clock
import scala.concurrent.duration.{Duration, FiniteDuration}

/** The settings, as the environment gives them. */
final case class Settings(
    name: String,
    answerLimit: FiniteDuration,
    askLimit: FiniteDuration,
    model: String,
    venueKey: String,
    modelKey: Option[String],
    speech: Speech = Speech()
)

object Settings:

  /** The model a test scripts. */
  val Scripted = "scripted"

  /** An edge renews its hold every 2 seconds, and one that is shorter is always lost. */
  val LeastHold: FiniteDuration = FiniteDuration(3, "s")

  def from(env: Map[String, String]): Settings =
    def set(name: String)  = env.get(name).map(_.trim).filter(_.nonEmpty)
    def list(name: String) =
      set(name).fold(Vector.empty)(_.split(',').map(_.trim).filter(_.nonEmpty).toVector)
    def limit(name: String, otherwise: String) =
      Duration(set(name).getOrElse(otherwise)) match
        case time: FiniteDuration if time > Duration.Zero => time
        case _ => throw IllegalArgumentException(s"$name must be a time, such as $otherwise")
    val hold = limit("SMITH_EDGE_HOLD", "6s")
    if hold < Settings.LeastHold then
      throw IllegalArgumentException(
        s"SMITH_EDGE_HOLD must be $LeastHold or more: an edge renews its hold every 2 seconds"
      )
    val settings = Settings(
      set("SMITH_NAME").getOrElse("smith"),
      limit("SMITH_ANSWER_LIMIT", "60s"),
      limit("SMITH_ASK_LIMIT", "5m"),
      set("SMITH_MODEL").getOrElse("claude-sonnet-5-6"),
      set("SMITH_VENUE_KEY")
        .getOrElse(throw IllegalArgumentException("SMITH_VENUE_KEY is needed: it admits a venue")),
      set("ANTHROPIC_API_KEY"),
      Speech(
        list("SMITH_SPEECH_VENUES"),
        limit("SMITH_EDGE_LIMIT", "5m"),
        hold,
        limit("SMITH_READING_AFTER", "2500ms"),
        list("SMITH_HEARD_AS")
      )
    )
    if settings.model == Scripted && settings.modelKey.isDefined then
      throw IllegalArgumentException(
        "SMITH_MODEL is scripted and ANTHROPIC_API_KEY is set: a scripted model answers from a " +
          "test's script, so a service with a key never runs with one"
      )
    settings

/** The service's parts, the same in a test and in `run`. */
object Service:

  def endpoints(
      wiring: Wiring,
      venueKey: String,
      people: Acl
  ): Seq[EndpointClients => HttpEndpoint] = Seq(
    clients => MeetingsEndpoint(clients, wiring, people),
    clients => VenueEndpoint(clients, wiring, venueKey),
    // The surface's own routes move it, and only the smith does that.
    clients =>
      SurfaceEndpoint(
        "/surfaces",
        Acl.DenyAll,
        clients.componentClient,
        clients.viewClient,
        MeetingSurface,
        MeetingSurfaceRows,
        OnlyTheSmith
      )
  )

  private object OnlyTheSmith extends Interpreter:
    def interpret(surface: Surface, text: String): Interpretation =
      Interpretation.NotUnderstood("only the smith moves this surface")

@main def run(): Unit =
  val settings = Settings.from(sys.env)
  if settings.model == Settings.Scripted then
    throw IllegalArgumentException(
      "SMITH_MODEL is scripted, and there is no script here: a test starts the service itself"
    )
  val model: ModelProvider = settings.modelKey.fold(
    throw IllegalArgumentException("ANTHROPIC_API_KEY is needed: it is the model's key")
  )(AnthropicProvider.withApiKey(_, settings.model))
  val timers = TimerRuntime(Wiring.TimersEvery)
  val wiring = Wiring(
    settings.name,
    settings.answerLimit,
    settings.askLimit,
    Clock.systemUTC(),
    LeaveReadings(_),
    () => timers.timerScheduler,
    settings.speech
  )
  val service = Ankka.service
    .registerAll(Components(wiring).descriptors ++ AgentRuntime.descriptors)
    .withExtension(AgentRuntime.withDefaultModel(model))
    .withExtension(ProjectionRuntime())
    .withExtension(timers)
    .withExtension(
      HttpServer.of(Service.endpoints(wiring, settings.venueKey, Oidc.authenticate())*)
    )
    .start()

  sys.addShutdownHook(service.terminate())
  scala.concurrent.Await.result(service.whenTerminated, Duration.Inf): Unit
