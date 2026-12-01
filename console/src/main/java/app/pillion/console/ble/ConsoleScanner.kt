package app.pillion.console.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.ParcelUuid
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Finds consoles by their service UUID (FEFB or the alternate vendor). Some consoles may not
 * advertise the service (open question 2), so [scan] can also list every BLE device nearby.
 * Callers must hold BLUETOOTH_SCAN (12+) or location (≤ 11).
 */
class ConsoleScanner(context: Context) {

    data class Found(val device: BluetoothDevice, val name: String?, val rssi: Int, val isConsole: Boolean) {
        val address: String get() = device.address
    }

    private val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter

    /** Emits the growing list of devices seen, consoles first, strongest first. */
    @SuppressLint("MissingPermission")
    fun scan(onlyConsoles: Boolean = true): Flow<List<Found>> = callbackFlow {
        val scanner = adapter?.takeIf { it.isEnabled }?.bluetoothLeScanner
        if (scanner == null) {
            close(IllegalStateException("Bluetooth is off"))
            return@callbackFlow
        }
        val seen = LinkedHashMap<String, Found>()
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val uuids = result.scanRecord?.serviceUuids.orEmpty()
                val found = Found(
                    device = result.device,
                    name = result.scanRecord?.deviceName ?: result.device.name,
                    rssi = result.rssi,
                    isConsole = uuids.any { it == SERVICE_TIO || it == SERVICE_ALT },
                )
                seen[found.address] = found
                trySend(seen.values.sortedWith(compareBy<Found>({ !it.isConsole }, { -it.rssi })))
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) = results.forEach { onScanResult(0, it) }

            override fun onScanFailed(errorCode: Int) {
                close(IllegalStateException("Scan failed: $errorCode"))
            }
        }
        val filters = if (onlyConsoles) {
            listOf(SERVICE_TIO, SERVICE_ALT).map { ScanFilter.Builder().setServiceUuid(it).build() }
        } else {
            emptyList()
        }
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        scanner.startScan(filters, settings, callback)
        awaitClose { runCatching { scanner.stopScan(callback) } }
    }

    /** Waits for one saved bike by its address (reconnect). Low power, works with the screen off. */
    @SuppressLint("MissingPermission")
    fun scanFor(address: String): Flow<Found> = callbackFlow {
        val scanner = adapter?.takeIf { it.isEnabled }?.bluetoothLeScanner
        if (scanner == null) {
            close(IllegalStateException("Bluetooth is off"))
            return@callbackFlow
        }
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                trySend(Found(result.device, result.scanRecord?.deviceName ?: result.device.name, result.rssi, true))
            }

            override fun onScanFailed(errorCode: Int) {
                close(IllegalStateException("Scan failed: $errorCode"))
            }
        }
        val filter = ScanFilter.Builder().setDeviceAddress(address).build()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_BALANCED).build()
        scanner.startScan(listOf(filter), settings, callback)
        awaitClose { runCatching { scanner.stopScan(callback) } }
    }

    /** A bike we've met before, without scanning (direct connect). */
    fun device(address: String): BluetoothDevice? = runCatching { adapter?.getRemoteDevice(address) }.getOrNull()

    val isBluetoothOn: Boolean get() = adapter?.isEnabled == true

    private companion object {
        val SERVICE_TIO = ParcelUuid(ConsoleGatt.TIO.service)
        val SERVICE_ALT = ParcelUuid(ConsoleGatt.ALT.service)
    }
}
