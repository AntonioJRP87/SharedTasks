package com.antonio.sharedtasks

import androidx.compose.ui.window.ComposeUIViewController
import com.antonio.sharedtasks.designsystem.gallery.ComponentGallery
import com.antonio.sharedtasks.designsystem.theme.SharedTasksTheme
import platform.UIKit.UIViewController

/**
 * Dev-only entry point: shows every design system component in each state, to check them by hand.
 * Only the `Dev` build of the iOS app calls it (see `ContentView.swift`).
 */
@Suppress("FunctionName")
fun GalleryViewController(): UIViewController {
    return ComposeUIViewController { SharedTasksTheme { ComponentGallery() } }
}
