package app.pillion.ride.debug

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import kotlinx.coroutines.delay
import app.pillion.ride.ui.screens.ConsoleTestScreen
import app.pillion.ride.ui.components.Tag
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pillion.console.ble.ConsoleLink
import app.pillion.console.protocol.Maneuver
import app.pillion.ride.R
import app.pillion.ride.container
import app.pillion.ride.ui.components.Banner
import app.pillion.ride.ui.components.ButtonSize
import app.pillion.ride.ui.components.DisabledArea
import app.pillion.ride.ui.components.ButtonStyle
import app.pillion.ride.ui.components.FootNote
import app.pillion.ride.ui.components.InSheet
import app.pillion.ride.ui.components.PillionButton
import app.pillion.ride.ui.components.PillionScreen
import app.pillion.ride.ui.components.PillionSwitch
import app.pillion.ride.ui.components.PillionTopBar
import app.pillion.ride.ui.components.RowGroup
import app.pillion.ride.ui.components.RowSpec
import app.pillion.ride.ui.components.SectionHeader
import app.pillion.ride.ui.components.TileContent
import app.pillion.ride.ui.components.Trailing
import app.pillion.ride.ui.screens.ConsoleTestOrder
import app.pillion.ride.ui.screens.labelRes
import app.pillion.ride.ui.theme.Alphas
import app.pillion.ride.ui.theme.Dimens
import app.pillion.ride.ui.theme.PillionColors
import app.pillion.ride.ui.theme.PillionTheme
import app.pillion.ride.ui.theme.PillionType
import app.pillion.ride.ui.theme.Shapes
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Console lab (43). Dev build only, opened from Settings › Developer or a long-press on About's version. */
class DebugActivity : ComponentActivity() {

    private val vm: DebugViewModel by viewModels()

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        permissions.launch(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
            } else {
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
            },
        )
        setContent {
            PillionTheme {
                // 43 Test my bike: the onboarding test on Pillion's own link. 44 Advanced: the raw
                // controls on the lab's own link; only then does Pillion let go of the bike (B2).
                var advanced by rememberSaveable { mutableStateOf(false) }
                LaunchedEffect(advanced) {
                    if (advanced) {
                        container.ride.heldByLab.value = true
                        delay(HANDOVER_MS) // let Pillion's link close before the lab dials
                        vm.connect()
                    } else {
                        vm.disconnect()
                        container.ride.heldByLab.value = false
                    }
                }
                if (advanced) {
                    BackHandler { advanced = false }
                    ConsoleLab(vm, onBack = { advanced = false }, actions = labActions())
                } else {
                    ConsoleTestScreen(
                        onBack = ::finish, onDone = ::finish, onFeedback = ::finish,
                        title = stringResource(R.string.lab_title), firstLine = stringResource(R.string.lab_line),
                        topAction = {
                            PillionButton(
                                stringResource(R.string.advanced), { advanced = true },
                                style = ButtonStyle.Tonal, size = ButtonSize.Small, icon = R.drawable.ic_code,
                            )
                        },
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        container.ride.screenStarted()
        app.pillion.ride.ride.RideService.start(this) // the test runs on Pillion's link
    }

    override fun onStop() {
        super.onStop()
        container.ride.screenStopped()
    }

    private fun labActions() = LabActions(
        copy = {
            getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Pillion log", vm.logText()))
        },
        share = { f ->
            val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            if (f.uri != null) {
                send.putExtra(Intent.EXTRA_STREAM, f.uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else {
                send.putExtra(Intent.EXTRA_TEXT, f.file?.readText().orEmpty())
            }
            runCatching { startActivity(Intent.createChooser(send, f.name)) }
        },
        openFolder = {
            val uri = Uri.parse("content://com.android.externalstorage.documents/document/primary%3ADownload%2FPillion%2Flogs")
            val ok = runCatching {
                startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, DocumentsContract.Document.MIME_TYPE_DIR))
            }.isSuccess
            if (!ok) runCatching { startActivity(Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS)) }
        },
    )

    /** Hand the bike back to Pillion. */
    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) {
            vm.disconnect()
            container.ride.heldByLab.value = false
        }
    }
}

private const val HANDOVER_MS = 600L

class LabActions(val copy: () -> Unit, val share: (DebugViewModel.LogFile) -> Unit, val openFolder: () -> Unit)

private val Maneuvers = listOf(
    Maneuver.LEFT to "Left", Maneuver.RIGHT to "Right", Maneuver.SLIGHT_LEFT to "Slight L", Maneuver.SLIGHT_RIGHT to "Slight R",
    Maneuver.SHARP_LEFT to "Sharp L", Maneuver.SHARP_RIGHT to "Sharp R", Maneuver.KEEP_LEFT to "Keep L", Maneuver.KEEP_RIGHT to "Keep R",
    Maneuver.STRAIGHT to "Straight", Maneuver.UTURN to "U-turn", Maneuver.RAMP_LEFT to "Ramp L", Maneuver.RAMP_RIGHT to "Ramp R",
    Maneuver.MERGE to "Merge", Maneuver.ROUNDABOUT to "Roundabout", Maneuver.REROUTING to "Reroute", Maneuver.ARRIVED to "Arrived",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConsoleLab(vm: DebugViewModel, onBack: () -> Unit, actions: LabActions) {
    val state by vm.link.state.collectAsStateWithLifecycle()
    val flavor by vm.flavor.collectAsStateWithLifecycle()
    val maneuver by vm.maneuver.collectAsStateWithLifecycle()
    val distance by vm.distance.collectAsStateWithLifecycle()
    val exit by vm.exit.collectAsStateWithLifecycle()
    val road by vm.road.collectAsStateWithLifecycle()
    val arrive by vm.arrive.collectAsStateWithLifecycle()
    val repeating by vm.repeating.collectAsStateWithLifecycle()
    val caller by vm.caller.collectAsStateWithLifecycle()
    val missed by vm.missed.collectAsStateWithLifecycle()
    val ringing by vm.ringing.collectAsStateWithLifecycle()
    val sms by vm.sms.collectAsStateWithLifecycle()
    val battery by vm.batteryLevel.collectAsStateWithLifecycle()
    val song by vm.song.collectAsStateWithLifecycle()
    val album by vm.album.collectAsStateWithLifecycle()
    val volume by vm.volume.collectAsStateWithLifecycle()
    val playing by vm.playing.collectAsStateWithLifecycle()
    val record by vm.record.collectAsStateWithLifecycle()
    val log by vm.log.collectAsStateWithLifecycle()
    val saved by vm.saved.collectAsStateWithLifecycle()
    val ready = state is ConsoleLink.State.Ready
    val rich = flavor.isRich

    PillionScreen(topBar = { PillionTopBar(title = stringResource(R.string.advanced), onBack = onBack, trailing = { Tag("DEBUG") }) }) {
        FootNote("Send any frame, see what comes back. Debug builds only.")
        if (!ready && vm.bikeName != null && state !is ConsoleLink.State.Connecting && state !is ConsoleLink.State.Handshaking) {
            Banner(R.drawable.ic_bluetooth, "Bike disconnected", "Turn the key on", "Reconnect") { vm.connect() }
        }
        LabCard {
            Text(statusText(state, vm.bikeName), style = PillionType.bodySmall, color = PillionColors.Muted)
            LabButtons {
                if (ready || state is ConsoleLink.State.Connecting || state is ConsoleLink.State.Handshaking) {
                    LabButton("Disconnect", vm::disconnect)
                } else {
                    LabButton("Connect", vm::connect, primary = true)
                }
            }
        }
        Segmented(ConsoleTestOrder.map { androidx.compose.ui.res.stringResource(it.labelRes) }, ConsoleTestOrder.indexOf(flavor)) {
            vm.flavor.value = ConsoleTestOrder[it]
        }

        DisabledArea(!ready) { Column {
        SectionHeader("Navigation")
        LabCard {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.InlineGap), verticalArrangement = Arrangement.spacedBy(Dimens.InlineGap)) {
                Maneuvers.forEach { (m, name) -> LabChip("$name · ${m.letter}", m == maneuver) { vm.maneuver.value = m } }
            }
            Stepper("Distance", "$distance m", { vm.distance.value = step(distance, -1) }, { vm.distance.value = step(distance, 1) })
            Stepper("Roundabout exit", "$exit", { vm.exit.value = (exit - 1).coerceAtLeast(1) }, { vm.exit.value = (exit + 1).coerceAtMost(9) })
            LabField("Road name (Type 1 only)", road, enabled = rich) { vm.road.value = it }
            LabField("Arrive at", arrive) { vm.arrive.value = it }
            LabButtons {
                LabButton("Send once", vm::sendOnce)
                LabButton("Resend every 0.8 s", vm::toggleRepeat, primary = repeating, icon = R.drawable.ic_refresh)
            }
        }

        SectionHeader("Calls")
        LabCard {
            LabField("Caller name", caller) { vm.caller.value = it }
            Stepper("Missed calls", "$missed", { vm.missed.value = (missed - 1).coerceAtLeast(0) }, { vm.missed.value = missed + 1 })
            LabButtons {
                LabButton("Ring", vm::ring, primary = ringing, icon = R.drawable.ic_phone)
                LabButton("In call", vm::inCall)
                LabButton("End", vm::endCall)
                LabButton("Missed", vm::sendMissed)
            }
        }

        SectionHeader("SMS and battery")
        LabCard {
            Stepper("SMS count", "$sms", { vm.sms.value = (sms - 1).coerceAtLeast(0) }, { vm.sms.value = sms + 1 })
            Text("Phone battery", style = PillionType.bodySmall, color = PillionColors.Muted)
            Segmented(listOf("0", "1", "2", "3", "4"), battery) { vm.batteryLevel.value = it }
            LabButtons {
                LabButton("Send SMS count", vm::sendSms)
                LabButton("Send battery", vm::sendBattery)
            }
        }

        SectionHeader("Music (Type 1 only)")
        Faded(!rich) {
            LabCard {
                LabField("Song", song, enabled = rich) { vm.song.value = it }
                LabField("Album", album, enabled = rich) { vm.album.value = it }
                Stepper(
                    "Volume", "$volume", { vm.volume.value = (volume - 1).coerceAtLeast(0) },
                    { vm.volume.value = (volume + 1).coerceAtMost(DebugViewModel.MAX_VOLUME) },
                )
                LabButtons {
                    LabButton("Playing", { if (rich) vm.music(play = true) }, primary = rich && playing, icon = R.drawable.ic_play)
                    LabButton("Paused", { if (rich) vm.music(play = false) }, primary = rich && !playing, icon = R.drawable.ic_stop)
                    LabButton("Prev", { if (rich) vm.music(newTrack = true) })
                    LabButton("Next", { if (rich) vm.music(newTrack = true) })
                }
            }
        }

        } }

        SectionHeader("Live log")
        LabCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Record to file", style = PillionType.titleSmall, color = PillionColors.OnSurface)
                    Text("Downloads/${DebugViewModel.FOLDER}", style = PillionType.bodySmall, color = PillionColors.Muted)
                }
                PillionSwitch(record, { vm.record.value = it })
            }
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.SmallGap)) {
                if (log.isEmpty()) Text("Nothing yet", style = PillionType.bodySmall, color = PillionColors.Muted)
                log.takeLast(LOG_ON_SCREEN).forEach { Text(it, style = PillionType.bodySmall, color = PillionColors.OnSurface) }
            }
            LabButtons {
                LabButton("Save log", { vm.saveLog() }, primary = true, icon = R.drawable.ic_send)
                LabButton("Copy", actions.copy, icon = R.drawable.ic_code)
                PillionButton("Clear", vm::clearLog, style = ButtonStyle.DangerTonal, size = ButtonSize.Small)
            }
        }

        SectionHeader("UI checks")
        LabCard {
            Text("A fake bike that always shows as connected. For Home, Maps, bubble and notification without a console.", style = PillionType.bodySmall, color = PillionColors.Muted)
            LabButtons {
                LabButton("Fake bike", { vm.fakeBike() }, primary = true)
                LabButton("Remove fake bike", { vm.forgetFakeBike() })
            }
        }

        SectionHeader("Saved logs")
        val fmt = DateTimeFormatter.ofPattern("d MMM · HH:mm")
        val context = androidx.compose.ui.platform.LocalContext.current
        RowGroup(
            saved.map { f ->
                RowSpec(
                    Instant.ofEpochMilli(f.modified).atZone(ZoneId.systemDefault()).format(fmt),
                    "${f.name} · ${Formatter.formatShortFileSize(context, f.size)}",
                    TileContent.Icon(R.drawable.ic_letter), trailing = Trailing.Chevron, key = f.name,
                    onClick = { actions.share(f) },
                )
            } + RowSpec("Open logs folder", lead = TileContent.Icon(R.drawable.ic_map), trailing = Trailing.Chevron, onClick = actions.openFolder),
        )
    }
}

private fun statusText(state: ConsoleLink.State, bike: String?): String = when (state) {
    is ConsoleLink.State.Ready -> "Connected to ${state.name ?: bike} · mtu ${state.mtu}"
    is ConsoleLink.State.Connecting, is ConsoleLink.State.Handshaking -> "Connecting to ${bike ?: "bike"}…"
    is ConsoleLink.State.Disconnected -> "Not connected: ${state.reason}"
    else -> if (bike == null) "No bike saved. Pair one in Pillion first." else "Not connected"
}

/** Distance steps: 10 m under 200 (the lowercase "near" letter), 50 m under 1 km, then 500 m. */
private fun step(m: Int, dir: Int): Int {
    val size = when {
        m < 200 || (m == 200 && dir < 0) -> 10
        m < 1000 || (m == 1000 && dir < 0) -> 50
        else -> 500
    }
    return (m + dir * size).coerceIn(0, 99_000)
}

private const val LOG_ON_SCREEN = 40

// ---------------------------------------------------------------- lab parts (43, docs/COMPONENTS.md)

/** surface1 card; rows inside surface2, buttons surface3 (same as sheets). */
@Composable
private fun LabCard(content: @Composable ColumnScope.() -> Unit) {
    InSheet {
        Column(
            Modifier.fillMaxWidth().clip(Shapes.Surface).background(PillionColors.Surface1).padding(Dimens.BlockGap),
            verticalArrangement = Arrangement.spacedBy(Dimens.InlineGap),
            content = content,
        )
    }
}

@Composable
private fun Faded(on: Boolean, content: @Composable () -> Unit) {
    Box(if (on) Modifier.alpha(Alphas.Disabled) else Modifier) { content() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LabButtons(content: @Composable () -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().padding(top = Dimens.SmallGap),
        horizontalArrangement = Arrangement.spacedBy(Dimens.InlineGap),
        verticalArrangement = Arrangement.spacedBy(Dimens.InlineGap),
    ) { content() }
}

@Composable
private fun LabButton(label: String, onClick: () -> Unit, primary: Boolean = false, icon: Int? = null) =
    PillionButton(label, onClick, style = if (primary) ButtonStyle.Primary else ButtonStyle.Tonal, size = ButtonSize.Small, icon = icon)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LabChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = Dimens.ButtonSmall).clip(Shapes.Pill)
            .background(if (selected) PillionColors.OnSurface else PillionColors.Surface2)
            .combinedClickable(role = Role.RadioButton, onClick = onClick).padding(horizontal = Dimens.ChipPadding),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = PillionType.buttonSmall, color = if (selected) PillionColors.OnPrimary else PillionColors.OnSurface) }
}

/** SegmentedControl: pills in a surface1 track, selected = white. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = Dimens.InlineGap).clip(Shapes.Pill).background(PillionColors.Surface1).padding(Dimens.SmallGap),
    ) {
        options.forEachIndexed { i, label ->
            Box(
                Modifier.weight(1f).heightIn(min = Dimens.ButtonMid).clip(Shapes.Pill)
                    .background(if (i == selected) PillionColors.OnSurface else PillionColors.Surface1)
                    .combinedClickable(role = Role.RadioButton, onClick = { onSelect(i) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label, style = PillionType.buttonSmall, textAlign = TextAlign.Center,
                    color = if (i == selected) PillionColors.OnPrimary else PillionColors.OnSurface,
                )
            }
        }
    }
}

/** Stepper: label · − value + (40 circles) on a surface2 row. */
@Composable
private fun Stepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dimens.RowOneLine).clip(Shapes.Surface).background(PillionColors.Surface2)
            .padding(horizontal = Dimens.RowPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.InlineGap),
    ) {
        Text(label, style = PillionType.titleSmall, color = PillionColors.OnSurface, modifier = Modifier.weight(1f))
        Round("−", onMinus)
        Text(value, style = PillionType.titleSmall, color = PillionColors.OnSurface, textAlign = TextAlign.Center)
        Round("+", onPlus)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Round(sign: String, onClick: () -> Unit) {
    Box(
        Modifier.size(Dimens.Chip).clip(Shapes.Circle).border(Dimens.Hairline, PillionColors.Muted, Shapes.Circle)
            .combinedClickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(sign, style = PillionType.titleSmall, color = PillionColors.OnSurface) }
}

/** A labelled text field on a surface2 row. */
@Composable
private fun LabField(label: String, value: String, enabled: Boolean = true, onChange: (String) -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(Shapes.Surface).background(PillionColors.Surface2)
            .padding(horizontal = Dimens.RowPadding, vertical = Dimens.BlockGap),
        verticalArrangement = Arrangement.spacedBy(Dimens.SmallGap),
    ) {
        Text(label, style = PillionType.bodySmall, color = PillionColors.Muted)
        BasicTextField(
            value, onChange, enabled = enabled, singleLine = true,
            textStyle = PillionType.titleSmall.copy(color = PillionColors.OnSurface),
            cursorBrush = SolidColor(PillionColors.OnSurface),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

