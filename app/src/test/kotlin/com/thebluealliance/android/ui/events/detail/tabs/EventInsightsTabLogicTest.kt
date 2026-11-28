package com.thebluealliance.android.ui.events.detail.tabs

import com.thebluealliance.android.domain.model.EventCOPRs
import com.thebluealliance.android.domain.model.EventInsights
import com.thebluealliance.android.domain.model.EventOPRs
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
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
    fun `three part rows show middots and read commas`() {
        val data =
            JsonObject(
                mapOf(
                    "auto_points" to
                        JsonArray(
                            listOf(JsonPrimitive(1200), JsonPrimitive(25.5), JsonPrimitive(8.5)),
                        ),
                ),
            )
        val item = parseInsightsData(data).single()
        assertEquals("1200 total · 25.50 alliance · 8.50 team", item.value)
        assertEquals(
            "Auto Points, 1200 total, 25.50 alliance, 8.50 team",
            insightRowDescription(item),
        )
    }

    @Test
    fun `other rows read their visible value`() {
        val data = JsonObject(mapOf("average_score" to JsonPrimitive(97.5)))
        assertEquals(
            "Average Score, 97.50",
            insightRowDescription(parseInsightsData(data).single()),
        )
    }

    private val coprStats = listOf("Hub Second Active Shift Count", "autoTowerPoints")

    @Test
    fun `menu offers the three views then each component opr`() {
        assertEquals(
            listOf(
                StatType.StandardOPRs,
                StatType.QualInsights,
                StatType.PlayoffInsights,
                StatType.COPR("Hub Second Active Shift Count"),
                StatType.COPR("autoTowerPoints"),
            ),
            statTypeOptions(coprStats),
        )
    }

    @Test
    fun `menu offers the three views when there are no component oprs`() {
        assertEquals(
            listOf(StatType.StandardOPRs, StatType.QualInsights, StatType.PlayoffInsights),
            statTypeOptions(emptyList()),
        )
    }

    @Test
    fun `view labels are sentence case and component oprs keep their names`() {
        assertEquals(
            listOf(
                "OPRs",
                "Qual insights",
                "Playoff insights",
                "Hub Second Active Shift Count",
                "autoTowerPoints",
            ),
            statTypeOptions(coprStats).map(::statTypeLabel),
        )
    }

    @Test
    fun `a component opr named like a fixed view is a different view`() {
        // The menu marks by view, not label, so this COPR and OPRs are never both marked.
        assertNotEquals(StatType.StandardOPRs, StatType.COPR(statTypeLabel(StatType.StandardOPRs)))
    }

    @Test
    fun `tab opens on oprs when there are any`() {
        assertEquals(
            StatType.StandardOPRs,
            defaultStatType(
                EventOPRs(oprs = mapOf("frc254" to 1.0)),
                EventCOPRs(mapOf("autoTowerPoints" to mapOf("frc254" to 1.0))),
                EventInsights(qual = "{}"),
            ),
        )
    }

    @Test
    fun `tab opens on qual insights without oprs`() {
        assertEquals(
            StatType.QualInsights,
            defaultStatType(EventOPRs(), null, EventInsights("{}", "{}")),
        )
    }

    @Test
    fun `tab opens on playoff insights without oprs or qual insights`() {
        assertEquals(
            StatType.PlayoffInsights,
            defaultStatType(null, null, EventInsights(playoff = "{}")),
        )
    }

    @Test
    fun `tab opens on the first component opr with nothing else`() {
        assertEquals(
            StatType.COPR("autoTowerPoints"),
            defaultStatType(
                null,
                EventCOPRs(mapOf("autoTowerPoints" to mapOf("frc254" to 1.0))),
                null,
            ),
        )
    }

    @Test
    fun `tab opens on the first component opr in menu order`() {
        assertEquals(
            StatType.COPR("autoTowerPoints"),
            defaultStatType(
                null,
                EventCOPRs(
                    linkedMapOf(
                        "totalPoints" to mapOf("frc254" to 1.0),
                        "autoTowerPoints" to mapOf("frc254" to 1.0),
                    ),
                ),
                null,
            ),
        )
    }

    @Test
    fun `tab opens on oprs with no data at all`() {
        assertEquals(StatType.StandardOPRs, defaultStatType(null, null, null))
    }
}
