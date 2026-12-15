package com.antonio.sharedtasks.designsystem.snapshot

import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import java.io.File

/**
 * References live next to the tests; failed comparisons go to the build folder.
 * Gradle runs the tests of a module with the module folder as the working directory.
 */
internal fun defaultSnapshotStore(): SnapshotStore = SnapshotStore(
    referenceDir = File("src/androidHostTest/snapshots"),
    outputDir = File("build/snapshots"),
    updateRequested = updateRequestedByEnvironment(),
)

/** Captures the node with [tag] and compares it with the reference called [name]. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.assertMatchesSnapshot(
    name: String,
    tag: String,
    store: SnapshotStore = defaultSnapshotStore(),
) {
    val pixels = onNodeWithTag(tag).captureToImage().toPixelMap()
    store.verify(name, SnapshotImage(pixels.width, pixels.height, pixels.buffer.copyOf()))
}
