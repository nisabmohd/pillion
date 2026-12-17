package app.pillion.ride.ui.screens

import android.app.Application
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.pillion.console.ble.ConsoleScanner
import app.pillion.ride.R
import app.pillion.ride.container
import app.pillion.ride.data.Bike
import app.pillion.ride.ride.RideService
import app.pillion.ride.system.Links
import app.pillion.ride.system.RideLog
import app.pillion.ride.system.SystemPages
import app.pillion.ride.ui.components.BlockGap
import app.pillion.ride.ui.components.ButtonPair
import app.pillion.ride.ui.components.ButtonStyle
import app.pillion.ride.ui.components.CenterNote
import app.pillion.ride.ui.components.FootNote
import app.pillion.ride.ui.components.PageHead
import app.pillion.ride.ui.components.PillionButton
import app.pillion.ride.ui.components.PillionScreen
import app.pillion.ride.ui.components.PillionTopBar
import app.pillion.ride.ui.components.Radar
import app.pillion.ride.ui.components.RowGroup
import app.pillion.ride.ui.components.RowSpec
import app.pillion.ride.ui.components.SectionHeader
import app.pillion.ride.ui.components.RadarItem
import app.pillion.ride.ui.components.SkipPill
import app.pillion.ride.ui.components.TileContent
import app.pillion.ride.ui.components.Trailing
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Finding the console. Scans by service UUID; "Show all nearby devices" when the console hides it. */
class PairModel(app: Application) : AndroidViewModel(app) {
    enum class Stage { Searching, Pick, NotFound }

    private val scanner = ConsoleScanner(app)
    val stage = MutableStateFlow(Stage.Searching)
    val found = MutableStateFlow<List<ConsoleScanner.Found>>(emptyList())
    val showAll = MutableStateFlow(false)
    private var job: Job? = null

    fun search(all: Boolean = false) {
        job?.cancel()
        showAll.value = all
        found.value = emptyList()
        stage.value = Stage.Searching
        job = viewModelScope.launch {
            // Bluetooth may be off: give the rider time to turn it on.
            withTimeoutOrNull(BT_WAIT_MS) { while (!scanner.isBluetoothOn) delay(POLL_MS) }
            val result = withTimeoutOrNull(SCAN_MS) {
                scanner.scan(onlyConsoles = !all).catch { }.collect { list ->
                    found.value = list.filter { !all || !it.name.isNullOrBlank() }
                }
            }
            if (result != null) return@launch
            RideLog.line(getApplication(), "scan", "all=$all " + found.value.joinToString { "${it.name} ${it.rssi} dBm console=${it.isConsole}" })
            when {
                found.value.isNotEmpty() -> stage.value = Stage.Pick
                // The Xpulse 210 and Xtreme 125R don't advertise the console service: list everything with a name.
                !all -> search(all = true)
                else -> stage.value = Stage.NotFound
            }
        }
    }

    fun cantFind() {
        job?.cancel()
        stage.value = Stage.NotFound
    }

    fun foundIt() {
        stage.value = if (found.value.isEmpty()) Stage.NotFound else Stage.Pick
    }

    val isBluetoothOn get() = scanner.isBluetoothOn

    override fun onCleared() {
        job?.cancel()
    }

    private companion object {
        const val SCAN_MS = 15_000L
        const val BT_WAIT_MS = 30_000L
        const val POLL_MS = 500L
    }
}

@Composable
fun PairScreen(onBack: () -> Unit, onPaired: () -> Unit, onSkip: () -> Unit, onFeedback: () -> Unit) {
    val context = LocalContext.current
    val model: PairModel = viewModel()
    val stage by model.stage.collectAsStateWithLifecycle()
    val found by model.found.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (started) return@LaunchedEffect
        started = true
        if (!model.isBluetoothOn) SystemPages.enableBluetooth(context)
        model.search()
    }

    fun pick(f: ConsoleScanner.Found) {
        scope.launch {
            val settings = context.container.settings
            settings.setBike(Bike(f.address, f.name?.takeIf { it.isNotBlank() && !Bike.isConsoleCode(it) } ?: context.getString(R.string.your_bike)))
            settings.setOnboarded()
            settings.state.first { it.bike?.address == f.address } // saved before the service reads it
            RideService.start(context)
            context.container.ride.reconnect()
            onPaired()
        }
    }

    // Skip only in first setup: opened from inside the app (Pair / Switch bike), Back does that job.
    // Home then shows "No bike yet" with a Pair button (15).
    val firstSetup = remember { !context.container.settings.state.value.onboarded }
    fun skip() {
        scope.launch {
            context.container.settings.setOnboarded()
            RideService.start(context)
            onSkip()
        }
    }

    val skipPill: (@Composable () -> Unit)? =
        if (firstSetup) ({ SkipPill(stringResource(R.string.skip_for_now), ::skip) }) else null

    when (stage) {
        PairModel.Stage.Searching -> PillionScreen(
            topBar = { PillionTopBar(onBack = onBack, trailing = skipPill) },
            bottom = {
                CenterNote(stringResource(if (found.isEmpty()) R.string.searching_nearby else R.string.tap_your_bike))
                PillionButton(
                    stringResource(R.string.cant_find_bike), model::cantFind, Modifier.fillMaxWidth(), style = ButtonStyle.Tonal,
                )
            },
        ) {
            PageHead(stringResource(R.string.pair_title), stringResource(R.string.pair_line))
            Radar(
                R.drawable.ic_bluetooth,
                found.sortedByDescending { it.rssi }.map { f ->
                    RadarItem(f.address, f.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.unnamed_console)) { pick(f) }
                },
            )
        }

        PairModel.Stage.Pick -> PillionScreen(
            topBar = { PillionTopBar(onBack = onBack, trailing = skipPill) },
            bottom = {
                PillionButton(
                    stringResource(R.string.search_again), { model.search() }, Modifier.fillMaxWidth(),
                    style = ButtonStyle.Tonal, icon = R.drawable.ic_refresh,
                )
            },
        ) {
            PageHead(stringResource(R.string.pick_title), pluralStringResource(R.plurals.consoles_nearby, found.size, found.size))
            RowGroup(
                found.mapIndexed { i, f ->
                    RowSpec(
                        title = f.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.unnamed_console),
                        line = stringResource(if (f.rssi >= STRONG_RSSI) R.string.strong_signal else R.string.weak_signal),
                        lead = TileContent.Icon(R.drawable.ic_bluetooth),
                        inverted = i == 0,
                        trailing = Trailing.Chevron,
                        key = f.address,
                        onClick = { pick(f) },
                    )
                },
            )
            BlockGap()
            FootNote(stringResource(R.string.pick_note))
        }

        PairModel.Stage.NotFound -> PillionScreen(
            topBar = { PillionTopBar(onBack = onBack, trailing = skipPill) },
            bottom = {
                ButtonPair(stringResource(R.string.help), { Links.open(context, Links.HELP) }, stringResource(R.string.try_again), { model.search() })
            },
        ) {
            PageHead(stringResource(R.string.not_found_title), stringResource(R.string.not_found_line))
            RowGroup(
                RowSpec(stringResource(R.string.tip_key), stringResource(R.string.tip_key_line), TileContent.Icon(R.drawable.ic_bolt)),
                RowSpec(stringResource(R.string.tip_app), stringResource(R.string.tip_app_line), TileContent.Icon(R.drawable.ic_close)),
                RowSpec(stringResource(R.string.tip_near), stringResource(R.string.tip_near_line), TileContent.Icon(R.drawable.ic_bluetooth)),
                RowSpec(stringResource(R.string.tip_restart), stringResource(R.string.tip_restart_line), TileContent.Icon(R.drawable.ic_refresh)),
            )
            SectionHeader(stringResource(R.string.still_stuck))
            RowGroup(
                RowSpec(
                    stringResource(R.string.show_all_devices), stringResource(R.string.show_all_devices_line), TileContent.Icon(R.drawable.ic_bluetooth),
                    trailing = Trailing.Chevron, onClick = { model.search(all = true) },
                ),
                RowSpec(
                    stringResource(R.string.send_feedback), stringResource(R.string.send_feedback_model), TileContent.Icon(R.drawable.ic_letter),
                    trailing = Trailing.Chevron, onClick = onFeedback,
                ),
            )
        }
    }
}

private const val STRONG_RSSI = -70
