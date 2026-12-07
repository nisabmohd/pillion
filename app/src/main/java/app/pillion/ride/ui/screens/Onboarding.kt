package app.pillion.ride.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.pillion.ride.R
import app.pillion.ride.system.Perms
import app.pillion.ride.system.SystemPages
import app.pillion.ride.ui.components.BlockGap
import app.pillion.ride.ui.components.ButtonPair
import app.pillion.ride.ui.components.ButtonStyle
import app.pillion.ride.ui.components.ConsoleMirror
import app.pillion.ride.ui.components.FlowLine
import app.pillion.ride.ui.components.FootNote
import app.pillion.ride.ui.components.MirrorContent
import app.pillion.ride.ui.components.HeroText
import app.pillion.ride.ui.components.LogoTitle
import app.pillion.ride.ui.components.PageHead
import app.pillion.ride.ui.components.PillionButton
import app.pillion.ride.ui.components.PillionScreen
import app.pillion.ride.ui.components.PillionTopBar
import app.pillion.ride.ui.components.RowGroup
import app.pillion.ride.ui.components.RowSpec
import app.pillion.ride.ui.components.SectionHeader
import app.pillion.ride.ui.components.TileContent
import app.pillion.ride.ui.components.Trailing
import app.pillion.ride.ui.theme.Dimens

/** 01 Welcome. */
@Composable
fun WelcomeScreen(onStart: () -> Unit) {
    PillionScreen(
        bottom = {
            PillionButton(stringResource(R.string.get_started), onStart, Modifier.fillMaxWidth())
            FootNote(stringResource(R.string.unofficial), center = true)
        },
    ) {
        Spacer(Modifier.height(Dimens.TopBar + Dimens.TopGap))
        LogoTitle(stringResource(R.string.app_name))
        BlockGap(Dimens.TopGap)
        HeroText(stringResource(R.string.welcome_title), stringResource(R.string.welcome_line))
        BlockGap(Dimens.TopGap)
        // ConsoleMirror (01): what you'll get. A sample turn, not live data.
        val (number, unit) = splitUnit(stringResource(R.string.test_distance))
        ConsoleMirror(
            MirrorContent.Turn(
                R.drawable.ic_forward, false, number, unit,
                stringResource(R.string.welcome_sample_road), stringResource(R.string.welcome_sample_eta),
            ),
        )
        FlowLine(listOf(stringResource(R.string.google_maps), stringResource(R.string.app_name), stringResource(R.string.welcome_flow_console)))
    }
}

/** 02 A few permissions. Rows recheck when we come back from a system page. */
@Composable
fun PermissionsScreen(onBack: () -> Unit, onRestricted: () -> Unit, onContinue: () -> Unit) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var askedListener by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        tick++
        // Came back from notification access without it: on 13+ that's the restricted-settings wall.
        if (askedListener && !Perms.notificationAccess(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            askedListener = false
            onRestricted()
        }
        onPauseOrDispose { }
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onContinue() }

    // Re-read every permission whenever tick changes (resume, permission result).
    val nearby = remember(tick) { Perms.nearby(context) }
    val listener = remember(tick) { Perms.notificationAccess(context) }
    val phone = remember(tick) { Perms.phone(context) }
    val overlay = remember(tick) { Perms.overlay(context) }
    val battery = remember(tick) { Perms.batteryUnrestricted(context) }
    val ready = nearby && listener
    val allow = stringResource(R.string.allow)

    PillionScreen(
        topBar = { PillionTopBar(onBack = onBack) },
        bottom = {
            PillionButton(
                stringResource(R.string.continue_), {
                    if (!ready) return@PillionButton
                    if (!Perms.postNotifications(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notify.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        onContinue()
                    }
                },
                Modifier.fillMaxWidth(), style = if (ready) ButtonStyle.Primary else ButtonStyle.Off,
            )
        },
    ) {
        PageHead(stringResource(R.string.perms_title), stringResource(R.string.perms_line))
        RowGroup(
            RowSpec(
                stringResource(R.string.perm_nearby), stringResource(R.string.perm_nearby_line), TileContent.Icon(R.drawable.ic_bluetooth),
                trailing = if (nearby) Trailing.Check else Trailing.Button(allow),
                onClick = { if (!nearby) request.launch(Perms.nearby) },
            ),
            RowSpec(
                stringResource(R.string.perm_listener), stringResource(R.string.perm_listener_line), TileContent.Icon(R.drawable.ic_bell),
                trailing = if (listener) Trailing.Check else Trailing.Button(allow),
                onClick = { if (!listener) { askedListener = true; SystemPages.notificationAccess(context) } },
            ),
            RowSpec(
                stringResource(R.string.perm_phone), stringResource(R.string.perm_phone_line), TileContent.Icon(R.drawable.ic_phone),
                trailing = if (phone) Trailing.Check else Trailing.Button(allow),
                onClick = { if (!phone) request.launch(Perms.phone) },
            ),
            RowSpec(
                stringResource(R.string.perm_battery), stringResource(R.string.perm_battery_line), TileContent.Icon(R.drawable.ic_danger),
                trailing = if (battery) Trailing.Check else Trailing.Button(allow),
                onClick = { if (!battery) SystemPages.batteryOptimization(context) },
            ),
        )
        SectionHeader(stringResource(R.string.optional))
        RowGroup(
            RowSpec(
                stringResource(R.string.perm_overlay), stringResource(R.string.perm_overlay_line), TileContent.Icon(R.drawable.ic_widget),
                trailing = if (overlay) Trailing.Check else Trailing.Button(allow, primary = false),
                onClick = { if (!overlay) SystemPages.overlay(context) },
            ),
        )
    }
}

/** 03 One more step: Android's restricted settings for apps from outside the Play Store. */
@Composable
fun RestrictedScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    PillionScreen(
        topBar = { PillionTopBar(onBack = onBack) },
        bottom = {
            ButtonPair(
                stringResource(R.string.done), onBack,
                stringResource(R.string.open_app_info), { SystemPages.appInfo(context) },
            )
        },
    ) {
        PageHead(stringResource(R.string.restricted_title), stringResource(R.string.restricted_line))
        RowGroup(
            RowSpec(stringResource(R.string.restricted_1), stringResource(R.string.restricted_1_line), TileContent.Number(1)),
            RowSpec(stringResource(R.string.restricted_2), stringResource(R.string.restricted_2_line), TileContent.Number(2)),
            RowSpec(stringResource(R.string.restricted_3), stringResource(R.string.restricted_3_line), TileContent.Number(3)),
            RowSpec(stringResource(R.string.restricted_4), stringResource(R.string.restricted_4_line), TileContent.Number(4)),
        )
        BlockGap()
        FootNote(stringResource(R.string.restricted_note))
    }
}
