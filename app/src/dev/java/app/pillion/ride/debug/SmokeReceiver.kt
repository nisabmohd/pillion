package app.pillion.ride.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.pillion.ride.container
import app.pillion.ride.data.Bike
import app.pillion.ride.ride.Ride
import app.pillion.ride.ride.RideService
import kotlinx.coroutines.launch

/**
 * Dev build only, for tools/smoke.sh. Guarded by android.permission.DUMP, which only the adb shell
 * holds, so no app on the phone can send it.
 *   adb shell am broadcast -a app.pillion.ride.SMOKE --es do fake_bike   (onboarded + fake connected bike)
 *   adb shell am broadcast -a app.pillion.ride.SMOKE --es do forget      (no bike)
 *   adb shell am broadcast -a app.pillion.ride.SMOKE --es do fresh       (no bike, Welcome again)
 */
class SmokeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val c = context.container
        val done = goAsync()
        c.scope.launch {
            try {
                when (intent.getStringExtra("do")) {
                    "fake_bike" -> {
                        c.settings.setOnboarded()
                        c.settings.setBike(Bike(Ride.FAKE_ADDRESS, "Xpulse 210"))
                        c.settings.state.value // settle
                        RideService.start(context)
                    }
                    "forget" -> c.settings.setBike(null)
                    "fresh" -> {
                        c.settings.setBike(null)
                        c.settings.resetOnboarded()
                    }
                }
                done.resultData = "ok"
            } finally {
                done.finish()
            }
        }
    }
}
