package app.pillion.ride.ride

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.pillion.console.nav.NavState
import app.pillion.ride.MainActivity
import app.pillion.ride.R
import app.pillion.ride.container
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Keeps the ride alive while the phone is in a pocket: foreground service (connectedDevice), the
 * silent ongoing notification (screen 26) and the optional bubble (21–25). Runs while a bike is
 * saved; stops itself after a while with no bike in range and no ride.
 */
class RideService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val ride by lazy { container.ride }
    private val settings by lazy { container.settings }
    private lateinit var bubble: BubbleOverlay
    private var idleJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel(this)
        val started = runCatching {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, build(null, Ride.Connection.Connecting, Ride.Phase.Idle),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0,
            )
        }.isSuccess
        if (!started) {
            stopSelf()
            return
        }
        bubble = BubbleOverlay(this, ride, settings)
        ride.start()
        scope.launch {
            combine(ride.connection, ride.phase, ride.nav, settings.state, ride.appOpen) { c, p, n, _, open -> Snapshot(c, p, n, open) }
                .collect { (c, p, n, open) ->
                    notificationManager().notify(NOTIFICATION_ID, build(n, c, p))
                    bubble.update(c, p, n, open)
                }
        }
        scope.launch {
            combine(ride.connection, ride.phase, ride.appOpen) { c, p, open -> Triple(c, p, open) }
                .collect { (c, p, open) -> scheduleIdleStop(c, p, open) }
        }
        scope.launch { ride.toasts.collect(bubble::toast) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_RIDE -> ride.stopRide()
            ACTION_RECONNECT -> ride.reconnect()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        if (::bubble.isInitialized) bubble.remove()
        ride.stop()
        super.onDestroy()
    }

    /**
     * Run only while it's needed (BUGS.md B4): during a ride (waiting, live, lost bike, done), or while
     * Pillion is open. Not riding and Pillion closed: let go of the bike and stop after
     * [CLOSED_STOP_MS]. Google Maps starting a route wakes the service again (PillionListener).
     */
    private fun scheduleIdleStop(connection: Ride.Connection, phase: Ride.Phase, appOpen: Boolean) {
        idleJob?.cancel()
        if (phase !is Ride.Phase.Idle) return
        val wait = when {
            connection == Ride.Connection.NoBike -> 0L
            appOpen -> if (connection == Ride.Connection.Connected) return else IDLE_STOP_MS
            else -> CLOSED_STOP_MS
        }
        idleJob = scope.launch {
            delay(wait)
            stopSelf()
        }
    }

    // ---------------------------------------------------------------- notification

    private fun build(nav: NavState?, connection: Ride.Connection, phase: Ride.Phase): Notification {
        val bike = ride.bikeName ?: getString(R.string.your_bike)
        val units = settings.state.value.units
        val connected = connection == Ride.Connection.Connected
        val b = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openApp(this))
        when {
            phase is Ride.Phase.Live && !connected -> b
                .setContentTitle(getString(R.string.bike_disconnected))
                .setContentText(getString(R.string.notif_turns_paused))
                .setLargeIcon(tile(R.drawable.ic_bluetooth, mirror = false))
                .addAction(0, getString(R.string.reconnect), action(ACTION_RECONNECT))
                .addAction(0, getString(R.string.stop), action(ACTION_STOP_RIDE))
            phase is Ride.Phase.Live -> b
                .setContentTitle(nav?.let { RideText.turnShort(this, it, units) } ?: getString(R.string.live_on, bike))
                .setContentText(nav?.let { RideText.roadAndEta(this, it) } ?: getString(R.string.notif_waiting_turn))
                .setLargeIcon(tile(R.drawable.ic_forward, mirror = nav?.let(RideText.isLeft) == true))
                .addAction(0, getString(R.string.stop), action(ACTION_STOP_RIDE))
                .addAction(0, getString(R.string.open), openApp(this))
            phase is Ride.Phase.Done -> b.setContentTitle(getString(R.string.ride_done))
                .setContentText(RideText.rideDoneLine(this, phase.km, phase.minutes, units))
            connected -> b.setContentTitle(getString(R.string.connected_to, bike))
                .setContentText(getString(R.string.notif_start_route))
            connection == Ride.Connection.BluetoothOff -> b.setContentTitle(getString(R.string.bluetooth_off))
                .setContentText(getString(R.string.bluetooth_off_line))
            else -> b.setContentTitle(getString(R.string.looking_for, bike))
                .setContentText(getString(R.string.notif_turn_key))
        }
        return b.build()
    }

    /** White circle with a black icon, like the console tile (26). */
    private fun tile(icon: Int, mirror: Boolean): Bitmap {
        val size = resources.getDimensionPixelSize(android.R.dimen.notification_large_icon_width)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE })
        val d = ContextCompat.getDrawable(this, icon)!!.mutate()
        d.setTint(android.graphics.Color.BLACK)
        val inset = size / 4
        d.setBounds(inset, inset, size - inset, size - inset)
        if (mirror) canvas.scale(-1f, 1f, size / 2f, size / 2f)
        d.draw(canvas)
        return bmp
    }

    private fun action(name: String): PendingIntent = PendingIntent.getService(
        this, name.hashCode(), Intent(this, RideService::class.java).setAction(name),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun notificationManager() = getSystemService(NotificationManager::class.java)

    private data class Snapshot(val connection: Ride.Connection, val phase: Ride.Phase, val nav: NavState?, val appOpen: Boolean)

    companion object {
        const val ACTION_STOP_RIDE = "app.pillion.ride.STOP_RIDE"
        const val ACTION_RECONNECT = "app.pillion.ride.RECONNECT"
        private const val CHANNEL = "ride"
        private const val NOTIFICATION_ID = 1
        private const val IDLE_STOP_MS = 10 * 60_000L
        private const val CLOSED_STOP_MS = 60_000L

        /** Start (or poke) the service. Needs a saved bike and Bluetooth permission. */
        fun start(context: Context) {
            if (context.container.settings.state.value.let { it.loaded && it.bike == null }) return
            val bt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Manifest.permission.BLUETOOTH_CONNECT else Manifest.permission.BLUETOOTH
            if (ContextCompat.checkSelfPermission(context, bt) != PackageManager.PERMISSION_GRANTED) return
            // Android may refuse a start from the background (12+); the next app open or Maps turn tries again.
            runCatching { ContextCompat.startForegroundService(context, Intent(context, RideService::class.java)) }
        }

        fun send(context: Context, action: String) {
            runCatching { context.startService(Intent(context, RideService::class.java).setAction(action)) }
        }

        fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        fun createChannel(context: Context) {
            val channel = NotificationChannel(CHANNEL, context.getString(R.string.channel_ride), NotificationManager.IMPORTANCE_LOW).apply {
                description = context.getString(R.string.channel_ride_line)
                setShowBadge(false)
            }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
}
