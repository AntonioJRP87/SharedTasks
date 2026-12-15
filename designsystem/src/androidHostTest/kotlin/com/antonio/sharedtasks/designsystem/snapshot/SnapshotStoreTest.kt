package com.antonio.sharedtasks.designsystem.snapshot

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SnapshotStoreTest {

    private val root: File = Files.createTempDirectory("snapshots").toFile()
    private val references = File(root, "references")
    private val output = File(root, "output")

    @AfterTest
    fun cleanUp() {
        root.deleteRecursively()
    }

    private fun store(update: Boolean = false) = SnapshotStore(references, output, updateRequested = update)

    private fun image(argb: Int, width: Int = 20, height: Int = 20) =
        SnapshotImage(width, height, IntArray(width * height) { argb })

    private val red = 0xFFFF0000.toInt()
    private val blue = 0xFF0000FF.toInt()

    @Test
    fun withoutAReferenceItFailsAndNamesTheNewImage() {
        val error = assertFailsWith<AssertionError> { store().verify("button_claro", image(red)) }
        val actual = File(output, "button_claro.actual.png")
        assertContains(error.message.orEmpty(), actual.path)
        assertTrue(actual.exists())
    }

    @Test
    fun withoutAReferenceItNeverCreatesOne() {
        assertFailsWith<AssertionError> { store().verify("button_claro", image(red)) }
        assertFalse(File(references, "button_claro.png").exists())
    }

    @Test
    fun anEqualImagePasses() {
        File(references.apply { mkdirs() }, "button_claro.png").let { writePng(it, image(red)) }
        store().verify("button_claro", image(red))
        assertFalse(File(output, "button_claro.actual.png").exists())
    }

    @Test
    fun aDifferentImageFailsAndLeavesTheActualAndTheDifference() {
        writePng(File(references.apply { mkdirs() }, "button_claro.png"), image(red))
        val error = assertFailsWith<AssertionError> { store().verify("button_claro", image(blue)) }
        assertContains(error.message.orEmpty(), "button_claro.actual.png")
        assertContains(error.message.orEmpty(), "button_claro.diff.png")
        assertTrue(File(output, "button_claro.actual.png").exists())
        assertTrue(File(output, "button_claro.diff.png").exists())
    }

    @Test
    fun aDifferentSizeFailsWithoutADifferenceImage() {
        writePng(File(references.apply { mkdirs() }, "button_claro.png"), image(red, 20, 20))
        assertFailsWith<AssertionError> { store().verify("button_claro", image(red, 20, 30)) }
        assertTrue(File(output, "button_claro.actual.png").exists())
        assertFalse(File(output, "button_claro.diff.png").exists())
    }

    @Test
    fun theReferenceIsKeptWhenAComparisonFails() {
        writePng(File(references.apply { mkdirs() }, "button_claro.png"), image(red))
        assertFailsWith<AssertionError> { store().verify("button_claro", image(blue)) }
        assertEquals(red, readPng(File(references, "button_claro.png")).pixels[0])
    }

    @Test
    fun whenUpdatingItWritesTheReferenceAndPasses() {
        store(update = true).verify("button_claro", image(red))
        assertEquals(red, readPng(File(references, "button_claro.png")).pixels[0])
    }

    @Test
    fun whenUpdatingItReplacesADifferentReference() {
        writePng(File(references.apply { mkdirs() }, "button_claro.png"), image(red))
        store(update = true).verify("button_claro", image(blue))
        assertEquals(blue, readPng(File(references, "button_claro.png")).pixels[0])
    }

    @Test
    fun theReferenceIsWrittenOnlyWhenUpdating() {
        assertFailsWith<AssertionError> { store(update = false).verify("a", image(red)) }
        assertFalse(references.exists() && references.listFiles().orEmpty().isNotEmpty())
    }

    @Test
    fun twoRunsInARowGiveTheSameResult() {
        store(update = true).verify("button_claro", image(red))
        store().verify("button_claro", image(red))
        store().verify("button_claro", image(red))
    }

    @Test
    fun aPngRoundTripKeepsEveryPixelIncludingTransparency() {
        val source = SnapshotImage(2, 2, intArrayOf(red, 0x00112233, 0x80FF8800.toInt(), blue))
        val file = File(root, "round.png")
        writePng(file, source)
        assertEquals(source.pixels.toList(), readPng(file).pixels.toList())
    }

    @Test
    fun onlyTheValueOneRequestsAnUpdate() {
        assertTrue(isUpdateRequested("1"))
        assertFalse(isUpdateRequested(null))
        assertFalse(isUpdateRequested(""))
        assertFalse(isUpdateRequested("0"))
        assertFalse(isUpdateRequested("true"))
    }
}
