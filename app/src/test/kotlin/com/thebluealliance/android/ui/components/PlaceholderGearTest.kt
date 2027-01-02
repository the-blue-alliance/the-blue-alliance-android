package com.thebluealliance.android.ui.components

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.PI

class PlaceholderGearTest {
    private fun gear(number: Int) = gearFor("frc$number")

    @Test
    fun `every team number gets its own gear`() {
        val numbers = 1..19_999

        assertEquals(numbers.count(), numbers.map(::gear).distinct().size)
    }

    @Test
    fun `any ten teams in a row have ten different bodies`() {
        (1..19_990).forEach { first ->
            assertEquals(10, (first until first + 10).map { gear(it).body }.distinct().size)
        }
    }

    @Test
    fun `teams from 10,000 up get a sprocket`() {
        assertFalse(gear(9999).isSprocket)
        assertTrue(gear(10_000).isSprocket)
    }

    @Test
    fun `a second team shares its number's gear, and a key without a number still gets one`() {
        assertEquals(gear(254), gearFor("frc254B"))
        assertEquals(gear(0), gearFor("frc"))
    }

    @Test
    fun `teeth and the gaps between them are equally wide at the pitch circle`() {
        ToothCounts.forEach { teeth ->
            val gear = SpurGear(teeth)

            assertEquals(PI / (2 * teeth), gear.halfTooth(gear.pitchRadius), 1e-9)
        }
    }

    @Test
    fun `outlines run from the root to the outer radius, with room for the body inside`() {
        ToothCounts.forEach { teeth ->
            val gear = SpurGear(teeth)
            val sprocket = Sprocket(teeth)
            listOf(
                Triple(gear.outline(), gear.rootRadius, gear.rimRadius),
                Triple(sprocket.outline(), sprocket.rootRadius, sprocket.rimRadius),
            ).forEach { (outline, root, rim) ->
                val radii = outline.map { it.getDistance().toDouble() }

                assertEquals(GEAR_RADIUS, radii.max(), 0.01)
                assertEquals(root, radii.min(), 0.01)
                assertTrue(rim in 28.0..root, "$teeth teeth: rim $rim, root $root")
            }
        }
    }
}
