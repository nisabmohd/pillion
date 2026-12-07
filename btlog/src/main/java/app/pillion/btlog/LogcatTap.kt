package app.pillion.btlog

import kotlin.concurrent.thread

/**
 * The phone's system log (logcat). Without READ_LOGS Android only gives this app's own lines;
 * with it (adb pm grant) you also get the Bluetooth stack and other bike apps. That is the only
 * way to see what another app does: an app can't sniff another app's Bluetooth.
 *
 * Starts with everything still in the log buffer (the minutes before Start), then follows live.
 * [keep] filters lines (null = everything).
 */
internal class LogcatTap(private val keep: LineFilter?) {
    @Volatile private var process: Process? = null
    @Volatile private var stopped = false

    fun start() {
        thread(name = "logcat", isDaemon = true) {
            runCatching {
                // "uid" adds the app id column (3rd field): numbers for apps, names like "bluetooth" for system.
                val p = ProcessBuilder("logcat", "-v", "threadtime", "-v", "uid").redirectErrorStream(true).start()
                process = p
                if (stopped) p.destroy()
                p.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { if (keep == null || keep.keep(it)) Recorder.log("sys", it) }
                }
            }.onFailure { if (!stopped) Recorder.log("sys", "system log stopped: ${it.message}") }
        }
    }

    fun stop() {
        stopped = true
        process?.destroy()
        process = null
    }
}

/**
 * Keeps the Bluetooth stack, the picked apps (by uid), and any line that talks about Bluetooth.
 * A full system log is ~250 MB an hour on a busy phone; this is a few MB.
 */
internal class LineFilter(private val uids: Set<String>, private val packages: Set<String>) {
    fun keep(line: String): Boolean {
        if (line.startsWith("-")) return true // "--------- beginning of main"
        val uid = uidOf(line)
        if (uid != null && (uid in SYSTEM_BT || uid in uids)) return true
        val lower = line.lowercase()
        if (WORDS.any { it in lower }) return true
        return packages.any { it in line } // e.g. ActivityManager starting or killing a picked app
    }

    /** "12-07 02:02:57.203 radio  1092  1092 I Telephony: …" → "radio". */
    private fun uidOf(line: String): String? {
        var i = 0
        var field = 0
        val n = line.length
        while (i < n) {
            while (i < n && line[i] == ' ') i++
            val start = i
            while (i < n && line[i] != ' ') i++
            if (field == 2) return line.substring(start, i)
            field++
        }
        return null
    }

    private companion object {
        val SYSTEM_BT = setOf("bluetooth", "1002")
        val WORDS = listOf("bluetooth", "gatt", "btif", "bt_", "bta_", "btm_", "hci", "l2c", " ble", "ble ", "le_conn")
    }
}
