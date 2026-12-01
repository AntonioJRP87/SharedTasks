package com.antonio.sharedtasks.designsystem.theme

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

class MinTouchTargetAndroidTest {

    @Test
    fun theMinimumTouchTargetIs48dpOnAndroid() {
        assertEquals(48.dp, Sizes.minTouchTarget)
    }
}
