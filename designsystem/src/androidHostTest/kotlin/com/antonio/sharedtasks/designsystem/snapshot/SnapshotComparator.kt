package com.antonio.sharedtasks.designsystem.snapshot

import kotlin.math.abs
import kotlin.math.max

/** An image as plain ARGB pixels, so that the comparison is pure logic. */
internal class SnapshotImage(val width: Int, val height: Int, val pixels: IntArray) {
    init {
        require(pixels.size == width * height) { "Expected ${width * height} pixels but got ${pixels.size}" }
    }
}

/** A pixel differs when any channel (alpha included) is further than this from the reference. */
internal const val CHANNEL_TOLERANCE = 2

/** The share of pixels that may differ before the snapshot is rejected: 0.1 %. */
internal const val MAX_DIFFERING_SHARE = 0.001

/** The color of a differing pixel in the difference image. */
internal const val DIFF_MARK: Int = 0xFFFF00FF.toInt()

internal class SnapshotResult(
    val sameSize: Boolean,
    val differingPixels: Int,
    val totalPixels: Int,
    /** The reference, faded, with the differing pixels marked; null when the sizes differ. */
    val difference: SnapshotImage?,
) {
    val matches: Boolean
        get() = sameSize && differingPixels <= totalPixels * MAX_DIFFERING_SHARE
}

internal fun compareSnapshots(expected: SnapshotImage, actual: SnapshotImage): SnapshotResult {
    if (expected.width != actual.width || expected.height != actual.height) {
        return SnapshotResult(
            sameSize = false,
            differingPixels = 0,
            totalPixels = max(expected.pixels.size, actual.pixels.size),
            difference = null,
        )
    }
    var differing = 0
    val diff = IntArray(expected.pixels.size)
    for (i in expected.pixels.indices) {
        if (differsBeyondTolerance(expected.pixels[i], actual.pixels[i])) {
            differing++
            diff[i] = DIFF_MARK
        } else {
            diff[i] = faded(expected.pixels[i])
        }
    }
    return SnapshotResult(
        sameSize = true,
        differingPixels = differing,
        totalPixels = expected.pixels.size,
        difference = SnapshotImage(expected.width, expected.height, diff),
    )
}

private fun differsBeyondTolerance(a: Int, b: Int): Boolean {
    for (shift in intArrayOf(24, 16, 8, 0)) {
        if (abs(((a ushr shift) and 0xFF) - ((b ushr shift) and 0xFF)) > CHANNEL_TOLERANCE) return true
    }
    return false
}

/** Half way to white, opaque, so that the marked pixels stand out. */
private fun faded(argb: Int): Int {
    fun channel(shift: Int) = (((argb ushr shift) and 0xFF) + 0xFF) / 2
    return (0xFF shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
}
