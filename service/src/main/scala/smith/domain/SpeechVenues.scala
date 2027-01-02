package smith.domain

import java.net.URI
import scala.util.Try

/**
 * The speech venues the installation's operator lists, each by how its meetings' addresses begin.
 */
object SpeechVenues:

  /**
   * Whether an address is of a meeting in one of them. A listed venue ends where a part of the
   * address ends: `wss://calls.example.test` lists nothing at `wss://calls.example.test.other`.
   */
  def lists(venues: Vector[String], address: String): Boolean =
    plain(address) && venues.map(_.stripSuffix("/")).exists { venue =>
      address.startsWith(s"$venue/") && address.length > venue.length + 1
    }

  /** Nothing in it leads anywhere but where it reads: no user, query or `..`. */
  private def plain(address: String): Boolean = Try(URI(address)).toOption.exists { uri =>
    Set("ws", "wss").contains(uri.getScheme) && uri.getRawAuthority != null &&
    uri.getRawUserInfo == null && uri.getRawQuery == null && uri.getRawFragment == null &&
    uri.normalize == uri && !address.contains('%')
  }
