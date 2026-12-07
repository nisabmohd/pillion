package app.pillion.ride.ride

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.provider.Settings as SystemSettings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import app.pillion.ride.ui.components.MapsHandoffCard
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import android.view.WindowManager
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import app.pillion.console.nav.NavState
import app.pillion.ride.MainActivity
import app.pillion.ride.R
import app.pillion.ride.data.Settings
import app.pillion.ride.ui.components.Bubble
import app.pillion.ride.ui.components.BubbleCard
import app.pillion.ride.ui.components.MapToast
import app.pillion.ride.ui.theme.Dimens
import app.pillion.ride.ui.theme.PillionTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The optional bubble over Google Maps ("Display over apps"). Shown while a ride is live; tap it
 * for the card (22 / 24); short toasts at the bottom (20, 21, 23, 25). Nothing here needs a tap
 * mid-ride: the console already shows everything.
 */
class BubbleOverlay(private val context: Context, private val ride: Ride, private val settings: Settings) {

    private val wm = context.getSystemService(WindowManager::class.java)
    private val owner = OverlayOwner()
    private val scope = CoroutineScope(Dispatchers.Main.immediate)

    private var bubbleView: ComposeView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var toastView: ComposeView? = null
    private var toastJob: Job? = null

    private var live by mutableStateOf(false)
    private var disconnected by mutableStateOf(false)
    private var expanded by mutableStateOf(false)
    private var lastSent by mutableStateOf("")
    private var toast by mutableStateOf<Ride.Toast?>(null)
    private var doneText by mutableStateOf("")

    private fun allowed() = settings.state.value.bubble && SystemSettings.canDrawOverlays(context)

    /** [appOpen]: Pillion is in front and already shows the ride, so no bubble over it. */
    fun update(connection: Ride.Connection, phase: Ride.Phase, nav: NavState?, appOpen: Boolean) {
        live = phase is Ride.Phase.Live
        disconnected = live && connection != Ride.Connection.Connected
        if (nav != null) lastSent = RideText.turn(context, nav, settings.state.value.units)
        if (live && !appOpen && allowed()) showBubble() else removeBubble()
    }

    fun toast(t: Ride.Toast) {
        if (!allowed()) return
        if (t is Ride.Toast.Done) doneText = RideText.rideDone(context, t.km, t.minutes, settings.state.value.units)
        toast = t
        showToast()
        toastJob?.cancel()
        toastJob = scope.launch {
            delay(
                when (t) {
                    Ride.Toast.Waiting -> WAITING_MS
                    is Ride.Toast.Done -> DONE_MS
                    else -> SHORT_MS
                },
            )
            removeToast()
        }
    }

    fun remove() {
        removeBubble()
        removeToast()
        owner.destroy()
    }

    // ---------------------------------------------------------------- bubble window

    @SuppressLint("ClickableViewAccessibility")
    private fun showBubble() {
        if (bubbleView != null) return
        val metrics = context.resources.displayMetrics
        val params = overlayParams(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dockedX()
            y = (metrics.heightPixels * START_Y).toInt()
        }
        val view = composeView {
            PillionTheme {
                if (expanded) {
                    Box(Modifier.padding(Dimens.ScreenPadding)) { Card() }
                } else {
                    Bubble(
                        live = live, disconnected = disconnected,
                        modifier = Modifier
                            .pointerInput(Unit) { detectTapGestures { openCard(true) } }
                            .pointerInput(Unit) {
                                detectDragGestures { change, drag ->
                                    change.consume()
                                    params.x += drag.x.toInt()
                                    params.y += drag.y.toInt()
                                    bubbleView?.let { runCatching { wm.updateViewLayout(it, params) } }
                                }
                            },
                    )
                }
            }
        }
        view.setOnTouchListener { _, e -> if (e.action == MotionEvent.ACTION_OUTSIDE && expanded) openCard(false); false }
        bubbleParams = params
        bubbleView = view
        runCatching { wm.addView(view, params) }.onFailure { bubbleView = null }
    }

    @androidx.compose.runtime.Composable
    private fun Card() {
        if (disconnected) {
            BubbleCard(
                title = stringResource(R.string.bike_disconnected),
                line = stringResource(R.string.bubble_disconnected_line),
                disconnected = true,
                left = stringResource(R.string.stop), leftIcon = null, onLeft = { ride.stopRide(); openCard(false) },
                right = stringResource(R.string.reconnect), rightIcon = R.drawable.ic_refresh, onRight = { ride.reconnect(); openCard(false) },
            )
        } else {
            BubbleCard(
                title = stringResource(R.string.live_on, ride.bikeName ?: stringResource(R.string.your_bike)),
                line = stringResource(R.string.last_sent, lastSent),
                disconnected = false,
                left = stringResource(R.string.stop), leftIcon = R.drawable.ic_stop, onLeft = { ride.stopRide(); openCard(false) },
                right = stringResource(R.string.open_pillion), rightIcon = null, onRight = { openApp(); openCard(false) },
            )
        }
    }

    private fun openCard(open: Boolean) {
        expanded = open
        val params = bubbleParams ?: return
        val view = bubbleView ?: return
        if (open) {
            params.width = WindowManager.LayoutParams.MATCH_PARENT
            params.x = 0
        } else {
            params.width = WindowManager.LayoutParams.WRAP_CONTENT
            params.x = dockedX()
        }
        runCatching { wm.updateViewLayout(view, params) }
    }

    /** Right edge, fully on screen. */
    private fun dockedX(): Int {
        val m = context.resources.displayMetrics
        return m.widthPixels - (m.density * BUBBLE_WINDOW_DP).toInt()
    }

    private fun openApp() {
        context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
    }

    private fun removeBubble() {
        bubbleView?.let { runCatching { wm.removeView(it) } }
        bubbleView = null
        expanded = false
    }

    // ---------------------------------------------------------------- toast window

    private fun showToast() {
        if (toastView != null) return
        val waiting = toast == Ride.Toast.Waiting
        val params = overlayParams(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            // 20: the hand-off card + waiting bar sit near the bottom; other toasts above Maps' ETA bar.
            val dp = if (waiting) WAITING_BOTTOM_DP else TOAST_BOTTOM_DP
            y = (context.resources.displayMetrics.density * dp).toInt()
            if (waiting) width = WindowManager.LayoutParams.MATCH_PARENT
        }
        val view = composeView {
            PillionTheme {
                val bike = ride.bikeName ?: stringResource(R.string.your_bike)
                when (toast) {
                    Ride.Toast.Waiting -> Column(
                        Modifier.padding(horizontal = Dimens.BlockGap),
                        verticalArrangement = Arrangement.spacedBy(Dimens.BlockGap),
                    ) {
                        // The card sits over Maps' own buttons (Start). Show it briefly, then only the bar.
                        var card by remember { mutableStateOf(true) }
                        LaunchedEffect(Unit) {
                            delay(HANDOFF_CARD_MS)
                            card = false
                        }
                        if (card) {
                            MapsHandoffCard(
                                stringResource(R.string.handoff_title),
                                listOf(stringResource(R.string.handoff_1), stringResource(R.string.handoff_2), stringResource(R.string.handoff_3)),
                            )
                        }
                        MapToast(R.drawable.ic_logo_mark, stringResource(R.string.toast_waiting), live = true, logo = true, wide = true)
                    }
                    Ride.Toast.Live -> MapToast(R.drawable.ic_bluetooth, stringResource(R.string.toast_live, bike))
                    Ride.Toast.Rerouting -> MapToast(R.drawable.ic_refresh, stringResource(R.string.toast_rerouting))
                    is Ride.Toast.Done -> MapToast(
                        R.drawable.ic_flag,
                        stringResource(R.string.toast_done, doneText),
                    )
                    null -> Unit
                }
            }
        }
        toastView = view
        runCatching { wm.addView(view, params) }.onFailure { toastView = null }
    }

    private fun removeToast() {
        toastView?.let { runCatching { wm.removeView(it) } }
        toastView = null
    }

    // ---------------------------------------------------------------- plumbing

    private fun overlayParams(flags: Int) = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        flags,
        PixelFormat.TRANSLUCENT,
    )

    private fun composeView(content: @androidx.compose.runtime.Composable () -> Unit): ComposeView =
        ComposeView(context).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent(content)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        }

    /** Compose needs a lifecycle and saved state even outside an activity. */
    private class OverlayOwner : SavedStateRegistryOwner {
        private val registry = LifecycleRegistry(this)
        private val saved = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry

        init {
            saved.performRestore(null)
            registry.currentState = Lifecycle.State.RESUMED
        }

        fun destroy() {
            registry.currentState = Lifecycle.State.DESTROYED
        }
    }

    private companion object {
        const val START_Y = 0.42f
        const val BUBBLE_WINDOW_DP = 76 // Bubble 60 + 8 edge each side (Dimens.Bubble, BubbleEdge)
        const val TOAST_BOTTOM_DP = 100 // Dimens.ToastBottom: above Google Maps' ETA bar
        const val WAITING_BOTTOM_DP = 24
        const val HANDOFF_CARD_MS = 8_000L
        const val SHORT_MS = 3_500L
        const val DONE_MS = 6_000L
        const val WAITING_MS = 60_000L
    }
}

