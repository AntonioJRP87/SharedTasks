package com.antonio.sharedtasks.designsystem.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/* Values from design/tokens/dimens.json (dp on Android, pt on iOS). */

object Spacing {
    val xxs = 4.dp
    val xs = 8.dp
    val s = 12.dp
    val m = 16.dp
    val l = 20.dp
    val xl = 24.dp
    val xxl = 32.dp

    val screenMargin = 20.dp

    /** Screen margin to use when the text scale is 1.5 or more. */
    val screenMarginLargeText = 16.dp
    val blockGap = 20.dp
    val cardGap = 10.dp
}

object Radius {
    val field = RoundedCornerShape(12.dp)
    val card = RoundedCornerShape(16.dp)
    val cardCompact = RoundedCornerShape(14.dp)
    val sheet = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)

    /** Pill shape. */
    val button = CircleShape
}

object Sizes {
    /** 48 dp on Android, 44 pt on iOS. */
    val minTouchTarget: Dp get() = platformMinTouchTarget

    /** Minimum separation between neighbouring touch targets. */
    val minTouchTargetGap = 8.dp

    /** Minimum height: it grows with the text, it is never a fixed height. */
    val primaryButtonHeight = 52.dp
    val secondaryButtonHeight = 48.dp
    val fieldHeight = 52.dp
    val settingsRowHeight = 56.dp
    val icon = 24.dp

    /** Width of the border of buttons and fields. The kit does not define it. */
    val controlBorderWidth = 1.dp
    val focusOutline = 3.dp
    val focusGap = 2.dp
}

object Motion {
    const val SHORT_MS = 150
    const val MEDIUM_MS = 250
    const val UNDO_SNACKBAR_MIN_MS = 10_000L
}

/** Minimum touch target of the platform. */
internal expect val platformMinTouchTarget: Dp
