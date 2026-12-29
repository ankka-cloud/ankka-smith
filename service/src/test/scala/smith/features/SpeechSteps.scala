package smith.features

import smith.*
import smith.application.Calls.*

import java.util.concurrent.{CountDownLatch, TimeUnit}

/** A feature some of whose scenarios are in a speech venue, with the steps those share. */
abstract class SpeechFeatures(file: String) extends Features(file) with SpeechFixture:

  /** Longer than a scenario waits, and much shorter than it takes to speak it. */
  protected val Long: String = "orders is running. " * 150

  /** How much the venue had been given when what is looked at began. */
  protected var before: Int = 0

  private var gate = CountDownLatch(0)

  override def beforeEach(context: BeforeEach): Unit =
    super.beforeEach(context)
    before = 0
    gate = CountDownLatch(0)

  override def afterEach(context: AfterEach): Unit =
    gate.countDown()
    super.afterEach(context)

  protected def inSpeech: Boolean = rooms.contains(meeting)

  override protected def seatNamed(name: String): String =
    if !inSpeech then super.seatNamed(name)
    else
      val id = takesSeat(meeting, name).id
      seated += name -> id
      id

  protected def sitter(name: String): Sitter = rooms(meeting).sitters(name)

  protected def attendsInSpeech(name: String): Unit =
    meeting = inviteToSpeech(name)
    hears(meeting)

  /** The meeting of the Background, held in the speech venue instead: the same people and seats. */
  private def moves(): Unit =
    val convener    = client.meeting(meeting).convener
    val (here, all) = (present_, seated.toVector.sortBy(_(1)).map(_(0)))
    as(convener, "POST", s"/meetings/$meeting/end").ok: Unit
    seated = Map.empty
    attendsInSpeech(convener)
    all.foreach(seatNamed(_): Unit)
    here.foreach(present)

  /** Asks what is answered only once `ready` is called. */
  protected def asksAndWaits(name: String, project: String): Unit =
    gate = CountDownLatch(1)
    val held = gate
    mind.on(whichServices(project), "services_of" -> args("project" -> project))(
      ScriptedMind.statuses(_),
      beforeReply = held.await(30, TimeUnit.SECONDS): Unit
    )
    before = spoke(meeting).size
    question = questionOf(meeting, says(meeting, seated(name), whichServices(project))._1)

  protected def ready(): Unit = gate.countDown()

  /** The words of the answer to the last question, which the asker may always read. */
  protected def answerText: String = client.answer(meeting, question).text.get.trim

  /** Has the smith speak an answer that takes long, and waits until the venue is speaking it. */
  protected def speaksLong(name: String, reply: String = Long): Unit =
    mind.on("tell me all of it", "services_of" -> args("project" -> "shop"))(_ =>
      ScriptedMind.answers(reply)
    )
    before = spoke(meeting).size
    question = asks(meeting, seated(name), "Smith, tell me all of it")
    untilSpoken(meeting, answerText, "began", before): Unit

  Given("a meeting in a speech venue the smith attends, convened by {string}") { (name: String) =>
    attendsInSpeech(name)
  }
  Given("the meeting is in a speech venue")(() => moves())

  Given("the smith is speaking an answer to a question of {string} to the meeting") {
    (name: String) => speaksLong(name)
  }
  Then("the smith stops speaking") { () =>
    untilSpoken(meeting, answerText, "stopped", before): Unit
  }

  Given("the edge is away")(() => edgesGo(meeting))
  When("the edge returns") { () =>
    before = spoke(meeting).size
    edgesReturn(meeting)
  }

  Then("the answer is spoken to the meeting") { () =>
    val spoken = untilSpoken(meeting, answerText, "began", before)
    // Under the number it was said under, as its words and nothing else.
    assertEquals(spoken.words.trim, answerText)
    assertEquals(spoken.speech.split('/').head, meeting)
  }
  Then("the answer is not spoken") { () =>
    // The notice is said after it was decided, and the venue speaks in order.
    untilSpoken(meeting, "not everyone present may read", "finished", before): Unit
    assert(!spoke(meeting).exists(_.words.contains(answerText)))
  }
