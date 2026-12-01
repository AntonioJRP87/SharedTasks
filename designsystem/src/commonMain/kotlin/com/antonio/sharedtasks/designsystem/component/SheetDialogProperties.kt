package com.antonio.sharedtasks.designsystem.component

import androidx.compose.ui.window.DialogProperties

/**
 * The properties of the dialog that holds a bottom sheet: it fills the width, closes with the back
 * button and when touching outside of it, and does not animate on its own. On iOS the dialog of
 * Compose slides and scales when it appears, which is movement the sheet must be able to avoid, so
 * the sheet does its own fade.
 */
internal expect fun sheetDialogProperties(): DialogProperties
