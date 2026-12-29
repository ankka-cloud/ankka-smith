package smith.features

import ankka.agent.Json
import smith.application.Calls.*
import smith.domain.*

import java.net.URI
import java.net.http.{HttpClient, HttpRequest, HttpResponse}
import java.util.concurrent.Executors
import scala.concurrent.duration.DurationInt
import scala.concurrent.{Await, ExecutionContext, Future}

class HearingFeatures extends SpeechFeatures("speech/hearing.feature"):

  private val Asked   = "Smith, which services are running?"
  private var uttered = ""
  private var told    = 0
  private var refused = 0

  private def utterance: Utterance    = client.meeting(meeting).utterance(uttered).get
  private def words(u: Utterance)     = client.words(meeting, u.number)
  private def entry(id: String): Json =
    soon("the record holds it") {
      as("Carol", "GET", s"/meetings/$meeting/record").ok
        .list("entries")
        .find(_("utterance").flatMap(_.asString).contains(id))
    }
  private def saidNow(): Unit = told = client.meeting(meeting).said.size

  When("{string} says {string}") { (name: String, words: String) =>
    uttered = says(meeting, seated(name), words)._1
  }
  Then("an utterance is kept with the seat, the person {string}, the time and the words heard") {
    (name: String) =>
      assertEquals(utterance.subject, Some(subject(name)))
      val kept = entry(uttered)
      assertEquals(kept("seat").flatMap(_.asString), Some(seated(name)))
      assertEquals(kept("person").flatMap(_.asString), Some(subject(name)))
      assertEquals(kept("words").flatMap(_.asString), Some(Asked))
      assert(kept("at").flatMap(_.asString).exists(_.nonEmpty))
  }

  When("the speech venue gives the smith the sound of what {string} said") { (_: String) =>
    // What an edge would do if it passed on what it must not: the service takes no sound either.
    val request = HttpRequest
      .newBuilder(URI.create(s"http://127.0.0.1:$port/venue/meetings/$meeting/utterances"))
      .header("authorization", s"Bearer $venueKey")
      .header("content-type", "audio/wav")
      .POST(HttpRequest.BodyPublishers.ofByteArray("RIFF....WAVEfmt ".getBytes))
      .build()
    refused =
      HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString()).statusCode
  }
  Then("the speech venue is refused")(() => assertEquals(refused, 415))
  Then("no utterance is kept") { () =>
    val kept = client.meeting(meeting).utterances.filter(_.kind != UtteranceKind.ClaimCode)
    assertEquals(kept, Vector.empty)
  }

  When("{string} says {string} while {string} says {string}") {
    (one: String, first: String, other: String, second: String) =>
      given ExecutionContext =
        ExecutionContext.fromExecutor(Executors.newVirtualThreadPerTaskExecutor())
      val both = Vector(one -> first, other -> second).map((name, words) =>
        Future(saysHow(meeting, sitter(name), words, "for" -> "0.5"))
      )
      Await.result(Future.sequence(both), 20.seconds): Unit
  }
  Then("an utterance of {string} holds the words {string}") { (name: String, heard: String) =>
    val own = client.meeting(meeting).utterances.filter(_.subject.contains(subject(name)))
    assertEquals(own.flatMap(words), Vector(heard))
  }

  Given("the speech venue hears what the smith speaks from the seat of {string}") { (name: String) =>
    sitter(name).echo()
  }
  When("the smith speaks a reply to the meeting") { () =>
    installation.project("shop", "orders", "stock")
    Vector("carol", "dev").foreach(installation.mayRead(_, "shop"))
    before = spoke(meeting).size
    asksServices("Carol", "shop")
    untilSpoken(meeting, answerText, "finished", before): Unit
    // What the venue tells of it follows at once.
    Thread.sleep(800)
  }
  Then("no utterance of {string} holds words of that reply") { (name: String) =>
    val own = client.meeting(meeting).utterances.filter(_.subject.contains(subject(name)))
    assertEquals(own.map(_.kind), Vector(UtteranceKind.ClaimCode))
    assertEquals(client.meeting(meeting).questions.map(_.asker), Vector("carol"))
  }

  When("{string} says something the smith cannot make out") { (name: String) =>
    saidNow()
    uttered = saysHow(meeting, sitter(name), Asked, "unclear" -> "true")
  }
  Then("an utterance of {string} is kept without words") { (name: String) =>
    assertEquals((utterance.kind, utterance.subject), (UtteranceKind.Unclear, Some(subject(name))))
    assertEquals(words(utterance), None)
    val kept = entry(uttered)
    assertEquals((kept("unclear").flatMap(_.asBoolean), kept("words")), (Some(true), None))
  }
  Then("the smith replies nothing") { () =>
    Thread.sleep(500)
    assertEquals(client.meeting(meeting).said.size, told)
  }
  Then("the smith makes no reading")(() => assertEquals(installation.requests, Vector.empty))

  When("the speech venue reports the words {string} from no seat") { (words: String) =>
    uttered = saysHow(meeting, sitter("Dev"), words, "unnamed" -> "true")
  }
  Then("an utterance of an unidentified seat holds the words {string}") { (heard: String) =>
    assertEquals((utterance.seat, utterance.subject), (Meeting.Unnamed, None))
    assertEquals(words(utterance), Some(heard))
    assertEquals(client.meeting(meeting).questions, Vector.empty)
  }
