package com.antonio.sharedtasks.designsystem.snapshot

import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/**
 * Reads and writes the reference images and compares new captures with them.
 *
 * A reference is only ever written when [updateRequested] is true, so a missing or different
 * reference can never be accepted by accident.
 */
internal class SnapshotStore(
    private val referenceDir: File,
    private val outputDir: File,
    private val updateRequested: Boolean,
) {

    fun verify(name: String, actual: SnapshotImage) {
        val referenceFile = File(referenceDir, "$name.png")
        if (updateRequested) {
            writePng(referenceFile, actual)
            return
        }
        val actualFile = File(outputDir, "$name.actual.png")
        val diffFile = File(outputDir, "$name.diff.png")
        if (!referenceFile.exists()) {
            writePng(actualFile, actual)
            throw AssertionError("No reference for '$name'. New image: ${actualFile.path}")
        }
        val result = compareSnapshots(readPng(referenceFile), actual)
        if (result.matches) {
            actualFile.delete()
            diffFile.delete()
            return
        }
        writePng(actualFile, actual)
        val diff = result.difference
        if (diff != null) writePng(diffFile, diff) else diffFile.delete()
        val reason = if (result.sameSize) {
            "${result.differingPixels} of ${result.totalPixels} pixels differ"
        } else {
            "the size is different"
        }
        throw AssertionError(
            "'$name' does not match its reference ($reason). " +
                "Actual: ${actualFile.path}" + (if (diff != null) ", difference: ${diffFile.path}" else ""),
        )
    }
}

/** True only when the environment variable UPDATE_SNAPSHOTS is exactly "1". */
internal fun updateRequestedByEnvironment(): Boolean = isUpdateRequested(System.getenv("UPDATE_SNAPSHOTS"))

internal fun isUpdateRequested(value: String?): Boolean = value == "1"

internal fun writePng(file: File, image: SnapshotImage) {
    file.parentFile?.mkdirs()
    val buffer = BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_ARGB)
    buffer.setRGB(0, 0, image.width, image.height, image.pixels, 0, image.width)
    check(ImageIO.write(buffer, "png", file)) { "Could not write ${file.path}" }
}

internal fun readPng(file: File): SnapshotImage {
    val buffer = requireNotNull(ImageIO.read(file)) { "Could not read ${file.path}" }
    val pixels = IntArray(buffer.width * buffer.height)
    buffer.getRGB(0, 0, buffer.width, buffer.height, pixels, 0, buffer.width)
    return SnapshotImage(buffer.width, buffer.height, pixels)
}
