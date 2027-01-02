package com.thebluealliance.android.ui.components

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File
import java.util.Locale
import kotlin.math.PI
import kotlin.math.hypot

class TeamGearTest {
    private fun gear(number: Int) = TeamGear.forNumber(number)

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
        assertEquals(gear(254), TeamGear.forTeam("frc254B"))
        assertEquals(gear(0), TeamGear.forTeam("frc"))
    }

    @Test
    fun `teeth and the gaps between them are equally wide at the pitch circle`() {
        TeamGear.TOOTH_COUNTS.forEach { teeth ->
            val gear = SpurGear(teeth)

            assertEquals(PI / (2 * teeth), gear.halfTooth(gear.pitchRadius), 1e-9)
        }
    }

    @Test
    fun `outlines run from the root to the outer radius, with room for the body inside`() {
        TeamGear.TOOTH_COUNTS.forEach { teeth ->
            val gear = SpurGear(teeth)
            val sprocket = Sprocket(teeth)
            listOf(
                Triple(gear.outline(), gear.rootRadius, gear.rimRadius),
                Triple(sprocket.outline(), sprocket.rootRadius, sprocket.rimRadius),
            ).forEach { (outline, root, rim) ->
                val radii =
                    outline.map {
                        hypot(
                            it.x - TeamGear.SIZE / 2,
                            it.y - TeamGear.SIZE / 2,
                        )
                    }

                assertEquals(GEAR_RADIUS, radii.max(), 0.01)
                assertEquals(root, radii.min(), 0.01)
                assertTrue(rim in 28.0..root, "$teeth teeth: rim $rim, root $root")
            }
        }
    }

    /** The SVGs are what ports to other platforms are checked against. */
    @Test
    fun `gears match their reference drawings`() {
        val numbers = listOf(1, 5, 7, 10, 33, 842, 1619, 2468, 2826, 10_014)
        val gears = numbers.map(::gear)
        assertEquals(10, gears.map { it.body }.distinct().size)
        assertEquals(10, gears.map { it.bore }.distinct().size)
        assertEquals(5, gears.map { it.hub }.distinct().size)

        numbers.forEach { number ->
            val file = File("src/test/resources/team-gears/$number.svg")
            val svg = gear(number).shapes().toSvg()
            if (System.getenv("UPDATE_TEAM_GEARS") != null) file.writeText(svg)

            assertEquals(file.readText(), svg, "team $number")
        }
    }

    private fun List<TeamGear.Shape>.toSvg() =
        joinToString(
            separator = "\n",
            prefix = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 100 100\">\n",
            postfix = "\n</svg>\n",
        ) { shape ->
            val fill = "fill=\"#%06x\"".format(shape.rgb)
            when (shape) {
                is TeamGear.Circle ->
                    "<circle cx=\"${shape.x.svg()}\" cy=\"${shape.y.svg()}\" " +
                        "r=\"${shape.radius.svg()}\" $fill/>"
                is TeamGear.Polygon -> {
                    val points = shape.points.joinToString(" ") { "${it.x.svg()},${it.y.svg()}" }
                    "<polygon points=\"$points\" $fill/>"
                }
            }
        }

    private fun Double.svg() = "%.2f".format(Locale.ROOT, this)
}
