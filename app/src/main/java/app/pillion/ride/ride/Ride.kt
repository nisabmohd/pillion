package app.pillion.ride.ride

import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import app.pillion.console.ble.ConsoleLink
import app.pillion.console.ble.ConsoleScanner
import app.pillion.console.nav.NavState
import app.pillion.console.protocol.ConsoleEvent
import app.pillion.console.protocol.Flavor
import app.pillion.console.protocol.HeroProtocol
import app.pillion.console.protocol.Maneuver
import app.pillion.ride.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The ride: owns the console link while [RideService] runs. Reads Google Maps turns (from
 * [app.pillion.ride.nav.PillionListener]), resends the latest every 800 ms, reconnects by itself,
 * and hands calls and alerts to [Phone]. The UI only observes the flows here.
 */
class Ride(private val app: Context, private val settings: Settings, private val scope: CoroutineScope) {

    enum class Connection { NoBike, BluetoothOff, Connecting, Connected, Offline }

    sealed interface Phase {
        data object Idle : Phase
        /** The rider opened Google Maps from Pillion; waiting for a route to start. */
        data object Waiting : Phase
        data class Live(val startedAt: Long, val startRemainingM: Int?) : Phase
        data class Done(val km: Double, val minutes: Int) : Phase
    }

    /** Short messages for the bubble's toast (21, 23, 25). */
    sealed interface Toast {
        data object Waiting : Toast
        data object Live : Toast
        data object Rerouting : Toast
        data class Done(val km: Double, val minutes: Int) : Toast
    }

    val link = ConsoleLink(app)
    private val scanner = ConsoleScanner(app)
    val phone = Phone(app, this)

    private val _connection = MutableStateFlow(Connection.NoBike)
    val connection: StateFlow<Connection> = _connection.asStateFlow()

    private val _phase = MutableStateFlow<Phase>(Phase.Idle)
    val phase: StateFlow<Phase> = _phase.asStateFlow()

    /** The turn Google Maps shows right now; null when it isn't navigating. */
    private val _nav = MutableStateFlow<NavState?>(null)
    val nav: StateFlow<NavState?> = _nav.asStateFlow()

    /** True while Google Maps' notification is readable (notification access on). */
    val listenerConnected = MutableStateFlow(false)

    private val _toasts = MutableSharedFlow<Toast>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val toasts: SharedFlow<Toast> = _toasts.asSharedFlow()

    /** True while a Pillion screen is in front (activity onStart/onStop). RideService uses it (B4). */
    val appOpen = MutableStateFlow(false)
    private var openScreens = 0

    /** Call from every activity's onStart / onStop (Main and the dev Console lab). */
    fun screenStarted() { appOpen.value = ++openScreens > 0 }
    fun screenStopped() { openScreens = (openScreens - 1).coerceAtLeast(0); appOpen.value = openScreens > 0 }

    /** Console lab (dev) has the bike: Ride lets go so there's only ever one link (BUGS.md B2). */
    val heldByLab = MutableStateFlow(false)

    private val bluetoothOn = MutableStateFlow(scanner.isBluetoothOn)
    private val retry = MutableStateFlow(0)
    private var stoppedThisRide = false
    private var mapsGoneJob: Job? = null
    private var jobs = emptyList<Job>()
    private var waitingJob: Job? = null
    private var running = false

    val flavor get() = settings.state.value.flavor
    val alerts get() = settings.state.value.alerts
    val bikeName: String? get() = settings.state.value.bike?.name

    private val bluetoothReceiver = receiver { intent ->
        val s = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
        bluetoothOn.value = s == BluetoothAdapter.STATE_ON
    }

    // ---------------------------------------------------------------- lifecycle (RideService)

    fun start() {
        if (running) return
        running = true
        bluetoothOn.value = scanner.isBluetoothOn
        register(app, bluetoothReceiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
        phone.start()
        jobs = listOf(
            scope.launch { connectLoop() },
            scope.launch { navTicker() },
            scope.launch { link.events.collect(::onConsoleEvent) },
            scope.launch {
                link.state.collect { if (it is ConsoleLink.State.Ready) phone.onConnected() }
            },
        )
    }

    fun stop() {
        if (!running) return
        running = false
        jobs.forEach { it.cancel() }
        runCatching { app.unregisterReceiver(bluetoothReceiver) }
        phone.stop()
        link.disconnect()
        _connection.value = if (settings.state.value.bike == null) Connection.NoBike else Connection.Offline
    }

    /** Try now instead of waiting for the bike to show up (Reconnect buttons). */
    fun reconnect() {
        retry.value++
    }

    // ---------------------------------------------------------------- connection

    private suspend fun connectLoop() {
        combine(settings.state.map { it.bike }.distinctUntilChanged(), bluetoothOn, retry, heldByLab) { bike, on, _, lab -> Triple(bike, on, lab) }
            .collectLatest { (bike, on, lab) ->
                link.disconnect()
                when {
                    bike == null -> _connection.value = Connection.NoBike
                    lab -> _connection.value = Connection.Offline
                    !on && bike.address != FAKE_ADDRESS -> _connection.value = Connection.BluetoothOff
                    else -> keepConnected(bike.address)
                }
            }
    }

    private suspend fun keepConnected(address: String) {
        // Console lab › Fake bike: pretend to be connected so Home, Maps, bubble and notification can be
        // checked without a console. Frames go nowhere.
        if (address == FAKE_ADDRESS) {
            _connection.value = Connection.Connected
            kotlinx.coroutines.awaitCancellation()
        }
        var first = true
        while (currentCoroutineContextActive()) {
            _connection.value = if (first) Connection.Connecting else Connection.Offline
            val device = scanner.device(address) ?: return
            // After a drop, let Android connect when the bike is back (works with the screen off,
            // no scan: BUGS.md B3). Wait as long as it takes for the link to come up.
            link.connect(device, autoConnect = !first)
            if (!first) {
                link.state.first { it is ConsoleLink.State.Handshaking || it is ConsoleLink.State.Disconnected }
            }
            val result = withTimeoutOrNull(CONNECT_TIMEOUT_MS) {
                link.state.first { it is ConsoleLink.State.Ready || it is ConsoleLink.State.Disconnected }
            }
            if (result is ConsoleLink.State.Ready) {
                _connection.value = Connection.Connected
                // Push the current turn right away (Hero's frames came back ~1 s after a reconnect).
                if (!first) _nav.value?.let { if (_phase.value is Phase.Live) sendNav(it) }
                link.state.first { it !is ConsoleLink.State.Ready }
            } else {
                delay(RETRY_MS) // failed fast (e.g. 133): don't spin
            }
            link.disconnect()
            first = false
            _connection.value = Connection.Offline
        }
    }

    private suspend fun currentCoroutineContextActive() = kotlin.coroutines.coroutineContext.isActive

    // ---------------------------------------------------------------- navigation

    /** A Google Maps navigation notification was posted or updated. */
    fun onMapsNav(state: NavState) {
        if (stoppedThisRide) return
        mapsGoneJob?.cancel() // Maps came back within the grace period: carry on, no gap
        val previous = _nav.value
        _nav.value = state
        when {
            state.maneuver == Maneuver.ARRIVED -> finishRide()
            _phase.value !is Phase.Live -> {
                waitingJob?.cancel()
                _phase.value = Phase.Live(System.currentTimeMillis(), state.remainingM)
                _toasts.tryEmit(Toast.Live)
            }
            state.maneuver == Maneuver.REROUTING && previous?.maneuver != Maneuver.REROUTING ->
                _toasts.tryEmit(Toast.Rerouting)
        }
        if (_phase.value is Phase.Live) sendNav(state)
    }

    /** Google Maps' navigation notification went away: arrived or stopped. */
    fun onMapsGone() {
        mapsGoneJob?.cancel()
        val last = _nav.value
        val wasStopped = stoppedThisRide
        stoppedThisRide = false
        if (wasStopped || _phase.value !is Phase.Live) {
            _nav.value = null
            return
        }
        val nearEnd = last?.remainingM?.let { it < ARRIVAL_M } ?: false
        if (last?.maneuver == Maneuver.ARRIVED || nearEnd) {
            finishRide()
        } else {
            // Maps can drop and re-post its notification (reroute, Maps restarted). Keep sending the
            // last turn for a while so the console doesn't blank; end only if Maps stays gone.
            mapsGoneJob = scope.launch {
                delay(MAPS_GONE_GRACE_MS)
                if (_phase.value !is Phase.Live) return@launch
                _nav.value = null
                _phase.value = Phase.Idle
                repeat(2) { link.send(NavState.Cancelled.frame(flavor), "nav") }
            }
        }
    }

    /** Stop sending this ride (bubble / notification Stop). Maps keeps navigating on its own. */
    fun stopRide() {
        mapsGoneJob?.cancel()
        if (_nav.value != null) stoppedThisRide = true
        _nav.value = null
        _phase.value = Phase.Idle
        link.send(NavState.Cancelled.frame(flavor), "nav")
    }

    /** "Where to?" opened Google Maps: show "waiting for your route" for a while. */
    fun setWaiting() {
        if (_phase.value is Phase.Live) return
        _phase.value = Phase.Waiting
        _toasts.tryEmit(Toast.Waiting)
        waitingJob?.cancel()
        waitingJob = scope.launch {
            delay(WAITING_MS)
            if (_phase.value == Phase.Waiting) _phase.value = Phase.Idle
        }
    }

    private fun finishRide() {
        mapsGoneJob?.cancel()
        val live = _phase.value as? Phase.Live
        val arrived = NavState(Maneuver.ARRIVED, eta = _nav.value?.eta)
        repeat(3) { link.send(arrived.frame(flavor), "nav") }
        _nav.value = null
        if (live == null) {
            _phase.value = Phase.Idle
            return
        }
        val minutes = ((System.currentTimeMillis() - live.startedAt) / 60_000).toInt()
        val km = (live.startRemainingM ?: 0) / 1000.0
        val done = Phase.Done(km, minutes)
        _phase.value = done
        _toasts.tryEmit(Toast.Done(km, minutes))
        scope.launch {
            delay(DONE_MS)
            if (_phase.value == done) _phase.value = Phase.Idle
        }
    }

    private suspend fun navTicker() {
        while (true) {
            delay(NAV_REPEAT_MS)
            val state = _nav.value ?: continue
            if (_phase.value is Phase.Live) sendNav(state)
        }
    }

    private fun sendNav(state: NavState) {
        link.send(state.frame(flavor), "nav")
    }

    /** One right turn for a few seconds, then clear (bike sheet › Send a test turn). */
    fun sendTestTurn() {
        if (_phase.value is Phase.Live) return
        scope.launch {
            val turn = NavState(Maneuver.RIGHT, 350, road = TEST_ROAD)
            repeat(TEST_FRAMES) {
                link.send(turn.frame(flavor), "nav")
                delay(NAV_REPEAT_MS)
            }
            link.send(NavState.Cancelled.frame(flavor), "nav")
        }
    }

    private var consoleTest: Job? = null
    private var consoleTestFlavor: Flavor? = null

    /**
     * Console test (07/08): send the test turn in [type]'s frame every 800 ms, like a real ride,
     * until [stopConsoleTest]. Nav only: no call or music frames.
     */
    fun startConsoleTest(type: Flavor) {
        if (_phase.value is Phase.Live) return
        consoleTest?.cancel()
        consoleTestFlavor = type
        consoleTest = scope.launch {
            val turn = NavState(Maneuver.RIGHT, 350, road = TEST_ROAD)
            while (isActive) {
                link.send(turn.frame(type), "nav")
                delay(NAV_REPEAT_MS)
            }
        }
    }

    /** Stop the console test and clear the turn off the console. */
    fun stopConsoleTest() {
        val job = consoleTest ?: return
        job.cancel()
        consoleTest = null
        val type = consoleTestFlavor ?: flavor
        consoleTestFlavor = null
        if (_phase.value !is Phase.Live) link.send(NavState.Cancelled.frame(type), "nav")
    }

    // ---------------------------------------------------------------- console buttons

    private fun onConsoleEvent(event: ConsoleEvent) = phone.onConsoleEvent(event)

    /** Send one frame now (alerts). False if the bike isn't connected. */
    fun send(frame: ByteArray, key: String? = null): Boolean = link.send(frame, key)

    fun sendMissed(count: Int) {
        if (alerts.missedCalls) send(HeroProtocol.missedCalls(count))
    }

    companion object {
        const val NAV_REPEAT_MS = 800L
        private const val CONNECT_TIMEOUT_MS = 20_000L
        private const val MAPS_GONE_GRACE_MS = 20_000L
        private const val RETRY_MS = 5_000L
        private const val WAITING_MS = 5 * 60_000L
        private const val DONE_MS = 10_000L // "Ride done" notification, then back to connected
        private const val ARRIVAL_M = 100
        private const val TEST_FRAMES = 6
        private const val TEST_ROAD = "PILLION TEST"
        const val FAKE_ADDRESS = "00:00:00:00:00:00"
    }
}

internal fun receiver(onReceive: (Intent) -> Unit) = object : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = onReceive(intent)
}

/** Registers for system broadcasts (not exported: system broadcasts still arrive, other apps can't send). */
internal fun register(context: Context, receiver: android.content.BroadcastReceiver, filter: IntentFilter) {
    androidx.core.content.ContextCompat.registerReceiver(context, receiver, filter, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
}
