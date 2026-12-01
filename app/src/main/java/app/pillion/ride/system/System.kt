package app.pillion.ride.system

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.pillion.ride.BuildConfig
import app.pillion.ride.R
import app.pillion.ride.data.Place
import app.pillion.ride.nav.PillionListener

/** What Pillion is allowed to do right now (docs/PERMISSIONS.md). */
object Perms {
    val nearby: Array<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    val phone: Array<String> = arrayOf(
        Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CONTACTS, Manifest.permission.ANSWER_PHONE_CALLS,
    )

    fun has(context: Context, vararg permissions: String) =
        permissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

    fun nearby(context: Context) = has(context, *nearby)
    fun phone(context: Context) = has(context, *phone)
    fun notificationAccess(context: Context) = context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)
    fun overlay(context: Context) = Settings.canDrawOverlays(context)
    fun batteryUnrestricted(context: Context) =
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
    fun postNotifications(context: Context) =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || has(context, Manifest.permission.POST_NOTIFICATIONS)
}

/** System settings pages, each with fallbacks: exact page → app page → app info (Asusual SystemPages). */
object SystemPages {
    fun notificationAccess(context: Context) {
        val component = ComponentName(context, PillionListener::class.java).flattenToString()
        open(
            context,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                    .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component)
            } else {
                null
            },
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
            appInfoIntent(context),
        )
    }

    fun appInfo(context: Context) = open(context, appInfoIntent(context))

    fun overlay(context: Context) = open(
        context,
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri(context)),
        appInfoIntent(context),
    )

    @SuppressLint("BatteryLife") // a ride must never cut out: the whole point of the app
    fun batteryOptimization(context: Context) = open(
        context,
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri(context)),
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
        appInfoIntent(context),
    )

    @SuppressLint("MissingPermission")
    fun enableBluetooth(context: Context) = open(
        context,
        Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE),
        Intent(Settings.ACTION_BLUETOOTH_SETTINGS),
    )

    private fun appInfoIntent(context: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri(context))
    private fun packageUri(context: Context) = Uri.fromParts("package", context.packageName, null)

    /** Tries each intent in turn. */
    fun open(context: Context, vararg intents: Intent?): Boolean {
        for (intent in intents.filterNotNull()) {
            if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
                return true
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
        return false
    }
}

/** Google Maps does all routing. We only open it (docs/PRODUCT.md › The flow). */
object Maps {
    const val PACKAGE = PillionListener.MAPS

    fun installed(context: Context): Boolean = runCatching {
        context.packageManager.getApplicationInfo(PACKAGE, 0).enabled
    }.getOrDefault(false)

    /**
     * Where to? (20): Google Maps' directions screen, from your location, two-wheeler already
     * picked, cursor in "Choose destination". Falls back to just opening Maps.
     */
    fun openSearch(context: Context): Boolean {
        val directions = Intent(Intent.ACTION_VIEW, Uri.parse(DIRECTIONS)).setPackage(PACKAGE)
        val launch = context.packageManager.getLaunchIntentForPackage(PACKAGE)
        return SystemPages.open(context, *listOfNotNull(directions, launch).toTypedArray())
    }

    private const val DIRECTIONS = "https://www.google.com/maps/dir/?api=1&travelmode=two-wheeler"

    /** Starts navigation in two-wheeler mode, or opens a pasted Maps link. */
    fun navigate(context: Context, place: Place): Boolean {
        val q = place.query.trim()
        val intent = if (q.startsWith("http", ignoreCase = true) || q.startsWith("geo:", ignoreCase = true)) {
            Intent(Intent.ACTION_VIEW, Uri.parse(q))
        } else {
            Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=${Uri.encode(q)}&mode=l"))
        }
        return SystemPages.open(context, intent.setPackage(PACKAGE))
    }

    fun storePage(context: Context) = SystemPages.open(
        context,
        Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$PACKAGE")),
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", PACKAGE, null)),
    )
}

/**
 * Outside links open in the browser or mail app (no INTERNET permission). Placeholders until the
 * maintainer confirms them: TODO.md › Before coding.
 */
object Links {
    const val EMAIL = "hello.midapps@gmail.com"
    const val GITHUB = "https://github.com/nisabmohd/pillion"
    const val SPONSORS = "https://github.com/sponsors/nisabmohd"
    const val COFFEE = "https://buymeacoffee.com/nisabmohd"
    const val HELP = "$GITHUB#readme"

    fun open(context: Context, url: String) = SystemPages.open(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    fun mail(context: Context, subject: String) {
        val body = context.getString(R.string.mail_body, Build.MANUFACTURER + " " + Build.MODEL, Build.VERSION.RELEASE, BuildConfig.VERSION_NAME)
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$EMAIL"))
            .putExtra(Intent.EXTRA_SUBJECT, subject)
            .putExtra(Intent.EXTRA_TEXT, body)
        SystemPages.open(context, intent)
    }
}
