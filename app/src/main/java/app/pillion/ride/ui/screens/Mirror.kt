package app.pillion.ride.ui.screens

import android.content.Context
import app.pillion.console.nav.NavState
import app.pillion.console.protocol.Maneuver
import app.pillion.ride.R
import app.pillion.ride.data.Units
import app.pillion.ride.ride.RideText
import app.pillion.ride.ui.components.MirrorContent

/** ConsoleMirror content for the turn the bike was last sent. */
fun mirrorTurn(context: Context, nav: NavState, units: Units): MirrorContent.Turn {
    val eta = nav.eta?.let { RideText.clock(context, it) }
    return when (nav.maneuver) {
        Maneuver.REROUTING -> MirrorContent.Turn(R.drawable.ic_refresh, false, "", null, RideText.maneuver(context, nav), eta)
        Maneuver.ARRIVED, Maneuver.CANCELLED -> MirrorContent.Turn(R.drawable.ic_flag, false, "", null, RideText.maneuver(context, nav), eta)
        else -> {
            if (nav.distanceM <= 0) {
                MirrorContent.Turn(R.drawable.ic_forward, RideText.isLeft(nav), "", null, nav.road ?: nav.instruction, eta)
            } else {
                val (number, unit) = splitUnit(RideText.distance(context, nav.distanceM, units))
                MirrorContent.Turn(R.drawable.ic_forward, RideText.isLeft(nav), number, unit, nav.road, eta)
            }
        }
    }
}

/** The console test turn: right, 350 m, "PILLION TEST" on Type 1. */
fun mirrorTest(context: Context, withRoad: Boolean): MirrorContent.Turn {
    val (number, unit) = splitUnit(context.getString(R.string.test_distance))
    return MirrorContent.Turn(R.drawable.ic_forward, false, number, unit, if (withRoad) context.getString(R.string.test_road) else null, null)
}

fun mirrorReady(context: Context) =
    MirrorContent.Ready(context.getString(R.string.mirror_ready), context.getString(R.string.mirror_ready_line))

/** "350 m" → "350" + "m"; "1.2 km" → "1.2" + "km". */
internal fun splitUnit(distance: String): Pair<String, String?> {
    val i = distance.lastIndexOf(' ')
    return if (i <= 0) distance to null else distance.substring(0, i) to distance.substring(i + 1)
}
