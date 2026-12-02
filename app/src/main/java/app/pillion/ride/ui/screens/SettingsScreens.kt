package app.pillion.ride.ui.screens

import androidx.compose.runtime.Composable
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
import app.pillion.ride.BuildConfig
import app.pillion.ride.R
import app.pillion.ride.container
import app.pillion.ride.data.Alerts
import app.pillion.ride.data.Units
import app.pillion.ride.ride.Ride
import app.pillion.ride.system.Links
import app.pillion.ride.system.Perms
import app.pillion.ride.system.SystemPages
import app.pillion.ride.ui.components.BlockGap
import app.pillion.ride.ui.theme.Dimens
import app.pillion.ride.ui.components.LogoTitle
import app.pillion.ride.ui.components.PillionScreen
import app.pillion.ride.ui.components.PillionTopBar
import app.pillion.ride.ui.components.RowGroup
import app.pillion.ride.ui.components.RowSpec
import app.pillion.ride.ui.components.SectionHeader
import app.pillion.ride.ui.components.TileContent
import app.pillion.ride.ui.components.Trailing
import app.pillion.ride.ui.components.WarningCard
import kotlinx.coroutines.launch

/** 40 Settings. */
@Composable
fun SettingsScreen(onBack: () -> Unit, onPair: () -> Unit, onAlerts: () -> Unit, onAbout: () -> Unit, onConsoleTest: () -> Unit) {
    val context = LocalContext.current
    val c = context.container
    val settings by c.settings.state.collectAsStateWithLifecycle()
    val connection by c.ride.connection.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var sheet by remember { mutableStateOf<OpenSheet?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose { } }
    val overlay = remember(tick) { Perms.overlay(context) }
    val bubbleOn = settings.bubble && overlay

    PillionScreen(topBar = { PillionTopBar(stringResource(R.string.settings), onBack = onBack) }) {
        SectionHeader(stringResource(R.string.section_bike))
        val bike = settings.bike
        RowGroup(
            listOfNotNull(
                bike?.let {
                    RowSpec(
                        it.name, stringResource(statusLine(connection)), TileContent.Icon(R.drawable.ic_bluetooth),
                        inverted = connection == Ride.Connection.Connected, trailing = Trailing.Chevron, onClick = { sheet = OpenSheet.Bike },
                    )
                },
                RowSpec(
                    stringResource(if (bike == null) R.string.pair_bike else R.string.pair_another), lead = TileContent.Icon(R.drawable.ic_add),
                    trailing = Trailing.Chevron, onClick = onPair,
                ),
            ),
        )
        SectionHeader(stringResource(R.string.section_console))
        RowGroup(
            RowSpec(
                stringResource(R.string.console_alerts), stringResource(R.string.console_alerts_line), TileContent.Icon(R.drawable.ic_bell),
                trailing = Trailing.Chevron, onClick = onAlerts,
            ),
            RowSpec(
                stringResource(R.string.bubble), stringResource(R.string.bubble_line), TileContent.Icon(R.drawable.ic_widget),
                trailing = Trailing.Switch(bubbleOn),
                onClick = {
                    if (!bubbleOn && !overlay) {
                        scope.launch { c.settings.setBubble(true) }
                        SystemPages.overlay(context)
                    } else {
                        scope.launch { c.settings.setBubble(!bubbleOn) }
                    }
                },
            ),
            RowSpec(
                stringResource(R.string.distance_units), stringResource(if (settings.units == Units.KM) R.string.kilometres else R.string.miles),
                TileContent.Icon(R.drawable.ic_routing), trailing = Trailing.Chevron, onClick = { sheet = OpenSheet.Units },
            ),
        )
        SectionHeader(stringResource(R.string.section_app))
        RowGroup(
            RowSpec(
                stringResource(R.string.send_feedback), stringResource(R.string.send_feedback_line), TileContent.Icon(R.drawable.ic_letter),
                trailing = Trailing.Chevron, onClick = { sheet = OpenSheet.Feedback },
            ),
            RowSpec(
                stringResource(R.string.support_pillion), stringResource(R.string.support_pillion_line), TileContent.Icon(R.drawable.ic_hand_heart),
                trailing = Trailing.Chevron, onClick = { sheet = OpenSheet.Support(weekly = false) },
            ),
            RowSpec(
                stringResource(R.string.about), stringResource(R.string.version, BuildConfig.VERSION_NAME), TileContent.Icon(R.drawable.ic_info),
                trailing = Trailing.Chevron, onClick = onAbout,
            ),
        )
        if (BuildConfig.DEV) {
            SectionHeader(stringResource(R.string.section_developer))
            RowGroup(
                RowSpec(
                    stringResource(R.string.console_bench), stringResource(R.string.console_bench_line), TileContent.Icon(R.drawable.ic_code),
                    trailing = Trailing.Chevron,
                    onClick = { openLab(context) },
                ),
            )
        }
        BlockGap()
    }
    Sheets(sheet, { sheet = it }, onPair, onConsoleTest)
}

/** 41 Console alerts. */
@Composable
fun AlertsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val c = context.container
    val settings by c.settings.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val a = settings.alerts
    fun set(next: Alerts) = scope.launch { c.settings.setAlerts(next) }

    PillionScreen(topBar = { PillionTopBar(stringResource(R.string.console_alerts), onBack = onBack) }) {
        SectionHeader(stringResource(R.string.section_calls))
        RowGroup(
            RowSpec(
                stringResource(R.string.alert_caller), stringResource(R.string.alert_caller_line), TileContent.Icon(R.drawable.ic_phone),
                trailing = Trailing.Switch(a.callerName), onClick = { set(a.copy(callerName = !a.callerName)) },
            ),
            RowSpec(
                stringResource(R.string.alert_answer), stringResource(R.string.alert_answer_line), TileContent.Icon(R.drawable.ic_hand_heart),
                trailing = Trailing.Switch(a.answerFromBike), onClick = { set(a.copy(answerFromBike = !a.answerFromBike)) },
            ),
            RowSpec(
                stringResource(R.string.alert_missed), stringResource(R.string.alert_missed_line), TileContent.Icon(R.drawable.ic_history),
                trailing = Trailing.Switch(a.missedCalls), onClick = { set(a.copy(missedCalls = !a.missedCalls)) },
            ),
        )
        SectionHeader(stringResource(R.string.section_messages))
        RowGroup(
            RowSpec(
                stringResource(R.string.alert_sms), stringResource(R.string.alert_sms_line), TileContent.Icon(R.drawable.ic_sms),
                trailing = Trailing.Switch(a.smsCount), onClick = { set(a.copy(smsCount = !a.smsCount)) },
            ),
        )
        SectionHeader(stringResource(R.string.section_phone))
        RowGroup(
            RowSpec(
                stringResource(R.string.alert_battery), stringResource(R.string.alert_battery_line), TileContent.Icon(R.drawable.ic_bolt),
                trailing = Trailing.Switch(a.battery), onClick = { set(a.copy(battery = !a.battery)) },
            ),
        )
        SectionHeader(stringResource(R.string.section_music))
        RowGroup(
            RowSpec(
                stringResource(R.string.alert_music), stringResource(R.string.alert_music_line), TileContent.Icon(R.drawable.ic_play),
                trailing = Trailing.Switch(a.music), onClick = { set(a.copy(music = !a.music)) },
            ),
        )
        BlockGap()
    }
}

/** 42 About. */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var sheet by remember { mutableStateOf<OpenSheet?>(null) }
    var licence by remember { mutableStateOf<Licence?>(null) }
    PillionScreen(topBar = { PillionTopBar(stringResource(R.string.about), onBack = onBack) }) {
        // Dev build: long-press the version line for the Console lab (43).
        LogoTitle(
            stringResource(R.string.app_name), stringResource(R.string.about_line, BuildConfig.VERSION_NAME),
            onLongClick = if (BuildConfig.DEV) ({ openLab(context) }) else null,
        )
        BlockGap(Dimens.TopGap)
        WarningCard(stringResource(R.string.unofficial_app), stringResource(R.string.about_warning))
        SectionHeader(stringResource(R.string.section_project))
        RowGroup(
            RowSpec(
                stringResource(R.string.send_feedback), stringResource(R.string.send_feedback_line), TileContent.Icon(R.drawable.ic_letter),
                trailing = Trailing.Chevron, onClick = { sheet = OpenSheet.Feedback },
            ),
            RowSpec(
                stringResource(R.string.support_pillion), stringResource(R.string.support_forever), TileContent.Icon(R.drawable.ic_hand_heart),
                trailing = Trailing.Chevron, onClick = { sheet = OpenSheet.Support(weekly = false) },
            ),
        )
        SectionHeader(stringResource(R.string.section_licences))
        RowGroup(
            RowSpec(
                stringResource(R.string.pillion_on_github), lead = TileContent.Icon(R.drawable.ic_code),
                trailing = Trailing.Value(stringResource(R.string.lic_gpl)), onClick = { Links.open(context, Links.GITHUB) },
            ),
            RowSpec(
                stringResource(R.string.lic_fonts), lead = TileContent.Text(stringResource(R.string.lic_fonts_tile)),
                trailing = Trailing.Value(stringResource(R.string.lic_ofl)), onClick = { licence = Licence.Fonts },
            ),
            RowSpec(
                stringResource(R.string.lic_icons), lead = TileContent.Icon(R.drawable.ic_star),
                trailing = Trailing.Value(stringResource(R.string.lic_cc_by)), onClick = { licence = Licence.Icons },
            ),
        )
        BlockGap()
    }
    when (licence) {
        Licence.App -> LicenceSheet(stringResource(R.string.app_name), R.raw.licence_gpl3) { licence = null }
        Licence.Fonts -> LicenceSheet(stringResource(R.string.lic_fonts), R.raw.licence_ofl_racing_sans_one, R.raw.licence_ofl_inter, R.raw.licence_ofl_rajdhani) { licence = null }
        Licence.Icons -> LicenceSheet(stringResource(R.string.lic_icons), R.raw.licence_solar) { licence = null }
        null -> Unit
    }
    Sheets(sheet, { sheet = it }, {})
}

private enum class Licence { App, Fonts, Icons }

/** Console lab (43): dev build only, lives in app/src/dev. It takes the bike from Pillion while open. */
private fun openLab(context: android.content.Context) {
    runCatching { context.startActivity(android.content.Intent().setClassName(context, "app.pillion.ride.debug.DebugActivity")) }
}
