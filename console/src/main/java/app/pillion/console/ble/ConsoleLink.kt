package app.pillion.console.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import app.pillion.console.protocol.ConsoleEvent
import app.pillion.console.protocol.HeroProtocol
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * One BLE link to the console: connect, handshake, write frames, read button events.
 * Handshake (protocol/bluetooth.md): discover → MTU 65 → indicate TX credits → notify TX data →
 * grant 10 credits on RX credits → ready (or the console sends '5').
 *
 * All GATT work runs on one background thread through [GattQueue]. Callers must hold
 * BLUETOOTH_CONNECT. Reconnect lives in RideService (Phase 1).
 */
@SuppressLint("MissingPermission")
class ConsoleLink(context: Context) {

    sealed interface State {
        data object Idle : State
        data class Connecting(val address: String) : State
        data class Handshaking(val address: String) : State
        data class Ready(val address: String, val name: String?, val layout: String, val mtu: Int, val writeNoResponse: Boolean) : State
        data class Disconnected(val reason: String) : State
    }

    private val appContext = context.applicationContext
    private val thread = HandlerThread("ConsoleLink").apply { start() }
    private val handler = Handler(thread.looper)
    private val queue = GattQueue(handler, ::log)

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _events = MutableSharedFlow<ConsoleEvent>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val events: SharedFlow<ConsoleEvent> = _events.asSharedFlow()

    /** Debug trace: handshake steps, frames out, bytes in. */
    private val _trace = MutableSharedFlow<String>(extraBufferCapacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val trace: SharedFlow<String> = _trace.asSharedFlow()

    // Touched only on [handler]'s thread.
    private var gatt: BluetoothGatt? = null
    private var layout: ConsoleGatt? = null
    private var rxData: BluetoothGattCharacteristic? = null
    private var rxCredits: BluetoothGattCharacteristic? = null
    private var mtu = 23
    private var userClosed = false
    private var eventsSinceGrant = 0
    private val handshakeFallback = Runnable { val g = gatt; if (g != null && rxData != null) { log("handshake slow, ready anyway"); markReady(g) } }

    /**
     * [autoConnect] = true lets Android connect whenever the bike shows up again, with no scan and
     * with the screen off (BUGS.md B3). Use it after a drop; the first connect stays direct.
     */
    fun connect(device: BluetoothDevice, autoConnect: Boolean = false) {
        _state.value = State.Connecting(device.address) // now, so callers never see a stale state
        handler.post {
            closeGatt()
            userClosed = false
            log("connect ${device.address} bonded=${device.bondState == BluetoothDevice.BOND_BONDED} auto=$autoConnect")
            gatt = device.connectGatt(appContext, autoConnect, callback, BluetoothDevice.TRANSPORT_LE)
        }
    }

    fun disconnect() {
        handler.post {
            userClosed = true
            closeGatt()
            _state.value = State.Idle
        }
    }

    /**
     * Queue one frame for RX data. Frames with the same [key] (e.g. "nav") replace an unsent one.
     * Returns false if the link isn't ready.
     */
    fun send(frame: ByteArray, key: String? = null): Boolean {
        if (_state.value !is State.Ready) return false
        require(frame.size <= HeroProtocol.MAX_FRAME) { "frame too long: ${frame.size}" }
        queue.enqueue("write ${key ?: "frame"}", GattQueue.Kind.WRITE, key) {
            val c = rxData ?: return@enqueue false
            log("→ ${HeroProtocol.hex(frame)}")
            write(c, frame, c.preferredWriteType())
        }
        return true
    }

    // ---------------------------------------------------------------- GATT callback

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) = post {
            if (g != gatt) return@post
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    _state.value = State.Handshaking(g.device.address)
                    // Hero waits 1 s before discovery on an unbonded link; the console may ask to bond.
                    val delay = if (g.device.bondState == BluetoothDevice.BOND_BONDED) 0L else 1_000L
                    log("connected, discover in $delay ms")
                    handler.postDelayed({ if (g == gatt) g.discoverServices() }, delay)
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    log("disconnected status=$status")
                    closeGatt()
                    if (!userClosed) _state.value = State.Disconnected(gattStatus(status))
                }
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) = post {
            if (g != gatt) return@post
            logServices(g)
            val found = ConsoleGatt.ALL.firstNotNullOfOrNull { l -> g.getService(l.service)?.let { l to it } }
            if (status != BluetoothGatt.GATT_SUCCESS || found == null) {
                log("discovery: status=$status, no known console service")
                fail("No console service on this device")
                return@post
            }
            val (l, service) = found
            val txCredits = service.getCharacteristic(l.txCredits)
            val txData = service.getCharacteristic(l.txData)
            rxData = service.getCharacteristic(l.rxData)
            rxCredits = service.getCharacteristic(l.rxCredits)
            if (txCredits == null || txData == null || rxData == null || rxCredits == null) {
                fail("Console service is missing a characteristic")
                return@post
            }
            layout = l
            log("service ${l.label}, rx props=0x%02X".format(rxData!!.properties))

            queue.enqueue("mtu", GattQueue.Kind.MTU) { g.requestMtu(ConsoleGatt.MTU) }
            queue.enqueue("indicate tx credits", GattQueue.Kind.DESCRIPTOR) { subscribe(g, txCredits, BluetoothGattDescriptor.ENABLE_INDICATION_VALUE) }
            queue.enqueue("notify tx data", GattQueue.Kind.DESCRIPTOR) { subscribe(g, txData, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) }
            queue.enqueue("grant credits", GattQueue.Kind.WRITE) {
                eventsSinceGrant = 0
                write(rxCredits!!, byteArrayOf(ConsoleGatt.INITIAL_CREDITS.toByte()), BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
            }
            // The Hero app writes frames whether or not the handshake finished. If ours stalls
            // (late MTU answer, a refused step), don't sit there until Ride gives up and redials.
            handler.removeCallbacks(handshakeFallback)
            handler.postDelayed(handshakeFallback, HANDSHAKE_FALLBACK_MS)
        }

        override fun onMtuChanged(g: BluetoothGatt, newMtu: Int, status: Int) = post {
            if (status == BluetoothGatt.GATT_SUCCESS) mtu = newMtu
            log("mtu $newMtu status=$status")
            queue.done(GattQueue.Kind.MTU)
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) = post {
            log("cccd ${short(d.characteristic.uuid.toString())} status=$status")
            queue.done(GattQueue.Kind.DESCRIPTOR)
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) = post {
            if (status != BluetoothGatt.GATT_SUCCESS) log("write ${short(c.uuid.toString())} status=$status")
            if (c.uuid == layout?.rxCredits) markReady(g)
            queue.done(GattQueue.Kind.WRITE)
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) =
            post { incoming(g, c, value) }

        @Deprecated("Android 12 and below")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                @Suppress("DEPRECATION") val value = c.value?.copyOf() ?: return
                post { incoming(g, c, value) }
            }
        }
    }

    // ---------------------------------------------------------------- handler thread

    private fun incoming(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
        val l = layout ?: return
        when (c.uuid) {
            l.txCredits -> log("← credits ${HeroProtocol.hex(value)}")
            l.txData -> {
                val event = HeroProtocol.parseConsoleEvent(value)
                log("← ${HeroProtocol.hex(value)} $event")
                // Any notification means the console is talking to us: the status frame
                // `0A 41 00 32 65 0A` arrives every ~0.6 s (protocol/hero-ride-2026-12-07.md).
                markReady(g)
                _events.tryEmit(event)
                // Hero grants 10 credits once and never again (open question 4). TIO expects the
                // receiver to hand credits back, so we top up; harmless if the console ignores them.
                if (++eventsSinceGrant >= ConsoleGatt.INITIAL_CREDITS / 2) {
                    val grant = eventsSinceGrant
                    eventsSinceGrant = 0
                    queue.enqueue("regrant credits", GattQueue.Kind.WRITE) {
                        rxCredits?.let { write(it, byteArrayOf(grant.toByte()), BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) } ?: false
                    }
                }
            }
        }
    }

    private fun markReady(g: BluetoothGatt) {
        if (_state.value is State.Ready) return
        handler.removeCallbacks(handshakeFallback)
        val l = layout ?: return
        val noResponse = rxData?.preferredWriteType() == BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        _state.value = State.Ready(g.device.address, g.device.name, l.label, mtu, noResponse)
        log("ready")
    }

    private fun fail(reason: String) {
        log(reason)
        userClosed = true
        closeGatt()
        _state.value = State.Disconnected(reason)
    }

    private fun closeGatt() {
        handler.removeCallbacks(handshakeFallback)
        queue.clear()
        gatt?.let { runCatching { it.disconnect() }; runCatching { it.close() } }
        gatt = null
        layout = null
        rxData = null
        rxCredits = null
        mtu = 23
    }

    private fun subscribe(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray): Boolean {
        if (!g.setCharacteristicNotification(c, true)) return false
        val d = c.getDescriptor(ConsoleGatt.CCCD) ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            g.writeDescriptor(d, value) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            d.value = value
            @Suppress("DEPRECATION")
            g.writeDescriptor(d)
        }
    }

    private fun write(c: BluetoothGattCharacteristic, value: ByteArray, type: Int): Boolean {
        val g = gatt ?: return false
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

    /** Write type is open question 5: use without-response when the console offers it. */
    private fun BluetoothGattCharacteristic.preferredWriteType(): Int =
        if (properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0) {
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        } else {
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        }

    private fun post(block: () -> Unit) {
        handler.post(block)
    }

    /** Everything the console offers, one line per service: what a console nobody has tested needs (Xpulse 200 4V). */
    private fun logServices(g: BluetoothGatt) = g.services.forEach { s ->
        log("service ${s.uuid}: " + s.characteristics.joinToString { "${it.uuid} props=0x%02X".format(it.properties) })
    }

    private fun log(line: String) {
        _trace.tryEmit(line)
    }

    private fun short(uuid: String) = uuid.take(8)

    private companion object {
        const val HANDSHAKE_FALLBACK_MS = 6_000L
    }

    private fun gattStatus(status: Int) = when (status) {
        0 -> "Disconnected"
        8 -> "Out of range (timeout)"
        19 -> "Console closed the link"
        22 -> "Link dropped by phone"
        133 -> "Connection failed (133)"
        else -> "Disconnected ($status)"
    }
}
