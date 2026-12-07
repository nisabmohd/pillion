package app.pillion.ride.debug

import android.app.Application
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.pillion.console.ble.ConsoleLink
import app.pillion.console.ble.ConsoleScanner
import app.pillion.console.protocol.ConsoleEvent
import app.pillion.console.protocol.Flavor
import app.pillion.console.protocol.HeroProtocol
import app.pillion.console.protocol.Maneuver
import app.pillion.ride.BuildConfig
import app.pillion.ride.container
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Console lab (43, dev build only). Its own [ConsoleLink] to the saved bike (Pillion's own link is
 * released while the lab is open: Ride.heldByLab), every frame through the real [HeroProtocol] encoders and GattQueue.
 */
class DebugViewModel(app: Application) : AndroidViewModel(app) {

    val link = ConsoleLink(app)
    private val scanner = ConsoleScanner(app)
    private val settings = app.container.settings

    val flavor = MutableStateFlow(settings.state.value.flavor)

    // Navigation
    val maneuver = MutableStateFlow(Maneuver.RIGHT)
    val distance = MutableStateFlow(350)
    val exit = MutableStateFlow(2)
    val road = MutableStateFlow("Linking Rd")
    val arrive = MutableStateFlow(LocalTime.now().plusMinutes(12).withSecond(0).withNano(0).toString())
    val repeating = MutableStateFlow(false)

    // Calls, SMS, battery, music
    val caller = MutableStateFlow("Rahul")
    val missed = MutableStateFlow(2)
    val ringing = MutableStateFlow(false)
    val sms = MutableStateFlow(3)
    val batteryLevel = MutableStateFlow(3)
    val song = MutableStateFlow("Kesariya")
    val album = MutableStateFlow("Brahmastra")
    val volume = MutableStateFlow(8)
    val playing = MutableStateFlow(true)

    // Log
    val record = MutableStateFlow(true)
    private val _log = MutableStateFlow<List<String>>(emptyList())
    val log: StateFlow<List<String>> = _log
    val saved = MutableStateFlow<List<LogFile>>(emptyList())

    data class LogFile(val name: String, val size: Long, val modified: Long, val uri: Uri?, val file: File?)

    private var navJob: Job? = null
    private var callJob: Job? = null
    private val fileLines = mutableListOf<String>()
    private var recordFile: LogFile? = null

    init {
        viewModelScope.launch { link.trace.collect { addLog(it) } }
        viewModelScope.launch {
            link.events.collect { e ->
                if (ringing.value && (e == ConsoleEvent.AnswerCall || e == ConsoleEvent.EndCall)) stopRing()
            }
        }
        connect()
        refreshSaved()
    }

    // ---------------------------------------------------------------- connection

    val bikeName get() = settings.state.value.bike?.name

    fun connect() {
        val bike = settings.state.value.bike ?: return addLog("No bike saved. Pair one in Pillion first.")
        if (bike.address == app.pillion.ride.ride.Ride.FAKE_ADDRESS) return addLog("Fake bike: nothing to connect to", toFile = false)
        val device = scanner.device(bike.address) ?: return addLog("Bluetooth is off")
        link.connect(device)
    }

    fun disconnect() {
        stopNav()
        stopRing()
        link.disconnect()
    }

    // ---------------------------------------------------------------- navigation

    private fun navFrame(): ByteArray {
        val eta = runCatching { LocalTime.parse(arrive.value.trim()) }.getOrNull()
        return HeroProtocol.nav(
            maneuver = maneuver.value,
            distanceM = distance.value,
            flavor = flavor.value,
            eta = eta,
            roundaboutExit = if (maneuver.value == Maneuver.ROUNDABOUT) exit.value else 0,
            remainingM = distance.value + REMAINING_EXTRA_M,
            road = road.value.takeIf { flavor.value.isRich },
        )
    }

    fun sendOnce() {
        stopNav()
        send(navFrame(), "nav")
    }

    fun toggleRepeat() {
        if (repeating.value) return stopNav()
        repeating.value = true
        navJob = viewModelScope.launch {
            while (isActive) {
                send(navFrame(), "nav") // reads the controls every time: change them while it runs
                delay(NAV_REPEAT_MS)
            }
        }
    }

    private fun stopNav() {
        navJob?.cancel()
        repeating.value = false
    }

    // ---------------------------------------------------------------- calls, sms, battery, music

    fun ring() {
        if (ringing.value) return stopRing()
        ringing.value = true
        callJob = viewModelScope.launch {
            while (isActive) {
                send(HeroProtocol.incomingCall(caller.value, null, flavor.value))
                delay(CALL_REPEAT_MS)
            }
        }
    }

    fun inCall() {
        stopRing()
        if (!flavor.value.isRich) return addLog("In call: Full consoles only")
        send(HeroProtocol.callScreen(caller.value, HeroProtocol.CallState.ACTIVE, seconds = 0))
    }

    fun endCall() {
        stopRing()
        if (flavor.value.isRich) send(HeroProtocol.callScreen("", HeroProtocol.CallState.IDLE)) else addLog("End: nothing to send on this type")
    }

    private fun stopRing() {
        callJob?.cancel()
        ringing.value = false
    }

    fun sendMissed() = send(HeroProtocol.missedCalls(missed.value))
    fun sendSms() = send(HeroProtocol.smsCount(sms.value))
    fun sendBattery() = send(HeroProtocol.battery(BATTERY_PERCENT[batteryLevel.value], flavor.value))

    fun music(play: Boolean? = null, newTrack: Boolean = false) {
        if (play != null) playing.value = play
        send(
            HeroProtocol.music(
                song.value, album.value, playing.value, progress = if (newTrack) 0 else null,
                volumePercent = volume.value * 100 / MAX_VOLUME,
            ),
        )
    }

    private fun send(frame: ByteArray, key: String? = null) {
        if (!link.send(frame, key)) addLog("not connected, not sent")
    }

    // ---------------------------------------------------------------- log

    private fun addLog(line: String, toFile: Boolean = true) {
        val stamped = "${LocalTime.now().format(TIME)}  $line"
        _log.update { (it + stamped).takeLast(LOG_LINES) }
        if (toFile && record.value) appendToFile("${LocalDateTime.now()}  ${flavor.value}  $line")
    }

    fun clearLog() {
        _log.value = emptyList()
    }

    fun logText() = _log.value.joinToString("\n")

    private fun header() = buildString {
        appendLine("# Pillion ${BuildConfig.VERSION_NAME} · ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}")
        appendLine("# Bike: ${bikeName ?: "none"} · console type: ${flavor.value}")
        appendLine("# May contain caller names. Stays on this phone unless you share it.")
    }

    private fun appendToFile(line: String) {
        fileLines += line
        viewModelScope.launch(Dispatchers.IO) {
            synchronized(fileLines) {
                if (fileLines.isEmpty()) return@synchronized
                val text = fileLines.joinToString("\n", postfix = "\n")
                fileLines.clear()
                val target = recordFile ?: newFile(header()).also { recordFile = it } ?: return@synchronized
                write(target, text, append = true)
            }
            refreshSaved()
        }
    }

    /** Save log: the on-screen lines as a new file. */
    fun saveLog() = viewModelScope.launch(Dispatchers.IO) {
        newFile(header() + logText() + "\n")
        refreshSaved()
        withContext(Dispatchers.Main) { addLog("saved to Downloads/Pillion/logs", toFile = false) }
    }

    private fun newFile(text: String): LogFile? {
        val name = "pillion-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss")) + ".log"
        val app = getApplication<Application>()
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, name)
                    put(MediaStore.Downloads.MIME_TYPE, "text/x-log") // text/plain makes Android add ".txt"
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER)
                }
                val uri = app.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
                LogFile(name, 0, System.currentTimeMillis(), uri, null).also { write(it, text, append = false) }
            } else {
                val dir = app.getExternalFilesDir("logs") ?: return null
                LogFile(name, 0, System.currentTimeMillis(), null, File(dir, name)).also { write(it, text, append = false) }
            }
        }.getOrNull().also { trim() }
    }

    private fun write(f: LogFile, text: String, append: Boolean) {
        val app = getApplication<Application>()
        runCatching {
            if (f.uri != null) {
                app.contentResolver.openOutputStream(f.uri, if (append) "wa" else "w")?.use { it.write(text.toByteArray()) }
            } else if (f.file != null) {
                if (append) f.file.appendText(text) else f.file.writeText(text)
            }
        }
    }

    fun refreshSaved() = viewModelScope.launch(Dispatchers.IO) { saved.value = list() }

    private fun list(): List<LogFile> {
        val app = getApplication<Application>()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val out = mutableListOf<LogFile>()
            runCatching {
                app.contentResolver.query(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    arrayOf(MediaStore.Downloads._ID, MediaStore.Downloads.DISPLAY_NAME, MediaStore.Downloads.SIZE, MediaStore.Downloads.DATE_MODIFIED),
                    "${MediaStore.Downloads.RELATIVE_PATH} LIKE ?", arrayOf("%$FOLDER%"),
                    "${MediaStore.Downloads.DATE_MODIFIED} DESC",
                )?.use { c ->
                    while (c.moveToNext()) {
                        val id = c.getLong(0)
                        out += LogFile(
                            c.getString(1), c.getLong(2), c.getLong(3) * 1000,
                            android.content.ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id), null,
                        )
                    }
                }
            }
            out
        } else {
            app.getExternalFilesDir("logs")?.listFiles().orEmpty().sortedByDescending { it.lastModified() }
                .map { LogFile(it.name, it.length(), it.lastModified(), null, it) }
        }
    }

    /** Keep the 20 newest files. */
    private fun trim() {
        val app = getApplication<Application>()
        list().drop(KEEP_FILES).forEach { f ->
            runCatching { if (f.uri != null) app.contentResolver.delete(f.uri, null, null) else f.file?.delete() }
        }
    }

    /** UI check without a console: a bike that always shows as connected (Ride.FAKE_ADDRESS). */
    fun fakeBike() = viewModelScope.launch {
        settings.setBike(app.pillion.ride.data.Bike(app.pillion.ride.ride.Ride.FAKE_ADDRESS, "Xpulse 210"))
        settings.setOnboarded()
        addLog("fake bike saved: close the lab, Home shows Connected", toFile = false)
    }

    fun forgetFakeBike() = viewModelScope.launch {
        if (settings.state.value.bike?.address == app.pillion.ride.ride.Ride.FAKE_ADDRESS) settings.setBike(null)
        addLog("fake bike removed", toFile = false)
    }

    override fun onCleared() {
        link.disconnect()
    }

    companion object {
        const val FOLDER = "Pillion/logs"
        // In the companion: init {} logs before instance fields below it exist.
        private val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
        private const val NAV_REPEAT_MS = 800L
        private const val CALL_REPEAT_MS = 1_000L
        private const val LOG_LINES = 200
        private const val KEEP_FILES = 20
        private const val REMAINING_EXTRA_M = 3_550
        const val MAX_VOLUME = 15
        private val BATTERY_PERCENT = listOf(5, 25, 45, 70, 95)
    }
}
