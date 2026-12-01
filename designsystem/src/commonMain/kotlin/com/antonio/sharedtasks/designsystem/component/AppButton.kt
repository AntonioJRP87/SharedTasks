package com.antonio.sharedtasks.designsystem.component


import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import com.antonio.sharedtasks.designsystem.a11y.focusRing
import com.antonio.sharedtasks.designsystem.draw.ControlOutline
import com.antonio.sharedtasks.designsystem.draw.controlOutline
import com.antonio.sharedtasks.designsystem.theme.AppColors
import com.antonio.sharedtasks.designsystem.theme.AppTheme
import com.antonio.sharedtasks.designsystem.theme.Radius
import com.antonio.sharedtasks.designsystem.theme.Sizes
import com.antonio.sharedtasks.designsystem.theme.Spacing

enum class ButtonStyle {
    /** Filled button for the main action of a screen. */
    Primary,

    /** Outlined button for the other actions. */
    Secondary,
}

/**
 * The app's button, in the pill shape of the design kit.
 *
 * It never has a fixed height: it is at least as tall as its style asks for and grows with its text,
 * so it keeps working when the text size of the system is raised. It is always at least as big as the
 * minimum touch target and it shows a focus ring when it has the focus.
 *
 * Colors of the states, all taken from the theme: pressed uses `primaryPressed` (primary) or
 * `border` (secondary); disabled uses `border` as fill and `controlBorder` as text (primary) or a
 * dashed `controlBorder` outline (secondary). The kit does not define the disabled colors, so they
 * are derived from existing tokens.
 */
@Composable
fun AppButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: ButtonStyle = ButtonStyle.Primary,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val look = buttonLook(style, enabled, pressed, AppTheme.colors)
    val shape = Radius.button
    val minimumHeight = when (style) {
        ButtonStyle.Primary -> Sizes.primaryButtonHeight
        ButtonStyle.Secondary -> Sizes.secondaryButtonHeight
    }

    Box(
        modifier = modifier
            .focusRing(shape)
            .defaultMinSize(minWidth = Sizes.minTouchTarget, minHeight = maxOf(minimumHeight, Sizes.minTouchTarget))
            .clip(shape)
            .background(look.container)
            .controlOutline(look.outline, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = Spacing.l, vertical = Spacing.xs),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = AppTheme.type.cardTitle.copy(color = look.content, textAlign = TextAlign.Center),
        )
    }
}

private class ButtonLook(val container: Color, val content: Color, val outline: ControlOutline?)

private fun buttonLook(style: ButtonStyle, enabled: Boolean, pressed: Boolean, colors: AppColors): ButtonLook =
    when (style) {
        ButtonStyle.Primary -> when {
            !enabled -> ButtonLook(colors.border, colors.controlBorder, outline = null)
            pressed -> ButtonLook(colors.primaryPressed, colors.onPrimary, outline = null)
            else -> ButtonLook(colors.primary, colors.onPrimary, outline = null)
        }
        ButtonStyle.Secondary -> when {
            !enabled -> ButtonLook(Color.Transparent, colors.controlBorder, ControlOutline(colors.controlBorder, dashed = true))
            pressed -> ButtonLook(colors.border, colors.text, ControlOutline(colors.controlBorder, dashed = false))
            else -> ButtonLook(colors.surface, colors.text, ControlOutline(colors.controlBorder, dashed = false))
        }
    }
