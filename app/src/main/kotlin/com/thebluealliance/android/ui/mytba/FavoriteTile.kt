package com.thebluealliance.android.ui.mytba

import androidx.compose.runtime.Composable
import com.thebluealliance.android.domain.model.Favorite
import com.thebluealliance.android.domain.model.ModelType
import com.thebluealliance.android.ui.components.LeadingIconTile
import com.thebluealliance.android.ui.components.TeamAvatarTile
import com.thebluealliance.android.ui.theme.TbaIcons

/** A favorite's leading tile: a team's avatar, or an icon for any other kind of favorite. */
@Composable
internal fun FavoriteTile(favorite: Favorite) {
    when (favorite.modelType) {
        ModelType.TEAM -> TeamAvatarTile(favorite.modelKey)
        ModelType.EVENT_TEAM -> LeadingIconTile(TbaIcons.Groups)
        ModelType.DISTRICT -> LeadingIconTile(TbaIcons.Map)
        else -> LeadingIconTile(TbaIcons.CalendarMonth)
    }
}
