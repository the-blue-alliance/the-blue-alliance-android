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

/**
 * How long, at most, API 26–30 hold the first frame for the stored theme. After this the app draws
 * in the system theme, so a DataStore read that never finishes can't leave the splash up.
 */
internal const val FIRST_FRAME_HOLD_TIMEOUT_MS = 1_000L

/**
 * Whether the held first frame may draw: once the composition has the stored theme, or once
 * [elapsedMs] since the hold began reaches [timeoutMs].
 */
internal fun mayDrawFirstFrame(
    themeResolved: Boolean,
    elapsedMs: Long,
    timeoutMs: Long = FIRST_FRAME_HOLD_TIMEOUT_MS,
): Boolean = themeResolved || elapsedMs >= timeoutMs
