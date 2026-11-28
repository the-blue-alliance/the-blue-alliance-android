package com.thebluealliance.android.core.theme

import androidx.compose.ui.graphics.Color

/**
 * Fixed TBA brand colors: not theme roles, so they don't shift with the scheme or light/dark mode.
 * They match the web server's CSS variables (tba_variables.less) and STYLE_GUIDE.md.
 */
object TbaBrandColors {
    /** TBA Blue (Material Indigo 500): the seed, both schemes' primaryContainer, launcher icons. */
    val Blue = Color(0xFF3F51B5)

    /** Section and table headers (Material Indigo 400), a step lighter than the [Blue] app bar. */
    val HeaderBlue = Color(0xFF5C6BC0)

    /**
     * A band that sits between a [Blue] bar and a [HeaderBlue] header, such as the Insights stat
     * picker: the sRGB midpoint of [Blue] and [HeaderBlue], one step from each. White text on it is
     * 5.78:1.
     */
    val BandBlue = Color(0xFF4E5EBA)

    /** Content on [Blue], [BandBlue] and [HeaderBlue] (6.87:1, 5.78:1 and 4.86:1). */
    val OnBlue = Color.White

    /** Secondary content on [Blue], e.g. unselected tabs and chips (about 5.1:1, WCAG AA). */
    val OnBlueMuted = Color.White.copy(alpha = 0.8f)

    /**
     * Outlines on [Blue] and [BandBlue], e.g. unselected chip borders (about 3.6:1 and 3.2:1, WCAG
     * non-text 3:1).
     */
    val OnBlueOutline = Color.White.copy(alpha = 0.6f)
}
