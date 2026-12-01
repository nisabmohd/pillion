package app.pillion.ride.debug

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pillion.ride.R
import app.pillion.console.ble.ConsoleLink
import app.pillion.console.protocol.Flavor

/**
 * Debug-only bench (src/debug, never in release). Deliberately plain Material: the component and
 * no-raw-values rules cover ui/, which this isn't.
 */
class DebugActivity : ComponentActivity() {

    private val vm: DebugViewModel by viewModels()

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}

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
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize()) { DebugScreen(vm) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DebugScreen(vm: DebugViewModel) {
    val state by vm.link.state.collectAsStateWithLifecycle()
    val devices by vm.devices.collectAsStateWithLifecycle()
    val scanning by vm.scanning.collectAsStateWithLifecycle()
    val all by vm.allDevices.collectAsStateWithLifecycle()
    val flavor by vm.flavor.collectAsStateWithLifecycle()
    val repeat by vm.repeatNav.collectAsStateWithLifecycle()
    val ringing by vm.ringing.collectAsStateWithLifecycle()
    val log by vm.log.collectAsStateWithLifecycle()
    val ready = state is ConsoleLink.State.Ready

    LazyColumn(
        Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { Text(stringResource(R.string.debug_title), style = MaterialTheme.typography.titleLarge) }
        item { Text(state.toString(), style = MaterialTheme.typography.bodyMedium) }

        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (scanning) {
                    OutlinedButton(vm::stopScan) { Text(stringResource(R.string.debug_stop_scan)) }
                } else {
                    Button(vm::scan) { Text(stringResource(R.string.debug_scan)) }
                }
                Toggle(stringResource(R.string.debug_all_devices), all) { vm.allDevices.value = it }
                if (state !is ConsoleLink.State.Idle) {
                    OutlinedButton(vm::disconnect) { Text(stringResource(R.string.debug_disconnect)) }
                }
            }
        }
        items(devices, key = { it.address }) { d ->
            Column(Modifier.fillMaxWidth().clickable { vm.connect(d) }.padding(vertical = 8.dp)) {
                Text(
                    (d.name ?: stringResource(R.string.debug_no_name)) + if (d.isConsole) "  ★" else "",
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text("${d.address}  ${d.rssi} dBm", style = MaterialTheme.typography.bodySmall)
            }
        }

        item { HorizontalDivider() }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Flavor.entries.forEach { f ->
                    FilterChip(selected = f == flavor, onClick = { vm.flavor.value = f }, label = { Text(f.name) })
                }
            }
        }
        item { Toggle(stringResource(R.string.debug_repeat_nav), repeat) { vm.repeatNav.value = it } }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Send(R.string.debug_right_350, ready, vm::right350)
                Send(R.string.debug_right_80, ready, vm::rightNear)
                Send(R.string.debug_roundabout, ready, vm::roundabout2)
                Send(R.string.debug_uturn, ready, vm::uturn)
                Send(R.string.debug_rerouting, ready, vm::rerouting)
                Send(R.string.debug_arrived, ready, vm::arrived)
                Send(R.string.debug_cancelled, ready, vm::cancelled)
                Send(R.string.debug_stop_nav, ready, vm::stopNav)
                Send(if (ringing) R.string.debug_call_stop else R.string.debug_call, ready, vm::toggleCall)
                Send(R.string.debug_missed, ready, vm::missed)
                Send(R.string.debug_sms, ready, vm::sms)
                Send(R.string.debug_battery, ready, vm::battery)
                Send(R.string.debug_fake_bike, true) { vm.fakeBike() }
                Send(R.string.debug_fake_ride, true) { vm.fakeRide() }
                Send(R.string.debug_fake_arrive, true) { vm.fakeArrive() }
            }
        }

        item { HorizontalDivider() }
        items(log) { line ->
            Text(line, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
        }
    }
}

@Composable
private fun Send(label: Int, enabled: Boolean, onClick: () -> Unit) {
    FilledTonalButton(onClick, enabled = enabled) { Text(stringResource(label)) }
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Switch(checked, onChange)
        Text(label)
    }
}
