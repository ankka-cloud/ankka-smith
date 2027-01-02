package smith.domain

class PlainSuite extends munit.FunSuite:

  test("words are lower case with no punctuation, and numerals are words") {
    assertEquals(Plain.of("Smith, YES!", "smith"), "smith yes")
    for (digits, words) <- Vector(
        "0"      -> "zero",
        "7"      -> "seven",
        "15"     -> "fifteen",
        "20"     -> "twenty",
        "42"     -> "forty two",
        "100"    -> "one hundred",
        "317"    -> "three hundred seventeen",
        "2048"   -> "two thousand forty eight",
        "120000" -> "one hundred twenty thousand",
        "007"    -> "zero zero seven"
      )
    do assertEquals(Plain.of(s"it is $digits.", "smith"), s"it is $words")
  }

  test("a number too long to say is said by its digits, and an id by its parts") {
    assertEquals(Plain.words("12345678").mkString(" "), "one two three four five six seven eight")
    assertEquals(Plain.words("o-17").mkString(" "), "o seventeen")
  }

  test("the smith's name is known by the ways it is heard, and by nothing like them") {
    val ways = Vector("smyth", "the smith", "Smith")
    assertEquals(Plain.of("Smyth, yes", "smith", ways), "smith yes")
    assertEquals(Plain.of("The Smith, yes", "smith", ways), "smith yes")
    assertEquals(Plain.of("Smithy, yes", "smith", ways), "smithy yes")
    assertEquals(Plain.of("Smyth, yes", "smith"), "smyth yes")
    assertEquals(Plain.of("hey Vulcan", "the vulcan", Vector("vulcan")), "hey the vulcan")
    assertEquals(Plain.of("hey the Vulcan", "the vulcan", Vector("vulcan")), "hey the vulcan")
  }
