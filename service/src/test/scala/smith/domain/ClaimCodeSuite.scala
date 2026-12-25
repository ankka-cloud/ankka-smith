package smith.domain

class ClaimCodeSuite extends munit.FunSuite:

  test("a code is three words of a list of 2,048 different ones") {
    assertEquals(ClaimCode.words.distinct.size, 2048)
    val words = ClaimCode.draw().split(' ').toVector
    assertEquals(words.size, 3)
    assert(words.forall(ClaimCode.words.contains), words)
  }

  test("codes do not repeat, and use the whole list") {
    val drawn = Vector.fill(4000)(ClaimCode.draw())
    assertEquals(drawn.distinct.size, drawn.size)
    assert(drawn.flatMap(_.split(' ')).distinct.size > 1900)
  }

  test("a code is known however it is typed, and among other words") {
    val hash                  = ClaimCode.hash("c-1", "able baker cable")
    def matches(said: String) = ClaimCode.candidates(said).exists(ClaimCode.hash("c-1", _) == hash)
    assert(matches("Able, baker - CABLE!"))
    assert(matches("Smith, my code is able baker cable."))
    assert(!matches("able baker"))
    assert(!matches("able cable baker"))
  }

  test("the same code of another claim has another hash") {
    assertNotEquals(ClaimCode.hash("c-1", "a b c"), ClaimCode.hash("c-2", "a b c"))
  }
