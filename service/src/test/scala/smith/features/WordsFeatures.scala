package smith.features

import ankka.agent.Json
import smith.*
import smith.application.*
import smith.application.Calls.*
import smith.domain.*

import scala.util.Try

class WordsFeatures extends SpeechFeatures("meeting/words.feature"):

  private var spoken = ""

  private def say(name: String, words: String): Unit =
    spoken = says(meeting, seated(name), words)._1

  private def record(name: String): Vector[Json] =
    as(name, "GET", s"/meetings/$meeting/record").ok.list("entries")

  private def utterances(of: String): Vector[Json] =
    record("Carol").filter(_("person").flatMap(_.asString).contains(subject(of)))

  private def wordsOf(entry: Json): Option[String] = entry("words").flatMap(_.asString)

  When("{string} says {string}")((name: String, words: String) => say(name, words))
  Given("{string} said {string}")((name: String, words: String) => say(name, words))
  Then("an utterance is kept with the seat, the person {string}, the time and the words") {
    (name: String) =>
      val entry = utterances(name).last
      assertEquals(entry("seat").flatMap(_.asString), Some(seated(name)))
      assertEquals(wordsOf(entry), Some("Smith, which services are running?"))
      assert(entry("at").flatMap(_.asString).exists(_.nonEmpty))
  }

  Given("a seat named {string} said {string} before anyone claimed it") {
    (seat: String, words: String) =>
      seatNamed(seat): Unit
      say(seat, words)
      assertEquals(client.meeting(meeting).utterance(spoken).get.subject, None)
  }
  When("{string} claims the seat named {string}") { (name: String, seat: String) =>
    sit(meeting, name, seated(seat)): Unit
  }
  Then("that utterance is an utterance of {string}") { (name: String) =>
    assertEquals(client.meeting(meeting).utterance(spoken).get.subject, Some(subject(name)))
  }

  When("{string} takes back their words") { (name: String) =>
    as(name, "POST", s"/meetings/$meeting/words/take-back").ok: Unit
  }
  Then("no utterance of {string} holds words") { (name: String) =>
    val numbers = client.meeting(meeting).utterances.filter(_.subject.contains(subject(name)))
    assert(numbers.nonEmpty)
    assertEquals(numbers.flatMap(u => client.words(meeting, u.number)), Vector.empty)
    soonest("the record holds none of them")(utterances(name).flatMap(wordsOf).isEmpty)
    // Nor does any event, of this meeting or another: the same words are kept in other scenarios,
    // each where they can be removed. `SpeechCriteriaSuite` looks everywhere for words said once.
    val found = Try(testKit.assertNoPersonalValue("which services are running")).failed.toOption
    assert(!found.exists(_.getMessage.contains("event_journal")), found)
  }
  Then("the meeting still shows that {string} said something at that time") { (name: String) =>
    val entry = utterances(name).last
    assertEquals(entry("utterance").flatMap(_.asString), Some(spoken))
    assert(entry("at").flatMap(_.asString).exists(_.nonEmpty))
  }

  Given("the smith answered a question {string} asked") { (name: String) =>
    installation.project("shop", "orders")
    Vector("carol", "dev").foreach(installation.mayRead(_, "shop"))
    asksServices(name, "shop")
    assertEquals(howGiven(meeting, question), Some(How.ToMeeting))
  }
  Then("the answer and its basis are kept") { () =>
    val answer = answerAs("Carol", meeting, question).ok
    assert(answer.text("text").contains("orders is running"))
    assertEquals(answer.list("basis").size, 1)
  }
  Then("the question the answer names holds no words") { () =>
    val named = answerAs("Carol", meeting, question).ok.text("question")
    soonest("the record shows it with no words") {
      record("Carol")
        .find(_("utterance").flatMap(_.asString).contains(named))
        .exists(wordsOf(_).isEmpty)
    }
  }

  Given("the smith asked {string} whether to give an answer to the meeting") { (name: String) =>
    mind.on("which projects are mine", "projects" -> args())(_ => ScriptedMind.answers("None yet."))
    question = asks(meeting, seated(name), "Smith, which projects are mine?")
    assert(client.meeting(meeting).openAsk(subject(name)).isDefined)
  }
  Given("{string} said yes") { (name: String) =>
    say(name, "Smith, yes")
    soonest("the answer is given")(howGiven(meeting, question).contains(How.ToMeetingOnYes))
  }
  Then("the yes of {string} is kept with the answer") { (name: String) =>
    val yes = client.meeting(meeting).answer(question).flatMap(_.yes).get
    assertEquals((yes.by, yes.utterance), (subject(name), spoken))
  }

  When("{string} takes back the words of {string}") { (name: String, other: String) =>
    // There is no way to name somebody else's: what a person takes back is their own.
    answered = as(name, "POST", s"/meetings/$meeting/words/take-back/${subject(other)}")
    as(name, "POST", s"/meetings/$meeting/words/take-back").ok: Unit
  }
  Then("{string} is refused")((_: String) => assertEquals(answered.status, 404))
  Then("the utterance of {string} holds its words") { (name: String) =>
    assertEquals(wordsOf(utterances(name).last), Some("Smith, which services are running?"))
  }

  private var ended: Meeting = null
  Given("the meeting has ended") { () =>
    as("Carol", "POST", s"/meetings/$meeting/end").ok: Unit
    said(meeting): Unit
    ended = client.meeting(meeting)
  }
  When("{string} removes the meeting") { (name: String) =>
    as(name, "DELETE", s"/meetings/$meeting").ok: Unit
  }
  Then("no utterance, answer or basis of the meeting is kept") { () =>
    assertEquals(as("Carol", "GET", s"/meetings/$meeting/record").status, 404)
    assertEquals(client.meetingIfAny(meeting), None)
    assert(ended.utterances.nonEmpty && ended.said.nonEmpty && ended.answers.nonEmpty)
    val words = ended.utterances.flatMap(u => client.words(meeting, u.number))
    assertEquals(words, Vector.empty)
    val told = ended.said.flatMap(s =>
      client.forKeyValueEntity(Numbered(meeting, s.number)).call(SaidWords.get).invoke()
    )
    assertEquals(told, Vector.empty)
    val answer = client.answer(meeting, question)
    assertEquals((answer.text, answer.basis), (None, Basis()))
    soonest("no surface of it is kept") {
      SurfaceSteerer.read(client, meeting).isEmpty &&
      !SurfaceSteerer
        .read(client, MeetingSurface.ofPerson("dev"))
        .flatMap(_.anchor)
        .exists(_.id.startsWith(meeting))
    }
    assertEquals(testKit.leaves.standing.filter(ended.toEnd.contains), Vector.empty)
  }

  private var read = Vector.empty[Json]
  When("{string} reads their utterances") { (name: String) =>
    read = record(name).filter(_("person").flatMap(_.asString).contains(subject(name)))
  }
  Then("{string} is given the words the smith heard") { (_: String) =>
    val entry = read.find(_("utterance").flatMap(_.asString).contains(spoken)).get
    assertEquals(wordsOf(entry), Some("Smith, which services are running?"))
  }
