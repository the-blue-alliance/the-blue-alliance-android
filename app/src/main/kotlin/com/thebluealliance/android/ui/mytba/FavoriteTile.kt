package com.thebluealliance.android.ui.mytba

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import com.thebluealliance.android.domain.model.Favorite
import com.thebluealliance.android.domain.model.ModelType
import com.thebluealliance.android.ui.components.LeadingTileSize
import com.thebluealliance.android.ui.components.TeamAvatarTile
import com.thebluealliance.android.ui.theme.TbaIcons

/** A favorite's leading tile: a team's avatar, or an icon for any other kind of favorite. */
@Composable
internal fun FavoriteTile(
    favorite: Favorite,
    season: Int?,
    redAlliance: Boolean,
) {
    if (favorite.modelType == ModelType.TEAM) {
        TeamAvatarTile(favorite.modelKey, season, redAlliance)
        return
    }
    Box(
        modifier =
            Modifier
                .size(LeadingTileSize)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = favoriteIcon(favorite.modelType),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun favoriteIcon(modelType: Int): ImageVector =
    when (modelType) {
        ModelType.EVENT_TEAM -> TbaIcons.Groups
        ModelType.DISTRICT -> TbaIcons.Map
        else -> TbaIcons.CalendarMonth
    }
