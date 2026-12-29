package smith

import smith.application.Calls.*
import smith.domain.SayingKind

import java.nio.file.Path
import java.util.concurrent.Executors
import scala.concurrent.duration.{DurationInt, Duration}
import scala.concurrent.{Await, ExecutionContext, Future}

/** Who the scenes kept in `stage/scenes` are about, and what they may read. */
trait ScenePeople extends StageInSpeech:

  protected val everybody = Vector("dev", "eve", "fay", "gil", "hana")
  protected val guests    = (1 to 10).map(n => s"guest-$n").toVector

  protected def ready(): Unit =
    installation.project("shop", "orders", "stock")
    installation.project("payroll", "runs")
    (("carol" +: everybody) ++ guests).foreach(installation.mayRead(_, "shop"))
    installation.mayRead("carol", "payroll")
    for project <- Vector("shop", "payroll") do
      mind.on(s"services of $project", "services_of" -> args("project" -> project))(
        ScriptedMind.statuses(_)
      )
    mind.on("how is orders", "service" -> args("project" -> "shop", "name" -> "orders"))(
      ScriptedMind.statuses(_)
    )

  protected def passes(told: Told): Unit =
    assertEquals(told.report("failure"), None)
    assertEquals(told.exit, 0)

  protected def scene(name: String): Path = Path.of(s"../stage/scenes/$name.yaml")

/**
 * The scenes kept in `stage/scenes`, played with a scripted model. Those for an installation are
 * played here too, so that a scene somebody takes to one is known to play.
 */
class ScenesSuite extends ScenePeople:

  override def munitTimeout: Duration = 10.minutes

  /** How many times the scene of sixty lines is played: ten, to measure it. */
  private val playings = sys.env.get("SMITH_PLAYINGS").fold(2)(_.toInt)

  test("two people") {
    ready()
    passes(plays(scene("two-people"), Vector("carol", "dev")))
  }

  test("twenty unclaimed seats") {
    ready()
    passes(plays(scene("unclaimed"), Vector("carol")))
    assertEquals(installation.requests, Vector.empty)
  }

  test("ten later arrivals") {
    ready()
    val told = plays(scene("arrivals"), "carol" +: guests, within = 120)
    passes(told)
    // Each of them is asked about, and the convener's yes and no are for that one alone.
    val meeting = lastPlayed
    assertEquals(
      guests.map(g => client.meeting(meeting).earlier.contains(g)),
      Vector.tabulate(10)(_ % 2 == 1)
    )
  }

  // ── In speech ──────────────────────────────────────────────────────────────

  test("two people in a speech venue") {
    ready()
    passes(playsInSpeech(scene("speech-two-people"), Vector("carol", "dev")))
  }

  test("a scene written for a text venue, in a speech venue") {
    ready()
    passes(playsInSpeech(scene("two-people"), Vector("carol", "dev")))
  }

  test("the edge is restarted while an answer is spoken") {
    ready()
    // As slow as it needs to be for an edge to be killed in the middle.
    val told = playsInSpeech(scene("speech-restart"), Vector("carol", "dev"), 120, rate = 60)
    passes(told)
    val kinds = client.meeting(lastPlayed).said.map(_.kind)
    assertEquals(kinds.count(_ == SayingKind.HeardNothing), 1, kinds)
  }

  test("somebody arrives in the middle of an answer") {
    ready()
    val people = Vector("carol", "eve")
    passes(playsInSpeech(scene("speech-arrival-mid-answer"), people, 90, rate = 60))
    val kinds = client.meeting(lastPlayed).said.map(_.kind)
    assertEquals(kinds.count(_ == SayingKind.RestAlone), 1, kinds)
  }

  test("SC-008: six people and sixty lines, the same every time and in under three minutes") {
    ready()
    val pool               = Executors.newFixedThreadPool(5)
    given ExecutionContext = ExecutionContext.fromExecutor(pool)
    try
      val all = Future.traverse((1 to playings).toVector) { _ =>
        Future {
          val began = System.nanoTime()
          val told  = plays(scene("six-people"), "carol" +: everybody, within = 180)
          (told, (System.nanoTime() - began) / 1e9)
        }
      }
      val played = Await.result(all, 9.minutes)
      played.foreach((told, _) => passes(told))
      assertEquals(played.map((told, _) => StageProcess.timeless(told.report)).distinct.size, 1)
      val lines = played.head._1.report("lines").flatMap(_.asArray).fold(0)(_.size)
      assertEquals(lines, 60)
      println(played.map((_, took) => f"$took%.1f").mkString("SC-008 seconds: ", ", ", ""))
    finally pool.shutdown()
  }
