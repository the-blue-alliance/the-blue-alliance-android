package com.thebluealliance.android.ui.mytba

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.thebluealliance.android.core.theme.TbaAllianceColors
import com.thebluealliance.android.domain.model.Favorite
import com.thebluealliance.android.domain.model.ModelType
import com.thebluealliance.android.ui.theme.TbaIcons
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.random.Random

/** Side of a favorite's leading tile; every row has one, so titles share one start edge. */
internal val FavoriteTileSize = 40.dp

/**
 * A favorite's leading tile: a team's avatar on its alliance color, a greyscale pixel placeholder
 * for a team without one, or an icon for any other kind of favorite. Decorative, since the row's
 * title already names it.
 */
@Composable
internal fun FavoriteTile(
    favorite: Favorite,
    avatar: String?,
    redAlliance: Boolean,
) {
    val tile = Modifier.size(FavoriteTileSize).clip(MaterialTheme.shapes.small)
    if (favorite.modelType != ModelType.TEAM) {
        Box(
            modifier = tile.background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = favoriteIcon(favorite.modelType),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    val bitmap = remember(avatar) { avatar?.let(::decodeAvatar) }
    if (bitmap == null) {
        PlaceholderAvatar(favorite.modelKey, tile)
        return
    }
    Image(
        bitmap = bitmap,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        // Avatars are 40px pixel art; keep their pixels crisp instead of blurring the upscale.
        filterQuality = FilterQuality.None,
        modifier =
            tile.background(
                if (redAlliance) TbaAllianceColors.AvatarRed else TbaAllianceColors.AvatarBlue,
            ),
    )
}

@Composable
private fun favoriteIcon(modelType: Int): ImageVector =
    when (modelType) {
        ModelType.EVENT_TEAM -> TbaIcons.Groups
        ModelType.DISTRICT -> TbaIcons.Map
        else -> TbaIcons.CalendarMonth
    }

/** Whether a team's avatar sits on red rather than blue, for one opening of the tab ([seed]). */
internal fun isRedAlliance(
    seed: Int,
    teamKey: String,
): Boolean = Random(seed xor teamKey.hashCode()).nextBoolean()

private fun decodeAvatar(base64: String): ImageBitmap? =
    try {
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    } catch (_: IllegalArgumentException) {
        null // Not valid base64: show the placeholder instead.
    }

/**
 * A greyscale stand-in for a team without an avatar: a mirrored pixel pattern, like the pixel-art
 * avatars it sits among, picked from [teamKey] so a team always gets the same one.
 */
@Composable
private fun PlaceholderAvatar(
    teamKey: String,
    modifier: Modifier,
) {
    val cells = remember(teamKey) { placeholderCells(teamKey) }
    Canvas(modifier.background(PlaceholderBackground)) {
        // Whole-pixel cells, so neighbouring cells meet without anti-aliased seams.
        val cell = floor(size.minDimension / (PLACEHOLDER_GRID + 2))
        val origin = ((size.width - cell * PLACEHOLDER_GRID) / 2).roundToInt().toFloat()
        cells.forEachIndexed { index, shade ->
            if (shade == null) return@forEachIndexed
            drawRect(
                color = shade,
                topLeft =
                    Offset(
                        origin + (index % PLACEHOLDER_GRID) * cell,
                        origin + (index / PLACEHOLDER_GRID) * cell,
                    ),
                size = Size(cell, cell),
            )
        }
    }
}

/** Cells per side of a placeholder's pattern. */
internal const val PLACEHOLDER_GRID = 5

private val PlaceholderBackground = Color(0xFFBDBDBD)

// Blank cells are listed twice, so about half the grid stays open and the pattern reads as a shape.
private val PlaceholderShades = listOf(null, null, Color(0xFF616161), Color(0xFF8A8A8A))

/**
 * A placeholder's cells, row by row, [PLACEHOLDER_GRID] to a side: each a grey or null for blank.
 * Mirrored left to right, and the same for the same [teamKey].
 */
internal fun placeholderCells(teamKey: String): List<Color?> {
    val random = Random(teamKey.hashCode())
    val half = (PLACEHOLDER_GRID + 1) / 2
    return List(PLACEHOLDER_GRID) {
        val left = List(half) { PlaceholderShades[random.nextInt(PlaceholderShades.size)] }
        left + left.dropLast(PLACEHOLDER_GRID % 2).reversed()
    }.flatten()
}
