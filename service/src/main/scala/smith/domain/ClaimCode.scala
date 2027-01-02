package smith.domain

import java.nio.charset.StandardCharsets.UTF_8
import java.security.{MessageDigest, SecureRandom}
import java.time.Duration
import java.util.HexFormat
import scala.io.Source

/**
 * The short words a claim gives its person to say from their seat.
 *
 * Four words of 1,401, from a secure random source: 41 bits, for one use within five minutes, so an
 * earlier code tells nothing of the next. Only the hash is ever stored. No word is one sound away
 * from another or from a number, because a code is heard and never matched by likeness.
 */
object ClaimCode:

  val Lives: Duration = Duration.ofMinutes(5)

  private val Length = 4
  private val random = SecureRandom()

  val words: Vector[String] =
    val source = Source.fromResource("claim-words.txt")(using scala.io.Codec.UTF8)
    try source.getLines().map(_.trim).filter(_.nonEmpty).toVector
    finally source.close()

  private val all: Set[String] = words.toSet

  /** Whether a word could be one of a code's. */
  def known(word: String): Boolean = all(word)

  def draw(): String = Vector.fill(Length)(words(random.nextInt(words.size))).mkString(" ")

  /** The claim is hashed with the code, so one table of codes does not open every claim. */
  def hash(claim: String, code: String): String =
    val digest = MessageDigest.getInstance("SHA-256")
    digest.update(claim.getBytes(UTF_8))
    digest.update(0.toByte)
    HexFormat.of.formatHex(digest.digest(Spoken.words(code).mkString(" ").getBytes(UTF_8)))

  /**
   * The most words of an utterance that claims a seat: "my claim code is" and the code, and more.
   */
  val SaidWithin = 12

  /**
   * Every run of words in what was said that could be a code: a person may say "my code is" first,
   * and that must not leave the code in what is kept.
   */
  def candidates(said: String): Vector[String] =
    Spoken.words(said).sliding(Length).filter(_.sizeIs == Length).map(_.mkString(" ")).toVector
