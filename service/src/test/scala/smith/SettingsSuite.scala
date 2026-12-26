package smith

import scala.concurrent.duration.DurationInt

class SettingsSuite extends munit.FunSuite:

  private val least = Map("SMITH_VENUE_KEY" -> "k")

  test("what is not set is what the documentation says") {
    val settings = Settings.from(least)
    assertEquals(
      settings,
      Settings("smith", 60.seconds, 5.minutes, "claude-sonnet-5-6", "k", None)
    )
  }

  test("a service with no venue key does not start") {
    interceptMessage[IllegalArgumentException]("SMITH_VENUE_KEY is needed: it admits a venue") {
      Settings.from(Map("SMITH_VENUE_KEY" -> " "))
    }
  }

  test("a scripted model never runs beside a model's key") {
    assertEquals(Settings.from(least + ("SMITH_MODEL" -> "scripted")).model, "scripted")
    intercept[IllegalArgumentException] {
      Settings.from(least ++ Map("SMITH_MODEL" -> "scripted", "ANTHROPIC_API_KEY" -> "key"))
    }
  }

  test("a limit is a time") {
    assertEquals(Settings.from(least + ("SMITH_ANSWER_LIMIT" -> "20s")).answerLimit, 20.seconds)
    for wrong <- Vector("0s", "Inf", "-1s") do
      intercept[IllegalArgumentException](Settings.from(least + ("SMITH_ASK_LIMIT" -> wrong)))
  }
