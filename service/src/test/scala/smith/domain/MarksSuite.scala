package smith.domain

import scala.util.Random

class MarksSuite extends munit.FunSuite:

  private val elements =
    "</?speak>|<break time=\"300ms\"/>|</?emphasis( level=\"moderate\")?>|" +
      "</?say-as( interpret-as=\"(characters|time)\")?>"

  /** That nothing in what is marked is a mark but what `Marks` makes. */
  private def onlyItsOwn(marked: String): Unit =
    val rest = marked.replaceAll(elements, "")
    assert(!rest.contains('<') && !rest.contains('>'), marked)

  test("without its marks a reply is its words, whatever they are") {
    val random = Random(17)
    val parts  = Vector(
      "orders",
      "orders-v2",
      "shop",
      " ",
      ". ",
      "? ",
      "!\n",
      "o-17",
      "10:42",
      "<break/>",
      "&",
      "&amp;",
      "&lt;",
      "</speak>",
      "<emphasis level=\"strong\">",
      ">",
      "<",
      "\"",
      "'",
      "é",
      "\u00a0",
      "🙂",
      "\t",
      ""
    )
    for _ <- 1 to 5000 do
      val words  = Vector.fill(random.nextInt(12))(parts(random.nextInt(parts.size))).mkString
      val names  = Vector("orders", "shop", "&", "<", "orders-v2").filter(_ => random.nextBoolean())
      val marked = Marks.mark(words, names, times = random.nextBoolean())
      assertEquals(Marks.plain(marked), words)
      onlyItsOwn(marked)
  }

  test(
    "a sentence is followed by a pause, a name is stressed once, an id is read by its characters"
  ) {
    assertEquals(
      Marks.mark("orders runs. orders has o-17 late.", Set("orders")),
      "<speak><emphasis level=\"moderate\">orders</emphasis> runs.<break time=\"300ms\"/> orders " +
        "has <say-as interpret-as=\"characters\">o-17</say-as> late.</speak>"
    )
  }

  test("a longer name is not taken for one it holds, nor a word for a name in it") {
    val marked = Marks.mark("orders-v2 and reorders", Set("orders", "orders-v2"))
    assertEquals(
      marked,
      "<speak><emphasis level=\"moderate\">orders-v2</emphasis> and reorders</speak>"
    )
  }

  test("times are read as times only in what the smith worded itself") {
    assert(Marks.mark("at 10:42", times = true).contains("\"time\">10:42<"))
    assertEquals(Marks.mark("at 10:42"), "<speak>at 10:42</speak>")
  }

  test("marks in the words are words") {
    val said = "the note says <break time=\"2s\"/> & </speak>"
    assertEquals(
      Marks.mark(said),
      "<speak>the note says &lt;break time=\"2s\"/&gt; &amp; &lt;/speak&gt;</speak>"
    )
  }
