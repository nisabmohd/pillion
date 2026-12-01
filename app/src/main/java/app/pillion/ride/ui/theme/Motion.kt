package app.pillion.ride.ui.theme

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.InfiniteRepeatableSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.navigation.NavBackStackEntry

/*
 * Motion (ported from Burrow). Material defaults: push = shared axis X, sheets slide up (M3's own).
 * Only the pairing radar loops (docs/DESIGN.md › Motion).
 */
object Motion {
    private val standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    private const val SHORT = 150
    private const val MEDIUM = 300
    private const val RADAR = 2400

    fun <T> standard(): FiniteAnimationSpec<T> = tween(MEDIUM, easing = standard)
    fun <T> quick(): FiniteAnimationSpec<T> = tween(SHORT, easing = standard)

    /** One radar ring growing outward, 0 → 1, forever. */
    val radar: InfiniteRepeatableSpec<Float> = infiniteRepeatable(tween(RADAR, easing = LinearEasing), RepeatMode.Restart)

    // Shared axis X for pushed screens.
    private const val SLIDE = 8 // 1/8 of the width
    val push: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        slideInHorizontally(tween(MEDIUM, easing = standard)) { it / SLIDE } + fadeIn(tween(MEDIUM))
    }
    val pushOut: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        slideOutHorizontally(tween(MEDIUM, easing = standard)) { -it / SLIDE } + fadeOut(tween(SHORT))
    }
    val pop: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        slideInHorizontally(tween(MEDIUM, easing = standard)) { -it / SLIDE } + fadeIn(tween(MEDIUM))
    }
    val popOut: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        slideOutHorizontally(tween(MEDIUM, easing = standard)) { it / SLIDE } + fadeOut(tween(SHORT))
    }
    val fadeEnter: EnterTransition get() = fadeIn(tween(MEDIUM))
    val fadeExit: ExitTransition get() = fadeOut(tween(SHORT))
}
