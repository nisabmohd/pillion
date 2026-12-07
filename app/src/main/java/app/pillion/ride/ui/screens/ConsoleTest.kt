package app.pillion.ride.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pillion.console.protocol.Flavor
import app.pillion.ride.R
import app.pillion.ride.container
import app.pillion.ride.ride.Ride
import app.pillion.ride.ui.components.Banner
import app.pillion.ride.ui.components.BlockGap
import app.pillion.ride.ui.components.ButtonPair
import app.pillion.ride.ui.components.ButtonStyle
import app.pillion.ride.ui.components.ConsoleMirror
import app.pillion.ride.ui.components.PageHead
import app.pillion.ride.ui.components.PillionScreen
import app.pillion.ride.ui.components.PillionTopBar
import app.pillion.ride.ui.components.RowGroup
import app.pillion.ride.ui.components.RowSpec
import app.pillion.ride.ui.components.SectionHeader
import app.pillion.ride.ui.components.StepBar
import app.pillion.ride.ui.components.TextLink
import app.pillion.ride.ui.components.TileContent
import app.pillion.ride.ui.components.Trailing
import kotlinx.coroutines.launch

/**
 * 07 / 08 / 09 Console test. Sends a right turn in each console type (Full → Turns + calls →
 * Turns only) every 800 ms until the rider says it showed. Optional: skip while not connected.
 */
@Composable
fun ConsoleTestScreen(
    onBack: () -> Unit,
    onDone: () -> Unit,
    onFeedback: () -> Unit,
    /** Test my bike (43) reuses this screen with its own title, first line and an Advanced pill. */
    title: String? = null,
    firstLine: String? = null,
    topAction: (@Composable () -> Unit)? = null,
) {
    val context = LocalContext.current
    val c = context.container
    val settings by c.settings.state.collectAsStateWithLifecycle()
    val connection by c.ride.connection.collectAsStateWithLifecycle()
    val connected = connection == Ride.Connection.Connected
    val scope = rememberCoroutineScope()
    var step by rememberSaveable { mutableStateOf(0) }
    var nothing by rememberSaveable { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    val type = ConsoleTestOrder[step]
    val last = step == ConsoleTestOrder.lastIndex

    LaunchedEffect(step, nothing, connected) {
        if (connected && !nothing) c.ride.startConsoleTest(type) else c.ride.stopConsoleTest()
    }
    DisposableEffect(Unit) { onDispose { c.ride.stopConsoleTest() } }

    fun save(f: Flavor) = scope.launch {
        c.settings.setFlavor(f)
        onDone()
    }

    fun restart() {
        step = 0
        nothing = false
    }

    if (nothing) {
        PillionScreen(
            topBar = { PillionTopBar(onBack = onBack) },
            bottom = { ButtonPair(stringResource(R.string.skip_for_now), { save(Flavor.MUSIC) }, stringResource(R.string.test_again), ::restart) },
        ) {
            PageHead(stringResource(R.string.nothing_title), stringResource(R.string.nothing_line))
            RowGroup(
                RowSpec(stringResource(R.string.nothing_key), stringResource(R.string.nothing_key_line), TileContent.Icon(R.drawable.ic_bolt)),
                RowSpec(stringResource(R.string.nothing_app), stringResource(R.string.nothing_app_line), TileContent.Icon(R.drawable.ic_close)),
                RowSpec(
                    stringResource(R.string.nothing_pick), stringResource(R.string.nothing_pick_line), TileContent.Icon(R.drawable.ic_widget),
                    trailing = Trailing.Chevron, onClick = { picking = true },
                ),
            )
            SectionHeader(stringResource(R.string.still_stuck))
            RowGroup(
                RowSpec(
                    stringResource(R.string.send_feedback), stringResource(R.string.send_feedback_console), TileContent.Icon(R.drawable.ic_letter),
                    trailing = Trailing.Chevron, onClick = onFeedback,
                ),
            )
        }
    } else {
        val line = when {
            step == 0 -> R.string.test_line_first
            last -> R.string.test_line_last
            else -> R.string.test_line_second
        }
        PillionScreen(
            topBar = { PillionTopBar(onBack = onBack, trailing = topAction) },
            bottom = {
                if (connected) {
                    TextLink(stringResource(R.string.test_again_send), R.drawable.ic_refresh) { c.ride.startConsoleTest(type) }
                    ButtonPair(
                        stringResource(if (last) R.string.test_no_last else R.string.test_no_next),
                        { if (last) nothing = true else step++ },
                        stringResource(R.string.test_yes), { save(type) },
                    )
                } else {
                    // Optional step: the bike may not be on yet. Skip keeps the current type.
                    ButtonPair(
                        stringResource(R.string.skip_for_now), onDone,
                        stringResource(R.string.test_connecting), {}, rightStyle = ButtonStyle.Off,
                    )
                }
            },
        ) {
            if (!connected) {
                // docs/STATES.md: the test needs the bike. Banner + Send disabled; Skip still works.
                BlockGap()
                Banner(
                    R.drawable.ic_bluetooth, stringResource(R.string.bike_disconnected), stringResource(R.string.offline_line),
                    stringResource(R.string.reconnect),
                ) { c.ride.reconnect() }
            }
            PageHead(title ?: stringResource(R.string.test_title), if (step == 0 && firstLine != null) firstLine else stringResource(line))
            StepBar(
                stringResource(R.string.test_step, step + 1, ConsoleTestOrder.size, stringResource(type.labelRes)),
                ConsoleTestOrder.size, step,
            )
            SectionHeader(stringResource(R.string.test_should_see))
            ConsoleMirror(mirrorTest(context, withRoad = type.isRich))
            BlockGap()
        }
    }

    if (picking) {
        ConsoleTypeSheet(
            settings.flavor, onDismiss = { picking = false },
            onPick = { f -> scope.launch { c.settings.setFlavor(f) } },
            onRunTest = { picking = false; restart() },
            canTest = connected,
        )
    }
}
