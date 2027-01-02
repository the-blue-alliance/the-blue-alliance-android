package com.thebluealliance.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.PlatformContext
import coil3.Uri
import coil3.annotation.ExperimentalCoilApi
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.network.HttpException
import coil3.network.NetworkHeaders
import coil3.network.cachecontrol.CacheControlCacheStrategy
import coil3.network.httpHeaders
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.thebluealliance.android.BuildConfig
import com.thebluealliance.android.core.theme.TbaAllianceColors
import kotlinx.coroutines.delay
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds

/** Side of a list row's leading tile; every row has one, so titles share one start edge. */
internal val LeadingTileSize = 40.dp

/** The season whose team avatars to show; null until TBA's current season is known. */
val LocalAvatarSeason = compositionLocalOf<Int?> { null }

/** Picks the alliance color each team avatar on a screen sits on; see [isRedAlliance]. */
val LocalAllianceSeed = compositionLocalOf { 0 }

/** A leading tile for a row that isn't a team, among rows that are. Decorative. */
@Composable
internal fun LeadingIconTile(icon: ImageVector) {
    Box(
        modifier =
            Modifier
                .size(LeadingTileSize)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * A team row's leading tile: the team's avatar on its alliance color, or a greyscale
 * gear for a team without one this season. At a past event, that means its avatar from
 * [eventYear], else its newest. Blank until the season is known and the image has loaded.
 * Decorative, since the row's title already names the team.
 */
@Composable
internal fun TeamAvatarTile(
    teamKey: String,
    eventYear: Int? = null,
) {
    val season = LocalAvatarSeason.current
    val redAlliance = isRedAlliance(LocalAllianceSeed.current, teamKey)
    val tile = Modifier.size(LeadingTileSize).clip(MaterialTheme.shapes.small)
    val blank = MaterialTheme.colorScheme.surfaceVariant
    if (season == null) {
        Box(tile.background(blank))
        return
    }
    var url by remember(teamKey, season, eventYear) {
        mutableStateOf(nextAvatarUrl(teamKey, season, eventYear))
    }
    val current = url
    if (current == null) {
        PlaceholderGear(teamKey, tile)
        return
    }
    // A row flung past never asks for its avatar, which would hold up the rows that stay.
    var settled by remember(teamKey) { mutableStateOf(current in loadedAvatarUrls) }
    if (!settled) {
        LaunchedEffect(teamKey) {
            delay(AVATAR_LOAD_DELAY)
            settled = true
        }
        Box(tile.background(blank))
        return
    }
    var loaded by remember(current) { mutableStateOf(false) }
    // Set once the network fails, so a saved copy shows even if it is out of date.
    var savedCopyOnly by remember(current) { mutableStateOf(false) }
    val context = LocalPlatformContext.current
    // Keyed, as Coil ignores a request that differs only in its cache policy.
    key(savedCopyOnly) {
        AsyncImage(
            model =
                remember(context, current, savedCopyOnly) {
                    avatarRequest(context, current, savedCopyOnly)
                },
            contentDescription = null,
            contentScale = ContentScale.Fit,
            // Avatars are 40px pixel art; keep their pixels crisp instead of blurring the upscale.
            filterQuality = FilterQuality.None,
            onSuccess = {
                loaded = true
                loadedAvatarUrls += current
            },
            onError = { error ->
                val missing = (error.result.throwable as? HttpException)?.response?.code == 404
                when {
                    missing -> {
                        missingAvatarUrls += current
                        url = nextAvatarUrl(teamKey, season, eventYear)
                    }
                    !savedCopyOnly -> savedCopyOnly = true
                    // Not remembered as missing, so the row tries again next time.
                    else -> url = null
                }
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
}

private fun avatarRequest(
    context: PlatformContext,
    url: String,
    savedCopyOnly: Boolean,
): ImageRequest =
    ImageRequest
        .Builder(context)
        .data(url)
        .httpHeaders(AvatarHeaders)
        .fetcherFactory<Uri>(AvatarFetcherFactory)
        .networkCachePolicy(if (savedCopyOnly) CachePolicy.DISABLED else CachePolicy.ENABLED)
        .build()

// The server only sends avatar images to requests that come from TBA.
private val AvatarHeaders =
    NetworkHeaders.Builder().set("Referer", "https://www.thebluealliance.com/").build()

// Coil otherwise keeps its first answer for good, whether an avatar or a 404. The server lets both
// expire after a day, so this picks up new and changed avatars.
@OptIn(ExperimentalCoilApi::class)
private val AvatarFetcherFactory =
    OkHttpNetworkFetcherFactory(cacheStrategy = { CacheControlCacheStrategy() })

// How long a row is on screen before it asks for its avatar.
private val AVATAR_LOAD_DELAY = 150.milliseconds

// Avatars shown this session: these come straight from the cache, so they skip the delay.
private val loadedAvatarUrls = mutableSetOf<String>()

// Avatars the server said don't exist, so scrolling back doesn't ask again this session.
private val missingAvatarUrls = mutableSetOf<String>()

private const val FIRST_AVATAR_YEAR = 2018
private const val YEAR_WITHOUT_AVATARS = 2021

/**
 * The next avatar to try, skipping any in [missing]; null once none are left. Only this season's
 * counts, so a team can choose to have none. A past event's teams try [eventYear], then every year
 * from the newest back, as a team from an old event may be long gone.
 */
internal fun nextAvatarUrl(
    teamKey: String,
    season: Int,
    eventYear: Int? = null,
    missing: Set<String> = missingAvatarUrls,
): String? =
    avatarYears(season, eventYear)
        .map { "${BuildConfig.TBA_BASE_URL}avatar/$it/$teamKey.png" }
        .firstOrNull { it !in missing }

private fun avatarYears(
    season: Int,
    eventYear: Int?,
): List<Int> =
    if (eventYear == null || eventYear >= season) {
        listOf(season)
    } else {
        (listOf(eventYear) + (season downTo FIRST_AVATAR_YEAR))
            .distinct()
            .filter { it >= FIRST_AVATAR_YEAR && it != YEAR_WITHOUT_AVATARS }
    }

/** Whether a team's avatar sits on red rather than blue, for one opening of its screen ([seed]). */
internal fun isRedAlliance(
    seed: Int,
    teamKey: String,
): Boolean = Random(seed xor teamKey.hashCode()).nextBoolean()
