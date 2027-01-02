package smith.domain

import java.util.regex.Pattern

/**
 * How a reply is spoken, written into its words: the marks of the interface with a speech venue.
 *
 * The words are escaped before a mark is added, so nothing a person said, a system gave or a model
 * wrote is ever one. Without its marks a reply is its words, character for character.
 */
object Marks:

  private val Pause = "<break time=\"300ms\"/>"

  /** An id, such as `o-17`, which is read by its characters. */
  private val Id = "[A-Za-z]{1,3}-?[0-9]{1,6}"

  /** A time as the smith writes one. */
  private val Time = "(?:[01][0-9]|2[0-3]):[0-5][0-9]"

  private val Before = "(?<![\\p{L}\\p{N}_-])"
  private val After  = "(?![\\p{L}\\p{N}_-])"

  /**
   * The words with marks: a pause between sentences, stress on the first mention of each of
   * `names`, and ids by their characters. `times` is for what the smith itself worded: the times in
   * it are read as times.
   */
  def mark(words: String, names: Iterable[String] = Nil, times: Boolean = false): String =
    val known = names.filter(_.nonEmpty).toVector.distinct.sortBy(-_.length)
    val name  = Option.when(known.nonEmpty)(known.map(Pattern.quote).mkString("(?<name>", "|", ")"))
    val time  = Option.when(times)(s"(?<time>$Time)")
    val whole = (name ++ time ++ Some(s"(?<id>$Id)")).mkString(s"$Before(?:", "|", s")$After")
    val found = Pattern.compile(s"$whole|(?<=[.!?])(?<pause>\\s+)(?=\\S)").matcher(words)
    val marked                            = StringBuilder("<speak>")
    var at                                = 0
    var stressed                          = Set.empty[String]
    def group(of: String, there: Boolean) = if there then Option(found.group(of)) else None
    while found.find() do
      marked ++= escape(words.substring(at, found.start))
      val text = escape(found.group)
      marked ++= (
        if found.group("pause") != null then Pause + text
        else if group("name", known.nonEmpty).isDefined then
          if stressed(text) then text
          else
            stressed += text
            s"<emphasis level=\"moderate\">$text</emphasis>"
        else if group("time", times).isDefined then s"<say-as interpret-as=\"time\">$text</say-as>"
        else s"<say-as interpret-as=\"characters\">$text</say-as>"
      )
      at = found.end
    (marked ++= escape(words.substring(at)) ++= "</speak>").toString

  /** The words again. */
  def plain(marked: String): String =
    marked
      .replaceAll("<[^>]*>", "")
      .replace("&lt;", "<")
      .replace("&gt;", ">")
      .replace("&amp;", "&")

  private def escape(words: String): String =
    words.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
