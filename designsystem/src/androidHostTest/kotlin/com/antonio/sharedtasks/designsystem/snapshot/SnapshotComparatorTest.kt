package com.antonio.sharedtasks.designsystem.snapshot

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SnapshotComparatorTest {

    private val gray = 0xFF808080.toInt()

    private fun image(width: Int, height: Int, argb: Int = gray) =
        SnapshotImage(width, height, IntArray(width * height) { argb })

    private fun SnapshotImage.with(index: Int, argb: Int) =
        SnapshotImage(width, height, pixels.copyOf().also { it[index] = argb })

    @Test
    fun identicalImagesMatch() {
        val result = compareSnapshots(image(10, 10), image(10, 10))
        assertTrue(result.matches)
        assertEquals(0, result.differingPixels)
    }

    @Test
    fun aPixelWithinTheChannelToleranceStillMatches() {
        val slightlyOff = 0xFF828282.toInt() // +2 in every channel
        val result = compareSnapshots(image(10, 10), image(10, 10).with(0, slightlyOff))
        assertTrue(result.matches)
        assertEquals(0, result.differingPixels)
    }

    @Test
    fun aPixelJustOutsideTheChannelToleranceIsCounted() {
        val off = 0xFF838080.toInt() // +3 in red only
        val result = compareSnapshots(image(10, 10), image(10, 10).with(0, off))
        assertEquals(1, result.differingPixels)
    }

    @Test
    fun aDifferenceInAlphaIsCounted() {
        val result = compareSnapshots(image(10, 10), image(10, 10).with(5, 0x00808080))
        assertEquals(1, result.differingPixels)
    }

    @Test
    fun fewDifferingPixelsUnderTheLimitStillMatch() {
        // 100 x 100 = 10 000 pixels; 0.1 % = 10 pixels.
        val expected = image(100, 100)
        var actual = image(100, 100)
        repeat(10) { actual = actual.with(it, 0xFFFFFFFF.toInt()) }
        val result = compareSnapshots(expected, actual)
        assertEquals(10, result.differingPixels)
        assertTrue(result.matches)
    }

    @Test
    fun moreDifferingPixelsThanTheLimitDoNotMatch() {
        val expected = image(100, 100)
        var actual = image(100, 100)
        repeat(11) { actual = actual.with(it, 0xFFFFFFFF.toInt()) }
        val result = compareSnapshots(expected, actual)
        assertEquals(11, result.differingPixels)
        assertFalse(result.matches)
    }

    @Test
    fun imagesOfDifferentSizeDoNotMatch() {
        val result = compareSnapshots(image(10, 10), image(10, 11))
        assertFalse(result.matches)
        assertFalse(result.sameSize)
    }

    @Test
    fun theDifferenceImageMarksOnlyTheDifferingPixels() {
        val expected = image(4, 1)
        val actual = expected.with(2, 0xFFFFFFFF.toInt())
        val diff = compareSnapshots(expected, actual).difference!!
        assertEquals(4, diff.width)
        assertEquals(DIFF_MARK, diff.pixels[2])
        assertTrue(diff.pixels[0] != DIFF_MARK)
        assertTrue(diff.pixels[1] != DIFF_MARK)
        assertTrue(diff.pixels[3] != DIFF_MARK)
    }

    @Test
    fun thereIsNoDifferenceImageWhenTheSizesDiffer() {
        assertEquals(null, compareSnapshots(image(2, 2), image(3, 3)).difference)
    }
}
