package com.antonio.sharedtasks.designsystem.component

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonio.sharedtasks.designsystem.a11y.LocalReducedMotion
import com.antonio.sharedtasks.designsystem.a11y.focusRing
import com.antonio.sharedtasks.designsystem.a11y.minimumTouchTarget
import com.antonio.sharedtasks.designsystem.a11y.motionSpec
import com.antonio.sharedtasks.designsystem.draw.ControlOutline
import com.antonio.sharedtasks.designsystem.draw.controlOutline
import com.antonio.sharedtasks.designsystem.theme.AppColors
import com.antonio.sharedtasks.designsystem.theme.AppTheme
import com.antonio.sharedtasks.designsystem.theme.Radius

// The kit does not define the size of the switch: these are the usual 52 x 32 dp track and a thumb
// that is 24 dp when on and 16 dp when off. The thumb is centered in one of two slots.
private val TrackWidth = 52.dp
private val TrackHeight = 32.dp
private val ThumbSizeOn = 24.dp
private val ThumbSizeOff = 16.dp
private val ThumbCenterOn = 36.dp
private val ThumbCenterOff = 16.dp
private val MarkSize = 14.dp
private val OutlineWidth = 2.dp

/**
 * An on/off switch. When on, the thumb sits on the right and shows a check mark, so the state is
 * visible without relying on color. The thumb slides in 150 to 250 ms, or jumps when the system asks
 * for reduced motion. The touch target is at least the minimum size even though the track is smaller.
 */
@Composable
fun AppSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val look = switchLook(checked, enabled, AppTheme.colors)
    val shape = Radius.button
    val spec = motionSpec<Dp>(reducedMotion = LocalReducedMotion.current)
    val thumbCenter by animateDpAsState(if (checked) ThumbCenterOn else ThumbCenterOff, spec)
    val thumbSize by animateDpAsState(if (checked) ThumbSizeOn else ThumbSizeOff, spec)

    Box(
        modifier = modifier
            .toggleable(
                value = checked,
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .minimumTouchTarget(),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(TrackWidth, TrackHeight)
                .focusRing(visible = focused, shape = shape)
                .clip(shape)
                .background(look.track)
                .controlOutline(look.outline, shape),
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbCenter - thumbSize / 2, y = (TrackHeight - thumbSize) / 2)
                    .size(thumbSize)
                    .clip(CircleShape)
                    .background(look.thumb),
                contentAlignment = Alignment.Center,
            ) {
                if (checked) CheckMark(color = look.mark, size = MarkSize)
            }
        }
    }
}

private class SwitchLook(val track: Color, val thumb: Color, val mark: Color, val outline: ControlOutline?)

private fun switchLook(checked: Boolean, enabled: Boolean, colors: AppColors): SwitchLook = when {
    enabled && checked -> SwitchLook(colors.primary, colors.onPrimary, colors.primary, outline = null)
    enabled -> SwitchLook(
        track = colors.surface,
        thumb = colors.switchOff,
        mark = colors.switchOff,
        outline = ControlOutline(colors.switchOff, dashed = false, width = OutlineWidth),
    )
    checked -> SwitchLook(colors.border, colors.controlBorder, colors.border, outline = null)
    else -> SwitchLook(
        track = Color.Transparent,
        thumb = colors.controlBorder,
        mark = colors.controlBorder,
        outline = ControlOutline(colors.controlBorder, dashed = true, width = OutlineWidth),
    )
}
