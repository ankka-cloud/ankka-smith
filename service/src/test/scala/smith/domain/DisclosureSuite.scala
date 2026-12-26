package smith.domain

import java.time.Instant

class DisclosureSuite extends munit.FunSuite:

  private val now = Instant.EPOCH
  private def reading(what: String, outcome: ReadingOutcome = ReadingOutcome.Answered) =
    Reading(ReadingKind.Platform, what, "carol", "l-1", now, outcome, what, AskBy.Readers)
  private def asking(who: String, of: String, may: MayRead) =
    Asking(who, of, AskBy.Readers, Some("l-1"), may, now)

  private val shop    = reading("GET /services/shop")
  private val payroll = reading("GET /services/payroll")
  private val dev     = Audience(Set("dev"), Set.empty)

  private def of(
      audience: Audience,
      basis: Vector[Reading],
      askings: Vector[Asking],
      followed: Boolean = false
  ) = Disclosure.of(audience, Basis(basis), askings, followed)

  test("to the meeting when everybody else may make every reading") {
    val askings = Vector(shop, payroll).map(r => asking("dev", r.what, MayRead.Yes))
    assertEquals(of(dev, Vector(shop, payroll), askings), Disclosure.ToMeeting)
  }

  test("to the asker alone when one person may not make one of the readings") {
    val askings =
      Vector(asking("dev", shop.what, MayRead.Yes), asking("dev", payroll.what, MayRead.No))
    assertEquals(of(dev, Vector(shop, payroll), askings), Disclosure.ToAskerAlone(Set("dev")))
  }

  test("who cannot be asked about, and who was not asked about, may not read") {
    val cannot = Vector(asking("dev", shop.what, MayRead.CannotSay))
    assertEquals(of(dev, Vector(shop), cannot), Disclosure.ToAskerAlone(Set("dev")))
    assertEquals(of(dev, Vector(shop), Vector.empty), Disclosure.ToAskerAlone(Set("dev")))
  }

  test("a reading that failed was still made, so everybody else must be able to make it") {
    val failed = reading("GET /services/shop/stock", ReadingOutcome.Failed)
    assertEquals(
      of(dev, Vector(shop, failed), Vector(asking("dev", shop.what, MayRead.Yes))),
      Disclosure.ToAskerAlone(Set("dev"))
    )
    val both = Vector(shop, failed).map(r => asking("dev", r.what, MayRead.Yes))
    assertEquals(of(dev, Vector(shop, failed), both), Disclosure.ToMeeting)
  }

  test("an unidentified seat, and an answer that followed a private one, keep it with the asker") {
    val yes = Vector(asking("dev", shop.what, MayRead.Yes))
    assertEquals(
      of(dev.copy(unidentified = Set("s-3")), Vector(shop), yes),
      Disclosure.ToAskerAlone(Set.empty)
    )
    assertEquals(of(dev, Vector(shop), yes, followed = true), Disclosure.ToAskerAlone(Set.empty))
  }

  test("an asker with nobody else there is answered to the meeting") {
    assertEquals(
      of(Audience(Set.empty, Set.empty), Vector(shop), Vector.empty),
      Disclosure.ToMeeting
    )
  }
