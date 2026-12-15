package com.antonio.sharedtasks.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.antonio.sharedtasks.designsystem.a11y.LocalReducedMotion
import com.antonio.sharedtasks.designsystem.a11y.focusRing
import com.antonio.sharedtasks.designsystem.a11y.minimumTouchTarget
import com.antonio.sharedtasks.designsystem.a11y.motionSpec
import com.antonio.sharedtasks.designsystem.theme.AppTheme
import com.antonio.sharedtasks.designsystem.theme.Radius
import com.antonio.sharedtasks.designsystem.theme.Spacing
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import sharedtasks.designsystem.generated.resources.Res
import sharedtasks.designsystem.generated.resources.hoja_cerrar
import sharedtasks.designsystem.generated.resources.ic_close

/**
 * A sheet that comes up from the bottom and has to be dealt with before going back to the screen.
 * It is shown while it is in the composition; take it out of the composition in [onDismiss] to close it.
 *
 * When it opens, screen readers announce it with its [title] and the focus goes to the title. The
 * focus stays inside while it is open, and what is behind it is out of reach (it is held in a
 * dialog, which is modal on both systems). It closes with its visible "Cerrar" button, with the
 * back button of Android, with the Esc key, with the escape gesture of the screen reader and by
 * touching outside of it: dragging is never the only way. When it goes away the focus goes back to
 * [returnFocusTo], the element that opened it.
 *
 * It comes in with a fade of 150 to 250 ms, and without any animation when the system asks for
 * reduced motion. When the text is large, its content scrolls and nothing is cut.
 */
@Composable
fun BottomSheet(
    onDismiss: () -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    returnFocusTo: FocusRequester? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = AppTheme.colors
    val reducedMotion = LocalReducedMotion.current
    val titleFocus = remember { FocusRequester() }
    val closeText = stringResource(Res.string.hoja_cerrar)
    // The dialog window has its own density; carry over the one of the screen so the text scale is the same inside
    val density = LocalDensity.current

    // Whichever way the sheet closes, the focus goes back to what opened it
    DisposableEffect(Unit) {
        onDispose { returnFocusTo?.let { runCatching { it.requestFocus() } } }
    }

    Dialog(onDismissRequest = onDismiss, properties = sheetDialogProperties()) {
        CompositionLocalProvider(LocalDensity provides density) {
            val alpha = remember { Animatable(if (reducedMotion) 1f else 0f) }
            LaunchedEffect(Unit) {
                titleFocus.requestFocus()
                if (alpha.value < 1f) alpha.animateTo(1f, motionSpec(reducedMotion))
            }

            // The dialog window covers the whole screen, so the platform never sees a touch as "outside":
            // the empty part around the sheet closes it. It has no click action of its own on purpose,
            // because screen readers already have the "Cerrar" button.
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) { detectTapGestures(onTap = { onDismiss() }) },
                contentAlignment = Alignment.BottomCenter,
            ) {
                Column(
                    modifier = modifier
                        .fillMaxWidth()
                        .graphicsLayer { this.alpha = alpha.value }
                        .clip(Radius.sheet)
                        // Touches on the sheet itself must not reach the empty part behind it
                        .pointerInput(Unit) { detectTapGestures { } }
                        .background(colors.sheet)
                        .semantics {
                            paneTitle = title
                            isTraversalGroup = true
                        }
                        .onPreviewKeyEvent { event ->
                            if (event.key == Key.Escape && event.type == KeyEventType.KeyUp) {
                                onDismiss()
                                true
                            } else {
                                false
                            }
                        }
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = Spacing.l, vertical = Spacing.m),
                    verticalArrangement = Arrangement.spacedBy(Spacing.m),
                ) {
                    // Decorative handle
                    Box(
                        Modifier
                            .align(Alignment.CenterHorizontally)
                            .size(width = 32.dp, height = 4.dp)
                            .clip(CircleShape)
                            .background(colors.controlBorder),
                    )
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                            BasicText(
                                text = title,
                                style = AppTheme.type.sheetTitle.copy(color = colors.text),
                                modifier = Modifier
                                    .focusRequester(titleFocus)
                                    .focusable()
                                    .semantics { heading() },
                            )
                            if (subtitle != null) {
                                BasicText(text = subtitle, style = AppTheme.type.secondary.copy(color = colors.textSecondary))
                            }
                        }
                        CloseButton(contentDescription = closeText, onClick = onDismiss)
                    }
                    content()
                }
            }
        }
    }
}

@Composable
private fun CloseButton(contentDescription: String, onClick: () -> Unit) {
    val colors = AppTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    Box(
        modifier = Modifier
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { this.contentDescription = contentDescription }
            .minimumTouchTarget(),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .focusRing(visible = focused, shape = CircleShape)
                .clip(CircleShape)
                .background(colors.background),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(Res.drawable.ic_close),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                colorFilter = ColorFilter.tint(colors.text),
            )
        }
    }
}
