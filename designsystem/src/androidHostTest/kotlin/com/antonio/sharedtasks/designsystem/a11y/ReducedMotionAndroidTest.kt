package com.antonio.sharedtasks.designsystem.a11y

import android.provider.Settings
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import com.antonio.sharedtasks.designsystem.ComposeTestBase
import kotlin.test.Test
import kotlin.test.assertEquals
import org.robolectric.RuntimeEnvironment

@OptIn(ExperimentalTestApi::class)
class ReducedMotionAndroidTest : ComposeTestBase() {

    private fun reportedWithAnimationScale(scale: Float?): Boolean? {
        val resolver = RuntimeEnvironment.getApplication().contentResolver
        if (scale != null) Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, scale)
        var reported: Boolean? = null
        runComposeUiTest {
            setContent { reported = rememberSystemReducedMotion() }
            waitForIdle()
        }
        return reported
    }

    @Test
    fun isOffWhenTheAnimationScaleIsTheDefault() {
        assertEquals(false, reportedWithAnimationScale(null))
    }

    @Test
    fun isOnWhenTheAnimationsAreRemoved() {
        assertEquals(true, reportedWithAnimationScale(0f))
    }

    @Test
    fun isOffWhenTheAnimationsAreOnlySlowedDown() {
        assertEquals(false, reportedWithAnimationScale(0.5f))
    }

    @Test
    fun isOffWhenTheAnimationScaleSettingDoesNotExist() {
        // Devices where the setting was never written fall back to the default scale of 1
        val resolver = RuntimeEnvironment.getApplication().contentResolver
        Settings.Global.putString(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, null)

        assertEquals(false, reportedWithAnimationScale(null))
    }
}
