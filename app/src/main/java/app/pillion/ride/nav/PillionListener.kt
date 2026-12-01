package app.pillion.ride.nav

import android.app.Notification
import android.os.Build
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.telecom.TelecomManager
import app.pillion.console.nav.MapsParser
import app.pillion.ride.PillionApp
import app.pillion.ride.ride.RideService

/**
 * Reads three things from notifications, nothing else:
 * - Google Maps' navigation notification → the current turn (docs/NAV_PARSING.md);
 * - the dialer's incoming-call notification → the caller's name;
 * - how many notifications the default SMS app shows → SMS count (never sender or text).
 */
class PillionListener : NotificationListenerService() {

    private val ride get() = (application as PillionApp).container.ride

    override fun onListenerConnected() {
        ride.listenerConnected.value = true
        runCatching { activeNotifications }.getOrNull()?.forEach(::onPosted)
        countSms()
    }

    override fun onListenerDisconnected() {
        ride.listenerConnected.value = false
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        onPosted(sbn)
        if (sbn.packageName == smsPackage()) countSms()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        when {
            isMapsNav(sbn) -> ride.onMapsGone()
            sbn.packageName == smsPackage() -> countSms()
        }
    }

    private fun onPosted(sbn: StatusBarNotification) {
        when {
            isMapsNav(sbn) -> {
                val texts = fields(sbn.notification)
                val state = MapsParser.parse(texts)
                MapsLog.write(this, texts, state)
                if (state == null) return
                RideService.start(this) // the ride may begin while Pillion isn't open
                ride.onMapsNav(state)
            }
            isIncomingCall(sbn) -> ride.phone.callerFromNotification =
                sbn.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        }
    }

    private fun isMapsNav(sbn: StatusBarNotification): Boolean =
        sbn.packageName == MAPS && sbn.isOngoing &&
            (sbn.notification.category == null || sbn.notification.category == Notification.CATEGORY_NAVIGATION ||
                sbn.notification.category == Notification.CATEGORY_SERVICE || sbn.notification.category == Notification.CATEGORY_TRANSPORT)

    private fun isIncomingCall(sbn: StatusBarNotification): Boolean {
        val n = sbn.notification
        if (n.category != Notification.CATEGORY_CALL) return false
        val dialer = runCatching { getSystemService(TelecomManager::class.java).defaultDialerPackage }.getOrNull()
        return sbn.packageName == dialer || sbn.packageName in DIALERS
    }

    private fun countSms() {
        val pkg = smsPackage() ?: return
        val count = runCatching { activeNotifications }.getOrNull().orEmpty().count { sbn ->
            sbn.packageName == pkg && !sbn.isOngoing && (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0
        }
        ride.phone.onSmsCount(count)
    }

    private fun smsPackage(): String? = runCatching { Telephony.Sms.getDefaultSmsPackage(this) }.getOrNull()

    /** Every text field Google Maps may use (it moves them between versions). */
    private fun fields(n: Notification): List<String?> {
        val e = n.extras
        return listOf(
            e.getCharSequence(Notification.EXTRA_TITLE),
            e.getCharSequence(Notification.EXTRA_TEXT),
            e.getCharSequence(Notification.EXTRA_SUB_TEXT),
            e.getCharSequence(Notification.EXTRA_BIG_TEXT),
            e.getCharSequence(Notification.EXTRA_INFO_TEXT),
            e.getCharSequence(Notification.EXTRA_SUMMARY_TEXT),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) n.tickerText else null,
        ).map { it?.toString() }
    }

    companion object {
        const val MAPS = "com.google.android.apps.maps"
        private val DIALERS = setOf("com.google.android.dialer", "com.samsung.android.incallui", "com.android.incallui")
    }
}
