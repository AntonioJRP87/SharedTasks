package com.antonio.sharedtasks

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController

@Suppress("FunctionName")
fun MainViewController(): UIViewController {
    return ComposeUIViewController { App() }
}