package com.antonio.sharedtasks.designsystem.a11y

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIAccessibilityDarkerSystemColorsEnabled
import platform.UIKit.UIAccessibilityDarkerSystemColorsStatusDidChangeNotification

@Composable
actual fun rememberSystemHighContrast(): Boolean {
    var enabled by remember { mutableStateOf(UIAccessibilityDarkerSystemColorsEnabled()) }

    DisposableEffect(Unit) {
        val observer = NSNotificationCenter.defaultCenter.addObserverForName(
            name = UIAccessibilityDarkerSystemColorsStatusDidChangeNotification,
            `object` = null,
            queue = NSOperationQueue.mainQueue,
        ) { _ -> enabled = UIAccessibilityDarkerSystemColorsEnabled() }
        onDispose { NSNotificationCenter.defaultCenter.removeObserver(observer) }
    }

    return enabled
}
