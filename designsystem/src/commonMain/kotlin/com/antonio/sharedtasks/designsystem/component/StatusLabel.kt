package com.antonio.sharedtasks.designsystem.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.unit.dp
import com.antonio.sharedtasks.designsystem.theme.AppTheme
import com.antonio.sharedtasks.designsystem.theme.Radius
import com.antonio.sharedtasks.designsystem.theme.Spacing
import org.jetbrains.compose.resources.painterResource

/**
 * The state of a task as a small label with an icon and a word, in the colors of that state. The
 * state is never shown by color alone. The icon is decorative: screen readers read the word.
 */
@Composable
fun StatusLabel(kind: StatusKind, text: String, modifier: Modifier = Modifier) {
    val tokens = AppTheme.colors.forStatus(kind)

    Row(
        modifier = modifier
            .clip(Radius.button)
            .background(tokens.container)
            .padding(horizontal = Spacing.s, vertical = Spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
    ) {
        Image(
            painter = painterResource(statusIcon(kind)),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            colorFilter = ColorFilter.tint(tokens.text),
        )
        BasicText(text = text, style = AppTheme.type.label.copy(color = tokens.text))
    }
}
