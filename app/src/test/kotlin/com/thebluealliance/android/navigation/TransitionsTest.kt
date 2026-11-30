package com.thebluealliance.android.navigation

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.TweenSpec
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.scene.Scene
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class TransitionsTest {
    private val size = IntSize(1000, 2000)
    private val density = Density(2f)

    private fun ContentTransform.enterShift() =
        targetContentEnter.config.slide
            ?.slideOffset
            ?.invoke(size)

    private fun ContentTransform.exitShift() =
        initialContentExit.config.slide
            ?.slideOffset
            ?.invoke(size)

    private fun TweenSpec<*>.at(fraction: Float) = easing.transform(fraction)

    private fun ContentTransform.exitFade() =
        initialContentExit.config.fade!!.animationSpec as TweenSpec<*>

    private fun ContentTransform.enterFade() =
        targetContentEnter.config.fade!!.animationSpec as TweenSpec<*>

    @Test
    fun sharedAxisX_forwardShiftsBoth30dpTowardLeadingEdge() {
        val push = Transitions.sharedAxisX(forward = true, LayoutDirection.Ltr, density)
        assertEquals(IntOffset(60, 0), push.enterShift())
        assertEquals(IntOffset(-60, 0), push.exitShift())
    }

    @Test
    fun sharedAxisX_backwardMirrorsForward() {
        val pop = Transitions.sharedAxisX(forward = false, LayoutDirection.Ltr, density)
        assertEquals(IntOffset(-60, 0), pop.enterShift())
        assertEquals(IntOffset(60, 0), pop.exitShift())
    }

    @Test
    fun sharedAxisX_rtlMirrorsLtr() {
        val push = Transitions.sharedAxisX(forward = true, LayoutDirection.Rtl, density)
        assertEquals(IntOffset(-60, 0), push.enterShift())
        assertEquals(IntOffset(60, 0), push.exitShift())
    }

    @Test
    fun sharedAxisX_fadesThrough() {
        val push = Transitions.sharedAxisX(forward = true, LayoutDirection.Ltr, density)
        assertEquals(Transitions.DURATION_MILLIS, push.exitFade().durationMillis)
        // Emphasized easing passes 0.35 before the halfway point, so both fades are at their ends.
        assertEquals(1f, push.exitFade().at(0.5f))
        assertEquals(0f, push.enterFade().at(0.05f))
        assertEquals(1f, push.enterFade().at(1f), 0.001f)
    }

    @Test
    fun fadeThrough_scalesInFrom92PercentWithoutShift() {
        val tab = Transitions.fadeThrough()
        assertEquals(
            Transitions.FADE_THROUGH_START_SCALE,
            tab.targetContentEnter.config.scale
                ?.scale,
        )
        assertNull(tab.enterShift())
        assertNull(tab.exitShift())
    }

    @Test
    fun predictivePop_movesLikeButtonBack() {
        val gesture = Transitions.predictivePop(LayoutDirection.Ltr, density)
        val button = Transitions.sharedAxisX(forward = false, LayoutDirection.Ltr, density)
        assertEquals(button.enterShift(), gesture.enterShift())
        assertEquals(button.exitShift(), gesture.exitShift())
        assertNull(gesture.targetContentEnter.config.scale)
        assertNull(gesture.initialContentExit.config.scale)
    }

    @Test
    fun predictivePop_tracksGestureLinearly() {
        val pop = Transitions.predictivePop(LayoutDirection.Ltr, density)
        val slide =
            pop.initialContentExit.config.slide!!
                .animationSpec as TweenSpec<*>
        assertEquals(0.25f, slide.at(0.25f), 0.001f)
        assertEquals(0.5f, pop.exitFade().at(0.175f), 0.001f)
        assertEquals(1f, pop.exitFade().at(0.35f), 0.001f)
        assertEquals(0f, pop.enterFade().at(0.35f), 0.001f)
        assertEquals(1f, pop.enterFade().at(1f), 0.001f)
    }

    @Test
    fun emphasizedEasing_joinsItsTwoCurves() {
        assertEquals(0f, Transitions.EmphasizedEasing.transform(0f), 0.001f)
        assertEquals(0.4f, Transitions.EmphasizedEasing.transform(0.166666f), 0.001f)
        assertEquals(1f, Transitions.EmphasizedEasing.transform(1f), 0.001f)
    }

    private class FakeScene(
        all: List<NavEntry<String>>,
    ) : Scene<String> {
        override val key: Any = all.last().contentKey
        override val entries = listOf(all.last())
        override val previousEntries = all.dropLast(1)
        override val content: @Composable () -> Unit = {}
    }

    private fun tab(key: String) = NavEntry(key, metadata = Transitions.tabRoot) {}

    private fun screen(key: String) = NavEntry(key) {}

    private val within = Transitions.sharedAxisX(forward = true, LayoutDirection.Ltr, density)

    @Test
    fun between_usesSharedAxisWithinTabBothWays() {
        val districts = FakeScene(listOf(tab("Events"), tab("Districts")))
        val district = FakeScene(listOf(tab("Events"), tab("Districts"), screen("2024fim")))
        assertSame(within, Transitions.between(districts, district) { within })
        assertSame(within, Transitions.between(district, districts) { within })
    }

    @Test
    fun between_fadesThroughTabSwitchWhicheverScreenIsOnTop() {
        val event = FakeScene(listOf(tab("Events"), screen("2024casf")))
        val team =
            FakeScene(listOf(tab("Events"), screen("2024casf"), tab("Teams"), screen("frc254")))
        for ((from, to) in listOf(event to team, team to event)) {
            val switch = Transitions.between(from, to) { within }
            assertNull(switch.enterShift())
            assertNotNull(switch.targetContentEnter.config.scale)
        }
    }

    @Test
    fun between_usesSharedAxisWithoutAnyTabRoot() {
        val event = FakeScene(listOf(screen("2024casf")))
        val match = FakeScene(listOf(screen("2024casf"), screen("2024casf_qm1")))
        assertSame(within, Transitions.between(event, match) { within })
    }
}
