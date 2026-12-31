package com.thebluealliance.android.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.network.HttpException
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import com.thebluealliance.android.BuildConfig
import com.thebluealliance.android.core.theme.TbaAllianceColors
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.random.Random

/** Side of a list row's leading tile; every row has one, so titles share one start edge. */
internal val LeadingTileSize = 40.dp

/**
 * A team row's leading tile: the team's avatar on its alliance color, or a greyscale pixel
 * placeholder for a team without one. Blank until [season] is known and the image has loaded.
 * Decorative, since the row's title already names the team.
 */
@Composable
internal fun TeamAvatarTile(
    teamKey: String,
    season: Int?,
    redAlliance: Boolean,
) {
    val tile = Modifier.size(LeadingTileSize).clip(MaterialTheme.shapes.small)
    val blank = MaterialTheme.colorScheme.surfaceVariant
    if (season == null) {
        Box(tile.background(blank))
        return
    }
    var url by remember(teamKey, season) { mutableStateOf(nextAvatarUrl(teamKey, season)) }
    val current = url
    if (current == null) {
        PlaceholderAvatar(teamKey, tile)
        return
    }
    var loaded by remember(current) { mutableStateOf(false) }
    val context = LocalPlatformContext.current
    AsyncImage(
        model =
            remember(context, current) {
                ImageRequest
                    .Builder(context)
                    .data(current)
                    .httpHeaders(AvatarHeaders)
                    .build()
            },
        contentDescription = null,
        contentScale = ContentScale.Fit,
        // Avatars are 40px pixel art; keep their pixels crisp instead of blurring the upscale.
        filterQuality = FilterQuality.None,
        onSuccess = { loaded = true },
        onError = { error ->
            val missing = (error.result.throwable as? HttpException)?.response?.code == 404
            if (missing) missingAvatarUrls += current
            // Offline or a server error isn't remembered, so the row tries again next time.
            url = if (missing) nextAvatarUrl(teamKey, season) else null
        },
        modifier =
            tile.background(
                when {
                    !loaded -> blank
                    redAlliance -> TbaAllianceColors.AvatarRed
                    else -> TbaAllianceColors.AvatarBlue
                },
            ),
    )
}

// The server only sends avatar images to requests that come from TBA.
private val AvatarHeaders =
    NetworkHeaders.Builder().set("Referer", "https://www.thebluealliance.com/").build()

// Avatars the server said don't exist, so scrolling back doesn't ask again this session.
private val missingAvatarUrls = mutableSetOf<String>()

/** This season's avatar, then last season's, skipping any in [missing]; null once both are. */
internal fun nextAvatarUrl(
    teamKey: String,
    season: Int,
    missing: Set<String> = missingAvatarUrls,
): String? =
    listOf(season, season - 1)
        .map { "${BuildConfig.TBA_BASE_URL}avatar/$it/$teamKey.png" }
        .firstOrNull { it !in missing }

/** Whether a team's avatar sits on red rather than blue, for one opening of its list ([seed]). */
internal fun isRedAlliance(
    seed: Int,
    teamKey: String,
): Boolean = Random(seed xor teamKey.hashCode()).nextBoolean()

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
