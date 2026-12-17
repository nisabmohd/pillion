package app.pillion.ride.nav

import android.content.Context
import app.pillion.console.nav.NavState
import app.pillion.ride.BuildConfig
import app.pillion.ride.system.RideLog
import java.io.File
import java.time.LocalTime

/**
 * Debug builds only: every Google Maps navigation notification's text, one line each, with what
 * the parser made of it. Copy it off the phone after a ride:
 *   adb pull /sdcard/Android/data/app.pillion.ride/files/maps-log.txt
 * Each new line becomes a MapsParserTest case (docs/NAV_PARSING.md › Unit tests).
 */
object MapsLog {
    private const val MAX_BYTES = 2L * 1024 * 1024
    private var last = ""

    fun write(context: Context, fields: List<String?>, parsed: NavState?) {
        if (!BuildConfig.DEV) return
        val texts = fields.joinToString(" | ") { it.orEmpty().replace('\n', ' ') }
        if (texts == last) return
        last = texts
        RideLog.line(context, "maps", "$texts  =>  $parsed")
        val dir = context.getExternalFilesDir(null) ?: return
        val file = File(dir, "maps-log.txt")
        if (file.length() > MAX_BYTES) file.delete()
        runCatching { file.appendText("${LocalTime.now().withNano(0)}  $texts  =>  $parsed\n") }
    }
}
