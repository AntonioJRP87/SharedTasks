package com.antonio.sharedtasks.designsystem.snapshot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.antonio.sharedtasks.designsystem.ComposeTestBase
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class AssertMatchesSnapshotTest : ComposeTestBase() {

    private val root: File = Files.createTempDirectory("snapshots").toFile()
    private val references = File(root, "references")
    private val output = File(root, "output")

    @AfterTest
    fun cleanUp() {
        root.deleteRecursively()
    }

    private fun store(update: Boolean) = SnapshotStore(references, output, update)

    private fun androidx.compose.ui.test.ComposeUiTest.square(color: Color) = setContent {
        Box(Modifier.testTag("square").size(24.dp).background(color))
    }

    @Test
    fun theCapturedNodeIsWrittenAsTheReferenceAndThenMatchesIt() = runComposeUiTest {
        square(Color.Red)
        assertMatchesSnapshot("square", "square", store(update = true))
        assertMatchesSnapshot("square", "square", store(update = false))
        val reference = readPng(File(references, "square.png"))
        assertTrue(reference.width > 0 && reference.height > 0)
        assertEquals(0xFFFF0000.toInt(), reference.pixels[reference.pixels.size / 2])
    }

    @Test
    fun aNodeThatLooksDifferentFails() {
        runComposeUiTest {
            square(Color.Red)
            assertMatchesSnapshot("square", "square", store(update = true))
        }
        runComposeUiTest {
            square(Color.Blue)
            assertFailsWith<AssertionError> { assertMatchesSnapshot("square", "square", store(update = false)) }
        }
        assertTrue(File(output, "square.actual.png").exists())
    }
}
