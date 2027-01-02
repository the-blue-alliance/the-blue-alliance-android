package com.thebluealliance.android.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * A greyscale stand-in for a team without an avatar: a gear, or a chain sprocket from team 10,000
 * up, modeled on the parts FRC teams build with. Its features encode the team number.
 */
@Composable
internal fun PlaceholderGear(
    teamKey: String,
    modifier: Modifier,
) {
    val gear = remember(teamKey) { gearFor(teamKey) }
    val outline = remember(gear) { outlinePath(gear.teeth, gear.isSprocket) }
    Canvas(modifier.background(TileColor)) {
        scale(size.minDimension / (2 * CENTER), pivot = Offset.Zero) { drawGear(gear, outline) }
    }
}

/** What a gear looks like. [body], [bore] and [hub] each pick one of ten or five designs. */
internal data class Gear(
    val body: Int,
    val teeth: Int,
    val bore: Int,
    val hub: Int,
    val isLight: Boolean,
    val isSprocket: Boolean,
)

internal val ToothCounts = listOf(18, 19, 20, 21, 22, 24, 26, 28, 30, 32)

/**
 * The gear for a team number, different for every number below 20,000. The last digit picks the
 * body, the most visible part, so neighbors in a sorted list never match. It also shifts the other
 * features, so they change from one team to the next too.
 */
internal fun gearFor(teamKey: String): Gear {
    val number = teamKey.filter(Char::isDigit).toIntOrNull() ?: 0
    val ones = number % 10
    val tens = number / 10 % 10
    val hundreds = number / 100 % 10
    val thousands = number / 1000 % 10
    val finish = (thousands + 3 * ones + 7 * tens + 3 * hundreds) % 10
    return Gear(
        body = ones,
        teeth = ToothCounts[(tens + 3 * ones) % 10],
        bore = (hundreds + 7 * ones + 3 * tens) % 10,
        hub = finish % 5,
        isLight = finish >= 5,
        isSprocket = number >= 10_000,
    )
}

// Drawn on a 100 x 100 grid, then scaled to the tile.
private const val CENTER = 50f
internal const val GEAR_RADIUS = 43.0
private const val HUB_RADIUS = 17f
private const val BOLT_CIRCLE_RADIUS = 13f

private val TileColor = Color(0xFFC8C8C8)
private val DarkMetal = Color(0xFF505050)
private val DarkRecess = Color(0xFF858585)
private val LightMetal = Color(0xFF747474)
private val LightRecess = Color(0xFF9C9C9C)

private const val TOP = -PI / 2

private fun polar(
    radius: Double,
    angle: Double,
) = Offset((radius * cos(angle)).toFloat(), (radius * sin(angle)).toFloat())

private fun polar(
    radius: Float,
    angle: Double,
) = polar(radius.toDouble(), angle)

/** A full-depth involute spur gear with a 20 degree pressure angle, sized by its outer radius. */
internal class SpurGear(
    private val teeth: Int,
) {
    val module = 2 * GEAR_RADIUS / (teeth + 2)
    val pitchRadius = module * teeth / 2
    val rootRadius = pitchRadius - 1.25 * module
    private val baseRadius = pitchRadius * cos(PRESSURE_ANGLE)

    /** Inside of the rim that carries the teeth. */
    val rimRadius = rootRadius - 1.2 * module

    /** Half the angle a tooth spans at [radius], along its involute flank. */
    fun halfTooth(radius: Double): Double =
        PI / (2 * teeth) + involute(PRESSURE_ANGLE) -
            involute(acos(min(1.0, baseRadius / radius)))

    /** Around the gear from the top, as points relative to its center. */
    fun outline(): List<Offset> {
        val fillet = 0.38 * module
        val filletCenter = rootRadius + fillet
        val flankStart = maxOf(baseRadius, filletCenter)
        // The fillet touches the root circle and the radial line below the flank.
        val filletAngle = asin(fillet / filletCenter)
        val side =
            (0..FILLET_STEPS).map { step ->
                val turn = (PI / 2 - filletAngle) * step / FILLET_STEPS
                val across = filletCenter - fillet * cos(turn)
                val along = fillet * sin(turn)
                val radius = sqrt(across * across + along * along)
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
        val PRESSURE_ANGLE = Math.toRadians(20.0)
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

    fun outline(): List<Offset> {
        val seat = 0.5025 * rollerDiameter
        val side =
            (0..SEAT_STEPS).map { step ->
                val turn = SEAT_ANGLE * step / SEAT_STEPS
                (rootRadius + seat - seat * cos(turn)) to seat * sin(turn)
            }
        // The flank leaves the seat at a tangent and ends at the outer radius.
        val (x, y) = side.last()
        val dx = sin(SEAT_ANGLE)
        val dy = cos(SEAT_ANGLE)
        val toward = x * dx + y * dy
        val length = -toward + sqrt(toward * toward - (x * x + y * y - GEAR_RADIUS * GEAR_RADIUS))
        val half = side + ((x + dx * length) to (y + dy * length))
        val seatOutline = half.asReversed().map { (u, v) -> u to -v } + half.drop(1)
        return (0 until teeth).flatMap { tooth ->
            val angle = TOP + tooth * 2 * PI / teeth
            seatOutline.map { (u, v) ->
                Offset(
                    (u * cos(angle) - v * sin(angle)).toFloat(),
                    (u * sin(angle) + v * cos(angle)).toFloat(),
                )
            }
        }
    }

    private companion object {
        val SEAT_ANGLE = Math.toRadians(70.0)
        const val SEAT_STEPS = 6
    }
}

// Only 20 outlines exist, and they are most of the work, so rows share them. Main thread only.
private val outlinePaths = mutableMapOf<Pair<Int, Boolean>, Path>()

private fun outlinePath(
    teeth: Int,
    isSprocket: Boolean,
): Path =
    outlinePaths.getOrPut(teeth to isSprocket) {
        polygon(if (isSprocket) Sprocket(teeth).outline() else SpurGear(teeth).outline())
    }

private fun polygon(points: List<Offset>) =
    Path().apply {
        points.forEachIndexed { index, point ->
            if (index == 0) {
                moveTo(CENTER + point.x, CENTER + point.y)
            } else {
                lineTo(CENTER + point.x, CENTER + point.y)
            }
        }
        close()
    }

private fun DrawScope.drawGear(
    gear: Gear,
    outline: Path,
) {
    val metal = if (gear.isLight) LightMetal else DarkMetal
    val recess = if (gear.isLight) LightRecess else DarkRecess
    val rim =
        (if (gear.isSprocket) Sprocket(gear.teeth).rimRadius else SpurGear(gear.teeth).rimRadius)
            .toFloat()
    drawPath(outline, metal)
    drawBody(gear.body, rim, metal, recess)
    drawHub(gear.hub, recess)
    drawBore(gear.bore)
}

private fun DrawScope.drawBody(
    body: Int,
    rim: Float,
    metal: Color,
    recess: Color,
) {
    val middle = (HUB_RADIUS + rim) / 2
    val depth = rim - HUB_RADIUS

    fun holes(count: Int) {
        val radius = min(depth / 2, middle * sin(PI / count).toFloat() - 1.75f)
        around(count) { disc(radius, TileColor, polar(middle, it)) }
    }

    fun spokes(
        count: Int,
        width: Float,
        behind: Color = TileColor,
    ) {
        disc(rim, behind)
        around(count) { spoke(it, rim + 1, width, metal) }
        disc(HUB_RADIUS, metal)
    }
    when (body) {
        0 -> holes(6)
        1 -> spokes(3, width = 6.5f)
        // Turned down between the hub and the rim.
        2 -> spokes(0, width = 0f, behind = recess)
        3 -> spokes(5, width = 5f)
        4 -> holes(4)
        5 -> slots(middle, width = 0.55f * depth)
        // Molded, with ribs and three pin bosses.
        6 -> {
            spokes(6, width = 2.6f, behind = recess)
            around(3) {
                disc(0.42f * depth, metal, polar(middle, it))
                disc(0.22f * depth, TileColor, polar(middle, it))
            }
        }
        7 -> holes(10)
        8 -> spokes(6, width = 4.5f)
        // A six-lobed hub bolted to the plate.
        else -> {
            val lobe = rim - 4.6f
            disc(rim, recess)
            disc(HUB_RADIUS + 1, metal)
            around(6) {
                spoke(it, lobe, 8f, metal)
                disc(4f, metal, polar(lobe, it))
                disc(1.9f, TileColor, polar(lobe, it))
            }
        }
    }
}

/** Three curved slots, with a bridge at 3 o'clock: one slot along the bottom would look a smile. */
private fun DrawScope.slots(
    radius: Float,
    width: Float,
) {
    val bridge = Math.toDegrees((4.0 + width / 2) / radius).toFloat()
    repeat(3) {
        drawArc(
            color = TileColor,
            startAngle = it * 120f + bridge,
            sweepAngle = 120f - 2 * bridge,
            useCenter = false,
            topLeft = Offset(CENTER - radius, CENTER - radius),
            size = Size(2 * radius, 2 * radius),
            style = Stroke(width, cap = StrokeCap.Round),
        )
    }
}

private fun DrawScope.drawHub(
    hub: Int,
    recess: Color,
) {
    when (hub) {
        0 -> Unit
        1 -> drawCircle(recess, BOLT_CIRCLE_RADIUS, Offset(CENTER, CENTER), style = Stroke(1.6f))
        2 -> bolts(3, offset = 0.0)
        3 -> bolts(4, offset = PI / 4)
        else -> bolts(6, offset = PI / 6)
    }
}

private fun DrawScope.bolts(
    count: Int,
    offset: Double,
) = around(count) { disc(1.8f, TileColor, polar(BOLT_CIRCLE_RADIUS, it + offset)) }

private fun DrawScope.drawBore(bore: Int) {
    when (bore) {
        0 -> hex(HALF_INCH_HEX, turn = 0.0)
        1 -> hex(THREE_EIGHTHS_HEX, turn = 0.0)
        // 8 mm with a key.
        2 -> {
            disc(4.4f, TileColor)
            slot(width = 2.4f, reach = 6f)
        }
        // Bearing.
        3 -> disc(9f, TileColor)
        // Motor spline.
        4 -> {
            val points = List(28) { polar(if (it % 2 == 0) 7.2f else 5.4f, it * PI / 14) }
            drawPath(polygon(points), TileColor)
        }
        // Shifter dog.
        5 -> {
            disc(6.5f, TileColor)
            repeat(4) { slot(width = 4f, reach = 9.5f, degrees = it * 90f) }
        }
        6 -> hex(HALF_INCH_HEX, turn = PI / 6)
        // 1/2 in. with a key.
        7 -> {
            disc(6.8f, TileColor)
            slot(width = 3.4f, reach = 9f)
        }
        // 5 mm.
        8 -> disc(2.9f, TileColor)
        else -> hex(THREE_EIGHTHS_HEX, turn = PI / 6)
    }
}

// Corner radii.
private const val HALF_INCH_HEX = 8.08f
private const val THREE_EIGHTHS_HEX = 6.06f

private fun DrawScope.hex(
    radius: Float,
    turn: Double,
) = drawPath(polygon(List(6) { polar(radius, turn + it * PI / 3) }), TileColor)

private fun DrawScope.slot(
    width: Float,
    reach: Float,
    degrees: Float = 0f,
) = rotate(degrees, pivot = Offset(CENTER, CENTER)) {
    drawRect(TileColor, Offset(CENTER - width / 2, CENTER - reach), Size(width, reach))
}

private fun DrawScope.disc(
    radius: Float,
    color: Color,
    from: Offset = Offset.Zero,
) = drawCircle(color, radius, Offset(CENTER, CENTER) + from)

private fun DrawScope.spoke(
    angle: Double,
    reach: Float,
    width: Float,
    color: Color,
) {
    val center = Offset(CENTER, CENTER)
    drawLine(color, center, center + polar(reach, angle), width)
}

private inline fun around(
    count: Int,
    draw: (angle: Double) -> Unit,
) = repeat(count) { draw(TOP + it * 2 * PI / count) }
