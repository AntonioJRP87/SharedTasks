package com.antonio.sharedtasks.di

import com.antonio.sharedtasks.data.initializeFirebase

/**
 * Single iOS startup entry point, called once from `iOSApp.init`.
 * Firebase must be configured exactly once (`FirebaseApp.configure()` throws if repeated),
 * so it lives here and not in `MainViewController`, which SwiftUI may call many times.
 */
fun startKoinIos() {
    initializeFirebase()
    initKoin()
}
