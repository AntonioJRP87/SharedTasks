package com.antonio.sharedtasks.designsystem

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// NATIVE graphics so that the UI is really drawn (needed to capture pixels).
// SDK 34 on purpose: the Compose UI test library calls InputManager.getInstance(), removed in newer SDKs.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
actual abstract class ComposeTestBase actual constructor()
