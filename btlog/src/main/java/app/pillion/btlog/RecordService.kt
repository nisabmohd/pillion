package app.pillion.btlog

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.IBinder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Keeps recording with the screen off (foreground service). Notification has a Stop button. */
@SuppressLint("MissingPermission")
class RecordService : Service() {

    private var bike: BikeTap? = null
    private var logcat: LogcatTap? = null
    private var receiverOn = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            finish()
            return START_NOT_STICKY
        }
        if (Recorder.recording) return START_NOT_STICKY
        if (!goForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }
        begin()
        return START_NOT_STICKY
    }

    private fun begin() {
        val p = Prefs(this)
        val tree = p.tree
        if (tree == null) {
            finish()
            return
        }
        val now = Date()
        val label = (p.bikeName ?: "system").replace(Regex("[^A-Za-z0-9_-]"), "_").take(24)
        val file = "pillion-btlog-${SimpleDateFormat("yyyy-MM-dd-HHmmss", Locale.US).format(now)}-$label.txt"
        val logcatOn = p.logcat && logsAllowed(this)
        val version = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull()
        val header = """
            Pillion BT Log $version
            Started ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(now)}
            Phone ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})
            Bike ${p.bike?.let { "${p.bikeName} ($it)" } ?: "none"}
            System log ${if (!logcatOn) "off" else if (p.onlyBluetooth) "Bluetooth + ${p.apps(this).joinToString().ifEmpty { "no apps" }}" else "everything"}
            Can contain names and phone numbers. Check before sharing.
        """.trimIndent()
        if (!Recorder.open(this, tree, file, header)) {
            Recorder.log("app", getString(R.string.cant_open))
            finish()
            return
        }
        registerReceiver(system, IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        })
        receiverOn = true
        p.bike?.let { address -> bike = BikeTap(this, address).also { it.start() } }
        if (logcatOn) {
            val filter = if (p.onlyBluetooth) {
                val apps = p.apps(this)
                val uids = apps.mapNotNull { pkg -> runCatching { packageManager.getApplicationInfo(pkg, 0).uid.toString() }.getOrNull() }
                Recorder.log("app", "system log: Bluetooth + ${apps.joinToString().ifEmpty { "no apps" }} (uids ${uids.joinToString()})")
                LineFilter(uids.toSet() + android.os.Process.myUid().toString(), apps)
            } else {
                Recorder.log("app", "system log: everything")
                null
            }
            logcat = LogcatTap(filter).also { it.start() }
        }
    }

    private fun finish() {
        bike?.stop()
        bike = null
        logcat?.stop()
        logcat = null
        if (receiverOn) runCatching { unregisterReceiver(system) }
        receiverOn = false
        Recorder.close()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (Recorder.recording) finish()
        super.onDestroy()
    }

    /** Phone-wide Bluetooth events: shows when any app (or the system) connects or drops the bike. */
    private val system = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            } else {
                @Suppress("DEPRECATION") intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            }
            val who = device?.let { d -> "${runCatching { d.name }.getOrNull()} ${d.address}" }.orEmpty()
            val what = when (intent.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED ->
                    "bluetooth " + when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)) {
                        BluetoothAdapter.STATE_ON -> "on"
                        BluetoothAdapter.STATE_OFF -> "off"
                        BluetoothAdapter.STATE_TURNING_ON -> "turning on"
                        else -> "turning off"
                    }
                BluetoothDevice.ACTION_ACL_CONNECTED -> "link up $who"
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> "link down $who"
                BluetoothDevice.ACTION_BOND_STATE_CHANGED ->
                    "bond $who ${intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, -1)}"
                else -> return
            }
            Recorder.log("phone", what)
        }
    }

    private fun goForeground(): Boolean {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, RecordService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        val icon = Icon.createWithResource(this, R.drawable.ic_notify)
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(icon)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text))
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(icon, getString(R.string.stop), stop).build())
            .build()
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.onFailure { Recorder.log("app", "can't record in the background: ${it.message}") }.isSuccess
    }

    companion object {
        private const val CHANNEL = "recording"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_STOP = "app.pillion.btlog.STOP"

        fun start(context: Context) {
            context.startForegroundService(Intent(context, RecordService::class.java))
        }

        fun stop(context: Context) {
            context.startService(Intent(context, RecordService::class.java).setAction(ACTION_STOP))
        }

        fun logsAllowed(context: Context) =
            context.checkSelfPermission(android.Manifest.permission.READ_LOGS) == PackageManager.PERMISSION_GRANTED
    }
}

/** What the user picked last time. */
internal class Prefs(context: Context) {
    private val p = context.getSharedPreferences("btlog", Context.MODE_PRIVATE)

    var tree: Uri?
        get() = p.getString("tree", null)?.let(Uri::parse)
        set(v) = p.edit().putString("tree", v?.toString()).apply()

    val bike: String? get() = p.getString("bike", null)
    val bikeName: String? get() = p.getString("bikeName", null)

    fun setBike(address: String?, name: String?) =
        p.edit().putString("bike", address).putString("bikeName", name).apply()

    var logcat: Boolean
        get() = p.getBoolean("logcat", true)
        set(v) = p.edit().putBoolean("logcat", v).apply()

    var onlyBluetooth: Boolean
        get() = p.getBoolean("onlyBluetooth", true)
        set(v) = p.edit().putBoolean("onlyBluetooth", v).apply()

    /** Apps whose whole log is kept. First time: any installed app with "hero" in its id, plus Pillion. */
    fun apps(context: Context): Set<String> =
        p.getStringSet("apps", null) ?: launchable(context).map { it.first }
            .filter { "hero" in it.lowercase() || it == PILLION }.toSet()

    fun setApps(apps: Set<String>) = p.edit().putStringSet("apps", apps).apply()

    companion object {
        const val PILLION = "app.pillion.ride"

        /** (package, label) of every app with a launcher icon, by label. */
        fun launchable(context: Context): List<Pair<String, String>> {
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            return pm.queryIntentActivities(intent, 0)
                .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
                .distinctBy { it.first }
                .filter { it.first != context.packageName }
                .sortedBy { it.second.lowercase() }
        }
    }
}
