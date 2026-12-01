package com.antonio.sharedtasks.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import kotlin.coroutines.cancellation.CancellationException
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.FontResource
import org.jetbrains.compose.resources.getFontResourceBytes
import org.jetbrains.compose.resources.getSystemResourceEnvironment
import sharedtasks.designsystem.generated.resources.Res
import sharedtasks.designsystem.generated.resources.atkinson_hyperlegible_bold
import sharedtasks.designsystem.generated.resources.atkinson_hyperlegible_regular

/**
 * Atkinson Hyperlegible, bundled with the app. The system font is used until the fonts are known to
 * be readable, and it stays that way if they cannot be read.
 */
@Composable
fun rememberAtkinsonHyperlegible(): FontFamily = rememberFontFamily(
    regular = Res.font.atkinson_hyperlegible_regular,
    bold = Res.font.atkinson_hyperlegible_bold,
)

@Composable
internal fun rememberFontFamily(regular: FontResource, bold: FontResource): FontFamily {
    val readable by produceState(initialValue = false, regular, bold) {
        value = canReadFont(regular) && canReadFont(bold)
    }
    // The composable Font() throws if a resource is missing, and Compose does not allow catching
    // errors around composable calls, so it is only called once the fonts are known to be readable.
    return if (readable) {
        FontFamily(Font(regular, FontWeight.Normal), Font(bold, FontWeight.Bold))
    } else {
        FontFamily.Default
    }
}

@OptIn(ExperimentalResourceApi::class)
internal suspend fun canReadFont(font: FontResource): Boolean =
    try {
        getFontResourceBytes(getSystemResourceEnvironment(), font)
        true
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        false
    }
