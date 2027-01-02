package com.thebluealliance.android.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale

/** A greyscale stand-in for a team without an avatar: its [TeamGear]. */
@Composable
internal fun PlaceholderGear(
    teamKey: String,
    modifier: Modifier,
) {
    val shapes =
        remember(teamKey) {
            TeamGear.forTeam(teamKey).shapes().map { it.toPath() to Color(0xFF000000 or it.rgb) }
        }
    Canvas(modifier) {
        scale((size.minDimension / TeamGear.SIZE).toFloat(), pivot = Offset.Zero) {
            shapes.forEach { (path, color) -> drawPath(path, color) }
        }
    }
}

private fun TeamGear.Shape.toPath() =
    Path().apply {
        when (val shape = this@toPath) {
            is TeamGear.Circle ->
                addOval(
                    Rect(
                        Offset(shape.x.toFloat(), shape.y.toFloat()),
                        shape.radius.toFloat(),
                    ),
                )
            is TeamGear.Polygon -> {
                shape.points.forEachIndexed { index, (x, y) ->
                    if (index == 0) {
                        moveTo(x.toFloat(), y.toFloat())
                    } else {
                        lineTo(x.toFloat(), y.toFloat())
                    }
                }
                close()
            }
        }
    }
