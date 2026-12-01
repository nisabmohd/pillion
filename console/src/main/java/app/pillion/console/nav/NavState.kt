package app.pillion.console.nav

import app.pillion.console.protocol.Flavor
import app.pillion.console.protocol.HeroProtocol
import app.pillion.console.protocol.Maneuver
import java.time.LocalTime

/** One turn, as read from Google Maps' navigation notification. */
data class NavState(
    val maneuver: Maneuver,
    val distanceM: Int = 0,
    val road: String? = null,
    val eta: LocalTime? = null,
    val remainingM: Int? = null,
    val remainingMin: Int? = null,
    val roundaboutExit: Int = 0,
    /** The instruction as Google Maps wrote it, for the bubble and notification. */
    val instruction: String = "",
) {
    /** The type-1 frame for this turn. */
    fun frame(flavor: Flavor): ByteArray = HeroProtocol.nav(
        maneuver = maneuver,
        distanceM = distanceM,
        flavor = flavor,
        eta = eta,
        roundaboutExit = roundaboutExit,
        remainingM = remainingM,
        road = road,
    )

    companion object {
        /** Sent once when navigation stops without arriving. */
        val Cancelled = NavState(Maneuver.CANCELLED)
    }
}
