package com.thebluealliance.android.config

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import com.thebluealliance.android.ui.theme.ThemeMode

/** The per-app night mode that makes the system start the app in this theme. */
internal fun ThemeMode.toAppNightMode(): Int =
    when (this) {
        ThemeMode.AUTO -> UiModeManager.MODE_NIGHT_AUTO
        ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
        ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
    }

/**
 * Tells the system the app's theme, so the next cold start's splash screen and first frame are
 * already in it instead of switching once the setting has been read.
 */
@RequiresApi(Build.VERSION_CODES.S)
internal fun Context.applyAppNightMode(mode: ThemeMode) {
    getSystemService(UiModeManager::class.java)?.setApplicationNightMode(mode.toAppNightMode())
}
