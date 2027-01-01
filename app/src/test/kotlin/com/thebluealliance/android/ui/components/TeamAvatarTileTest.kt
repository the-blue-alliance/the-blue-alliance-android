package com.thebluealliance.android.ui.components

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TeamAvatarTileTest {
    @Test
    fun `only this season's avatar is used outside past events`() {
        val current = nextAvatarUrl("frc254", 2026, missing = emptySet())!!

        assertTrue(current.endsWith("/avatar/2026/frc254.png"), current)
        assertNull(nextAvatarUrl("frc254", 2026, missing = setOf(current)))
        assertEquals(listOf(2026), avatarYearsTried(2026))
    }

    private fun avatarYearsTried(eventYear: Int): List<Int> {
        val missing = mutableSetOf<String>()
        return generateSequence { nextAvatarUrl("frc254", 2026, eventYear, missing) }
            .onEach { missing += it }
            .map { it.substringAfter("/avatar/").substringBefore('/').toInt() }
            .toList()
    }

    @Test
    fun `a past event's teams try its year, then the newest back, skipping years with none`() {
        assertEquals(listOf(2019, 2026, 2025, 2024, 2023, 2022, 2020, 2018), avatarYearsTried(2019))
        assertEquals(listOf(2026, 2025, 2024, 2023, 2022, 2020, 2019, 2018), avatarYearsTried(2015))
        assertEquals(avatarYearsTried(2015), avatarYearsTried(2021))
    }

    @Test
    fun `a placeholder is the same for the same team and mirrored left to right`() {
        val cells = placeholderCells("frc118")

        assertEquals(cells, placeholderCells("frc118"))
        assertEquals(PLACEHOLDER_GRID * PLACEHOLDER_GRID, cells.size)
        cells.chunked(PLACEHOLDER_GRID).forEach { row -> assertEquals(row, row.reversed()) }
    }

    @Test
    fun `different teams get different placeholders`() {
        val keys = (1..50).map { "frc$it" }

        assertEquals(keys.size, keys.map(::placeholderCells).distinct().size)
    }

    @Test
    fun `alliance colors hold for one opening of the list and vary across teams`() {
        val keys = (1..50).map { "frc$it" }
        val seed = 42

        assertEquals(keys.map { isRedAlliance(seed, it) }, keys.map { isRedAlliance(seed, it) })
        assertTrue(keys.any { isRedAlliance(seed, it) })
        assertTrue(keys.any { !isRedAlliance(seed, it) })
        assertNotEquals(
            keys.map { isRedAlliance(seed, it) },
            keys.map { isRedAlliance(seed + 1, it) },
        )
    }
}
