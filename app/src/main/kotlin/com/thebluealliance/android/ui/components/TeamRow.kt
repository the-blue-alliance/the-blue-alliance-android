package com.thebluealliance.android.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.thebluealliance.android.domain.INFO_SEPARATOR
import com.thebluealliance.android.domain.model.Team
import com.thebluealliance.android.domain.teamLabel
import com.thebluealliance.android.ui.theme.TbaIcons

/** A link to [team]; [leading] sits before its name. */
@Composable
fun TeamRow(
    team: Team,
    onClick: () -> Unit,
    showChevron: Boolean = false,
    subtitlePrefix: String? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .returnsFocus()
                .handCursor()
                .clickable(
                    onClickLabel = "View team ${team.number}",
                    onClick = onClick,
                ).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(modifier = Modifier.width(16.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = teamLabel(team.number, team.nickname, team.name),
                style = MaterialTheme.typography.titleMedium,
            )
            val location = listOfNotNull(team.city, team.state, team.country).joinToString(", ")
            val subtitle =
                listOfNotNull(
                    subtitlePrefix,
                    location.ifEmpty { null },
                ).joinToString(INFO_SEPARATOR)
            if (subtitle.isNotEmpty()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (showChevron) {
            Icon(
                imageVector = TbaIcons.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
