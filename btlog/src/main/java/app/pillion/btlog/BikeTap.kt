package app.pillion.btlog

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanRecord
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import java.util.UUID

/**
 * Connects to one bike and logs everything it can see: adverts, every service / characteristic /
 * descriptor with its handle, every readable value, every notification and indication (hex +
 * text), MTU, RSSI, and every connect / drop with its status code. Reconnects by itself.
 *
 * Generic for any vehicle. On a console with a known Hero-style service it also grants credits,
 * like Pillion does, or the console never sends its events.
 */
@SuppressLint("MissingPermission")
internal class BikeTap(private val context: Context, private val address: String) {

    private class Known(val label: String, val service: UUID, val txData: UUID, val rxCredits: UUID)

    private val thread = HandlerThread("bike").apply { start() }
    private val handler = Handler(thread.looper)
    private val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter

    private var gatt: BluetoothGatt? = null
    private var stopped = false
    private var attempt = 0
    private var connectedAt = 0L

    private val ops = ArrayDeque<Pair<String, () -> Boolean>>()
    private var current: String? = null

    private var lastAdvert: String? = null
    private var adverts = 0

    private var grantChar: BluetoothGattCharacteristic? = null
    private var dataUuid: UUID? = null
    private var eventsSinceGrant = 0

    fun start() {
        handler.post {
            log("bike $address")
            scanThenConnect()
        }
    }

    fun stop() {
        handler.post {
            stopped = true
            stopScan()
            closeGatt()
            log("bike: stopped")
            thread.quitSafely()
        }
    }

    private fun log(message: String) = Recorder.log("bike", message)

    // ---------------------------------------------------------------- adverts

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            handler.post { advert(result) }
        }

        override fun onScanFailed(errorCode: Int) {
            handler.post { log("scan failed code=$errorCode") }
        }
    }

    private fun scanThenConnect() {
        if (stopped) return
        val scanner = adapter?.takeIf { it.isEnabled }?.bluetoothLeScanner
        if (scanner == null) {
            log("Bluetooth is off, retry in ${RETRY_MS / 1000} s")
            handler.postDelayed({ scanThenConnect() }, RETRY_MS)
            return
        }
        lastAdvert = null
        adverts = 0
        log("listening for adverts (${SCAN_MS / 1000} s)")
        val filter = ScanFilter.Builder().setDeviceAddress(address).build()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        runCatching { scanner.startScan(listOf(filter), settings, scanCallback) }
            .onFailure { log("scan: ${it.message}") }
        handler.postDelayed({
            stopScan()
            log("adverts heard: $adverts")
            connect()
        }, SCAN_MS)
    }

    private fun stopScan() {
        runCatching { adapter?.bluetoothLeScanner?.stopScan(scanCallback) }
    }

    private fun advert(r: ScanResult) {
        adverts++
        val record = r.scanRecord
        val raw = record?.bytes?.let(::trimAdvert)?.hex().orEmpty()
        if (raw == lastAdvert) return // same advert again: only log changes
        lastAdvert = raw
        log(
            "advert rssi=${r.rssi} name=${record?.deviceName} connectable=${r.isConnectable} " +
                "services=${record?.serviceUuids.orEmpty()} maker=${maker(record)} raw=$raw",
        )
    }

    /** Scan records come zero-padded to 62 bytes: keep the AD structures only. */
    private fun trimAdvert(bytes: ByteArray): ByteArray {
        var i = 0
        while (i < bytes.size) {
            val len = bytes[i].toInt() and 0xFF
            if (len == 0) break
            i += len + 1
        }
        return bytes.copyOf(minOf(i, bytes.size))
    }

    private fun maker(record: ScanRecord?): String {
        val data = record?.manufacturerSpecificData ?: return "-"
        return (0 until data.size()).joinToString(",") { "0x%04X:%s".format(data.keyAt(it), data.valueAt(it)?.hex()) }
            .ifEmpty { "-" }
    }

    // ---------------------------------------------------------------- connection

    private fun connect() {
        if (stopped) return
        val device = runCatching { adapter?.getRemoteDevice(address) }.getOrNull()
        if (device == null) {
            log("no such device, retry in ${RETRY_MS / 1000} s")
            handler.postDelayed({ scanThenConnect() }, RETRY_MS)
            return
        }
        attempt++
        log("connect #$attempt name=${device.name} bond=${bondName(device.bondState)}")
        gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
    }

    private fun closeGatt() {
        handler.removeCallbacks(opTimeout)
        handler.removeCallbacks(rssiTick)
        ops.clear()
        current = null
        grantChar = null
        dataUuid = null
        gatt?.let { runCatching { it.disconnect() }; runCatching { it.close() } }
        gatt = null
    }

    private fun stateChanged(g: BluetoothGatt, status: Int, newState: Int) {
        if (g != gatt) {
            runCatching { g.close() }
            return
        }
        log("state ${stateName(newState)} status=$status (${statusName(status)})")
        when (newState) {
            BluetoothProfile.STATE_CONNECTED -> {
                connectedAt = SystemClock.elapsedRealtime()
                enqueue("mtu $MTU") { g.requestMtu(MTU) }
                enqueue("discover") { g.discoverServices() }
            }
            BluetoothProfile.STATE_DISCONNECTED -> {
                if (connectedAt > 0) log("was connected ${(SystemClock.elapsedRealtime() - connectedAt) / 1000} s")
                connectedAt = 0
                closeGatt()
                if (!stopped) {
                    log("retry in ${RETRY_MS / 1000} s")
                    handler.postDelayed({ scanThenConnect() }, RETRY_MS)
                }
            }
        }
    }

    private fun discovered(g: BluetoothGatt, status: Int) {
        log("discovery status=$status, ${g.services.size} services")
        for (s in g.services) {
            val kind = if (s.type == BluetoothGattService.SERVICE_TYPE_PRIMARY) "primary" else "secondary"
            log("service ${s.uuid} $kind handle=0x%04X".format(s.instanceId))
            for (c in s.characteristics) {
                log("  char ${c.uuid} handle=0x%04X %s".format(c.instanceId, props(c.properties)))
                for (d in c.descriptors) log("    desc ${d.uuid}")
            }
        }
        // Values: model, firmware, serial etc. tell vehicles apart. Skip GAP/GATT (Android blocks those).
        for (s in g.services) {
            if (s.uuid == GAP || s.uuid == GATT_SERVICE) continue
            for (c in s.characteristics) {
                if (c.properties and BluetoothGattCharacteristic.PROPERTY_READ != 0) {
                    enqueue("read ${short(c.uuid)}") { g.readCharacteristic(c) }
                }
            }
        }
        for (s in g.services) for (c in s.characteristics) {
            val notify = c.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0
            val indicate = c.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0
            if (notify || indicate) {
                val value = if (notify) BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE else BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                enqueue("subscribe ${short(c.uuid)} ${if (notify) "notify" else "indicate"}") { subscribe(g, c, value) }
            }
        }
        val known = KNOWN.firstNotNullOfOrNull { k -> g.getService(k.service)?.let { k to it } }
        if (known != null) {
            val (k, service) = known
            grantChar = service.getCharacteristic(k.rxCredits)
            dataUuid = k.txData
            log("known console service ${k.label}: granting $CREDITS credits so it sends events")
            grantChar?.let { c -> enqueue("grant $CREDITS credits") { write(g, c, byteArrayOf(CREDITS.toByte())) } }
        }
        handler.postDelayed(rssiTick, RSSI_MS)
    }

    private fun incoming(c: BluetoothGattCharacteristic, value: ByteArray, kind: String) {
        log("← $kind 0x%04X %s  %s  |%s|".format(c.instanceId, short(c.uuid), value.hex(), value.ascii()))
        if (c.uuid != dataUuid) return
        if (++eventsSinceGrant >= CREDITS / 2) {
            val n = eventsSinceGrant
            eventsSinceGrant = 0
            val g = gatt ?: return
            grantChar?.let { ch -> enqueue("regrant $n credits") { write(g, ch, byteArrayOf(n.toByte())) } }
        }
    }

    private val rssiTick = object : Runnable {
        override fun run() {
            val g = gatt ?: return
            enqueue("rssi") { g.readRemoteRssi() }
            handler.postDelayed(this, RSSI_MS)
        }
    }

    // ---------------------------------------------------------------- one GATT operation at a time

    private fun enqueue(name: String, op: () -> Boolean) {
        ops.addLast(name to op)
        if (current == null) next()
    }

    private fun next() {
        handler.removeCallbacks(opTimeout)
        while (true) {
            val (name, op) = ops.removeFirstOrNull() ?: run { current = null; return }
            current = name
            val started = runCatching(op).getOrElse { log("$name: ${it.message}"); false }
            if (started) {
                handler.postDelayed(opTimeout, OP_TIMEOUT_MS)
                return
            }
            log("$name: could not start")
        }
    }

    private val opTimeout = Runnable {
        log("$current: no answer in ${OP_TIMEOUT_MS / 1000} s")
        next()
    }

    private fun subscribe(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray): Boolean {
        if (!g.setCharacteristicNotification(c, true)) return false
        val d = c.getDescriptor(CCCD) ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            g.writeDescriptor(d, value) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            d.value = value
            @Suppress("DEPRECATION")
            g.writeDescriptor(d)
        }
    }

    private fun write(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray): Boolean {
        log("→ write 0x%04X %s  %s".format(c.instanceId, short(c.uuid), value.hex()))
        val type = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            g.writeCharacteristic(c, value, type) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            c.writeType = type
            @Suppress("DEPRECATION")
            c.value = value
            @Suppress("DEPRECATION")
            g.writeCharacteristic(c)
        }
    }

    // ---------------------------------------------------------------- callbacks (binder thread → handler)

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            handler.post { stateChanged(g, status, newState) }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            handler.post {
                if (g != gatt) return@post
                next()
                discovered(g, status)
            }
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            handler.post { log("mtu $mtu status=$status"); next() }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            handler.post { log("cccd ${short(d.characteristic.uuid)} status=$status"); next() }
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            handler.post { log("write ${short(c.uuid)} status=$status"); next() }
        }

        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
            handler.post { read(c, value, status) }
        }

        @Deprecated("Android 12 and below")
        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
            @Suppress("DEPRECATION") val value = c.value?.copyOf() ?: ByteArray(0)
            handler.post { read(c, value, status) }
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            val kind = kindOf(c)
            handler.post { incoming(c, value, kind) }
        }

        @Deprecated("Android 12 and below")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
            @Suppress("DEPRECATION") val value = c.value?.copyOf() ?: return
            val kind = kindOf(c)
            handler.post { incoming(c, value, kind) }
        }

        override fun onReadRemoteRssi(g: BluetoothGatt, rssi: Int, status: Int) {
            handler.post { log("rssi $rssi dBm"); next() }
        }

        override fun onPhyUpdate(g: BluetoothGatt, txPhy: Int, rxPhy: Int, status: Int) {
            handler.post { log("phy tx=$txPhy rx=$rxPhy status=$status") }
        }

        override fun onServiceChanged(g: BluetoothGatt) {
            handler.post {
                log("services changed, discovering again")
                enqueue("discover") { g.discoverServices() }
            }
        }
    }

    private fun read(c: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
        log("read 0x%04X %s status=%d  %s  |%s|".format(c.instanceId, short(c.uuid), status, value.hex(), value.ascii()))
        next()
    }

    private fun kindOf(c: BluetoothGattCharacteristic) =
        if (c.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) "notify" else "indicate"

    private companion object {
        const val MTU = 247
        const val CREDITS = 10
        const val SCAN_MS = 6_000L
        const val RETRY_MS = 3_000L
        const val OP_TIMEOUT_MS = 5_000L
        const val RSSI_MS = 10_000L

        val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        val GAP: UUID = UUID.fromString("00001800-0000-1000-8000-00805f9b34fb")
        val GATT_SERVICE: UUID = UUID.fromString("00001801-0000-1000-8000-00805f9b34fb")

        // Same layouts as console/ble/ConsoleGatt.kt (protocol/bluetooth.md).
        val KNOWN = listOf(
            Known(
                "TIO FEFB",
                UUID.fromString("0000fefb-0000-1000-8000-00805f9b34fb"),
                txData = UUID.fromString("00000002-0000-1000-8000-008025000000"),
                rxCredits = UUID.fromString("00000003-0000-1000-8000-008025000000"),
            ),
            Known(
                "ALT E837D9A2",
                UUID.fromString("e837d9a2-9c49-4493-9547-8e6918a59ca8"),
                txData = UUID.fromString("b792a4bb-db87-436a-9066-db63c5fb3f00"),
                rxCredits = UUID.fromString("f535dd6e-7975-4abd-9719-491e38a81179"),
            ),
        )

        fun short(uuid: UUID): String {
            val s = uuid.toString()
            return if (s.startsWith("0000") && s.endsWith("-0000-1000-8000-00805f9b34fb")) s.substring(4, 8) else s
        }

        fun props(p: Int): String = listOf(
            BluetoothGattCharacteristic.PROPERTY_BROADCAST to "broadcast",
            BluetoothGattCharacteristic.PROPERTY_READ to "read",
            BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE to "write-no-response",
            BluetoothGattCharacteristic.PROPERTY_WRITE to "write",
            BluetoothGattCharacteristic.PROPERTY_NOTIFY to "notify",
            BluetoothGattCharacteristic.PROPERTY_INDICATE to "indicate",
            BluetoothGattCharacteristic.PROPERTY_SIGNED_WRITE to "signed-write",
            BluetoothGattCharacteristic.PROPERTY_EXTENDED_PROPS to "extended",
        ).filter { p and it.first != 0 }.joinToString("|") { it.second }

        fun stateName(s: Int) = when (s) {
            BluetoothProfile.STATE_CONNECTED -> "connected"
            BluetoothProfile.STATE_CONNECTING -> "connecting"
            BluetoothProfile.STATE_DISCONNECTING -> "disconnecting"
            else -> "disconnected"
        }

        /** HCI / GATT status codes seen on drops. */
        fun statusName(s: Int) = when (s) {
            0 -> "ok"
            8 -> "out of range (supervision timeout)"
            19 -> "bike closed the link"
            22 -> "phone closed the link"
            34 -> "LMP response timeout"
            62 -> "connection failed to start"
            133 -> "GATT_ERROR (Android generic)"
            147 -> "connection timeout"
            else -> "?"
        }

        fun bondName(b: Int) = when (b) {
            BluetoothDevice.BOND_BONDED -> "bonded"
            BluetoothDevice.BOND_BONDING -> "bonding"
            else -> "none"
        }
    }
}
