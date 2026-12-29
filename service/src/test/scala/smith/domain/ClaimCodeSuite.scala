package smith.domain

class ClaimCodeSuite extends munit.FunSuite:

  test("a code is four words of a list of 1,401 different ones") {
    assertEquals(ClaimCode.words.distinct.size, 1401)
    val words = ClaimCode.draw().split(' ').toVector
    assertEquals(words.size, 4)
    assert(words.forall(ClaimCode.words.contains), words)
  }

  test("codes do not repeat, and use the whole list") {
    val drawn = Vector.fill(4000)(ClaimCode.draw())
    assertEquals(drawn.distinct.size, drawn.size)
    assert(drawn.flatMap(_.split(' ')).distinct.size > 1350)
  }

  test("a code is known however it is typed, and among other words") {
    val hash                  = ClaimCode.hash("c-1", "able baker two cable")
    def matches(said: String) = ClaimCode.candidates(said).exists(ClaimCode.hash("c-1", _) == hash)
    assert(matches("Able, baker - two CABLE!"))
    assert(matches("Smith, my code is able baker two cable."))
    assert(!matches("able baker two"))
    assert(!matches("able two cable baker"))
  }

  test("the same code of another claim has another hash") {
    assertNotEquals(ClaimCode.hash("c-1", "a b c d"), ClaimCode.hash("c-2", "a b c d"))
  }

  test("a code is known however it is written down when it is heard, and only whole") {
    val hash                  = ClaimCode.hash("c-1", "able baker two cable")
    def matches(said: String) =
      ClaimCode.candidates(Plain.of(said, "smith")).exists(ClaimCode.hash("c-1", _) == hash)
    assert(matches("My code is Able, Baker 2 cable."))
    assert(!matches("able baker 2"))
    assert(!matches("able baker 2 table"))
    assert(!matches("able baker 3 cable"))
    assert(!matches("able baker too cable"))
  }

  test("a code has at least 33 bits") {
    assert(math.pow(ClaimCode.words.size, 4) > math.pow(2, 33))
  }
