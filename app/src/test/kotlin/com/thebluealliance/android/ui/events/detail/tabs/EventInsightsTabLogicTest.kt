package com.thebluealliance.android.ui.events.detail.tabs

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class EventInsightsTabLogicTest {
    @Test
    fun `opr row description labels each column`() {
        assertEquals(
            "Team 33, OPR 71.09, DPR 17.28, CCWM 53.81",
            oprRowDescription("33", 71.0912, 17.2777, 53.81),
        )
    }

    @Test
    fun `opr row description keeps sign and two decimals`() {
        assertEquals(
            "Team 9999, OPR 0.00, DPR 5.50, CCWM -5.50",
            oprRowDescription("9999", 0.0, 5.5, -5.5),
        )
    }

    @Test
    fun `copr row description names the selected stat`() {
        assertEquals(
            "Team 254, Total Auto Points 12.35",
            coprRowDescription("254", "Total Auto Points", 12.345678),
        )
    }

    @Test
    fun `success ratio reads as x of y and a percent`() {
        assertEquals("76 of 148, 51.4 percent", spokenSuccessRatio(76, 148, 51.351))
    }

    @Test
    fun `success ratio row keeps its visible text and reads the spoken ratio`() {
        val data =
            JsonObject(
                mapOf(
                    "coral_count" to
                        JsonArray(
                            listOf(JsonPrimitive(76), JsonPrimitive(148), JsonPrimitive(51.351)),
                        ),
                ),
            )
        val item = parseInsightsData(data).single()
        assertEquals("76 / 148 (51.4%)", item.value)
        assertEquals("Coral Count, 76 of 148, 51.4 percent", insightRowDescription(item))
    }

    @Test
    fun `other rows read their visible value`() {
        val data = JsonObject(mapOf("average_score" to JsonPrimitive(97.5)))
        assertEquals(
            "Average Score, 97.50",
            insightRowDescription(parseInsightsData(data).single()),
        )
    }
}
