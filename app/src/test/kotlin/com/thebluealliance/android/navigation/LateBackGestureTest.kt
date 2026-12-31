package com.thebluealliance.android.navigation

import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventInput
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Test

class LateBackGestureTest {
    private class GestureInput : NavigationEventInput() {
        fun start() = dispatchOnBackStarted(NavigationEvent())

        fun progress() = dispatchOnBackProgressed(NavigationEvent())
    }

    // Android can report swipe progress after the screen handling the swipe is gone.
    @Test
    fun `back progress after the input is removed does not crash`() {
        val dispatcher = NavigationEventDispatcher()
        val input = GestureInput()
        dispatcher.addInput(input)
        input.start()
        dispatcher.removeInput(input)

        assertDoesNotThrow { input.progress() }
    }
}
