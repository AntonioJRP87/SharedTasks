package com.antonio.sharedtasks.designsystem.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.antonio.sharedtasks.designsystem.theme.AppTheme
import com.antonio.sharedtasks.designsystem.theme.Spacing
import org.jetbrains.compose.resources.stringResource
import sharedtasks.designsystem.generated.resources.Res
import sharedtasks.designsystem.generated.resources.gallery_section_bottom_sheet
import sharedtasks.designsystem.generated.resources.gallery_section_buttons
import sharedtasks.designsystem.generated.resources.gallery_section_chips
import sharedtasks.designsystem.generated.resources.gallery_section_persons
import sharedtasks.designsystem.generated.resources.gallery_section_status_labels
import sharedtasks.designsystem.generated.resources.gallery_section_switch
import sharedtasks.designsystem.generated.resources.gallery_section_task_card
import sharedtasks.designsystem.generated.resources.gallery_section_text_field
import sharedtasks.designsystem.generated.resources.gallery_section_undo_message
import sharedtasks.designsystem.generated.resources.gallery_title

/** Tag of the bottom sheet of the gallery, so that tests can find it in its own window. */
internal const val GALLERY_SHEET_TAG = "gallery_sheet"

/**
 * Every component of the design system in each of its states, on one scrollable page. It is a
 * test page for development and for the screenshot tests: it holds no logic and no real data, and
 * the app that people use does not link to it.
 *
 * With [sheetInitiallyOpen] the bottom sheet starts open, which is how it is captured.
 */
@Composable
fun ComponentGallery(modifier: Modifier = Modifier, sheetInitiallyOpen: Boolean = false) {
    val colors = AppTheme.colors
    Column(
        modifier = modifier
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .safeDrawingPadding()
            .padding(Spacing.screenMargin),
        verticalArrangement = Arrangement.spacedBy(Spacing.blockGap),
    ) {
        BasicText(
            text = stringResource(Res.string.gallery_title),
            style = AppTheme.type.screenTitle.copy(color = colors.text),
            modifier = Modifier.semantics { heading() },
        )
        ButtonsSection()
        TextFieldSection()
        ChipsSection()
        StatusLabelsSection()
        TaskCardSection()
        PersonsSection()
        SwitchSection()
        BottomSheetSection(initiallyOpen = sheetInitiallyOpen)
        UndoMessageSection()
    }
}

/** A titled block of the gallery: the title is a heading so that it can be navigated to. */
@Composable
internal fun GallerySection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        BasicText(
            text = title,
            style = AppTheme.type.sectionTitle.copy(color = AppTheme.colors.text),
            modifier = Modifier.semantics { heading() },
        )
        content()
    }
}

@Composable internal fun sectionButtons() = stringResource(Res.string.gallery_section_buttons)

@Composable internal fun sectionTextField() = stringResource(Res.string.gallery_section_text_field)

@Composable internal fun sectionChips() = stringResource(Res.string.gallery_section_chips)

@Composable internal fun sectionStatusLabels() = stringResource(Res.string.gallery_section_status_labels)

@Composable internal fun sectionTaskCard() = stringResource(Res.string.gallery_section_task_card)

@Composable internal fun sectionPersons() = stringResource(Res.string.gallery_section_persons)

@Composable internal fun sectionSwitch() = stringResource(Res.string.gallery_section_switch)

@Composable internal fun sectionBottomSheet() = stringResource(Res.string.gallery_section_bottom_sheet)

@Composable internal fun sectionUndoMessage() = stringResource(Res.string.gallery_section_undo_message)
