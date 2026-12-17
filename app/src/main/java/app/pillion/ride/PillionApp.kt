package app.pillion.ride

import android.app.Application
import android.content.Context
import app.pillion.ride.data.Settings
import app.pillion.ride.ride.Ride
import app.pillion.ride.system.RideLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** The one place objects are made (no DI framework). */
class AppContainer(context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val settings = Settings(context, scope)
    val ride = Ride(context, settings, scope)
}

class PillionApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        if (BuildConfig.DEV) logRides()
    }

    /** Dev builds: what the bike and the connection do, into Downloads/Pillion/logs. */
    private fun logRides() {
        val ride = container.ride
        container.scope.launch { ride.link.trace.collect { RideLog.line(this@PillionApp, "bike", it) } }
        container.scope.launch { ride.connection.collect { RideLog.line(this@PillionApp, "app", "connection $it, console type ${ride.flavor}") } }
        container.scope.launch { ride.listenerConnected.collect { RideLog.line(this@PillionApp, "app", "notification access $it") } }
    }
}

val Context.container: AppContainer get() = (applicationContext as PillionApp).container
