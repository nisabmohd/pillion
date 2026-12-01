package app.pillion.ride.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pillion.console.protocol.Flavor
import app.pillion.ride.R
import app.pillion.ride.container
import app.pillion.ride.data.Place
import app.pillion.ride.data.PlaceKind
import app.pillion.ride.data.Settings
import app.pillion.ride.ride.Ride
import app.pillion.ride.ride.RideText
import app.pillion.ride.system.Links
import app.pillion.ride.system.Maps
import app.pillion.ride.system.Perms
import app.pillion.ride.system.SystemPages
import app.pillion.ride.ui.components.Banner
import app.pillion.ride.ui.components.BikeCard
import app.pillion.ride.ui.components.BlockGap
import app.pillion.ride.ui.components.CenterNote
import app.pillion.ride.ui.components.Chip
import app.pillion.ride.ui.components.ChipRow
import app.pillion.ride.ui.components.EmptyState
import app.pillion.ride.ui.components.PillionScreen
import app.pillion.ride.ui.components.PillionTopBar
import app.pillion.ride.ui.components.RowGroup
import app.pillion.ride.ui.components.RowSpec
import app.pillion.ride.ui.components.SearchPill
import app.pillion.ride.ui.components.SectionHeader
import app.pillion.ride.ui.components.TileContent
import app.pillion.ride.ui.components.Trailing
import kotlinx.coroutines.launch

/** Which sheet is open on Home or Settings. */
sealed interface OpenSheet {
    data object Bike : OpenSheet
    data object ConsoleType : OpenSheet
    data object Forget : OpenSheet
    data class SavePlace(val place: Place?, val kind: PlaceKind) : OpenSheet
    data object Feedback : OpenSheet
    data object MapsMissing : OpenSheet
    data class Support(val weekly: Boolean) : OpenSheet
    data object Units : OpenSheet
}

/** 10–14 Home: bike card (or a problem banner), Where to?, places, recent. */
@Composable
fun HomeScreen(onSettings: () -> Unit, onPair: () -> Unit) {
    val context = LocalContext.current
    val c = context.container
    val settings by c.settings.state.collectAsStateWithLifecycle()
    val connection by c.ride.connection.collectAsStateWithLifecycle()
    val phase by c.ride.phase.collectAsStateWithLifecycle()
    val nav by c.ride.nav.collectAsStateWithLifecycle()
    val listening by c.ride.listenerConnected.collectAsStateWithLifecycle()
    var sheet by remember { mutableStateOf<OpenSheet?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose { } }
    val access = remember(tick, listening) { Perms.notificationAccess(context) }

    // Weekly support prompt: never in the first week, never while riding, at most once a week.
    LaunchedEffect(settings.loaded, phase) {
        val now = System.currentTimeMillis()
        if (settings.loaded && !settings.supportNever && phase is Ride.Phase.Idle && sheet == null &&
            now > settings.installedAt + 7 * Settings.DAY_MS && now > settings.supportNextAt
        ) {
            sheet = OpenSheet.Support(weekly = true)
        }
    }

    fun go(place: Place) {
        if (!Maps.installed(context)) {
            sheet = OpenSheet.MapsMissing
            return
        }
        c.scope.launch { c.settings.addRecent(place) }
        c.ride.setWaiting()
        Maps.navigate(context, place)
    }

    val bike = settings.bike
    val bikeName = bike?.name ?: stringResource(R.string.no_bike)

    PillionScreen(
        topBar = {
            PillionTopBar(
                stringResource(R.string.app_name), actionIcon = R.drawable.ic_settings,
                actionDescription = stringResource(R.string.settings), onAction = onSettings,
            )
        },
        bottom = if (settings.recent.isEmpty()) null else ({ CenterNote(stringResource(R.string.or_start_in_maps)) }),
    ) {
        BlockGap()
        if (connection == Ride.Connection.BluetoothOff) {
            Banner(
                R.drawable.ic_bluetooth, stringResource(R.string.bluetooth_off), stringResource(R.string.bluetooth_off_line),
                stringResource(R.string.turn_on),
            ) { SystemPages.enableBluetooth(context) }
        } else {
            val live = connection == Ride.Connection.Connected
            val turn = nav
            BikeCard(
                status = stringResource(
                    when {
                        bike == null -> R.string.status_no_bike
                        live && phase is Ride.Phase.Live -> R.string.status_live
                        live -> R.string.status_connected
                        connection == Ride.Connection.Connecting -> R.string.status_connecting
                        else -> R.string.status_not_connected
                    },
                ),
                live = live,
                name = bikeName,
                line = when {
                    bike == null -> stringResource(R.string.no_bike_line)
                    live && turn != null && phase is Ride.Phase.Live -> RideText.turn(context, turn, settings.units)
                    live -> stringResource(R.string.console_ready)
                    connection == Ride.Connection.Connecting -> stringResource(R.string.connecting_line)
                    else -> stringResource(R.string.offline_line)
                },
                onClick = { if (bike == null) onPair() else sheet = OpenSheet.Bike },
                action = when {
                    bike == null -> stringResource(R.string.pair_bike)
                    connection == Ride.Connection.Offline -> stringResource(R.string.reconnect)
                    else -> null
                },
                actionIcon = if (bike == null) null else R.drawable.ic_refresh,
                onAction = { if (bike == null) onPair() else c.ride.reconnect() },
            )
        }
        if (!access) {
            BlockGap()
            Banner(
                R.drawable.ic_bell, stringResource(R.string.cant_read_turns), stringResource(R.string.cant_read_turns_line),
                stringResource(R.string.fix),
            ) { SystemPages.notificationAccess(context) }
        }
        BlockGap()
        SearchPill {
            if (!Maps.installed(context)) {
                sheet = OpenSheet.MapsMissing
            } else {
                c.ride.setWaiting()
                Maps.openSearch(context)
            }
        }
        BlockGap()
        ChipRow {
            val home = settings.home
            val work = settings.work
            Chip(
                stringResource(if (home == null) R.string.set_home else R.string.home), R.drawable.ic_home,
                onLongClick = home?.let { { sheet = OpenSheet.SavePlace(it, PlaceKind.HOME) } },
            ) { if (home == null) sheet = OpenSheet.SavePlace(null, PlaceKind.HOME) else go(home) }
            Chip(
                stringResource(if (work == null) R.string.set_work else R.string.work), R.drawable.ic_work,
                onLongClick = work?.let { { sheet = OpenSheet.SavePlace(it, PlaceKind.WORK) } },
            ) { if (work == null) sheet = OpenSheet.SavePlace(null, PlaceKind.WORK) else go(work) }
            settings.others.forEach { p ->
                Chip(p.title, R.drawable.ic_map_point, onLongClick = { sheet = OpenSheet.SavePlace(p, PlaceKind.OTHER) }) { go(p) }
            }
            if (home != null && work != null || settings.others.isNotEmpty()) {
                Chip(stringResource(R.string.add), R.drawable.ic_add) { sheet = OpenSheet.SavePlace(null, PlaceKind.OTHER) }
            }
        }
        SectionHeader(stringResource(R.string.recent))
        if (settings.recent.isEmpty()) {
            EmptyState(stringResource(R.string.no_rides), stringResource(R.string.no_rides_line))
        } else {
            RowGroup(
                settings.recent.map { p ->
                    RowSpec(p.title, p.line, TileContent.Icon(R.drawable.ic_history), trailing = Trailing.Chevron, key = p.query, onClick = { go(p) })
                },
            )
        }
        BlockGap()
    }

    Sheets(sheet, { sheet = it }, onPair)
}

/** The sheets Home and Settings share. */
@Composable
fun Sheets(sheet: OpenSheet?, set: (OpenSheet?) -> Unit, onPair: () -> Unit) {
    val context = LocalContext.current
    val c = context.container
    val settings by c.settings.state.collectAsStateWithLifecycle()
    val connection by c.ride.connection.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val close = { set(null) }
    val bikeName = settings.bike?.name ?: stringResource(R.string.your_bike)
    when (sheet) {
        null -> Unit
        OpenSheet.Bike -> BikeSheet(
            name = bikeName,
            status = stringResource(statusLine(connection)),
            flavor = settings.flavor,
            onDismiss = close,
            onTestTurn = { c.ride.sendTestTurn(); close() },
            onReconnect = { c.ride.reconnect(); close() },
            onConsoleType = { set(OpenSheet.ConsoleType) },
            onSwitch = { close(); onPair() },
            onForget = { set(OpenSheet.Forget) },
        )
        OpenSheet.ConsoleType -> ConsoleTypeSheet(settings.flavor, close) { f: Flavor ->
            scope.launch { c.settings.setFlavor(f) }
            close()
        }
        OpenSheet.Forget -> ForgetSheet(bikeName, close) {
            scope.launch { c.settings.setBike(null) }
            close()
        }
        is OpenSheet.SavePlace -> SavePlaceSheet(sheet.place, sheet.kind, close) { place ->
            scope.launch {
                if (place.query.isBlank()) sheet.place?.let { c.settings.removePlace(it) } else c.settings.savePlace(place, sheet.place)
            }
            close()
        }
        OpenSheet.Feedback -> FeedbackSheet(close)
        OpenSheet.MapsMissing -> MapsMissingSheet(close) { Maps.storePage(context); close() }
        is OpenSheet.Support -> SupportSheet(
            weekly = sheet.weekly,
            onDismiss = {
                if (sheet.weekly) scope.launch { c.settings.snoozeSupport(NOT_NOW_DAYS) }
                close()
            },
            onNotNow = {
                if (sheet.weekly) scope.launch { c.settings.snoozeSupport(NOT_NOW_DAYS) }
                close()
            },
            onSupport = {
                scope.launch { c.settings.snoozeSupport(SUPPORT_DAYS) }
                Links.open(context, Links.COFFEE)
                close()
            },
            onNever = {
                scope.launch { c.settings.neverAskSupport() }
                close()
            },
        )
        OpenSheet.Units -> UnitsSheet(settings.units, close) { u ->
            scope.launch { c.settings.setUnits(u) }
            close()
        }
    }
}

fun statusLine(connection: Ride.Connection): Int = when (connection) {
    Ride.Connection.Connected -> R.string.connected
    Ride.Connection.Connecting -> R.string.connecting
    Ride.Connection.BluetoothOff -> R.string.bluetooth_off
    Ride.Connection.NoBike -> R.string.no_bike
    Ride.Connection.Offline -> R.string.not_connected
}

private const val NOT_NOW_DAYS = 7
private const val SUPPORT_DAYS = 30
