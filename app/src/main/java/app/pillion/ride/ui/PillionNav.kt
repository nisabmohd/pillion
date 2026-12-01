package app.pillion.ride.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import app.pillion.ride.container
import app.pillion.ride.ui.screens.AboutScreen
import app.pillion.ride.ui.screens.AlertsScreen
import app.pillion.ride.ui.screens.ConsoleTestScreen
import app.pillion.ride.ui.screens.FeedbackSheet
import app.pillion.ride.ui.screens.HomeScreen
import app.pillion.ride.ui.screens.PairScreen
import app.pillion.ride.ui.screens.PermissionsScreen
import app.pillion.ride.ui.screens.RestrictedScreen
import app.pillion.ride.ui.screens.SettingsScreen
import app.pillion.ride.ui.screens.WelcomeScreen
import app.pillion.ride.ui.theme.Motion

private object Route {
    const val WELCOME = "welcome"
    const val PERMISSIONS = "permissions"
    const val RESTRICTED = "restricted"
    const val PAIR = "pair"
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val ALERTS = "alerts"
    const val ABOUT = "about"
    const val CONSOLE_TEST = "console_test"
}

@Composable
fun PillionNav() {
    val settings by LocalContext.current.container.settings.state.collectAsStateWithLifecycle()
    if (!settings.loaded) return
    val nav = rememberNavController()
    val start = remember { if (settings.onboarded) Route.HOME else Route.WELCOME }
    var feedback by remember { mutableStateOf(false) }

    NavHost(
        nav, start,
        enterTransition = Motion.push, exitTransition = Motion.pushOut,
        popEnterTransition = Motion.pop, popExitTransition = Motion.popOut,
    ) {
        composable(Route.WELCOME) { WelcomeScreen { nav.navigate(Route.PERMISSIONS) } }
        composable(Route.PERMISSIONS) {
            PermissionsScreen(
                onBack = nav::up,
                onRestricted = { nav.navigate(Route.RESTRICTED) },
                onContinue = { nav.navigate(Route.PAIR) },
            )
        }
        composable(Route.RESTRICTED) { RestrictedScreen(onBack = nav::up) }
        composable(Route.PAIR) {
            PairScreen(
                onBack = nav::up,
                onPaired = {
                    // Home underneath, console test (07) on top: Back or Skip lands on Home.
                    nav.navigate(Route.HOME) { popUpTo(0) { inclusive = true } }
                    nav.navigate(Route.CONSOLE_TEST)
                },
                onSkip = { nav.navigate(Route.HOME) { popUpTo(0) { inclusive = true } } },
                onFeedback = { feedback = true },
            )
        }
        composable(Route.HOME) {
            HomeScreen(
                onSettings = { nav.navigate(Route.SETTINGS) }, onPair = { nav.navigate(Route.PAIR) },
                onConsoleTest = { nav.navigate(Route.CONSOLE_TEST) },
            )
        }
        composable(Route.SETTINGS) {
            SettingsScreen(
                onBack = nav::up,
                onPair = { nav.navigate(Route.PAIR) },
                onAlerts = { nav.navigate(Route.ALERTS) },
                onAbout = { nav.navigate(Route.ABOUT) },
                onConsoleTest = { nav.navigate(Route.CONSOLE_TEST) },
            )
        }
        composable(Route.ALERTS) { AlertsScreen(onBack = nav::up) }
        composable(Route.ABOUT) { AboutScreen(onBack = nav::up) }
        composable(Route.CONSOLE_TEST) {
            ConsoleTestScreen(onBack = nav::up, onDone = nav::up, onFeedback = { feedback = true })
        }
    }
    if (feedback) FeedbackSheet { feedback = false }
}

/** Back that never leaves the app empty. */
private fun NavHostController.up() {
    if (previousBackStackEntry != null) popBackStack()
}
