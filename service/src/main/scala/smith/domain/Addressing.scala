package smith.domain

import java.time.Duration

/** Words as they are compared: lower case, with no punctuation. */
object Spoken:
  def words(said: String): Vector[String] =
    said.toLowerCase.split("[^\\p{L}\\p{N}]+").iterator.filter(_.nonEmpty).toVector

/** Which utterances the smith replies to. */
enum Addressing:
  case ByName, ByNameAndFollowUps, ByJudgement

object Addressing:

  /** How long after a reply the next words of the person replied to may be a follow-up. */
  val FollowUpWithin: Duration = Duration.ofSeconds(60)

  def wire(way: Addressing): String = way match
    case ByName             => "by name"
    case ByNameAndFollowUps => "by name and follow-ups"
    case ByJudgement        => "by judgement"

  def parse(text: String): Option[Addressing] = values.find(wire(_) == text)

  /** Whether the smith is named, as a whole word, in any case. A name may be several words. */
  def names(said: String, name: String): Boolean =
    Spoken.words(said).containsSlice(Spoken.words(name)) && Spoken.words(name).nonEmpty

  /** What was said with the smith's name taken out, the first time it is said. */
  private def others(said: String, name: String): Vector[String] =
    val words = Spoken.words(said)
    val named = Spoken.words(name)
    words.indexOfSlice(named) match
      case -1 => words
      case at => words.patch(at, Nil, named.size)

  /**
   * A yes or a no said to the smith: it names the smith, and its first other word is the answer.
   */
  def answer(said: String, name: String): Option[Boolean] =
    if !names(said, name) then None
    else
      others(said, name).headOption.collect {
        case "yes" => true
        case "no"  => false
      }

  /** A yes or a no and nothing else, which asks the smith nothing when no question is open. */
  def bareAnswer(said: String, name: String): Boolean =
    answer(said, name).isDefined && others(said, name).sizeIs == 1

  /** What the way of addressing says of a present person's utterance. */
  def verdict(way: Addressing, said: String, name: String, followsReply: Boolean): Verdict =
    if bareAnswer(said, name) then Verdict.NotAsked
    else if names(said, name) then Verdict.Asked
    else
      way match
        case ByName                             => Verdict.NotAsked
        case ByNameAndFollowUps if followsReply => Verdict.Judge(followUp = true)
        case ByNameAndFollowUps                 => Verdict.NotAsked
        case ByJudgement                        => Verdict.Judge(followUp = false)

enum Verdict:
  /** The smith is named: a question. */
  case Asked

  /** The judge says whether it is a question. */
  case Judge(followUp: Boolean)
  case NotAsked
