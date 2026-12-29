package smith.domain

import java.time.Instant

class EchoSuite extends munit.FunSuite:

  private val said = "Carol, may Dev read it? Say \"Smith, yes\" or \"Smith, no\"."

  test("a run of three of its words or more is its own, and so is all of it") {
    assert(Echo.is(said, said))
    assert(Echo.is("say smith yes or smith no", said))
    assert(Echo.is("I am reading", "I am reading."))
    assert(Echo.is("done", "Done."))
  }

  test("two of its words are a person's, or nobody could say yes while it speaks") {
    assert(!Echo.is("Smith, yes", said))
    assert(!Echo.is("Smith, what runs in shop?", said))
    assert(!Echo.is("may Carol read it", said))
    assert(!Echo.is("", said))
  }

  test("it is what is being said, or was a moment ago, and nothing said before") {
    val at                   = Instant.parse("2026-01-01T09:00:00Z")
    def ended(seconds: Long) =
      Speaking(Some(at), 5, Some(SpeakingEnded(SpeakingEnd.Finished, at.minusSeconds(seconds))))
    val meeting = Meeting(
      "m",
      speaking = Map(1 -> ended(5), 2 -> ended(1), 3 -> Speaking(Some(at)), 4 -> Speaking())
    )
    assertEquals(Echo.spokenAt(meeting, at), Vector(2, 3))
  }
