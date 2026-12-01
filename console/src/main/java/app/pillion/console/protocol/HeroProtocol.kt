package app.pillion.console.protocol

import java.nio.charset.Charset
import java.text.Normalizer
import java.time.LocalTime
import java.util.Locale

/**
 * Frames for the Hero console, written from protocol/packets.md (our own code, no Hero code).
 * Pure Kotlin: no Android types, so every frame is unit-tested on the JVM.
 *
 * Every frame is ASCII: '\n' + type char + fixed-width fields + '\n'. Numbers zero-padded, text
 * padded with '~'. One frame = one GATT write, at most [MAX_FRAME] bytes.
 */
object HeroProtocol {
    const val MAX_FRAME = 62 // MTU 65 - 3
    const val NEAR_THRESHOLD_M = 200

    private val CP1252: Charset = Charset.forName("windows-1252")
    private const val PAD = '~'
    private const val TEXT_WIDTH = 18
    private const val NAME_MAX = 17
    private const val RIDER_MAX = 15
    private const val MUSIC_WIDTH = 20
    private const val NO_DISTANCE = "~~~~~~"

    // ---------------------------------------------------------------- navigation

    /**
     * Type-1 navigation frame. Short form (19 B) on simple consoles, long form (~50 B) on rich.
     * Resend the latest frame every 800 ms while navigating.
     *
     * @param eta arrival time, or null if unknown (sent as 00:00 AM)
     * @param roundaboutExit 1..9 for roundabouts, 0 otherwise
     * @param remainingM trip distance left (long form only), null before the first fix
     */
    fun nav(
        maneuver: Maneuver,
        distanceM: Int,
        flavor: Flavor = Flavor.NAVIGATION,
        eta: LocalTime? = null,
        roundaboutExit: Int = 0,
        remainingM: Int? = null,
        road: String? = null,
        gpsLost: Boolean = false,
    ): ByteArray {
        val ended = maneuver == Maneuver.ARRIVED || maneuver == Maneuver.CANCELLED
        val near = maneuver.hasNearForm && distanceM in 0 until NEAR_THRESHOLD_M
        val rich = flavor.isRich
        val time = if (maneuver == Maneuver.CANCELLED) null else eta
        val hh = time?.let { twoDigits(if (it.hour % 12 == 0) 12 else it.hour % 12) } ?: "00"
        val ap = if (time != null && time.hour >= 12) 'P' else 'A'
        val mm = time?.let { twoDigits(it.minute) } ?: "00"

        val sb = StringBuilder()
            .append('1')
            .append(if (near) maneuver.letter.lowercaseChar() else maneuver.letter)
            .append(if (ended) "000001" else distance(distanceM))
            .append(hh)
            .append(if (rich) ap.lowercaseChar() else ap)
            .append(mm)
            .append(if (rich) 'm' else 'M')
            .append(twoDigits(if (maneuver == Maneuver.ROUNDABOUT) roundaboutExit.coerceIn(0, 9) else 0))
            .append(if (gpsLost) '1' else '0')
        if (rich) {
            val left = when {
                maneuver == Maneuver.ARRIVED -> "000001"
                remainingM == null -> NO_DISTANCE
                else -> distance(remainingM)
            }
            val street = if (maneuver == Maneuver.ARRIVED) "" else asciiText(road)
            sb.append(left)
                .append("~~~~") // remaining time: not used
                .append(PAD) // next-next direction: not used
                .append("04") // second roundabout: constant
                .append(roadField(street))
        }
        return frame(sb.toString(), CP1252)
    }

    /** 5 chars + unit: metres `00350` + '1', km `001.5` + 'k' under 10 km, whole km above. */
    fun distance(meters: Int): String {
        val m = meters.coerceAtLeast(0)
        return when {
            m < 1000 -> String.format(Locale.US, "%05d", m) + "1"
            m < 10_000 -> String.format(Locale.US, "%05.1f", m / 1000.0) + "k"
            else -> String.format(Locale.US, "%05d", (m / 1000).coerceAtMost(99_999)) + "k"
        }
    }

    /** Hero's overflow quirk: up to 18 padded; longer names are cut to 18 and get one extra '~'. */
    private fun roadField(s: String): String =
        if (s.length > TEXT_WIDTH) s.take(TEXT_WIDTH) + PAD else pad(s, TEXT_WIDTH)

    // ---------------------------------------------------------------- calls

    /** Incoming call. Simple consoles: type 2. Rich: type-7 ringing. Repeat every 1 s. */
    fun incomingCall(name: String?, number: String?, flavor: Flavor = Flavor.NAVIGATION): ByteArray {
        val who = asciiName(name).ifEmpty { number.orEmpty().filter(Char::isDigit) }.take(NAME_MAX)
        return if (flavor.isRich) callScreen(who, CallState.RINGING) else frame("2$who")
    }

    enum class CallState(val code: Char) { IDLE('0'), RINGING('1'), ACTIVE('2'), OUTGOING('4') }

    /** Type-7 call screen (rich consoles). [seconds] is the call timer while active/outgoing. */
    fun callScreen(who: String, state: CallState, seconds: Int? = null, volumePercent: Int? = null): ByteArray {
        val name = asciiName(who).take(NAME_MAX)
        val line1 = if (state == CallState.IDLE) pad("", TEXT_WIDTH) else pad(name, TEXT_WIDTH)
        val talking = state == CallState.ACTIVE || state == CallState.OUTGOING
        val line2 = if (talking) line1 else pad("", TEXT_WIDTH)
        val timer = if (talking && seconds != null) {
            val s = seconds.coerceIn(0, 9 * 3600 + 3599)
            "0" + (s / 3600) + twoDigits((s % 3600) / 60) + twoDigits(s % 60)
        } else NO_DISTANCE
        val volume = if (state == CallState.ACTIVE && volumePercent != null) volumeLetter(volumePercent) else 'd'
        return frame("7$line1${state.code}${line2}0$timer$volume")
    }

    fun missedCalls(count: Int): ByteArray = frame("5" + twoDigits(count.coerceIn(0, 99)))

    // ---------------------------------------------------------------- alerts

    fun smsCount(count: Int): ByteArray = frame("60" + count.coerceAtLeast(0))

    /**
     * Phone battery. NAVIGATION consoles only get low ('0') / normal ('3') (open question 12).
     * Others get level 0–4, signal 0–4 and the rider's name.
     */
    fun battery(percent: Int, flavor: Flavor, signal: Int = 0, rider: String? = null): ByteArray =
        when (flavor) {
            Flavor.NAVIGATION -> frame("3" + if (percent <= 20) '0' else '3')
            Flavor.COMMON_FEATURES ->
                frame("3${batteryLevel(percent)}${signal.coerceIn(0, 4)}${asciiName(rider).take(RIDER_MAX)}")
            Flavor.MUSIC ->
                frame("3${batteryLevel(percent)}${signal.coerceIn(0, 4)}${pad(asciiName(rider).take(RIDER_MAX), TEXT_WIDTH)}")
        }

    /** 0–20 % → 0, 21–39 → 1, 40–59 → 2, 60–79 → 3, ≥ 80 → 4. */
    fun batteryLevel(percent: Int): Int = when {
        percent <= 20 -> 0
        percent < 40 -> 1
        percent < 60 -> 2
        percent < 80 -> 3
        else -> 4
    }

    /** Volume percent → console letter 'd'..'n' (protocol/music.md). */
    fun volumeLetter(percent: Int): Char = when (percent) {
        in 6..10 -> 'e'; in 11..15 -> 'f'; in 16..40 -> 'g'; in 41..50 -> 'h'
        in 51..60 -> 'i'; in 61..70 -> 'j'; in 71..80 -> 'k'; in 81..90 -> 'l'
        in 91..95 -> 'm'; in 96..100 -> 'n'; else -> 'd'
    }

    // ---------------------------------------------------------------- music (rich only)

    /**
     * Type-9 music frame. [progress] 0..100 goes out as a raw byte (open question 11); 10 is
     * bumped to 11 so it can never look like a '\n' frame end. Null progress → 'd'.
     */
    fun music(
        song: String?,
        artist: String?,
        playing: Boolean,
        progress: Int?,
        volumePercent: Int,
        sessionEnded: Boolean = false,
    ): ByteArray {
        val s = pad(asciiText(song).ifEmpty { "Unknown" }.take(MUSIC_WIDTH), MUSIC_WIDTH)
        val a = pad(asciiText(artist).ifEmpty { "Unknown" }.take(MUSIC_WIDTH), MUSIC_WIDTH)
        val head = "\n9$s$a${if (sessionEnded) "01" else "00"}${if (playing) '0' else '1'}"
            .toByteArray(Charsets.US_ASCII)
        val p = progress?.coerceIn(0, 100)?.let { if (it == 0x0A) 0x0B else it } ?: 'd'.code
        return head + byteArrayOf(p.toByte(), volumeLetter(volumePercent).code.toByte(), 0x0A)
    }

    // ---------------------------------------------------------------- console → phone

    /** Decode a TX-data notification. Only byte[2] is known to matter (open question 3). */
    fun parseConsoleEvent(bytes: ByteArray): ConsoleEvent {
        if (bytes.size < 3) return ConsoleEvent.Unknown(bytes)
        return when (bytes[2].toInt() and 0xFF) {
            0x0A -> ConsoleEvent.AnswerCall
            0x0F -> ConsoleEvent.EndCall
            0x35 -> ConsoleEvent.Ready
            0x23 -> ConsoleEvent.PlayPause
            0x28 -> ConsoleEvent.NextTrack
            0x2D -> ConsoleEvent.PrevTrack
            0x41 -> ConsoleEvent.MediaVolumeUp
            0x46 -> ConsoleEvent.MediaVolumeDown
            0x37 -> ConsoleEvent.CallVolumeUp
            0x3C -> ConsoleEvent.CallVolumeDown
            0x32 -> ConsoleEvent.MuteToggle
            else -> ConsoleEvent.Unknown(bytes)
        }
    }

    // ---------------------------------------------------------------- helpers

    fun hex(bytes: ByteArray): String = bytes.joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }

    private fun frame(body: String, charset: Charset = Charsets.US_ASCII): ByteArray =
        ("\n" + body + "\n").toByteArray(charset).also { check(it.size <= MAX_FRAME) { "frame ${it.size} B" } }

    private fun pad(s: String, width: Int): String = s.take(width).padEnd(width, PAD)

    private fun twoDigits(n: Int): String = String.format(Locale.US, "%02d", n)

    /** Drop accents (é → e), then keep only what the console can draw. */
    private fun latin(s: String?): String =
        Normalizer.normalize(s ?: "", Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    private fun asciiName(s: String?): String =
        latin(s).replace(Regex("[^A-Za-z0-9 ]"), "").replace(Regex(" +"), " ").trim()

    private fun asciiText(s: String?): String =
        latin(s).replace(Regex("[^A-Za-z0-9 +\\-._]"), "").replace(Regex(" +"), " ").trim()
}

sealed interface ConsoleEvent {
    data object AnswerCall : ConsoleEvent
    data object EndCall : ConsoleEvent
    data object Ready : ConsoleEvent
    data object PlayPause : ConsoleEvent
    data object NextTrack : ConsoleEvent
    data object PrevTrack : ConsoleEvent
    data object MediaVolumeUp : ConsoleEvent
    data object MediaVolumeDown : ConsoleEvent
    data object CallVolumeUp : ConsoleEvent
    data object CallVolumeDown : ConsoleEvent
    data object MuteToggle : ConsoleEvent
    class Unknown(val raw: ByteArray) : ConsoleEvent {
        override fun toString() = "Unknown(${HeroProtocol.hex(raw)})"
    }
}
