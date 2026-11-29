package com.thebluealliance.android.config

import android.app.UiModeManager
import com.thebluealliance.android.ui.theme.ThemeMode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AppNightModeTest {
    @Test
    fun `Auto follows the system`() {
        assertEquals(UiModeManager.MODE_NIGHT_AUTO, ThemeMode.AUTO.toAppNightMode())
    }

    @Test
    fun `Light is never night`() {
        assertEquals(UiModeManager.MODE_NIGHT_NO, ThemeMode.LIGHT.toAppNightMode())
    }

    @Test
    fun `Dark is always night`() {
        assertEquals(UiModeManager.MODE_NIGHT_YES, ThemeMode.DARK.toAppNightMode())
    }
}
