package com.antonio.sharedtasks.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.antonio.sharedtasks.designsystem.a11y.LocalReducedMotion
import com.antonio.sharedtasks.designsystem.a11y.focusRing
import com.antonio.sharedtasks.designsystem.a11y.minimumTouchTarget
import com.antonio.sharedtasks.designsystem.a11y.motionSpec
import com.antonio.sharedtasks.designsystem.theme.AppTheme
import com.antonio.sharedtasks.designsystem.theme.Motion
import com.antonio.sharedtasks.designsystem.theme.Radius
import com.antonio.sharedtasks.designsystem.theme.Spacing
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import sharedtasks.designsystem.generated.resources.Res
import sharedtasks.designsystem.generated.resources.anuncio_puedes_deshacer
import sharedtasks.designsystem.generated.resources.toast_deshacer

/**
 * Shows the message of [state], if there is one, and takes it away after at least 10 seconds.
 *
 * The time does not run while the undo button has the focus or is being pressed, and it starts again
 * when that ends. If the system suggests a longer time for people who use accessibility services, that
 * one is used. A new message replaces the one being shown and gets its own time. It fades in and out,
 * or just appears when the system asks for reduced motion.
 */
@Composable
fun UndoSnackbarHost(state: UndoMessageState, modifier: Modifier = Modifier) {
    val message = state.current
    val reducedMotion = LocalReducedMotion.current
    val accessibilityManager = LocalAccessibilityManager.current
    var held by remember(message) { mutableStateOf(false) }

    // The last message stays in place while it fades out
    var lastMessage by remember { mutableStateOf<UndoMessage?>(null) }
    if (message != null && lastMessage !== message) lastMessage = message

    LaunchedEffect(message, held) {
        if (message != null && !held) {
            val minimum = Motion.UNDO_SNACKBAR_MIN_MS
            val recommended = accessibilityManager?.calculateRecommendedTimeoutMillis(
                originalTimeoutMillis = minimum,
                containsIcons = false,
                containsText = true,
                containsControls = true,
            ) ?: minimum
            delay(maxOf(minimum, recommended))
            state.dismiss(message)
        }
    }

    Box(modifier) {
        AnimatedVisibility(
            visible = message != null,
            enter = fadeIn(motionSpec(reducedMotion)),
            exit = fadeOut(motionSpec(reducedMotion)),
        ) {
            lastMessage?.let { shown ->
                UndoSnackbar(
                    message = shown.text,
                    onUndo = { state.undo(shown) },
                    onHeldChange = { held = it },
                )
            }
        }
    }
}

/**
 * A message with an undo button, on a dark bar. The message is announced by screen readers together
 * with how to undo it, without interrupting what they are saying. [onHeldChange] tells whether the
 * undo button has the focus or is being pressed, in which case the message should not be closed.
 */
@Composable
fun UndoSnackbar(
    message: String,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
    onHeldChange: (Boolean) -> Unit = {},
) {
    val colors = AppTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val held = pressed || focused
    LaunchedEffect(held) { onHeldChange(held) }
    val spoken = message + " " + stringResource(Res.string.anuncio_puedes_deshacer)

    Row(
        modifier = modifier
            .clip(Radius.cardCompact)
            .background(colors.snackbar.container)
            .padding(start = Spacing.m, top = Spacing.xs, bottom = Spacing.xs, end = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = message,
            style = AppTheme.type.body.copy(color = colors.snackbar.text),
            modifier = Modifier
                .weight(1f)
                .padding(end = Spacing.xs)
                .semantics {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = spoken
                },
        )
        Box(
            modifier = Modifier
                // The primary color does not stand out on the dark bar, so the ring uses the action color
                .focusRing(visible = focused, shape = Radius.field, color = colors.snackbarAction)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onUndo,
                )
                .minimumTouchTarget()
                .padding(horizontal = Spacing.s),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = stringResource(Res.string.toast_deshacer),
                style = AppTheme.type.cardTitle.copy(color = colors.snackbarAction),
            )
        }
    }
}
