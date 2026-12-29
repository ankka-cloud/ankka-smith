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

  /** Whether the words heard are a run of those said: three words of it or more, or all of it. */
  def is(heard: String, said: String): Boolean =
    val words = Plain.words(heard)
    val whole = Plain.words(said)
    words.nonEmpty && (words.sizeIs >= Run || words == whole) && whole.containsSlice(words)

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
