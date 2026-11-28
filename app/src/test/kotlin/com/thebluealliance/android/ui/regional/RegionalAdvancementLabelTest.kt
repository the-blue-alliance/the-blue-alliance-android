package com.thebluealliance.android.ui.regional

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class RegionalAdvancementLabelTest {
    @Test
    fun `pre-qualified teams read as pre-qualified`() {
        assertEquals("Pre-qualified", advancementLabel("PreQualified"))
    }

    @Test
    fun `event-qualified teams read as an event award`() {
        assertEquals("Event award", advancementLabel("EventQualified"))
    }

    @Test
    fun `pool-qualified teams read as the Regional Pool`() {
        assertEquals("Regional Pool", advancementLabel("PoolQualified"))
    }

    @Test
    fun `declined teams read as declined`() {
        assertEquals("Declined", advancementLabel("Declined"))
    }

    @Test
    fun `teams not invited get no badge`() {
        assertNull(advancementLabel("NotInvited"))
    }

    @Test
    fun `an unrecognised status gets no badge instead of the raw value`() {
        assertNull(advancementLabel("SomeFutureStatus"))
    }

    @Test
    fun `teams with no status get no badge`() {
        assertNull(advancementLabel(null))
    }
}
