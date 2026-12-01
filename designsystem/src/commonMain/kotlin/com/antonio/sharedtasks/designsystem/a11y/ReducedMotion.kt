package com.antonio.sharedtasks.designsystem.a11y

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.antonio.sharedtasks.designsystem.theme.Motion

/**
 * Whether the operating system asks for less movement.
 *
 * iOS: the "Reduce Motion" accessibility setting, kept up to date while the app is open.
 * Android: the "Remove animations" setting (animation scale set to 0), read when composing.
 */
@Composable
expect fun rememberSystemReducedMotion(): Boolean

/** Whether components should avoid movement. Provided by `SharedTasksTheme`. */
val LocalReducedMotion = staticCompositionLocalOf { false }

/**
 * The animation a component uses for a transition: between 150 and 250 ms with an ease-out curve,
 * or no animation at all when [reducedMotion] is on. Components that would otherwise slide or move
 * should fade instead, or simply not animate.
 */
fun <T> motionSpec(reducedMotion: Boolean, durationMillis: Int = Motion.SHORT_MS): FiniteAnimationSpec<T> =
    if (reducedMotion) {
        snap()
    } else {
        tween(
            durationMillis = durationMillis.coerceIn(Motion.SHORT_MS, Motion.MEDIUM_MS),
            easing = FastOutSlowInEasing,
        )
    }
