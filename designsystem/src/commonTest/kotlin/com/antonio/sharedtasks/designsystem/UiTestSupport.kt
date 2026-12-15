package com.antonio.sharedtasks.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.antonio.sharedtasks.designsystem.theme.SharedTasksTheme
import kotlin.test.assertFalse

/**
 * Shows [content] inside the app theme, in the requested mode, with the requested text scale and
 * with or without reduced motion, regardless of the settings of the device running the test.
 *
 * With [keyboardInput] the content behaves as if a keyboard were in use. Clickable elements can only
 * receive the focus in that mode: with a finger they cannot, and a test cannot switch the mode.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
internal fun ComposeUiTest.setThemedContent(
    darkTheme: Boolean = false,
    highContrast: Boolean = false,
    fontScale: Float = 1f,
    reducedMotion: Boolean = false,
    keyboardInput: Boolean = false,
    content: @Composable () -> Unit,
) {
    setContent {
        val density = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(density.density, fontScale),
            LocalInputModeManager provides if (keyboardInput) KeyboardInputMode else LocalInputModeManager.current,
        ) {
            SharedTasksTheme(
                darkTheme = darkTheme,
                highContrast = highContrast,
                reducedMotion = reducedMotion,
                content = content,
            )
        }
    }
}

/**
 * Fails if any text on screen does not fit in the space it was given. A text that is too tall for
 * its space is the signal Compose gives for all the ways of cutting text: a fixed height, a maximum
 * number of lines, an ellipsis, or a word wider than its space (which is wrapped by character).
 *
 * `TextLayoutResult.hasVisualOverflow` is not used because it also reports texts that are simply
 * shorter than the width they were offered.
 */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.assertNoTextOverflow() {
    val nodes = onAllNodes(
        SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
        useUnmergedTree = true,
    ).fetchSemanticsNodes()

    nodes.forEach { node ->
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        results.forEach { layout ->
            // An empty text has nothing to cut off; on iOS an empty single-line field reports an overflow
            if (layout.layoutInput.text.text.isEmpty()) return@forEach
            assertFalse(layout.isCutOff(), "A text does not fit in the space it was given")
        }
    }
}

private fun TextLayoutResult.isCutOff(): Boolean = didOverflowHeight

/** An input mode manager that always reports keyboard input. */
@OptIn(ExperimentalComposeUiApi::class)
private object KeyboardInputMode : InputModeManager {
    override val inputMode: InputMode = InputMode.Keyboard

    override fun requestInputMode(inputMode: InputMode): Boolean = inputMode == InputMode.Keyboard
}
