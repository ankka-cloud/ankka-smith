package smith.domain

class SpeechVenuesSuite extends munit.FunSuite:

  private val venues = Vector("wss://calls.example.test", "ws://localhost:8089/meetings/")

  test("a meeting in a listed venue is one, and nothing that only looks like it") {
    for good <- Vector(
        "wss://calls.example.test/m-1",
        "wss://calls.example.test/rooms/m-1",
        "ws://localhost:8089/meetings/m-1"
      )
    do assert(SpeechVenues.lists(venues, good), good)
    for bad <- Vector(
        "",
        "wss://calls.example.test",
        "wss://calls.example.test/",
        "wss://calls.example.test.other/m-1",
        "wss://calls.example.test@other.test/m-1",
        "https://calls.example.test/m-1",
        "wss://calls.example.test/m-1?to=other",
        "wss://calls.example.test/m-1#x",
        "ws://localhost:8089/meetings/../m-1",
        "ws://localhost:8089/meetings/%2e%2e/m-1",
        "ws://localhost:80890/meetings/m-1",
        "wss://calls.example.test/a b"
      )
    do assert(!SpeechVenues.lists(venues, bad), bad)
    assert(!SpeechVenues.lists(Vector.empty, "wss://calls.example.test/m-1"))
  }
