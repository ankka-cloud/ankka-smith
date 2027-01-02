package smith.domain

/**
 * Words as a rule reads them when they were heard and not typed. What hears writes "3" for "three"
 * and may spell the smith's name in another way, and a rule about words must not turn on either.
 */
object Plain:

  /**
   * What was said in lower case, with no punctuation, numerals as words, and the smith's name for
   * each of the ways it is heard.
   */
  def of(said: String, name: String, heardAs: Vector[String] = Vector.empty): String =
    val named = words(name)
    val ways  = heardAs.map(words).filter(w => w.nonEmpty && w != named).sortBy(-_.size)
    ways.foldLeft(words(said))(replaced(_, _, named)).mkString(" ")

  /** The words, compared as `Spoken` compares them, with numerals as words. */
  def words(said: String): Vector[String] = Spoken.words(said).flatMap { word =>
    if word.forall(c => c >= '0' && c <= '9') then number(word) else Vector(word)
  }

  private def replaced(in: Vector[String], way: Vector[String], by: Vector[String]) =
    val out = Vector.newBuilder[String]
    var at  = 0
    while at < in.size do
      // A way that is part of the name, where the name itself was heard, is left as it is.
      if in.startsWith(by, at) then
        out ++= by
        at += by.size
      else if in.startsWith(way, at) then
        out ++= by
        at += way.size
      else
        out += in(at)
        at += 1
    out.result()

  private val units = Vector(
    "zero",
    "one",
    "two",
    "three",
    "four",
    "five",
    "six",
    "seven",
    "eight",
    "nine",
    "ten",
    "eleven",
    "twelve",
    "thirteen",
    "fourteen",
    "fifteen",
    "sixteen",
    "seventeen",
    "eighteen",
    "nineteen"
  )
  private val tens =
    Vector("", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")

  /** A number that starts with a nought, or is a million or more, is read by its digits. */
  private def number(digits: String): Vector[String] =
    if digits.length > 6 || digits.length > 1 && digits.head == '0' then
      digits.map(d => units(d - '0')).toVector
    else spelt(digits.toInt)

  private def spelt(n: Int): Vector[String] =
    def rest(of: Int) = if n % of == 0 then Vector.empty else spelt(n % of)
    if n < 20 then Vector(units(n))
    else if n < 100 then tens(n / 10) +: rest(10)
    else if n < 1000 then Vector(units(n / 100), "hundred") ++ rest(100)
    else spelt(n / 1000) ++ Vector("thousand") ++ rest(1000)
