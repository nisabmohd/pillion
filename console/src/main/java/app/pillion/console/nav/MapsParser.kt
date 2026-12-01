package app.pillion.console.nav

import app.pillion.console.protocol.Maneuver
import java.time.LocalTime
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Google Maps' navigation notification text → [NavState] (docs/NAV_PARSING.md). English only.
 *
 * Maps moves its text between title, text, sub text and big text from version to version, so
 * this doesn't trust any one field. It looks at every field:
 * - the field with a clock time ("14:32", "2:32 PM") is the trip summary: ETA, distance and time left;
 * - the first distance in any other field is the distance to the turn;
 * - the instruction words pick the maneuver; anything after "then" is the next step and is ignored;
 * - the road is what follows "onto" / "on" / "toward", or a field that's only a name.
 *
 * Built from the formats we know; add every real sample to MapsParserTest (open TODO).
 */
object MapsParser {

    /** Returns null when the text doesn't look like a turn (e.g. "Google Maps is running"). */
    fun parse(fields: List<String?>): NavState? {
        val all = fields.mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }.distinct()
        if (all.isEmpty()) return null
        val joined = all.joinToString(" · ").lowercase(Locale.ROOT)

        if (REROUTING.containsMatchIn(joined)) return NavState(Maneuver.REROUTING, instruction = all.first())

        val summary = all.firstOrNull { CLOCK.containsMatchIn(it) && !hasTurnWords(it) }
        val steps = all.filter { it != summary }
        val eta = summary?.let(::clock)
        val remainingM = summary?.let { distances(it).firstOrNull() }
        val remainingMin = summary?.let(::minutes)

        // The step text without the "then …" preview of the step after it.
        val step = steps.joinToString(" · ") { it.split(THEN, limit = 2).first() }
        val stepLower = step.lowercase(Locale.ROOT)

        val distance = distances(step).firstOrNull()
        // "You have arrived" ends the trip; "Destination will be on the right · 200 m" is still a turn.
        if (ARRIVED.containsMatchIn(stepLower) && (distance == null || distance < ARRIVED_WITHIN_M)) {
            return NavState(Maneuver.ARRIVED, eta = eta, remainingM = 0, instruction = steps.firstOrNull().orEmpty())
        }
        val (maneuver, exit) = maneuver(stepLower)
        if (distance == null && maneuver == Maneuver.STRAIGHT && !CONTINUE.containsMatchIn(stepLower)) {
            return null // no distance and no turn words: not a navigation notification
        }
        return NavState(
            maneuver = maneuver,
            distanceM = distance ?: 0,
            road = road(steps),
            eta = eta,
            remainingM = remainingM,
            remainingMin = remainingMin,
            roundaboutExit = exit,
            instruction = instructionLine(steps),
        )
    }

    // ---------------------------------------------------------------- maneuver

    /** First match wins, in the order of docs/NAV_PARSING.md. */
    fun maneuver(text: String): Pair<Maneuver, Int> {
        val t = text.lowercase(Locale.ROOT)
        fun has(vararg words: String) = words.any { t.contains(it) }
        val left = Regex("\\bleft\\b").containsMatchIn(t)
        val right = Regex("\\bright\\b").containsMatchIn(t)
        return when {
            has("roundabout", "rotary", "traffic circle") -> Maneuver.ROUNDABOUT to exitNumber(t)
            has("u-turn", "u turn", "uturn") -> Maneuver.UTURN to 0
            has("sharp left") -> Maneuver.SHARP_LEFT to 0
            has("sharp right") -> Maneuver.SHARP_RIGHT to 0
            has("slight left", "slightly left", "bear left") -> Maneuver.SLIGHT_LEFT to 0
            has("slight right", "slightly right", "bear right") -> Maneuver.SLIGHT_RIGHT to 0
            has("keep left") || (has("fork") && left) -> Maneuver.KEEP_LEFT to 0
            has("keep right") || (has("fork") && right) -> Maneuver.KEEP_RIGHT to 0
            has("ramp", "exit") -> (if (right && !left) Maneuver.RAMP_RIGHT else Maneuver.RAMP_LEFT) to 0
            has("merge") -> Maneuver.MERGE to 0
            has("turn left") || t.startsWith("left") -> Maneuver.LEFT to 0
            has("turn right") || t.startsWith("right") -> Maneuver.RIGHT to 0
            has("ferry") -> Maneuver.FERRY to 0
            left && !right -> Maneuver.LEFT to 0
            right && !left -> Maneuver.RIGHT to 0
            else -> Maneuver.STRAIGHT to 0
        }
    }

    private fun exitNumber(t: String): Int {
        Regex("(\\d)(st|nd|rd|th) exit").find(t)?.let { return it.groupValues[1].toInt() }
        ORDINALS.forEachIndexed { i, word -> if (t.contains("$word exit")) return i + 1 }
        return 0
    }

    // ---------------------------------------------------------------- numbers

    /** Every distance in [text], in metres, in order. "350 m", "1.5 km", "0,8 km", "500 ft", "1.2 mi". */
    fun distances(text: String): List<Int> = DISTANCE.findAll(text).map { m ->
        val n = m.groupValues[1].replace(',', '.').toDouble()
        val metres = when (m.groupValues[2].lowercase(Locale.ROOT)) {
            "km" -> n * 1000
            "mi" -> n * 1609.344
            "ft" -> n * 0.3048
            "yd" -> n * 0.9144
            else -> n
        }
        metres.roundToInt()
    }.toList()

    /** "14:32", "2:32 PM", "2:32 pm" → time. */
    fun clock(text: String): LocalTime? {
        val m = CLOCK.find(text) ?: return null
        var h = m.groupValues[1].toInt()
        val min = m.groupValues[2].toInt()
        when (m.groupValues[3].lowercase(Locale.ROOT).replace(".", "")) {
            "pm" -> if (h < 12) h += 12
            "am" -> if (h == 12) h = 0
        }
        return if (h in 0..23 && min in 0..59) LocalTime.of(h, min) else null
    }

    /** "54 min", "1 hr 20 min", "1 h 5 min" → minutes. */
    fun minutes(text: String): Int? {
        val t = text.lowercase(Locale.ROOT)
        val h = Regex("(\\d+)\\s*(h|hr|hrs|hour|hours)\\b").find(t)?.groupValues?.get(1)?.toInt()
        val m = Regex("(\\d+)\\s*(min|mins|minute|minutes)\\b").find(t)?.groupValues?.get(1)?.toInt()
        if (h == null && m == null) return null
        return (h ?: 0) * 60 + (m ?: 0)
    }

    // ---------------------------------------------------------------- road and text

    private fun road(steps: List<String>): String? {
        for (s in steps) {
            val first = s.split(THEN, limit = 2).first()
            ROAD_AFTER.find(first)?.let { return it.groupValues[2].trim().trimEnd('.', ',').ifEmpty { null } }
        }
        // A field that's only a name (no distance, no turn words): Maps often puts the road there.
        return steps.firstOrNull { s ->
            distances(s).isEmpty() && !looksLikeInstruction(s) && !CLOCK.containsMatchIn(s) && s.length <= 60
        }
    }

    private fun instructionLine(steps: List<String>): String =
        steps.joinToString(" · ") { it.split(THEN, limit = 2).first().trim().trimEnd('·', ' ') }
            .take(80)

    private fun hasTurnWords(s: String): Boolean {
        val t = s.lowercase(Locale.ROOT)
        return TURN_WORDS.any { t.contains(it) }
    }

    private fun looksLikeInstruction(s: String): Boolean {
        val t = s.lowercase(Locale.ROOT)
        return INSTRUCTION_WORDS.any { t.contains(it) }
    }

    private val DISTANCE = Regex("(\\d+(?:[.,]\\d+)?)\\s*(km|mi|ft|yd|m)\\b", RegexOption.IGNORE_CASE)
    private val CLOCK = Regex("\\b(\\d{1,2})[:.](\\d{2})\\s*([ap]\\.?m\\.?)?(?![\\d])", RegexOption.IGNORE_CASE)
    private val THEN = Regex("\\bthen\\b", RegexOption.IGNORE_CASE)
    private val REROUTING = Regex("\\b(rerouting|recalculating|finding a new route)\\b")
    private val ARRIVED = Regex("\\b(you have arrived|you've arrived|arrived|arrive at|arriving|your destination|destination will be|destination is)\\b")
    private val CONTINUE = Regex("\\b(continue|head|straight|stay on)\\b")
    private val ROAD_AFTER = Regex("\\b(onto|on to|on|toward|towards|into)\\s+(.+)$", RegexOption.IGNORE_CASE)
    private val ORDINALS = listOf("first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth", "ninth")
    private const val ARRIVED_WITHIN_M = 30
    private val TURN_WORDS = listOf(
        "turn", "left", "right", "u-turn", "roundabout", "rotary", "merge", "ramp", "keep", "fork", "continue",
        "head ", "straight", "ferry", "slight", "sharp",
    )
    private val INSTRUCTION_WORDS = listOf(
        "turn", "left", "right", "u-turn", "roundabout", "rotary", "merge", "exit", "ramp", "keep", "fork",
        "continue", "head", "straight", "ferry", "arriv", "destination", "reroute", "recalculat", "slight", "sharp",
    )
}
