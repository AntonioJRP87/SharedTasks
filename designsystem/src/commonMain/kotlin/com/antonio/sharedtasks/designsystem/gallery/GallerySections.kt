package com.antonio.sharedtasks.designsystem.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.antonio.sharedtasks.designsystem.component.AppButton
import com.antonio.sharedtasks.designsystem.component.AppSwitch
import com.antonio.sharedtasks.designsystem.component.AppTextField
import com.antonio.sharedtasks.designsystem.component.BottomSheet
import com.antonio.sharedtasks.designsystem.component.ButtonStyle
import com.antonio.sharedtasks.designsystem.component.FilterChipGroup
import com.antonio.sharedtasks.designsystem.component.PersonBadge
import com.antonio.sharedtasks.designsystem.component.PersonStyle
import com.antonio.sharedtasks.designsystem.component.StatusKind
import com.antonio.sharedtasks.designsystem.component.StatusLabel
import com.antonio.sharedtasks.designsystem.component.TaskCard
import com.antonio.sharedtasks.designsystem.component.UndoMessage
import com.antonio.sharedtasks.designsystem.component.UndoMessageState
import com.antonio.sharedtasks.designsystem.component.UndoSnackbar
import com.antonio.sharedtasks.designsystem.component.UndoSnackbarHost
import com.antonio.sharedtasks.designsystem.theme.AppTheme
import com.antonio.sharedtasks.designsystem.theme.Spacing
import org.jetbrains.compose.resources.stringResource
import sharedtasks.designsystem.generated.resources.Res
import sharedtasks.designsystem.generated.resources.gallery_button_primary
import sharedtasks.designsystem.generated.resources.gallery_button_secondary
import sharedtasks.designsystem.generated.resources.gallery_card_date
import sharedtasks.designsystem.generated.resources.gallery_card_description
import sharedtasks.designsystem.generated.resources.gallery_card_description_long
import sharedtasks.designsystem.generated.resources.gallery_chip_all
import sharedtasks.designsystem.generated.resources.gallery_chip_both
import sharedtasks.designsystem.generated.resources.gallery_chip_group_label
import sharedtasks.designsystem.generated.resources.gallery_chip_mine
import sharedtasks.designsystem.generated.resources.gallery_chip_partner
import sharedtasks.designsystem.generated.resources.gallery_field_date_helper
import sharedtasks.designsystem.generated.resources.gallery_field_date_label
import sharedtasks.designsystem.generated.resources.gallery_field_title_error
import sharedtasks.designsystem.generated.resources.gallery_field_title_label
import sharedtasks.designsystem.generated.resources.gallery_open_sheet
import sharedtasks.designsystem.generated.resources.gallery_person_alex
import sharedtasks.designsystem.generated.resources.gallery_person_marta
import sharedtasks.designsystem.generated.resources.gallery_sheet_option_one_day
import sharedtasks.designsystem.generated.resources.gallery_sheet_option_one_week
import sharedtasks.designsystem.generated.resources.gallery_sheet_option_three_days
import sharedtasks.designsystem.generated.resources.gallery_sheet_subtitle
import sharedtasks.designsystem.generated.resources.gallery_sheet_title
import sharedtasks.designsystem.generated.resources.gallery_show_message
import sharedtasks.designsystem.generated.resources.gallery_status_done
import sharedtasks.designsystem.generated.resources.gallery_status_overdue
import sharedtasks.designsystem.generated.resources.gallery_status_pending
import sharedtasks.designsystem.generated.resources.gallery_status_postponed
import sharedtasks.designsystem.generated.resources.gallery_switch_label
import sharedtasks.designsystem.generated.resources.gallery_task_title
import sharedtasks.designsystem.generated.resources.gallery_task_title_long
import sharedtasks.designsystem.generated.resources.gallery_undo_deleted

@Composable
internal fun ButtonsSection() = GallerySection(sectionButtons()) {
    val primary = stringResource(Res.string.gallery_button_primary)
    val secondary = stringResource(Res.string.gallery_button_secondary)
    AppButton(primary, onClick = {}, style = ButtonStyle.Primary)
    AppButton(primary, onClick = {}, style = ButtonStyle.Primary, enabled = false)
    AppButton(secondary, onClick = {}, style = ButtonStyle.Secondary)
    AppButton(secondary, onClick = {}, style = ButtonStyle.Secondary, enabled = false)
}

@Composable
internal fun TextFieldSection() = GallerySection(sectionTextField()) {
    var date by remember { mutableStateOf("") }
    val dateLabel = stringResource(Res.string.gallery_field_date_label)
    AppTextField(
        label = dateLabel,
        value = date,
        onValueChange = { date = it },
        helper = stringResource(Res.string.gallery_field_date_helper),
    )
    AppTextField(
        label = stringResource(Res.string.gallery_field_title_label),
        value = "",
        onValueChange = {},
        error = stringResource(Res.string.gallery_field_title_error),
    )
    AppTextField(label = dateLabel, value = "", onValueChange = {}, enabled = false)
}

@Composable
internal fun ChipsSection() = GallerySection(sectionChips()) {
    val options = listOf(
        stringResource(Res.string.gallery_chip_all),
        stringResource(Res.string.gallery_chip_mine),
        stringResource(Res.string.gallery_chip_partner),
        stringResource(Res.string.gallery_chip_both),
    )
    var selected by remember { mutableStateOf(options.first()) }
    FilterChipGroup(
        options = options,
        selected = selected,
        onSelected = { selected = it },
        optionText = { it },
        groupLabel = stringResource(Res.string.gallery_chip_group_label),
    )
}

@Composable
internal fun StatusLabelsSection() = GallerySection(sectionStatusLabels()) {
    StatusLabel(StatusKind.Pending, stringResource(Res.string.gallery_status_pending))
    StatusLabel(StatusKind.Postponed, stringResource(Res.string.gallery_status_postponed))
    StatusLabel(StatusKind.Overdue, stringResource(Res.string.gallery_status_overdue))
    StatusLabel(StatusKind.Done, stringResource(Res.string.gallery_status_done))
}

@Composable
internal fun TaskCardSection() = GallerySection(sectionTaskCard()) {
    val alex = stringResource(Res.string.gallery_person_alex)
    TaskCard(
        title = stringResource(Res.string.gallery_task_title),
        dateText = stringResource(Res.string.gallery_card_date),
        status = StatusKind.Pending,
        statusText = stringResource(Res.string.gallery_status_pending),
        description = stringResource(Res.string.gallery_card_description),
        onClick = {},
        modifier = Modifier.fillMaxWidth(),
    ) { PersonBadge(alex, PersonStyle.Purple) }
    TaskCard(
        title = stringResource(Res.string.gallery_task_title_long),
        dateText = stringResource(Res.string.gallery_card_date),
        status = StatusKind.Overdue,
        statusText = stringResource(Res.string.gallery_status_overdue),
        description = stringResource(Res.string.gallery_card_description_long),
        onClick = {},
        modifier = Modifier.fillMaxWidth(),
    ) { PersonBadge(stringResource(Res.string.gallery_person_marta), PersonStyle.Teal) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PersonsSection() = GallerySection(sectionPersons()) {
    val alex = stringResource(Res.string.gallery_person_alex)
    val marta = stringResource(Res.string.gallery_person_marta)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        PersonBadge(alex, PersonStyle.Purple)
        PersonBadge(marta, PersonStyle.Tile)
        PersonBadge(alex, PersonStyle.Teal)
        PersonBadge(marta, PersonStyle.Graphite)
        PersonBadge(alex, PersonStyle.Both)
        PersonBadge("", PersonStyle.Purple)
    }
}

@Composable
internal fun SwitchSection() = GallerySection(sectionSwitch()) {
    val label = stringResource(Res.string.gallery_switch_label)
    var on by remember { mutableStateOf(true) }
    var off by remember { mutableStateOf(false) }
    SwitchRow(label, on) { on = it }
    SwitchRow(label, off) { off = it }
    SwitchRow(label, checked = false, enabled = false) {}
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(label, style = AppTheme.type.body.copy(color = AppTheme.colors.text))
        AppSwitch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
internal fun BottomSheetSection(initiallyOpen: Boolean) = GallerySection(sectionBottomSheet()) {
    var open by remember { mutableStateOf(initiallyOpen) }
    AppButton(stringResource(Res.string.gallery_open_sheet), onClick = { open = true }, style = ButtonStyle.Secondary)
    if (open) {
        BottomSheet(
            onDismiss = { open = false },
            title = stringResource(Res.string.gallery_sheet_title),
            subtitle = stringResource(Res.string.gallery_sheet_subtitle),
            modifier = Modifier.testTag(GALLERY_SHEET_TAG),
        ) {
            AppButton(stringResource(Res.string.gallery_sheet_option_one_day), onClick = {}, style = ButtonStyle.Secondary)
            AppButton(stringResource(Res.string.gallery_sheet_option_three_days), onClick = {}, style = ButtonStyle.Secondary)
            AppButton(stringResource(Res.string.gallery_sheet_option_one_week), onClick = {}, style = ButtonStyle.Secondary)
        }
    }
}

@Composable
internal fun UndoMessageSection() = GallerySection(sectionUndoMessage()) {
    val message = stringResource(Res.string.gallery_undo_deleted)
    UndoSnackbar(message = message, onUndo = {})
    val state = remember { UndoMessageState() }
    AppButton(
        stringResource(Res.string.gallery_show_message),
        onClick = { state.show(UndoMessage(message) {}) },
        style = ButtonStyle.Secondary,
    )
    UndoSnackbarHost(state)
}
