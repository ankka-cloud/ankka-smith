package smith.domain

import java.time.{Duration, Instant}

/**
 * The smith's own speech, heard back from a seat. A venue is asked not to report it, and the smith
 * does not rest on that: its question ends in "say yes", and heard back that is a yes.
 */
object Echo:

  /** How long after it ended something the smith said may still be reported as heard. */
  val Lingers: Duration = Duration.ofSeconds(2)

  private val Run = 3

  /**
   * Whether the words heard are a run of those said: three words of it or more, or all of it. They
   * are read as a yes is read, or an echo the guard lets by could still say one. Speech that was
   * stopped ends inside a word, what hears may begin inside one, and what was said one after the
   * other may be heard as one.
   */
  def is(heard: String, said: Vector[String], manner: Manner): Boolean =
    // A yes is the name and one word, which must stay a person's however long the name is.
    val run      = Run.max(Plain.words(manner.name).size + 2)
    val readings = Plain.of(heard, manner.name, manner.heardAs) +: respelt(heard, manner)

    def runs(words: Vector[String], whole: Vector[String]): Boolean =
      words.nonEmpty && (words == whole ||
        words.sizeIs >= run && words.sizeIs <= whole.size &&
        whole.sliding(words.size).exists(isRun(words, _)))

    (said :+ said.mkString(" ")).exists { one =>
      val whole = Spoken.words(Plain.of(one, manner.name, manner.heardAs))
      // A numeral that was cut short is no part of the number's words, so both are looked at.
      readings.exists(r => runs(Spoken.words(r), whole)) ||
      runs(Spoken.words(heard), Spoken.words(one))
    }

  /**
   * What was heard, where it ends or begins inside a way the name is heard, with the name whole.
   */
  private def respelt(heard: String, manner: Manner): Vector[String] =
    val words = Plain.words(heard)
    val named = Plain.words(manner.name)
    val ends  = for
      way <- manner.heardAs.map(Plain.words)
      n   <- 1 to way.size.min(words.size)
      (rest, tail) = words.splitAt(words.size - n)
      if tail.init == way.take(n - 1) && way(n - 1).startsWith(tail.last)
    yield rest ++ named
    val begins = for
      way <- manner.heardAs.map(Plain.words)
      n   <- 1 to way.size.min(words.size)
      (head, rest) = words.splitAt(n)
      if head.tail == way.takeRight(n - 1) && way(way.size - n).endsWith(head.head)
    yield named ++ rest
    (ends ++ begins).map(w => Plain.of(w.mkString(" "), manner.name, manner.heardAs))

  private def isRun(heard: Vector[String], said: Vector[String]): Boolean =
    said.head.endsWith(heard.head) && said.last.startsWith(heard.last) &&
      heard.slice(1, heard.size - 1) == said.slice(1, said.size - 1)

  /**
   * What the smith was saying at a time, or had only just stopped saying, or said while what is
   * reported then was being heard: a stretch is told once it is over, however long it `lasted`.
   */
  def spokenAt(
      meeting: Meeting,
      at: Instant,
      lasted: Duration = Duration.ZERO
  ): Vector[Int] =
    val back = Lingers.plus(if lasted.isNegative then Duration.ZERO else lasted)
    meeting.speaking
      .collect {
        case (number, speaking)
            if speaking.began.isDefined &&
              speaking.ended.forall(ended => at.isBefore(ended.at.plus(back))) =>
          number
      }
      .toVector
      .sorted
