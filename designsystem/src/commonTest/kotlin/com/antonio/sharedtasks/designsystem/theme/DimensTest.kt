package com.antonio.sharedtasks.designsystem.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Expected values come from design/tokens/dimens.json
class DimensTest {

    @Test
    fun spacingScaleMatchesTheKit() {
        assertEquals(4.dp, Spacing.xxs)
        assertEquals(8.dp, Spacing.xs)
        assertEquals(12.dp, Spacing.s)
        assertEquals(16.dp, Spacing.m)
        assertEquals(20.dp, Spacing.l)
        assertEquals(24.dp, Spacing.xl)
        assertEquals(32.dp, Spacing.xxl)
    }

    @Test
    fun layoutSpacingMatchesTheKit() {
        assertEquals(20.dp, Spacing.screenMargin)
        assertEquals(16.dp, Spacing.screenMarginLargeText)
        assertEquals(20.dp, Spacing.blockGap)
        assertEquals(10.dp, Spacing.cardGap)
    }

    @Test
    fun radiiMatchTheKit() {
        assertEquals(RoundedCornerShape(12.dp), Radius.field)
        assertEquals(RoundedCornerShape(16.dp), Radius.card)
        assertEquals(RoundedCornerShape(14.dp), Radius.cardCompact)
        assertEquals(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), Radius.sheet)
        assertEquals(CircleShape, Radius.button)
    }

    @Test
    fun sizesMatchTheKit() {
        assertEquals(52.dp, Sizes.primaryButtonHeight)
        assertEquals(48.dp, Sizes.secondaryButtonHeight)
        assertEquals(52.dp, Sizes.fieldHeight)
        assertEquals(56.dp, Sizes.settingsRowHeight)
        assertEquals(24.dp, Sizes.icon)
    }

    @Test
    fun controlsHaveA1dpBorder() {
        assertEquals(1.dp, Sizes.controlBorderWidth)
    }

    @Test
    fun focusIndicatorIsA3dpOutlineWithA2dpGap() {
        assertEquals(3.dp, Sizes.focusOutline)
        assertEquals(2.dp, Sizes.focusGap)
    }

    @Test
    fun touchTargetsAreSeparatedByAtLeast8dp() {
        assertEquals(8.dp, Sizes.minTouchTargetGap)
    }

    @Test
    fun animationsLastBetween150And250Milliseconds() {
        assertEquals(150, Motion.SHORT_MS)
        assertEquals(250, Motion.MEDIUM_MS)
        assertTrue(Motion.SHORT_MS in 150..250)
        assertTrue(Motion.MEDIUM_MS in 150..250)
    }

    @Test
    fun theUndoMessageStaysAtLeast10Seconds() {
        assertTrue(Motion.UNDO_SNACKBAR_MIN_MS >= 10_000L)
    }
}
