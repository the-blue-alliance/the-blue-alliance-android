package com.thebluealliance.android.config

import android.app.UiModeManager
import com.thebluealliance.android.ui.theme.ThemeMode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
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

    @Test
    fun `First frame draws once the stored theme is in`() {
        assertTrue(mayDrawFirstFrame(themeResolved = true, elapsedMs = 0))
    }

    @Test
    fun `First frame holds while the stored theme is unread`() {
        assertFalse(
            mayDrawFirstFrame(
                themeResolved = false,
                elapsedMs =
                    FIRST_FRAME_HOLD_TIMEOUT_MS - 1,
            ),
        )
    }

    @Test
    fun `First frame draws in the system theme after the timeout`() {
        assertTrue(
            mayDrawFirstFrame(themeResolved = false, elapsedMs = FIRST_FRAME_HOLD_TIMEOUT_MS),
        )
    }
}
