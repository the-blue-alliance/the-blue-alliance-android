package com.thebluealliance.android.ui.teams

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thebluealliance.android.ui.common.EmptyBox
import com.thebluealliance.android.ui.common.StateContent
import com.thebluealliance.android.ui.common.UiState
import com.thebluealliance.android.ui.components.FastScrollbar
import com.thebluealliance.android.ui.components.ListItemType
import com.thebluealliance.android.ui.components.ReadingWidthBox
import com.thebluealliance.android.ui.components.SectionHeader
import com.thebluealliance.android.ui.components.SectionHeaderInfo
import com.thebluealliance.android.ui.components.TBATopAppBar
import com.thebluealliance.android.ui.components.TeamAvatarTile
import com.thebluealliance.android.ui.components.TeamRow
import com.thebluealliance.android.ui.components.TopBarAction
import com.thebluealliance.android.ui.components.TopBarTitle
import com.thebluealliance.android.ui.components.TopLevelContentWindowInsets
import com.thebluealliance.android.ui.components.isRedAlliance
import com.thebluealliance.android.ui.components.onlyBottom
import com.thebluealliance.android.ui.components.pageBackground
import com.thebluealliance.android.ui.components.rememberStickyHeaderFocusOrder
import com.thebluealliance.android.ui.components.stickyHeaderFocusOrder
import com.thebluealliance.android.ui.components.tabOrderedStickyHeader
import com.thebluealliance.android.ui.components.withoutBottom
import com.thebluealliance.android.ui.theme.TbaIcons
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlin.random.Random

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamsScreen(
    onNavigateToTeam: (String) -> Unit = {},
    onNavigateToSearch: () -> Unit,
    reselectFlow: Flow<Unit>,
    viewModel: TeamsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    // Shuffles which alliance color each avatar sits on; saved so colors hold on the way back.
    val allianceSeed by rememberSaveable { mutableIntStateOf(Random.nextInt()) }

    LaunchedEffect(reselectFlow) {
        reselectFlow.collect {
            listState.animateScrollToItem(0)
        }
    }

    Scaffold(
        contentWindowInsets = TopLevelContentWindowInsets,
        topBar = {
            TBATopAppBar(
                onRefresh = viewModel::refreshTeams,
                isRefreshing = isRefreshing && uiState !is UiState.Loading,
                title = { TopBarTitle("Teams") },
                secondaryActions =
                    listOf(
                        TopBarAction("Search", TbaIcons.Search, onNavigateToSearch),
                    ),
                showLamp = true,
            )
        },
    ) { innerPadding ->
        StateContent(
            state = uiState,
            isRefreshing = isRefreshing,
            onRefresh = viewModel::refreshTeams,
            modifier =
                Modifier
                    .padding(innerPadding.withoutBottom())
                    .fillMaxSize(),
            empty = { EmptyBox("No teams found") },
        ) { data ->
            val favoriteTeams =
                if (data.favoriteTeamKeys.isNotEmpty()) {
                    data.teams.filter { it.key in data.favoriteTeamKeys }
                } else {
                    emptyList()
                }

            val hasFavorites = favoriteTeams.isNotEmpty()

            val headerInfos =
                remember(hasFavorites, favoriteTeams.size, data.teams.size) {
                    if (!hasFavorites) {
                        emptyList()
                    } else {
                        buildList {
                            var index = 0
                            add(
                                SectionHeaderInfo(
                                    "favorites_header",
                                    "Favorites",
                                    index,
                                ),
                            )
                            index += 1 + favoriteTeams.size
                            add(
                                SectionHeaderInfo(
                                    "all_teams_header",
                                    "All teams",
                                    index,
                                ),
                            )
                        }
                    }
                }

            val headerKeys =
                remember(headerInfos) {
                    headerInfos.map { it.key }.toSet()
                }

            val stuckHeaderKey by remember(headerKeys) {
                derivedStateOf {
                    val stuck =
                        listState.layoutInfo.visibleItemsInfo
                            .firstOrNull { item ->
                                val key = item.key as? String
                                key != null && key in headerKeys && item.offset <= 0
                            }?.key as? String
                    stuck ?: headerInfos.firstOrNull()?.key
                }
            }

            FastScrollbar(listState = listState, contentPadding = innerPadding.onlyBottom()) {
                ReadingWidthBox(
                    innerPadding.onlyBottom(),
                    Modifier.fillMaxSize(),
                ) { readingPadding ->
                    val headerFocus = rememberStickyHeaderFocusOrder()
                    LazyColumn(
                        state = listState,
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .pageBackground()
                                .stickyHeaderFocusOrder(headerFocus),
                        contentPadding = readingPadding,
                    ) {
                        if (hasFavorites) {
                            tabOrderedStickyHeader(
                                headerFocus,
                                key = "favorites_header",
                                contentType = ListItemType.SectionHeader,
                            ) {
                                SectionHeader(
                                    label = "Favorites",
                                    isStuck = stuckHeaderKey == "favorites_header",
                                    allHeaders = headerInfos,
                                    onHeaderSelected = { info ->
                                        coroutineScope.launch {
                                            listState.animateScrollToItem(info.itemIndex)
                                        }
                                    },
                                )
                            }
                            items(
                                favoriteTeams,
                                key = { "fav_${it.key}" },
                                contentType = { ListItemType.TeamRow },
                            ) { team ->
                                TeamRow(
                                    team = team,
                                    onClick = { onNavigateToTeam(team.key) },
                                    leading = {
                                        TeamAvatarTile(
                                            teamKey = team.key,
                                            season = data.season,
                                            redAlliance = isRedAlliance(allianceSeed, team.key),
                                        )
                                    },
                                )
                            }
                            tabOrderedStickyHeader(
                                headerFocus,
                                key = "all_teams_header",
                                contentType = ListItemType.SectionHeader,
                            ) {
                                SectionHeader(
                                    label = "All teams",
                                    isStuck = stuckHeaderKey == "all_teams_header",
                                    allHeaders = headerInfos,
                                    onHeaderSelected = { info ->
                                        coroutineScope.launch {
                                            listState.animateScrollToItem(info.itemIndex)
                                        }
                                    },
                                )
                            }
                        }
                        items(
                            data.teams,
                            key = { it.key },
                            contentType = { ListItemType.TeamRow },
                        ) { team ->
                            TeamRow(
                                team = team,
                                onClick = { onNavigateToTeam(team.key) },
                                leading = {
                                    TeamAvatarTile(
                                        teamKey = team.key,
                                        season = data.season,
                                        redAlliance = isRedAlliance(allianceSeed, team.key),
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
