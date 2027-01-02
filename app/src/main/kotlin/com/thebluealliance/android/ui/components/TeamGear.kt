package com.thebluealliance.android.ui.components

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * A gear built from a team number, or a chain sprocket from team 10,000 up, modeled on the parts
 * FRC teams build with.
 *
 * Meant to be ported to other platforms, so it is only arithmetic: no Android or Compose, no
 * random numbers or hashes. A port needs two steps, [forNumber] and [shapes], and a way to fill
 * circles and polygons. Check it against the SVGs in `src/test/resources/team-gears`, whose
 * coordinates should match to within 0.01. Changing any of this changes teams' gears, so change
 * every platform together.
 */
internal data class TeamGear(
    /** Which of ten designs fills the space between the hub and the rim. */
    val body: Int,
    val teeth: Int,
    /** Which of ten shaft holes. */
    val bore: Int,
    /** Which of five bolt patterns or details on the hub. */
    val hub: Int,
    val isLight: Boolean,
    val isSprocket: Boolean,
) {
    /** A filled shape, on a square [SIZE] across with y pointing down. [rgb] is 0xRRGGBB. */
    sealed interface Shape {
        val rgb: Long
    }

    data class Circle(
        val x: Double,
        val y: Double,
        val radius: Double,
        override val rgb: Long,
    ) : Shape

    data class Polygon(
        val points: List<Point>,
        override val rgb: Long,
    ) : Shape

    data class Point(
        val x: Double,
        val y: Double,
    )

    /** What to draw, back to front. The first shape fills the whole square. */
    fun shapes(): List<Shape> {
        val sprocket = Sprocket(teeth)
        val spur = SpurGear(teeth)
        return GearDrawing(
            rim = if (isSprocket) sprocket.rimRadius else spur.rimRadius,
            metal = if (isLight) 0x747474 else 0x505050,
            recess = if (isLight) 0x9C9C9C else 0x858585,
        ).apply {
            background()
            polygon(if (isSprocket) sprocket.outline() else spur.outline(), metal)
            body(body)
            hub(hub)
            bore(bore)
        }.shapes
    }

    companion object {
        const val SIZE = 100.0
        val TOOTH_COUNTS = listOf(18, 19, 20, 21, 22, 24, 26, 28, 30, 32)

        /** The gear for the number in a team key. A second team, like frc254B, shares it. */
        fun forTeam(teamKey: String): TeamGear =
            forNumber(teamKey.filter { it in '0'..'9' }.toIntOrNull() ?: 0)

        /**
         * Different for every number below 20,000. The last digit picks the body, the most visible
         * part, so neighbors in a sorted list never match. It also shifts the other features, so
         * they change from one team to the next too.
         */
        fun forNumber(number: Int): TeamGear {
            val ones = number % 10
            val tens = number / 10 % 10
            val hundreds = number / 100 % 10
            val thousands = number / 1000 % 10
            val finish = (thousands + 3 * hundreds + 7 * tens + 3 * ones) % 10
            return TeamGear(
                body = ones,
                teeth = TOOTH_COUNTS[(tens + 3 * ones) % 10],
                bore = (hundreds + 3 * tens + 7 * ones) % 10,
                hub = finish % 5,
                isLight = finish >= 5,
                isSprocket = number >= 10_000,
            )
        }
    }
}

// Lengths are on the 100-wide square. Angles are in radians, clockwise from 3 o'clock.
internal const val GEAR_RADIUS = 43.0
private const val HUB_RADIUS = 17.0
private const val BOLT_CIRCLE_RADIUS = 13.0
private const val TOP = -PI / 2
private const val TILE = 0xC8C8C8L

private fun polar(
    radius: Double,
    angle: Double,
) = TeamGear.Point(
    TeamGear.SIZE / 2 + radius * cos(angle),
    TeamGear.SIZE / 2 + radius * sin(angle),
)

/** A full-depth involute spur gear with a 20 degree pressure angle, sized by its outer radius. */
internal class SpurGear(
    private val teeth: Int,
) {
    private val module = 2 * GEAR_RADIUS / (teeth + 2)
    val pitchRadius = module * teeth / 2
    val rootRadius = pitchRadius - 1.25 * module
    private val baseRadius = pitchRadius * cos(PRESSURE_ANGLE)

    /** Inside of the rim that carries the teeth. */
    val rimRadius = rootRadius - 1.2 * module

    /** Half the angle a tooth spans at [radius], along its involute flank. */
    fun halfTooth(radius: Double): Double =
        PI / (2 * teeth) + involute(PRESSURE_ANGLE) -
            involute(acos(min(1.0, baseRadius / radius)))

    fun outline(): List<TeamGear.Point> {
        val fillet = 0.38 * module
        val filletCenter = rootRadius + fillet
        val flankStart = max(baseRadius, filletCenter)
        // The fillet touches the root circle and the radial line below the flank.
        val filletAngle = asin(fillet / filletCenter)
        val side =
            (0..FILLET_STEPS).map { step ->
                val turn = (PI / 2 - filletAngle) * step / FILLET_STEPS
                val along = fillet * sin(turn)
                val radius = hypot(filletCenter - fillet * cos(turn), along)
                radius to halfTooth(flankStart) + filletAngle - asin(along / radius)
            } +
                (0..FLANK_STEPS).map { step ->
                    val radius = flankStart + (GEAR_RADIUS - flankStart) * step / FLANK_STEPS
                    radius to halfTooth(radius)
                }
        return (0 until teeth).flatMap { tooth ->
            val middle = TOP + tooth * 2 * PI / teeth
            side.map { (radius, half) -> polar(radius, middle - half) } +
                side.asReversed().map { (radius, half) -> polar(radius, middle + half) }
        }
    }

    private companion object {
        const val PRESSURE_ANGLE = 20 * PI / 180
        const val FILLET_STEPS = 4
        const val FLANK_STEPS = 5

        fun involute(angle: Double) = tan(angle) - angle
    }
}

/** A roller chain sprocket, sized by its outer radius: round roller seats with straight flanks. */
internal class Sprocket(
    private val teeth: Int,
) {
    private val pitch = 2 * GEAR_RADIUS / (0.6 + 1 / tan(PI / teeth))
    private val rollerDiameter = 0.52 * pitch
    val rootRadius = pitch / (2 * sin(PI / teeth)) - rollerDiameter / 2
    val rimRadius = rootRadius - 0.38 * pitch

    fun outline(): List<TeamGear.Point> {
        val seat = 0.5025 * rollerDiameter
        // Half a seat, as distances out from the center and across.
        val arc =
            (0..SEAT_STEPS).map { step ->
                val turn = SEAT_ANGLE * step / SEAT_STEPS
                (rootRadius + seat - seat * cos(turn)) to seat * sin(turn)
            }
        // The flank leaves the seat at a tangent and ends at the outer radius.
        val (out, across) = arc.last()
        val toward = out * sin(SEAT_ANGLE) + across * cos(SEAT_ANGLE)
        val length =
            sqrt(toward * toward - out * out - across * across + GEAR_RADIUS * GEAR_RADIUS) - toward
        val half =
            arc + ((out + length * sin(SEAT_ANGLE)) to (across + length * cos(SEAT_ANGLE)))
        val gap = half.drop(1).asReversed().map { (u, v) -> u to -v } + half
        return (0 until teeth).flatMap { tooth ->
            val middle = TOP + tooth * 2 * PI / teeth
            gap.map { (u, v) -> polar(hypot(u, v), middle + asin(v / hypot(u, v))) }
        }
    }

    private companion object {
        const val SEAT_ANGLE = 70 * PI / 180
        const val SEAT_STEPS = 6
    }
}

private class GearDrawing(
    private val rim: Double,
    val metal: Long,
    private val recess: Long,
) {
    val shapes = mutableListOf<TeamGear.Shape>()

    // Where holes sit, and how much room they have, between the hub and the rim.
    private val middle = (HUB_RADIUS + rim) / 2
    private val depth = rim - HUB_RADIUS

    fun background() {
        val edge = TeamGear.SIZE
        val corners = listOf(0.0 to 0.0, edge to 0.0, edge to edge, 0.0 to edge)
        polygon(corners.map { (x, y) -> TeamGear.Point(x, y) }, TILE)
    }

    fun body(design: Int) {
        when (design) {
            0 -> holes(6)
            1 -> spokes(3, width = 6.5)
            // Turned down between the hub and the rim.
            2 -> spokes(0, width = 0.0, behind = recess)
            3 -> spokes(5, width = 5.0)
            4 -> holes(4)
            5 -> slots()
            // Molded, with ribs and three pin bosses.
            6 -> {
                spokes(6, width = 2.6, behind = recess)
                around(3) { disc(0.42 * depth, metal, middle, it) }
                around(3) { disc(0.22 * depth, TILE, middle, it) }
            }
            7 -> holes(10)
            8 -> spokes(6, width = 4.5)
            // A six-lobed hub bolted to the plate.
            9 -> {
                val lobe = rim - 4.6
                disc(rim, recess)
                disc(HUB_RADIUS + 1, metal)
                around(6) { bar(it, lobe, 8.0, metal) }
                around(6) { disc(4.0, metal, lobe, it) }
                around(6) { disc(1.9, TILE, lobe, it) }
            }
        }
    }

    fun hub(design: Int) {
        when (design) {
            0 -> Unit
            // A raised shoulder.
            1 -> {
                disc(BOLT_CIRCLE_RADIUS + 0.8, recess)
                disc(BOLT_CIRCLE_RADIUS - 0.8, metal)
            }
            2 -> around(3) { disc(BOLT_RADIUS, TILE, BOLT_CIRCLE_RADIUS, it) }
            3 -> around(4) { disc(BOLT_RADIUS, TILE, BOLT_CIRCLE_RADIUS, it + PI / 4) }
            4 -> around(6) { disc(BOLT_RADIUS, TILE, BOLT_CIRCLE_RADIUS, it + PI / 6) }
        }
    }

    fun bore(design: Int) {
        when (design) {
            0 -> hex(HALF_INCH_HEX, turn = 0.0)
            1 -> hex(THREE_EIGHTHS_HEX, turn = 0.0)
            // 8 mm with a key.
            2 -> {
                disc(4.4, TILE)
                bar(TOP, 6.0, 2.4, TILE)
            }
            // Bearing.
            3 -> disc(9.0, TILE)
            // Motor spline.
            4 -> polygon(List(28) { polar(if (it % 2 == 0) 7.2 else 5.4, it * PI / 14) }, TILE)
            // Shifter dog.
            5 -> {
                disc(6.5, TILE)
                around(4) { bar(it, 9.5, 4.0, TILE) }
            }
            6 -> hex(HALF_INCH_HEX, turn = PI / 6)
            // 1/2 in. with a key.
            7 -> {
                disc(6.8, TILE)
                bar(TOP, 9.0, 3.4, TILE)
            }
            // 5 mm.
            8 -> disc(2.9, TILE)
            9 -> hex(THREE_EIGHTHS_HEX, turn = PI / 6)
        }
    }

    private fun holes(count: Int) {
        val radius = min(depth / 2, middle * sin(PI / count) - 1.75)
        around(count) { disc(radius, TILE, middle, it) }
    }

    private fun spokes(
        count: Int,
        width: Double,
        behind: Long = TILE,
    ) {
        disc(rim, behind)
        around(count) { bar(it, rim + 1, width, metal) }
        disc(HUB_RADIUS, metal)
    }

    /** Three round-ended slots, bridged at 3 o'clock: one along the bottom would look a smile. */
    private fun slots() {
        val half = 0.275 * depth
        val bridge = (4 + half) / middle
        repeat(3) { slot ->
            val start = slot * 2 * PI / 3 + bridge
            val sweep = 2 * PI / 3 - 2 * bridge
            val angles = (0..SLOT_STEPS).map { start + sweep * it / SLOT_STEPS }
            polygon(
                angles.map { polar(middle + half, it) } +
                    angles.asReversed().map { polar(middle - half, it) },
                TILE,
            )
            disc(half, TILE, middle, start)
            disc(half, TILE, middle, start + sweep)
        }
    }

    private fun hex(
        cornerRadius: Double,
        turn: Double,
    ) = polygon(List(6) { polar(cornerRadius, turn + it * PI / 3) }, TILE)

    /** A straight bar from the center, [reach] long. */
    private fun bar(
        angle: Double,
        reach: Double,
        width: Double,
        rgb: Long,
    ) {
        val corner = hypot(reach, width / 2)
        val spread = asin(width / 2 / corner)
        polygon(
            listOf(
                polar(width / 2, angle - PI / 2),
                polar(corner, angle - spread),
                polar(corner, angle + spread),
                polar(width / 2, angle + PI / 2),
            ),
            rgb,
        )
    }

    private fun disc(
        radius: Double,
        rgb: Long,
        distance: Double = 0.0,
        angle: Double = 0.0,
    ) {
        val center = polar(distance, angle)
        shapes += TeamGear.Circle(center.x, center.y, radius, rgb)
    }

    fun polygon(
        points: List<TeamGear.Point>,
        rgb: Long,
    ) {
        shapes += TeamGear.Polygon(points, rgb)
    }

    private inline fun around(
        count: Int,
        draw: (angle: Double) -> Unit,
    ) = repeat(count) { draw(TOP + it * 2 * PI / count) }

    private companion object {
        const val BOLT_RADIUS = 1.8
        const val HALF_INCH_HEX = 8.08
        const val THREE_EIGHTHS_HEX = 6.06
        const val SLOT_STEPS = 16
    }
}
