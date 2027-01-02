package com.thebluealliance.android.ui.mytba

import androidx.compose.runtime.Composable
import com.thebluealliance.android.domain.model.ModelType
import com.thebluealliance.android.ui.components.LeadingIconTile
import com.thebluealliance.android.ui.components.TeamAvatarTile
import com.thebluealliance.android.ui.theme.TbaIcons

/** A myTBA row's leading tile: a team's avatar, or an icon for anything else. */
@Composable
internal fun MyTbaTile(
    modelType: Int,
    modelKey: String,
) {
    when (modelType) {
        ModelType.TEAM -> TeamAvatarTile(modelKey)
        ModelType.EVENT_TEAM -> LeadingIconTile(TbaIcons.Groups)
        ModelType.DISTRICT -> LeadingIconTile(TbaIcons.Map)
        else -> LeadingIconTile(TbaIcons.CalendarMonth)
    }
}
