package app.pillion.ride.data

import java.net.URLDecoder

/**
 * What a rider pastes from Google Maps' Share button, read without the internet (docs/PLACES.md).
 * Usually "Name\nAddress\nhttps://maps.app.goo.gl/…". Pillion can't expand short links, so it keeps
 * the address (or lat,lng from a long link) and gives that to Google Maps to navigate to.
 */
data class PlaceLink(
    /** A name for the pill, if the text had one. */
    val name: String?,
    /** What Google Maps navigates to: an address, a place name or "lat,lng". Null = only a short link. */
    val destination: String?,
    /** The Maps link, if any. */
    val link: String?,
) {
    /** Only a bare short link: Maps can show the place but can't start turn-by-turn from it. */
    val linkOnly: Boolean get() = destination == null && link != null

    companion object {
        private val URL = Regex("""https?://\S+""")
        private val AT = Regex("""@(-?\d{1,3}\.\d+),(-?\d{1,3}\.\d+)""")
        private val Q = Regex("""[?&](?:q|query|destination|daddr)=([^&#]+)""")
        private val PLACE = Regex("""/maps/place/([^/@?]+)""")
        private val LAT_LNG = Regex("""^\s*-?\d{1,3}\.\d+\s*,\s*-?\d{1,3}\.\d+\s*$""")

        fun parse(text: String): PlaceLink {
            val link = URL.find(text)?.value?.trimEnd('.', ',', ')')
            val lines = text.replace(URL, "").lines().map { it.trim() }.filter { it.isNotEmpty() }
            val fromLink = link?.let(::fromUrl)
            val name = when {
                lines.size >= 2 -> lines[0]
                lines.size == 1 && link != null -> lines[0]
                else -> fromLink?.second
            }
            val destination = when {
                fromLink?.first != null -> fromLink.first
                lines.size >= 2 -> lines[1]
                lines.size == 1 -> lines[0]
                else -> null
            }
            return PlaceLink(name?.takeIf { !LAT_LNG.matches(it) }, destination, link)
        }

        /** (destination, name) from a long google.com/maps link; nulls for short links. */
        private fun fromUrl(url: String): Pair<String?, String?> {
            val name = PLACE.find(url)?.groupValues?.get(1)?.let(::decode)
            AT.find(url)?.let { return "${it.groupValues[1]},${it.groupValues[2]}" to name }
            Q.find(url)?.let { return decode(it.groupValues[1]) to name }
            return name to name
        }

        private fun decode(s: String) = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s).trim()
    }
}
