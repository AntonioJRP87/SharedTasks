package com.antonio.sharedtasks.designsystem.snapshot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.antonio.sharedtasks.designsystem.ComposeTestBase
import com.antonio.sharedtasks.designsystem.gallery.BottomSheetSection
import com.antonio.sharedtasks.designsystem.gallery.ButtonsSection
import com.antonio.sharedtasks.designsystem.gallery.ChipsSection
import com.antonio.sharedtasks.designsystem.gallery.GALLERY_SHEET_TAG
import com.antonio.sharedtasks.designsystem.gallery.PersonsSection
import com.antonio.sharedtasks.designsystem.gallery.StatusLabelsSection
import com.antonio.sharedtasks.designsystem.gallery.SwitchSection
import com.antonio.sharedtasks.designsystem.gallery.TaskCardSection
import com.antonio.sharedtasks.designsystem.gallery.TextFieldSection
import com.antonio.sharedtasks.designsystem.gallery.UndoMessageSection
import com.antonio.sharedtasks.designsystem.setThemedContent
import com.antonio.sharedtasks.designsystem.theme.AppTheme
import kotlin.test.Test
import org.robolectric.annotation.Config

/**
 * One screenshot of every component, in light mode, dark mode and with text at 200 %, compared with
 * the reference accepted by the user (see [SnapshotStore]). Everything that moves is fixed: no animations,
 * the message is shown directly and the sheet starts open. The screen is 390 dp wide, like the kit's captures.
 */
@OptIn(ExperimentalTestApi::class)
@Config(sdk = [34], qualifiers = "w390dp-h3000dp-xhdpi")
class ComponentSnapshotTest : ComposeTestBase() {

    private enum class Mode(val suffix: String, val dark: Boolean, val fontScale: Float) {
        Light("claro", false, 1f),
        Dark("oscuro", true, 1f),
        Text200("texto200", false, 2f),
    }

    private fun snapshot(
        component: String,
        mode: Mode,
        tag: String = "snapshot",
        content: @Composable () -> Unit,
    ) = runComposeUiTest {
        setThemedContent(darkTheme = mode.dark, fontScale = mode.fontScale, reducedMotion = true) {
            Box(Modifier.testTag("snapshot").width(390.dp).background(AppTheme.colors.background).padding(bottom = 4.dp)) { content() }
        }
        waitForIdle()
        assertMatchesSnapshot("${component}_${mode.suffix}", tag)
    }

    @Test fun buttonsLight() = snapshot("buttons", Mode.Light) { ButtonsSection() }
    @Test fun buttonsDark() = snapshot("buttons", Mode.Dark) { ButtonsSection() }
    @Test fun buttonsText200() = snapshot("buttons", Mode.Text200) { ButtonsSection() }

    @Test fun textFieldLight() = snapshot("text_field", Mode.Light) { TextFieldSection() }
    @Test fun textFieldDark() = snapshot("text_field", Mode.Dark) { TextFieldSection() }
    @Test fun textFieldText200() = snapshot("text_field", Mode.Text200) { TextFieldSection() }

    @Test fun chipsLight() = snapshot("chips", Mode.Light) { ChipsSection() }
    @Test fun chipsDark() = snapshot("chips", Mode.Dark) { ChipsSection() }
    @Test fun chipsText200() = snapshot("chips", Mode.Text200) { ChipsSection() }

    @Test fun statusLabelsLight() = snapshot("status_labels", Mode.Light) { StatusLabelsSection() }
    @Test fun statusLabelsDark() = snapshot("status_labels", Mode.Dark) { StatusLabelsSection() }
    @Test fun statusLabelsText200() = snapshot("status_labels", Mode.Text200) { StatusLabelsSection() }

    @Test fun taskCardLight() = snapshot("task_card", Mode.Light) { TaskCardSection() }
    @Test fun taskCardDark() = snapshot("task_card", Mode.Dark) { TaskCardSection() }
    @Test fun taskCardText200() = snapshot("task_card", Mode.Text200) { TaskCardSection() }

    @Test fun personsLight() = snapshot("persons", Mode.Light) { PersonsSection() }
    @Test fun personsDark() = snapshot("persons", Mode.Dark) { PersonsSection() }
    @Test fun personsText200() = snapshot("persons", Mode.Text200) { PersonsSection() }

    @Test fun switchLight() = snapshot("switch", Mode.Light) { SwitchSection() }
    @Test fun switchDark() = snapshot("switch", Mode.Dark) { SwitchSection() }
    @Test fun switchText200() = snapshot("switch", Mode.Text200) { SwitchSection() }

    @Test fun bottomSheetLight() = snapshot("bottom_sheet", Mode.Light, GALLERY_SHEET_TAG) { BottomSheetSection(initiallyOpen = true) }
    @Test fun bottomSheetDark() = snapshot("bottom_sheet", Mode.Dark, GALLERY_SHEET_TAG) { BottomSheetSection(initiallyOpen = true) }
    @Test fun bottomSheetText200() = snapshot("bottom_sheet", Mode.Text200, GALLERY_SHEET_TAG) { BottomSheetSection(initiallyOpen = true) }

    @Test fun undoMessageLight() = snapshot("undo_message", Mode.Light) { UndoMessageSection() }
    @Test fun undoMessageDark() = snapshot("undo_message", Mode.Dark) { UndoMessageSection() }
    @Test fun undoMessageText200() = snapshot("undo_message", Mode.Text200) { UndoMessageSection() }
}
