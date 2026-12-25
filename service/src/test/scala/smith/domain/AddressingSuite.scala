package smith.domain

import smith.domain.Addressing.*

class AddressingSuite extends munit.FunSuite:

  test("the smith is named as a whole word, in any case") {
    assert(names("Smith, what is running?", "smith"))
    assert(names("what is running, SMITH?", "smith"))
    assert(names("is that right, smith's list?", "smith"))
    assert(!names("the blacksmith is running late", "smith"))
    assert(!names("Smithson, what is running?", "smith"))
  }

  test("a name of two words is matched as two words together") {
    assert(names("Hey, Black Smith: what runs?", "black smith"))
    assert(!names("black is what the smith wears", "black smith"))
  }

  test("a yes names the smith, and its first other word is yes") {
    assertEquals(answer("Smith, yes", "smith"), Some(true))
    assertEquals(answer("yes, smith, go on", "smith"), Some(true))
    assertEquals(answer("No, Smith.", "smith"), Some(false))
    assertEquals(answer("yes", "smith"), None)
    assertEquals(answer("Smith, is it yes or no?", "smith"), None)
    assertEquals(answer("Smith, yesterday was fine", "smith"), None)
  }

  test("the way of addressing decides what is asked of the smith") {
    val named    = "Smith, what is running?"
    val unnamed  = "and since when?"
    val noFollow = false
    assertEquals(verdict(ByName, named, "smith", noFollow), Verdict.Asked)
    assertEquals(verdict(ByName, unnamed, "smith", followsReply = true), Verdict.NotAsked)
    assertEquals(
      verdict(ByNameAndFollowUps, unnamed, "smith", followsReply = true),
      Verdict.Judge(followUp = true)
    )
    assertEquals(verdict(ByNameAndFollowUps, unnamed, "smith", noFollow), Verdict.NotAsked)
    assertEquals(verdict(ByJudgement, unnamed, "smith", noFollow), Verdict.Judge(followUp = false))
    assertEquals(verdict(ByJudgement, named, "smith", noFollow), Verdict.Asked)
  }

  test("a yes with no question open asks the smith nothing") {
    for way <- Addressing.values do
      assertEquals(verdict(way, "Smith, yes.", "smith", followsReply = true), Verdict.NotAsked)
    assertEquals(verdict(ByName, "Smith, yes but why?", "smith", false), Verdict.Asked)
  }

  test("a way of addressing is written as the glossary writes it, and read back") {
    assertEquals(
      Addressing.values.toList.map(wire),
      List("by name", "by name and follow-ups", "by judgement")
    )
    assert(Addressing.values.forall(way => parse(wire(way)).contains(way)))
    assertEquals(parse("by shouting"), None)
  }
