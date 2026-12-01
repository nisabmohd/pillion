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
fun SettingsScreen(onBack: () -> Unit, onPair: () -> Unit, onAlerts: () -> Unit, onAbout: () -> Unit) {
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
                inverted = true, trailing = Trailing.Chevron, onClick = { sheet = OpenSheet.Support(weekly = false) },
            ),
            RowSpec(
                stringResource(R.string.about), stringResource(R.string.version, BuildConfig.VERSION_NAME), TileContent.Icon(R.drawable.ic_info),
                trailing = Trailing.Chevron, onClick = onAbout,
            ),
        )
        BlockGap()
    }
    Sheets(sheet, { sheet = it }, onPair)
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
    PillionScreen(topBar = { PillionTopBar(stringResource(R.string.about), onBack = onBack) }) {
        LogoTitle(stringResource(R.string.app_name), stringResource(R.string.about_line, BuildConfig.VERSION_NAME))
        BlockGap()
        WarningCard(stringResource(R.string.unofficial_app), stringResource(R.string.about_warning))
        SectionHeader(stringResource(R.string.section_project))
        RowGroup(
            RowSpec(
                stringResource(R.string.source_code), stringResource(R.string.on_github), TileContent.Icon(R.drawable.ic_code),
                trailing = Trailing.Chevron, onClick = { Links.open(context, Links.GITHUB) },
            ),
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
                stringResource(R.string.lic_font), stringResource(R.string.lic_font_line), TileContent.Icon(R.drawable.ic_info),
                trailing = Trailing.Chevron, onClick = { Links.open(context, FONT_URL) },
            ),
            RowSpec(
                stringResource(R.string.lic_icons), stringResource(R.string.lic_icons_line), TileContent.Icon(R.drawable.ic_info),
                trailing = Trailing.Chevron, onClick = { Links.open(context, ICONS_URL) },
            ),
            RowSpec(
                stringResource(R.string.lic_app), stringResource(R.string.lic_app_line), TileContent.Icon(R.drawable.ic_code),
                trailing = Trailing.Chevron, onClick = { Links.open(context, Links.GITHUB + "/blob/main/LICENSE") },
            ),
        )
        BlockGap()
    }
    Sheets(sheet, { sheet = it }, {})
}

private const val FONT_URL = "https://github.com/floriankarsten/space-grotesk"
private const val ICONS_URL = "https://icon-sets.iconify.design/solar/"
