package app.pillion.ride

import android.app.Application
import android.content.Context
import app.pillion.ride.data.Settings
import app.pillion.ride.ride.Ride
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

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
    }
}

val Context.container: AppContainer get() = (applicationContext as PillionApp).container
