package smith.domain

import java.time.{Duration, Instant}

class EchoSuite extends munit.FunSuite:

  private val said = "Carol, may Dev read it? Say \"Smith, yes\" or \"Smith, no\"."

  private def isEcho(heard: String, said: String, name: String = "smith") =
    Echo.is(heard, Vector(said), Manner(name, Duration.ofMinutes(5), Vector("smyth", "the smith")))

  test("a run of three of its words or more is its own, and so is all of it") {
    assert(isEcho(said, said))
    assert(isEcho("say smith yes or smith no", said))
    assert(isEcho("I am reading", "I am reading."))
    assert(isEcho("done", "Done."))
  }

  test("two of its words are a person's, or nobody could say yes while it speaks") {
    assert(!isEcho("Smith, yes", said))
    assert(!isEcho("Smith, what runs in shop?", said))
    assert(!isEcho("may Carol read it", said))
    assert(!isEcho("", said))
  }

  test("the smith's name is its own in every spelling it is heard in") {
    val heard = "Smyth, yes or the Smith, no"
    // It would otherwise be a yes, which is what the guard is for.
    assertEquals(Addressing.answer(Plain.of(heard, "smith", Vector("smyth")), "smith"), Some(true))
    assert(isEcho(heard, said))
  }

  test("a run that was cut inside a word is its own") {
    val arrival = "I am the smith, Smith. I answer questions about 1,700 orders."
    assert(isEcho("I am the smith, Smith. I answer question", arrival))
    assert(isEcho("mith, Smith. I answer", arrival))
    assert(isEcho("I answer questions about 1,7", arrival))
    assert(!isEcho("I am the smith, Smith. I ask", arrival))
    assert(!isEcho("I answer que about", arrival))
  }

  test("a run that was cut inside a spelling of the name is its own") {
    assert(isEcho("Smyth, yes or Smyt", said))
    assert(isEcho("The Smith, yes or the", said))
    assert(isEcho("yth, yes or Smith, n", said))
    assert(!isEcho("Smith, yes or smo", said))
  }

  test("a run from one thing it says into the next is its own") {
    val manner = Manner("smith", Duration.ofMinutes(5), Vector("smyth"))
    val both   = Vector(said, "I am reading.")
    assert(Echo.is("Smyth, yes or Smith, no. I am read", both, manner))
    assert(!Echo.is("Smith, no. What am I reading?", both, manner))
    assert(!Echo.is("Smith, yes", Vector.empty, manner))
  }

  test("a yes stays a person's when the smith's name is more than one word") {
    val asked = "Say \"Old Smith, yes\" or \"Old Smith, no\"."
    assert(!isEcho("Old Smith, yes", asked, "old smith"))
    assert(isEcho("Old Smith, yes or", asked, "old smith"))
    assert(!isEcho("Smith 42, yes", "Say \"Smith 42, yes\" or \"Smith 42, no\".", "smith 42"))
  }

  test("it is what is being said, or was a moment ago, and nothing said before") {
    val at                   = Instant.parse("2026-01-01T09:00:00Z")
    def ended(seconds: Long) =
      Speaking(
        Some(at),
        Some(5),
        Some(SpeakingEnded(SpeakingEnd.Finished, at.minusSeconds(seconds)))
      )
    val meeting = Meeting(
      "m",
      speaking = Map(1 -> ended(5), 2 -> ended(1), 3 -> Speaking(Some(at)), 4 -> Speaking())
    )
    assertEquals(Echo.spokenAt(meeting, at), Vector(2, 3))
    // A stretch of 4 seconds that is told now began while the first was being said.
    assertEquals(Echo.spokenAt(meeting, at, Duration.ofSeconds(4)), Vector(1, 2, 3))
    assertEquals(Echo.spokenAt(meeting, at, Duration.ofSeconds(-4)), Vector(2, 3))
  }
