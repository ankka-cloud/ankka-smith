package smith.domain

import java.time.Instant

class PresenceSuite extends munit.FunSuite:

  private def at(second: Int) = Instant.ofEpochSecond(second.toLong)

  test("a person is present from arriving until leaving, and not at the moment they left") {
    val presence = Presence().arrived("dev", at(10)).left("dev", at(20))
    assertEquals(
      List(9, 10, 19, 20).map(s => presence.wasPresent("dev", at(s))),
      List(false, true, true, false)
    )
    assert(!presence.isPresent("dev"))
    assert(presence.everPresent("dev"))
    assert(!presence.everPresent("eve"))
  }

  test("a person who returns was not present in between") {
    val presence =
      Presence().arrived("dev", at(10)).left("dev", at(20)).arrived("dev", at(30))
    assertEquals(presence.present, Set("dev"))
    assert(!presence.wasPresent("dev", at(25)))
    assert(presence.wasPresent("dev", at(15)))
    assert(presence.wasPresent("dev", at(35)))
  }

  test("arriving again while present changes nothing") {
    val presence = Presence().arrived("dev", at(10))
    assertEquals(presence.arrived("dev", at(20)), presence)
  }

  test("everybody leaves when a meeting ends") {
    val presence = Presence().arrived("dev", at(1)).arrived("eve", at(2)).allLeft(at(3))
    assertEquals(presence.present, Set.empty)
    assert(presence.wasPresent("eve", at(2)))
  }
