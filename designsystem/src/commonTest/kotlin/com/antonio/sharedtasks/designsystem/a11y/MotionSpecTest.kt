package com.antonio.sharedtasks.designsystem.a11y

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.TweenSpec
import com.antonio.sharedtasks.designsystem.theme.Motion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MotionSpecTest {

    @Test
    fun theDefaultTransitionLastsAsLongAsTheShortMotion() {
        val spec = motionSpec<Float>(reducedMotion = false) as TweenSpec<Float>

        assertEquals(Motion.SHORT_MS, spec.durationMillis)
    }

    @Test
    fun theMediumTransitionLastsAsLongAsTheMediumMotion() {
        val spec = motionSpec<Float>(reducedMotion = false, durationMillis = Motion.MEDIUM_MS) as TweenSpec<Float>

        assertEquals(Motion.MEDIUM_MS, spec.durationMillis)
    }

    @Test
    fun transitionsAreNeverShorterThan150Milliseconds() {
        val spec = motionSpec<Float>(reducedMotion = false, durationMillis = 10) as TweenSpec<Float>

        assertEquals(150, spec.durationMillis)
    }

    @Test
    fun transitionsAreNeverLongerThan250Milliseconds() {
        val spec = motionSpec<Float>(reducedMotion = false, durationMillis = 1_000) as TweenSpec<Float>

        assertEquals(250, spec.durationMillis)
    }

    @Test
    fun transitionsUseAnEaseOutCurve() {
        val spec = motionSpec<Float>(reducedMotion = false) as TweenSpec<Float>

        assertEquals(FastOutSlowInEasing, spec.easing)
    }

    @Test
    fun reducedMotionRemovesTheAnimation() {
        assertTrue(motionSpec<Float>(reducedMotion = true) is SnapSpec<Float>)
        assertTrue(motionSpec<Float>(reducedMotion = true, durationMillis = Motion.MEDIUM_MS) is SnapSpec<Float>)
    }
}
