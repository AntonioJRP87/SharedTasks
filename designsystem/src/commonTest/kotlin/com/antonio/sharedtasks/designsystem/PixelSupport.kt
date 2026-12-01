package com.antonio.sharedtasks.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import kotlin.math.abs
import kotlin.test.assertTrue

/** A screenshot of a node, read in dp so that tests do not depend on the density of the device. */
internal class Capture(private val pixels: PixelMap, private val density: Float) {

    fun colorAt(xDp: Float, yDp: Float): Color = pixels[(xDp * density).toInt(), (yDp * density).toInt()]

    /** The colors along a horizontal line, one per pixel. */
    fun rowColors(yDp: Float, fromXDp: Float, toXDp: Float): List<Color> =
        (((fromXDp * density).toInt())..((toXDp * density).toInt())).map { x -> pixels[x, (yDp * density).toInt()] }

    /** The average horizontal position, in dp, of the pixels of the area that are close to [color]. */
    fun centroidX(color: Color, fromXDp: Float, toXDp: Float, fromYDp: Float, toYDp: Float): Float? {
        var sum = 0L
        var count = 0
        for (x in (fromXDp * density).toInt()..(toXDp * density).toInt()) {
            for (y in (fromYDp * density).toInt()..(toYDp * density).toInt()) {
                if (pixels[x, y].isNear(color)) {
                    sum += x
                    count++
                }
            }
        }
        return if (count == 0) null else sum.toFloat() / count / density
    }

    /** How many pixels of the given area are NOT close to [color], for example to tell that something is drawn on a fill. */
    fun countNotNear(color: Color, fromXDp: Float, toXDp: Float, fromYDp: Float, toYDp: Float): Int {
        var count = 0
        for (x in (fromXDp * density).toInt()..(toXDp * density).toInt()) {
            for (y in (fromYDp * density).toInt()..(toYDp * density).toInt()) {
                if (!pixels[x, y].isNear(color)) count++
            }
        }
        return count
    }

    /** How many pixels of the given area are close to [color]. */
    fun countNear(color: Color, fromXDp: Float, toXDp: Float, fromYDp: Float, toYDp: Float): Int {
        var count = 0
        for (x in (fromXDp * density).toInt()..(toXDp * density).toInt()) {
            for (y in (fromYDp * density).toInt()..(toYDp * density).toInt()) {
                if (pixels[x, y].isNear(color)) count++
            }
        }
        return count
    }
}

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.capture(tag: String): Capture =
    Capture(onNodeWithTag(tag).captureToImage().toPixelMap(), density.density)

internal fun Color.isNear(other: Color, tolerance: Float = 0.03f): Boolean =
    abs(red - other.red) < tolerance && abs(green - other.green) < tolerance && abs(blue - other.blue) < tolerance

internal fun assertNear(expected: Color, actual: Color, message: String, tolerance: Float = 0.03f) {
    assertTrue(actual.isNear(expected, tolerance), "$message: expected $expected but was $actual")
}

/** The bounds of a node in dp, relative to the root. */
internal class Bounds(val left: Float, val right: Float, val top: Float, val bottom: Float) {
    val midY get() = (top + bottom) / 2f
}

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.boundsOf(tag: String): Bounds {
    val b = onNodeWithTag(tag).getBoundsInRoot()
    return Bounds(b.left.value, b.right.value, b.top.value, b.bottom.value)
}
