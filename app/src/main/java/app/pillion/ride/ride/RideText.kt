package app.pillion.ride.ride

import android.content.Context
import app.pillion.console.nav.NavState
import app.pillion.console.protocol.Maneuver
import app.pillion.ride.R
import app.pillion.ride.data.Units
import java.util.Locale
import kotlin.math.roundToInt

/** How a turn and a distance read in the app (docs/COPY.md › Numbers: "350 m", "1.2 km"). */
object RideText {

    fun distance(context: Context, meters: Int, units: Units): String = when (units) {
        Units.KM -> if (meters < 1000) {
            context.getString(R.string.dist_m, meters)
        } else {
            context.getString(R.string.dist_km, oneDecimal(meters / 1000.0))
        }
        Units.MI -> {
            val miles = meters / 1609.344
            if (miles < 0.1) context.getString(R.string.dist_ft, (meters * 3.28084).roundToInt()) else context.getString(R.string.dist_mi, oneDecimal(miles))
        }
    }

    /** "Right in 350 m" (no road). */
    fun turnShort(context: Context, nav: NavState, units: Units): String = when {
        nav.maneuver == Maneuver.REROUTING || nav.maneuver == Maneuver.ARRIVED || nav.maneuver == Maneuver.CANCELLED -> maneuver(context, nav)
        noDistance(nav) -> nav.instruction
        else -> context.getString(R.string.turn_in, maneuver(context, nav), distance(context, nav.distanceM, units))
    }

    /** Maps' first line ("Head toward St Anthony Rd") has no distance: show its own words, not "in 0 m". */
    private fun noDistance(nav: NavState) = nav.distanceM <= 0 && nav.instruction.isNotBlank()

    /** "Linking Rd · arrive 14:32", either part may be missing. */
    fun roadAndEta(context: Context, nav: NavState): String? {
        val eta = nav.eta?.let { context.getString(R.string.arrive_at, clock(context, it)) }
        return listOfNotNull(nav.road?.takeIf { it.isNotBlank() }, eta).joinToString(" · ").ifEmpty { null }
    }

    /** 14:32 or 2:32 PM, as the phone is set. */
    fun clock(context: Context, time: java.time.LocalTime): String {
        val pattern = if (android.text.format.DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
        return time.format(java.time.format.DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
    }

    /** "82 km · 1h 52m" */
    fun rideDoneLine(context: Context, km: Double, minutes: Int, units: Units): String =
        context.getString(R.string.ride_done_line, distance(context, (km * 1000).roundToInt(), units), duration(context, minutes))

    private fun duration(context: Context, minutes: Int): String =
        if (minutes >= 60) context.getString(R.string.time_h_m, minutes / 60, minutes % 60) else context.getString(R.string.time_m, minutes)

    /** "Right in 350 m · Linking Rd" */
    fun turn(context: Context, nav: NavState, units: Units): String {
        if (noDistance(nav) && nav.maneuver != Maneuver.ARRIVED && nav.maneuver != Maneuver.REROUTING) return nav.instruction
        val what = maneuver(context, nav)
        val base = when (nav.maneuver) {
            Maneuver.REROUTING, Maneuver.ARRIVED, Maneuver.CANCELLED -> what
            else -> context.getString(R.string.turn_in, what, distance(context, nav.distanceM, units))
        }
        return if (nav.road.isNullOrBlank()) base else context.getString(R.string.turn_on_road, base, nav.road)
    }

    fun maneuver(context: Context, nav: NavState): String = when (nav.maneuver) {
        Maneuver.LEFT -> context.getString(R.string.m_left)
        Maneuver.RIGHT -> context.getString(R.string.m_right)
        Maneuver.SLIGHT_LEFT -> context.getString(R.string.m_slight_left)
        Maneuver.SLIGHT_RIGHT -> context.getString(R.string.m_slight_right)
        Maneuver.SHARP_LEFT -> context.getString(R.string.m_sharp_left)
        Maneuver.SHARP_RIGHT -> context.getString(R.string.m_sharp_right)
        Maneuver.KEEP_LEFT -> context.getString(R.string.m_keep_left)
        Maneuver.KEEP_RIGHT -> context.getString(R.string.m_keep_right)
        Maneuver.STRAIGHT, Maneuver.CANCELLED -> context.getString(R.string.m_straight)
        Maneuver.UTURN -> context.getString(R.string.m_uturn)
        Maneuver.RAMP_LEFT -> context.getString(R.string.m_ramp_left)
        Maneuver.RAMP_RIGHT -> context.getString(R.string.m_ramp_right)
        Maneuver.MERGE -> context.getString(R.string.m_merge)
        Maneuver.ROUNDABOUT -> if (nav.roundaboutExit > 0) context.getString(R.string.m_roundabout_exit, nav.roundaboutExit) else context.getString(R.string.m_roundabout)
        Maneuver.FERRY -> context.getString(R.string.m_ferry)
        Maneuver.REROUTING -> context.getString(R.string.m_rerouting)
        Maneuver.ARRIVED -> context.getString(R.string.m_arrived)
    }

    /** "82 km in 1h 52m" */
    fun rideDone(context: Context, km: Double, minutes: Int, units: Units): String {
        val dist = distance(context, (km * 1000).roundToInt(), units)
        val time = if (minutes >= 60) context.getString(R.string.time_h_m, minutes / 60, minutes % 60) else context.getString(R.string.time_m, minutes)
        return context.getString(R.string.ride_done_stats, dist, time)
    }

    val isLeft: (NavState) -> Boolean = { it.maneuver in setOf(Maneuver.LEFT, Maneuver.SLIGHT_LEFT, Maneuver.SHARP_LEFT, Maneuver.KEEP_LEFT, Maneuver.RAMP_LEFT) }

    private fun oneDecimal(v: Double): String =
        if (v >= 10) v.roundToInt().toString() else String.format(Locale.getDefault(), "%.1f", v)
}
