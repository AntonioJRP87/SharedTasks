package com.antonio.sharedtasks.designsystem.theme

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

class MinTouchTargetIosTest {

    @Test
    fun theMinimumTouchTargetIs44ptOnIos() {
        assertEquals(44.dp, Sizes.minTouchTarget)
    }
}
