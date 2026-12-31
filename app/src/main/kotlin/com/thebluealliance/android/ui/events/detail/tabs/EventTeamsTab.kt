package com.thebluealliance.android.ui.events.detail.tabs

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.thebluealliance.android.domain.model.Team
import com.thebluealliance.android.ui.common.EmptyBox
import com.thebluealliance.android.ui.common.LoadingBox
import com.thebluealliance.android.ui.components.ReadingWidthBox
import com.thebluealliance.android.ui.components.TeamRow
import com.thebluealliance.android.ui.components.verticalScrollbar

@Composable
fun EventTeamsTab(
    teams: List<Team>?,
    eventYear: Int?,
    pitLocations: Map<String, String> = emptyMap(),
    onNavigateToTeam: (String) -> Unit,
    innerPadding: PaddingValues = PaddingValues.Zero,
) {
    if (teams == null) {
        LoadingBox(
            modifier = Modifier.padding(innerPadding),
        )
        return
    }
    if (teams.isEmpty()) {
        EmptyBox(
            modifier = Modifier.padding(innerPadding),
            message = "No teams",
        )
        return
    }
    ReadingWidthBox(innerPadding, Modifier.fillMaxSize()) { readingPadding ->
        val scrollbarState = rememberLazyListState()
        LazyColumn(
            state = scrollbarState,
            modifier = Modifier.fillMaxSize().verticalScrollbar(scrollbarState, readingPadding),
            contentPadding = readingPadding,
        ) {
            items(teams, key = { it.key }) { team ->
                val pitLocation = pitLocations[team.key]
                TeamRow(
                    team = team,
                    onClick = { onNavigateToTeam(team.key) },
                    subtitlePrefix = pitLocation?.let { "Pit $it" },
                    eventYear = eventYear,
                )
            }
        }
    }
}
