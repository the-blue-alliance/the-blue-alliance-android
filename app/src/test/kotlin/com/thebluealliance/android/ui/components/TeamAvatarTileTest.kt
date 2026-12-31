package com.thebluealliance.android.ui.components

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TeamAvatarTileTest {
    @Test
    fun `the avatar is this season's, then last season's, then none`() {
        val current = nextAvatarUrl("frc254", 2026, missing = emptySet())!!
        val previous = nextAvatarUrl("frc254", 2026, missing = setOf(current))!!

        assertTrue(current.endsWith("/avatar/2026/frc254.png"), current)
        assertTrue(previous.endsWith("/avatar/2025/frc254.png"), previous)
        assertNull(nextAvatarUrl("frc254", 2026, missing = setOf(current, previous)))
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
