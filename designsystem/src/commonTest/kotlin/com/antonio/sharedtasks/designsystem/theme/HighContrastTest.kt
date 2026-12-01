package com.antonio.sharedtasks.designsystem.theme

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HighContrastTest {

    @Test
    fun isOffWhenTheAppAndTheSystemSettingsAreOff() {
        assertFalse(resolveHighContrast(appSetting = false, systemHighContrast = false))
    }

    @Test
    fun isOnWhenOnlyTheAppSettingIsOn() {
        assertTrue(resolveHighContrast(appSetting = true, systemHighContrast = false))
    }

    @Test
    fun isOnWhenOnlyTheSystemSettingIsOn() {
        assertTrue(resolveHighContrast(appSetting = false, systemHighContrast = true))
    }

    @Test
    fun isOnWhenBothSettingsAreOn() {
        assertTrue(resolveHighContrast(appSetting = true, systemHighContrast = true))
    }

    @Test
    fun theAppSettingIsTreatedAsOffWhenItIsNotProvided() {
        assertFalse(resolveHighContrast(systemHighContrast = false))
        assertTrue(resolveHighContrast(systemHighContrast = true))
    }
}
