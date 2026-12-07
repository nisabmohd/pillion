package app.pillion.ride

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.pillion.ride.ride.RideService
import app.pillion.ride.ui.PillionNav
import app.pillion.ride.ui.theme.PillionTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Dark only: light icons on black bars.
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.BLACK), SystemBarStyle.dark(android.graphics.Color.BLACK))
        setContent { PillionTheme { PillionNav() } }
    }

    override fun onStart() {
        super.onStart()
        container.ride.screenStarted()
        RideService.start(this) // the app is in front, so Android always allows this
    }

    override fun onStop() {
        super.onStop()
        container.ride.screenStopped()
    }

    override fun onResume() {
        super.onResume()
        container.ride.phone.clearMissed()
    }
}
