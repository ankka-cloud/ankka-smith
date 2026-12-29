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
   * stopped ends inside a word, and what hears may begin inside one.
   */
  def is(heard: String, said: String, manner: Manner): Boolean =
    // A yes is the name and one word, which must stay a person's however long the name is.
    val run = Run.max(Spoken.words(manner.name).size + 2)

    def runs(read: String => Vector[String]): Boolean =
      val words = read(heard)
      val whole = read(said)
      words.nonEmpty && (words == whole ||
        words.sizeIs >= run && words.sizeIs <= whole.size &&
        whole.sliding(words.size).exists(isRun(words, _)))

    // A numeral that was cut short is no part of the number's words, so both are looked at.
    runs(s => Spoken.words(Plain.of(s, manner.name, manner.heardAs))) || runs(Spoken.words)

  private def isRun(heard: Vector[String], said: Vector[String]): Boolean =
    said.head.endsWith(heard.head) && said.last.startsWith(heard.last) &&
      heard.slice(1, heard.size - 1) == said.slice(1, said.size - 1)

  /** What the smith was saying at a time, or had only just stopped saying. */
  def spokenAt(meeting: Meeting, at: Instant): Vector[Int] =
    meeting.speaking
      .collect {
        case (number, speaking)
            if speaking.began.isDefined &&
              speaking.ended.forall(ended => at.isBefore(ended.at.plus(Lingers))) =>
          number
      }
      .toVector
      .sorted
