package app.pillion.ride.debug

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.pillion.console.ble.ConsoleLink
import app.pillion.ride.container
import app.pillion.ride.data.Bike
import app.pillion.console.ble.ConsoleScanner
import app.pillion.console.protocol.ConsoleEvent
import app.pillion.console.protocol.Flavor
import app.pillion.console.protocol.HeroProtocol
import app.pillion.console.protocol.Maneuver
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalTime

/** Phase 0 bench: find the console, connect, fire test frames, watch what comes back. */
class DebugViewModel(app: Application) : AndroidViewModel(app) {

    val link = ConsoleLink(app)
    private val scanner = ConsoleScanner(app)

    val devices = MutableStateFlow<List<ConsoleScanner.Found>>(emptyList())
    val scanning = MutableStateFlow(false)
    val allDevices = MutableStateFlow(false)
    val flavor = MutableStateFlow(Flavor.NAVIGATION)
    val repeatNav = MutableStateFlow(true)
    val ringing = MutableStateFlow(false)

    private val _log = MutableStateFlow<List<String>>(emptyList())
    val log: StateFlow<List<String>> = _log

    private var scanJob: Job? = null
    private var navJob: Job? = null
    private var callJob: Job? = null

    init {
        viewModelScope.launch { link.trace.collect(::addLog) }
        viewModelScope.launch {
            link.events.collect { e ->
                if (ringing.value && (e == ConsoleEvent.AnswerCall || e == ConsoleEvent.EndCall)) stopCall()
            }
        }
    }

    fun scan() {
        scanJob?.cancel()
        devices.value = emptyList()
        scanning.value = true
        scanJob = viewModelScope.launch {
            withTimeoutOrNull(SCAN_MS) {
                scanner.scan(onlyConsoles = !allDevices.value)
                    .catch { addLog("scan: ${it.message}") }
                    .collect { devices.value = it }
            }
            scanning.value = false
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        scanning.value = false
    }

    fun connect(found: ConsoleScanner.Found) {
        stopScan()
        link.connect(found.device)
    }

    fun disconnect() {
        navJob?.cancel()
        stopCall()
        link.disconnect()
    }

    // ---------------------------------------------------------------- test frames

    private val eta get() = LocalTime.now().plusMinutes(12)

    fun right350() = nav { HeroProtocol.nav(Maneuver.RIGHT, 350, flavor.value, eta, remainingM = 4_200, road = "MG Road") }
    fun rightNear() = nav { HeroProtocol.nav(Maneuver.RIGHT, 80, flavor.value, eta, remainingM = 3_930, road = "MG Road") }
    fun roundabout2() = nav { HeroProtocol.nav(Maneuver.ROUNDABOUT, 600, flavor.value, eta, 2, 2_700, "Outer Ring Road") }
    fun uturn() = nav { HeroProtocol.nav(Maneuver.UTURN, 250, flavor.value, eta, remainingM = 1_800, road = "Hosur Road") }
    fun rerouting() = nav { HeroProtocol.nav(Maneuver.REROUTING, 0, flavor.value, eta) }

    fun arrived() = once { HeroProtocol.nav(Maneuver.ARRIVED, 0, flavor.value, eta) }
    fun cancelled() = once { HeroProtocol.nav(Maneuver.CANCELLED, 0, flavor.value) }
    fun missed() = send(HeroProtocol.missedCalls(2))
    fun sms() = send(HeroProtocol.smsCount(3))
    fun battery() = send(HeroProtocol.battery(45, flavor.value, 4, "Rider"))

    /** UI check without Google Maps: feeds a made-up turn into the ride (bubble, notification). */
    fun fakeRide() {
        val ride = getApplication<Application>().container.ride
        app.pillion.ride.ride.RideService.start(getApplication())
        ride.onMapsNav(app.pillion.console.nav.NavState(Maneuver.RIGHT, 350, road = "Linking Rd", remainingM = 82_000))
    }

    fun fakeArrive() = getApplication<Application>().container.ride
        .onMapsNav(app.pillion.console.nav.NavState(Maneuver.ARRIVED))

    /** UI check without a console: saves a made-up bike so Home shows (it never connects). */
    fun fakeBike() = viewModelScope.launch {
        val settings = getApplication<Application>().container.settings
        settings.setBike(Bike("00:11:22:33:44:55", "Xpulse 210"))
        settings.setOnboarded()
        addLog("fake bike saved: open Pillion")
    }

    fun stopNav() {
        navJob?.cancel()
        addLog("nav repeat stopped")
    }

    fun toggleCall() {
        if (ringing.value) {
            stopCall()
            return
        }
        ringing.value = true
        callJob = viewModelScope.launch {
            while (isActive) {
                send(HeroProtocol.incomingCall("Rahul Sharma", "+919876543210", flavor.value))
                delay(CALL_REPEAT_MS)
            }
        }
    }

    private fun stopCall() {
        if (!ringing.value) return
        callJob?.cancel()
        ringing.value = false
        if (flavor.value.isRich) send(HeroProtocol.callScreen("", HeroProtocol.CallState.IDLE))
        addLog("call stopped")
    }

    /** Send now, then (if on) resend every 800 ms like a real ride. */
    private fun nav(frame: () -> ByteArray) {
        navJob?.cancel()
        if (!repeatNav.value) {
            send(frame(), "nav")
            return
        }
        navJob = viewModelScope.launch {
            while (isActive) {
                send(frame(), "nav")
                delay(NAV_REPEAT_MS)
            }
        }
    }

    private fun once(frame: () -> ByteArray) {
        navJob?.cancel()
        send(frame(), "nav")
    }

    private fun send(frame: ByteArray, key: String? = null) {
        if (!link.send(frame, key)) addLog("not ready, not sent")
    }

    /** Repeats of the same line (the 800 ms nav resend) collapse into one "×n" line. */
    private var lastLine = ""
    private var repeats = 1

    private fun addLog(line: String) {
        val time = LocalTime.now().withNano(0)
        _log.update { lines ->
            if (line == lastLine && lines.isNotEmpty()) {
                repeats++
                listOf("$time  $line  ×$repeats") + lines.drop(1)
            } else {
                lastLine = line
                repeats = 1
                (listOf("$time  $line") + lines).take(LOG_LINES)
            }
        }
    }

    override fun onCleared() {
        link.disconnect()
    }

    private companion object {
        const val SCAN_MS = 15_000L
        const val NAV_REPEAT_MS = 800L
        const val CALL_REPEAT_MS = 1_000L
        const val LOG_LINES = 200
    }
}
