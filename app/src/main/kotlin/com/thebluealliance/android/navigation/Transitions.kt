package com.thebluealliance.android.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.navigation3.ui.NavDisplay
import com.thebluealliance.android.ui.theme.TBAMotionTokens

object Transitions {
    /** The new screen fades in over the old one, which stays put beneath it. */
    private val tabTransition =
        fadeIn(TBAMotionTokens.fastEffectsSpec()) togetherWith
            ExitTransition.None

    /**
     * [tabTransition] in reverse. On a pop `NavDisplay` draws the screen being left above the one
     * it returns to, so that screen fades out to uncover it. Fading the returning screen in would
     * happen hidden beneath, so a back gesture would preview nothing and then cut.
     */
    private val tabPopTransition =
        EnterTransition.None togetherWith
            fadeOut(TBAMotionTokens.fastEffectsSpec())

    /**
     * Default transition for top-level tab transitions. Fades between the contents
     */
    val topLevelTransitionSpec =
        NavDisplay.transitionSpec {
            tabTransition
        } +
            NavDisplay.popTransitionSpec {
                tabPopTransition
            } +
            NavDisplay.predictivePopTransitionSpec {
                tabPopTransition
            }
}
