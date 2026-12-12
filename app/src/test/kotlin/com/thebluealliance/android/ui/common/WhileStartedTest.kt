package com.thebluealliance.android.ui.common

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class WhileStartedTest {
    private class Window(
        state: Lifecycle.State,
    ) : LifecycleOwner {
        private val registry = LifecycleRegistry.createUnsafe(this).apply { currentState = state }
        override val lifecycle: Lifecycle get() = registry

        fun moveTo(state: Lifecycle.State) {
            registry.currentState = state
        }
    }

    /** What a host in [window] reads from this bus. */
    private fun Channel<String>.readIn(window: Window) =
        receiveAsFlow().whileStarted(window.lifecycle)

    @Test
    fun `a stopped window leaves every message for the one on screen`() =
        runTest {
            val messages = Channel<String>(Channel.BUFFERED)
            val behind = Window(Lifecycle.State.CREATED)
            val onScreen = Window(Lifecycle.State.RESUMED)
            val shown = mutableListOf<String>()
            val readers =
                listOf(behind to "behind", onScreen to "on screen").map { (window, name) ->
                    launch { messages.readIn(window).collect { shown += "$name: $it" } }
                }
            runCurrent()
            messages.send("first")
            messages.send("second")
            runCurrent()
            assertEquals(listOf("on screen: first", "on screen: second"), shown)
            readers.forEach { it.cancel() }
        }

    @Test
    fun `a message sent while the window is stopped shows once it starts`() =
        runTest {
            val messages = Channel<String>(Channel.BUFFERED)
            val window = Window(Lifecycle.State.CREATED)
            val shown = mutableListOf<String>()
            val reader = launch { messages.readIn(window).collect { shown += it } }
            messages.send("while away")
            runCurrent()
            assertEquals(emptyList<String>(), shown)
            window.moveTo(Lifecycle.State.STARTED)
            runCurrent()
            assertEquals(listOf("while away"), shown)
            reader.cancel()
        }

    @Test
    fun `stopping the window leaves the message showing`() =
        runTest {
            val messages = Channel<String>(Channel.BUFFERED)
            val window = Window(Lifecycle.State.RESUMED)
            val events = mutableListOf<String>()
            val reader =
                launch {
                    messages.readIn(window).showLatest { message ->
                        events += "show $message"
                        try {
                            awaitCancellation()
                        } catch (e: CancellationException) {
                            events += "dismiss $message"
                            throw e
                        }
                    }
                }
            messages.send("retry?")
            runCurrent()
            window.moveTo(Lifecycle.State.CREATED)
            runCurrent()
            assertEquals(listOf("show retry?"), events)
            reader.cancel()
        }
}
