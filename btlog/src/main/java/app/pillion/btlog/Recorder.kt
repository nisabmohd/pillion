package app.pillion.btlog

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.provider.DocumentsContract
import java.io.Writer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArraySet

/**
 * One recording at a time. Every line goes to the screen (last [SCREEN_LINES]) and, while
 * recording, straight into the file (flushed every second, so a crash loses at most a second).
 * UI-free on purpose: this file and [BikeTap] can move into Pillion later as they are.
 */
object Recorder {
    data class Saved(val name: String, val uri: Uri, val chars: Long)

    private const val SCREEN_LINES = 300
    private const val FLUSH_MS = 1_000L

    private val lock = Any()
    private val screen = ArrayDeque<String>()
    private val time = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    private val listeners = CopyOnWriteArraySet<() -> Unit>()

    private var out: Writer? = null
    private var uri: Uri? = null
    private var name: String? = null
    private var lastFlush = 0L
    private var chars = 0L

    @Volatile var recording = false
        private set
    @Volatile var lines = 0L
        private set
    @Volatile var startedAt = 0L
        private set
    @Volatile var lastSaved: Saved? = null
        private set

    /** Creates [fileName] in the picked folder and starts writing. False if the folder refused. */
    fun open(context: Context, tree: Uri, fileName: String, header: String): Boolean = synchronized(lock) {
        if (recording) return true
        val doc = runCatching {
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            DocumentsContract.createDocument(context.contentResolver, parent, "text/plain", fileName)
        }.getOrNull() ?: return false
        val stream = context.contentResolver.openOutputStream(doc, "w") ?: return false
        out = stream.bufferedWriter()
        uri = doc
        name = fileName
        chars = 0
        lines = 0
        startedAt = SystemClock.elapsedRealtime()
        lastFlush = startedAt
        recording = true
        lastSaved = null
        screen.clear()
        write(header.trimEnd() + "\n\n")
        notifyListeners()
        true
    }

    fun log(tag: String, message: String) {
        synchronized(lock) {
            val line = "${time.format(Date())} [$tag] $message"
            screen.addLast(line)
            while (screen.size > SCREEN_LINES) screen.removeFirst()
            if (recording) {
                write(line + "\n")
                lines++
                val now = SystemClock.elapsedRealtime()
                if (now - lastFlush >= FLUSH_MS) {
                    runCatching { out?.flush() }
                    lastFlush = now
                }
            }
        }
        notifyListeners()
    }

    fun close(): Saved? {
        val saved = synchronized(lock) {
            if (!recording) return null
            write("\n-- stopped, $lines lines --\n")
            runCatching { out?.flush(); out?.close() }
            recording = false
            out = null
            val s = Saved(name!!, uri!!, chars)
            lastSaved = s
            s
        }
        notifyListeners()
        return saved
    }

    fun screenText(): String = synchronized(lock) { screen.joinToString("\n") }

    fun addListener(l: () -> Unit) = listeners.add(l)
    fun removeListener(l: () -> Unit) = listeners.remove(l)

    private fun write(s: String) {
        runCatching { out?.write(s) }
        chars += s.length
    }

    private fun notifyListeners() = listeners.forEach { it() }
}

internal fun ByteArray.hex(): String = joinToString(" ") { "%02X".format(it) }

/** Printable ASCII, dots for the rest: console frames are mostly text ("\n1u001.5k…"). */
internal fun ByteArray.ascii(): String =
    String(CharArray(size) { i -> (this[i].toInt() and 0xFF).let { if (it in 0x20..0x7E) it.toChar() else '.' } })
