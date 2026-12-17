package app.pillion.ride.system

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import app.pillion.ride.BuildConfig
import java.io.File
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors

/**
 * Dev builds only: one readable file per app start with what the bike and Google Maps said, for
 * adding a console nobody has tested (Xpulse 200 4V). Goes to Downloads/Pillion/logs, so the Console
 * lab lists it under "Saved logs" and can share it. Never leaves the phone by itself.
 *
 * Frames repeat every 800 ms, so a repeated line is counted, not written again.
 */
object RideLog {
    private const val FOLDER = "Pillion/logs" // same as the Console lab's
    private const val MAX_LINES = 20_000

    private val writer = Executors.newSingleThreadExecutor()
    private val time = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")

    // Touched only on [writer]'s thread.
    private var uri: Uri? = null
    private var file: File? = null
    private var opened = false
    private var lines = 0
    private val last = HashMap<String, String>()
    private val repeats = HashMap<String, Int>()

    fun line(context: Context, source: String, text: String) {
        if (!BuildConfig.DEV) return
        val app = context.applicationContext
        val at = LocalTime.now()
        writer.execute { runCatching { write(app, source, text.replace('\n', ' '), at) } }
    }

    private fun write(context: Context, source: String, text: String, at: LocalTime) {
        if (lines >= MAX_LINES) return
        // Frames out and bytes in repeat independently of each other.
        val key = source + text.take(1).takeIf { it == "→" || it == "←" }.orEmpty()
        if (last[key] == text) {
            repeats[key] = (repeats[key] ?: 0) + 1
            return
        }
        val stamp = at.format(time)
        val out = StringBuilder()
        repeats.remove(key)?.let { out.append("$stamp  $source  (the line above it, $it more times)\n") }
        last[key] = text
        out.append("$stamp  $source  $text\n")
        append(context, out.toString())
        lines++
    }

    private fun append(context: Context, text: String) {
        if (!opened) {
            opened = true
            open(context)
            append(context, header())
        }
        uri?.let { u -> context.contentResolver.openOutputStream(u, "wa")?.use { it.write(text.toByteArray()) } }
        file?.appendText(text)
    }

    private fun open(context: Context) {
        val name = "ride-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss")) + ".log"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, "text/x-log")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER)
            }
            uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        } else {
            file = context.getExternalFilesDir("logs")?.let { File(it, name) }
        }
    }

    private fun header() =
        "# Pillion ${BuildConfig.VERSION_NAME} · ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}\n" +
            "# Has the bike's Bluetooth address, names of nearby Bluetooth devices, streets of your route and maybe caller names. Check before sharing.\n"
}
