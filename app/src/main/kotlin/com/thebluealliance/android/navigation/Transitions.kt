package com.thebluealliance.android.navigation

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.navigation3.scene.Scene
import com.thebluealliance.android.ui.theme.TBAMotionTokens

/**
 * Navigation motion from the Material and Android guidance:
 * - Push and button back: Material shared axis X, a 30dp shift with a fade through.
 * - Switching tabs: Material fade through.
 * - Back gesture: the same shared axis X back, scrubbed by the gesture.
 *
 * NavDisplay takes the spec for a pair of scenes from the higher scene's entry metadata, so entries
 * carry none: these specs look at both scenes, so a tab switch is a fade through whichever screen
 * is on top of either tab.
 */
object Transitions {
    /** Entry metadata key marking the root screen of a tab. */
    internal const val TAB_ROOT = "tba.tabRoot"

    /** Metadata for a tab's root entry. */
    val tabRoot: Map<String, Any> = mapOf(TAB_ROOT to true)

    /** MaterialSharedAxis and MaterialFadeThrough: motionDurationLong1, 450ms in M3. */
    internal const val DURATION_MILLIS = 450

    /** mtrl_transition_shared_axis_slide_distance. */
    internal val SlideDistance = 30.dp

    /** FadeThroughProvider: the outgoing screen is gone, and the incoming one starts, here. */
    internal const val FADE_THROUGH_THRESHOLD = 0.35f

    /** MaterialFadeThrough's incoming start scale. */
    internal const val FADE_THROUGH_START_SCALE = 0.92f

    /**
     * m3_sys_motion_easing_emphasized_path_data, "M 0,0 C 0.05, 0, 0.133333, 0.06, 0.166666, 0.4
     * C 0.208333, 0.82, 0.25, 1, 1, 1": its two curves, normalized, are the emphasized accelerate
     * and decelerate curves.
     */
    internal val EmphasizedEasing =
        Easing { x ->
            if (x < EMPHASIZED_SPLIT_X) {
                EMPHASIZED_SPLIT_Y *
                    TBAMotionTokens.EmphasizedAccelerateEasing.transform(x / EMPHASIZED_SPLIT_X)
            } else {
                EMPHASIZED_SPLIT_Y +
                    (1f - EMPHASIZED_SPLIT_Y) *
                    TBAMotionTokens.EmphasizedDecelerateEasing.transform(
                        (x - EMPHASIZED_SPLIT_X) / (1f - EMPHASIZED_SPLIT_X),
                    )
            }
        }
    private const val EMPHASIZED_SPLIT_X = 0.166666f
    private const val EMPHASIZED_SPLIT_Y = 0.4f

    /** Fades out by [FADE_THROUGH_THRESHOLD] of [progress]. */
    private fun fadeThroughOut(progress: Easing) =
        Easing {
            (
                progress.transform(it) /
                    FADE_THROUGH_THRESHOLD
            ).coerceIn(0f, 1f)
        }

    /** Fades in after [FADE_THROUGH_THRESHOLD] of [progress]. */
    private fun fadeThroughIn(progress: Easing) =
        Easing {
            ((progress.transform(it) - FADE_THROUGH_THRESHOLD) / (1f - FADE_THROUGH_THRESHOLD))
                .coerceIn(0f, 1f)
        }

    private fun <T> timed(easing: Easing = EmphasizedEasing) =
        tween<T>(DURATION_MILLIS, easing = easing)

    /** The tab [scene] is in: the contentKey of the last tab root at or under it. */
    internal fun tabOf(scene: Scene<*>): Any? =
        (scene.previousEntries + scene.entries)
            .lastOrNull { it.metadata[TAB_ROOT] == true }
            ?.contentKey

    /** [fadeThrough] between scenes in different tabs, else [within]. */
    fun between(
        initial: Scene<*>,
        target: Scene<*>,
        within: () -> ContentTransform,
    ): ContentTransform = if (tabOf(initial) != tabOf(target)) fadeThrough() else within()

    /** Material fade through, for switching tabs. */
    fun fadeThrough(): ContentTransform =
        (
            fadeIn(timed(fadeThroughIn(EmphasizedEasing))) +
                scaleIn(timed(), initialScale = FADE_THROUGH_START_SCALE)
        ) togetherWith fadeOut(timed(fadeThroughOut(EmphasizedEasing)))

    /**
     * Material shared axis X. Forward, both screens shift toward the leading edge; backward, toward
     * the trailing edge. The outgoing one fades out as they go, then the incoming one fades in.
     */
    fun sharedAxisX(
        forward: Boolean,
        layoutDirection: LayoutDirection,
        density: Density,
    ): ContentTransform = sharedAxisX(forward, layoutDirection, density, EmphasizedEasing)

    /**
     * [sharedAxisX] back, for the back gesture to scrub. NavDisplay seeks it by gesture progress,
     * so it runs linear to stay with the finger: emphasized easing would finish the fade out by 16%
     * of the swipe. After release NavDisplay plays the rest with its own tween.
     */
    fun predictivePop(
        layoutDirection: LayoutDirection,
        density: Density,
    ): ContentTransform = sharedAxisX(forward = false, layoutDirection, density, LinearEasing)

    private fun sharedAxisX(
        forward: Boolean,
        layoutDirection: LayoutDirection,
        density: Density,
        easing: Easing,
    ): ContentTransform {
        val toTrailing = if (layoutDirection == LayoutDirection.Ltr) 1 else -1
        val shift =
            with(density) { SlideDistance.roundToPx() } * toTrailing * (if (forward) 1 else -1)
        return (
            slideInHorizontally(timed(easing)) { shift } +
                fadeIn(timed(fadeThroughIn(easing)))
        ) togetherWith (
            slideOutHorizontally(timed(easing)) { -shift } +
                fadeOut(timed(fadeThroughOut(easing)))
        )
    }
}
