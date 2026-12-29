package smith.domain

/** One thing in a meeting's record, in the order it happened. Its words are kept elsewhere. */
enum Entry(val seq: Long):
  case Spoken(utterance: Utterance) extends Entry(utterance.seq)
  case Answered(given_ : Given)     extends Entry(given_.seq)
  case Told(saying: Saying)         extends Entry(saying.seq)

/** What one person may read of a meeting. The only place that decides it. */
object Record:

  /** How many utterances back a question is understood from. */
  val ContextLength = 20

  private def reads(meeting: Meeting, subject: String)(u: Utterance): Boolean =
    u.subject.contains(subject) || meeting.mayRead(subject, u.heard)

  /** What the meeting was given that a person may read. Never an answer given to an asker alone. */
  def of(meeting: Meeting, subject: String, after: Long = 0): Vector[Entry] =
    val spoken   = meeting.utterances.filter(reads(meeting, subject)).map(Entry.Spoken(_))
    val answered =
      meeting.answers
        .filter(a => a.toMeeting && meeting.mayRead(subject, a.at))
        .map(Entry.Answered(_))
    val told = meeting.said
      .filter(s => s.seat.isEmpty || ownInSpeech(meeting, subject, s))
      .filter(s => s.kind != SayingKind.Answer && meeting.mayRead(subject, s.at))
      .map(Entry.Told(_))
    (spoken ++ answered ++ told).filter(_.seq > after).sortBy(_.seq)

  /** What was said to one seat, which a speech venue does not speak: its person reads it here. */
  private def ownInSpeech(meeting: Meeting, subject: String, saying: Saying): Boolean =
    meeting.inSpeech && saying.seat.flatMap(meeting.seat).exists(_.subject.contains(subject))

  /** Whether a person may read one answer: its asker always, and anyone it was given to. */
  def mayReadAnswer(meeting: Meeting, question: String, subject: String): Boolean =
    meeting.question(question).exists(_.asker == subject) && meeting.answer(question).isDefined ||
      meeting.answers.exists(a =>
        a.question == question && a.toMeeting && meeting.mayRead(subject, a.at)
      )

  /**
   * What a question is understood from: the last utterances before it that its asker may read, each
   * with its answer where they may read that too.
   */
  def context(meeting: Meeting, question: String): Vector[(Utterance, Option[String])] =
    meeting.question(question).fold(Vector.empty) { q =>
      val before = meeting.utterances.takeWhile(_.id != q.utterance)
      // An answer given since is not one it was asked in the light of.
      val given_ =
        meeting
          .utterance(q.utterance)
          .fold(Vector.empty)(u => meeting.answers.filter(_.seq < u.seq))
      before
        .filter(u => u.kind == UtteranceKind.Said && reads(meeting, q.asker)(u))
        .takeRight(ContextLength)
        .map { u =>
          val answer = meeting.questions
            .find(_.utterance == u.id)
            .map(_.id)
            .filter(id => given_.exists(_.question == id) && mayReadAnswer(meeting, id, q.asker))
          (u, answer)
        }
    }

  /**
   * Whether any of these answers holds what somebody in the meeting may not read: one given to its
   * asker alone, or one given to the meeting before a person came who has not been let read it. An
   * answer that had such a one in front of it could repeat it.
   */
  def holdsPrivate(meeting: Meeting, answers: Vector[String], audience: Audience): Boolean =
    answers.exists { question =>
      meeting.answer(question).exists { a =>
        !a.toMeeting || audience.others.exists(!meeting.mayRead(_, a.at))
      }
    }
