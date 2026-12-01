package com.antonio.sharedtasks.designsystem.component

import androidx.compose.ui.window.DialogProperties

internal actual fun sheetDialogProperties(): DialogProperties = DialogProperties(
    dismissOnBackPress = true,
    dismissOnClickOutside = true,
    usePlatformDefaultWidth = false,
)
