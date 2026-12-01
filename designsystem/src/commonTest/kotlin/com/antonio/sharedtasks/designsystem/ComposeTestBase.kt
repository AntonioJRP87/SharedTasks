package com.antonio.sharedtasks.designsystem

/**
 * Base class of the Compose UI tests. Each platform provides the runner its UI tests need:
 * Robolectric on the Android host (JVM), AndroidJUnit4 on an Android device and nothing on iOS.
 */
expect abstract class ComposeTestBase()
