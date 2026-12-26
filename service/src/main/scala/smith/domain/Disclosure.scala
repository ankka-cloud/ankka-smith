package smith.domain

/** Who was in the meeting when an answer was about to be given. */
final case class Audience(others: Set[String], unidentified: Set[String])

/** How an answer is given, before its asker says anything about it. */
enum Disclosure:
  case ToMeeting

  /** With the persons present who may not read it, as far as the installation can say. */
  case ToAskerAlone(couldNotRead: Set[String])

object Disclosure:

  /**
   * To the meeting only when nobody is unidentified, every asking about everybody else present is a
   * yes, of the readings that failed too because an answer names them, and no answer given to the
   * asker alone was in front of the model. A person nothing was asked about is taken as one who may
   * not read.
   */
  def of(
      audience: Audience,
      basis: Basis,
      askings: Vector[Asking],
      followedPrivate: Boolean
  ): Disclosure =
    val couldNotRead = audience.others.filterNot { person =>
      basis.readings.forall(reading =>
        askings.exists(a =>
          a.about == person && a.of == reading.what && a.mayRead == MayRead.Yes
        ) &&
          !askings.exists(a =>
            a.about == person && a.of == reading.what && a.mayRead != MayRead.Yes
          )
      )
    }
    if couldNotRead.isEmpty && audience.unidentified.isEmpty && !followedPrivate then ToMeeting
    else ToAskerAlone(couldNotRead)
