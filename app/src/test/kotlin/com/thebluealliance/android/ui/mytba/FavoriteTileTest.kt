package com.thebluealliance.android.ui.mytba

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FavoriteTileTest {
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
    fun `alliance colors hold for one opening of the tab and vary across teams`() {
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
