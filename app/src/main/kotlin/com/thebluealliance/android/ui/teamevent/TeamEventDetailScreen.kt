package com.thebluealliance.android.ui.teamevent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thebluealliance.android.R
import com.thebluealliance.android.domain.model.Alliance
import com.thebluealliance.android.domain.model.Award
import com.thebluealliance.android.domain.model.CmpAdvancement
import com.thebluealliance.android.domain.model.Event
import com.thebluealliance.android.domain.model.EventAdvancementPoints
import com.thebluealliance.android.domain.model.EventOPRs
import com.thebluealliance.android.domain.model.Match
import com.thebluealliance.android.domain.model.PlayoffType
import com.thebluealliance.android.domain.model.Ranking
import com.thebluealliance.android.domain.model.Team
import com.thebluealliance.android.ui.common.EmptyBox
import com.thebluealliance.android.ui.common.ErrorBox
import com.thebluealliance.android.ui.common.LoadingBox
import com.thebluealliance.android.ui.common.TouchPullToRefreshBox
import com.thebluealliance.android.ui.common.rememberQuantityStrings
import com.thebluealliance.android.ui.components.EventRow
import com.thebluealliance.android.ui.components.LinkRowInset
import com.thebluealliance.android.ui.components.ListItemType
import com.thebluealliance.android.ui.components.LocalTopBarRefresh
import com.thebluealliance.android.ui.components.MatchItem
import com.thebluealliance.android.ui.components.MatchList
import com.thebluealliance.android.ui.components.MediaTab
import com.thebluealliance.android.ui.components.MinLinkHeight
import com.thebluealliance.android.ui.components.ReadingWidthBox
import com.thebluealliance.android.ui.components.ScreenContentWindowInsets
import com.thebluealliance.android.ui.components.SectionHeader
import com.thebluealliance.android.ui.components.TBATab
import com.thebluealliance.android.ui.components.TBATabRow
import com.thebluealliance.android.ui.components.TBATopAppBar
import com.thebluealliance.android.ui.components.TeamRow
import com.thebluealliance.android.ui.components.TooltipIconButton
import com.thebluealliance.android.ui.components.TopBarAction
import com.thebluealliance.android.ui.components.TopBarTitle
import com.thebluealliance.android.ui.components.paddedClickable
import com.thebluealliance.android.ui.components.pageBackground
import com.thebluealliance.android.ui.components.pagerPageFocus
import com.thebluealliance.android.ui.components.readingWidth
import com.thebluealliance.android.ui.components.recordDescription
import com.thebluealliance.android.ui.components.statRowWidth
import com.thebluealliance.android.ui.components.tableWidth
import com.thebluealliance.android.ui.components.topBarTitleSemantics
import com.thebluealliance.android.ui.components.verticalScrollbar
import com.thebluealliance.android.ui.events.detail.EventDetailTab
import com.thebluealliance.android.ui.events.detail.tabs.AdvancementBreakdownRow
import com.thebluealliance.android.ui.events.detail.tabs.advancementBreakdownRows
import com.thebluealliance.android.ui.theme.TbaIcons
import com.thebluealliance.android.util.openUrl
import kotlinx.coroutines.launch

enum class TeamEventDetailTab(
    val readableName: String,
) {
    SUMMARY("Summary"),
    MATCHES("Matches"),
    MEDIA("Media"),
    STATS("Stats"),
    AWARDS("Awards"),
}

/** What the tab's error screen says when its load fails with nothing cached. */
internal val TeamEventDetailTab.loadErrorMessage: String
    get() =
        when (this) {
            TeamEventDetailTab.SUMMARY -> "Couldn't load team at event"
            else -> "Couldn't load ${readableName.lowercase()}"
        }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamEventDetailScreen(
    onNavigateUp: () -> Unit,
    onNavigateToMatch: (String) -> Unit,
    onNavigateToTeam: (String) -> Unit,
    onNavigateToEvent: (eventKey: String, initialTab: EventDetailTab) -> Unit,
    onNavigateToSearch: () -> Unit,
    onNavigateToPitMap: (eventKey: String, highlightedTeamKeys: List<String>) -> Unit = { _, _ -> },
    viewModel: TeamEventDetailViewModel,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val pagerState = rememberPagerState(pageCount = { TeamEventDetailTab.entries.size })
    val coroutineScope = rememberCoroutineScope()

    val team = uiState.team
    val event = uiState.event

    Scaffold(
        contentWindowInsets = ScreenContentWindowInsets,
        topBar = {
            Column {
                TBATopAppBar(
                    onRefresh = {
                        viewModel.refreshTab(
                            TeamEventDetailTab.entries[pagerState.currentPage],
                        )
                    },
                    isRefreshing =
                        isRefreshing && uiState.matches != null && uiState.awards != null,
                    title = {
                        if (team != null && event != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                // Both halves of the title are links: each gets a clipped,
                                // padded tap target. Their 6.dp insets replace the spaces
                                // that used to surround the "@" separator. The team link owns
                                // the heading and Refresh action; the event link reads "at".
                                Text(
                                    text = "${team.number}",
                                    maxLines = 1,
                                    modifier =
                                        Modifier
                                            .topBarTitleSemantics(LocalTopBarRefresh.current)
                                            .paddedClickable(
                                                MaterialTheme.shapes.small,
                                                horizontal = 6.dp,
                                                vertical = 4.dp,
                                                onClickLabel = "View team ${team.number}",
                                            ) { onNavigateToTeam(team.key) },
                                    style = MaterialTheme.typography.titleLarge,
                                )
                                Text(
                                    text = "@",
                                    maxLines = 1,
                                    style = MaterialTheme.typography.titleLarge,
                                    modifier = Modifier.clearAndSetSemantics {},
                                )
                                val eventName = event.shortName ?: event.name
                                Text(
                                    text = eventName,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier =
                                        Modifier
                                            // Unfilled, so the link hugs the name instead of
                                            // reaching across the empty bar to the actions.
                                            .weight(1f, fill = false)
                                            .semantics { contentDescription = "at $eventName" }
                                            .paddedClickable(
                                                MaterialTheme.shapes.small,
                                                horizontal = 6.dp,
                                                vertical = 4.dp,
                                                onClickLabel = "View event",
                                            ) { onNavigateToEvent(event.key, EventDetailTab.INFO) },
                                    style = MaterialTheme.typography.titleLarge,
                                )
                            }
                        } else {
                            TopBarTitle(
                                text = "Team @ Event",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    navigationIcon = {
                        TooltipIconButton("Back", TbaIcons.ArrowBack, onNavigateUp)
                    },
                    secondaryActions =
                        listOf(
                            TopBarAction("Search", TbaIcons.Search, onNavigateToSearch),
                        ),
                )

                TBATabRow(selectedTabIndex = pagerState.currentPage) {
                    TeamEventDetailTab.entries.forEach { tab ->
                        TBATab(
                            label = tab.readableName,
                            selected = pagerState.currentPage == tab.ordinal,
                            onClick = {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(
                                        tab.ordinal,
                                    )
                                }
                            },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        val bottomPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding())
        HorizontalPager(
            state = pagerState,
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding()),
        ) { page ->
            val tab = TeamEventDetailTab.entries[page]
            TouchPullToRefreshBox(
                isRefreshing =
                    isRefreshing &&
                        !uiState.loadFailed(tab) &&
                        uiState.matches != null &&
                        uiState.awards != null,
                onRefresh = { viewModel.refreshTab(tab) },
                modifier = Modifier.fillMaxSize().pageBackground().pagerPageFocus(pagerState, page),
            ) {
                val evt = uiState.event
                if (uiState.loadFailed(tab)) {
                    // The pull spinner is hidden over an error, so show the retry in progress here.
                    if (isRefreshing) {
                        LoadingBox(modifier = Modifier.padding(bottomPadding))
                    } else {
                        ErrorBox(
                            modifier = Modifier.padding(bottomPadding),
                            message = tab.loadErrorMessage,
                            onRetry = { viewModel.refreshTab(tab) },
                        )
                    }
                    return@TouchPullToRefreshBox
                }
                when (tab) {
                    TeamEventDetailTab.SUMMARY ->
                        SummaryTab(
                            teamKey = viewModel.teamKey,
                            eventKey = viewModel.eventKey,
                            event = evt,
                            eventYear = viewModel.eventYear,
                            team = uiState.team,
                            ranking = uiState.ranking,
                            alliances = uiState.alliances,
                            awards = uiState.awards,
                            matches = uiState.matches,
                            pitLocation = uiState.pitLocation,
                            cmpAdvancement = uiState.cmpAdvancement,
                            onNavigateToEvent = onNavigateToEvent,
                            onNavigateToTeam = onNavigateToTeam,
                            onNavigateToMatch = onNavigateToMatch,
                            onNavigateToPitMap = onNavigateToPitMap,
                            innerPadding = bottomPadding,
                        )
                    TeamEventDetailTab.MATCHES -> {
                        val tm = uiState.team
                        val hasBoth = evt != null && tm != null
                        val headerCount =
                            (if (evt != null) 1 else 0) + (if (hasBoth) 1 else 0) +
                                (if (tm != null) 1 else 0)
                        MatchList(
                            matches = uiState.matches,
                            playoffType = evt?.playoffType ?: PlayoffType.OTHER,
                            onNavigateToMatch = onNavigateToMatch,
                            headerItemCount = headerCount,
                            headerContent = {
                                if (evt != null) {
                                    item(
                                        key = "header_event",
                                        contentType = ListItemType.EventRow,
                                    ) {
                                        Box(Modifier.tableWidth()) {
                                            EventRow(
                                                event = evt,
                                                onClick = {
                                                    onNavigateToEvent(
                                                        evt.key,
                                                        EventDetailTab.INFO,
                                                    )
                                                },
                                                showYear = true,
                                                showChevron = true,
                                                showTile = true,
                                            )
                                        }
                                    }
                                }
                                if (evt != null && tm != null) {
                                    item(
                                        key = "header_divider",
                                        contentType = ListItemType.Divider,
                                    ) {
                                        Box(Modifier.tableWidth()) { HorizontalDivider() }
                                    }
                                }
                                if (tm != null) {
                                    item(key = "header_team", contentType = ListItemType.TeamRow) {
                                        Box(Modifier.tableWidth()) {
                                            TeamRow(
                                                team = tm,
                                                onClick = { onNavigateToTeam(tm.key) },
                                                showChevron = true,
                                                eventYear = viewModel.eventYear,
                                            )
                                        }
                                    }
                                }
                            },
                            innerPadding = bottomPadding,
                        )
                    }
                    TeamEventDetailTab.MEDIA ->
                        MediaTab(
                            media = uiState.media,
                            innerPadding = bottomPadding,
                        )
                    TeamEventDetailTab.STATS ->
                        StatsTab(
                            teamKey = viewModel.teamKey,
                            event = evt,
                            oprs = uiState.oprs,
                            advancementPoints = uiState.advancementPoints,
                            innerPadding = bottomPadding,
                        )
                    TeamEventDetailTab.AWARDS -> {
                        val tm = uiState.team
                        AwardsTab(
                            awards = uiState.awards,
                            event = evt,
                            eventYear = viewModel.eventYear,
                            team = tm,
                            onNavigateToEvent = onNavigateToEvent,
                            onNavigateToTeam = onNavigateToTeam,
                            innerPadding = bottomPadding,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryTab(
    teamKey: String,
    eventKey: String,
    event: Event?,
    eventYear: Int,
    team: Team?,
    ranking: Ranking?,
    alliances: List<Alliance>?,
    awards: List<Award>?,
    matches: List<Match>?,
    pitLocation: String?,
    cmpAdvancement: CmpAdvancement?,
    onNavigateToEvent: (eventKey: String, initialTab: EventDetailTab) -> Unit,
    onNavigateToTeam: (String) -> Unit,
    onNavigateToMatch: (String) -> Unit,
    onNavigateToPitMap: (eventKey: String, highlightedTeamKeys: List<String>) -> Unit = { _, _ -> },
    innerPadding: PaddingValues = PaddingValues.Zero,
) {
    ReadingWidthBox(innerPadding, Modifier.fillMaxSize()) { readingPadding ->
        val scrollbarState = rememberLazyListState()
        LazyColumn(
            state = scrollbarState,
            modifier = Modifier.fillMaxSize().verticalScrollbar(scrollbarState, readingPadding),
            contentPadding = readingPadding,
        ) {
            // Event header
            if (event != null) {
                item(key = "header_event", contentType = ListItemType.EventRow) {
                    EventRow(
                        event = event,
                        onClick = { onNavigateToEvent(event.key, EventDetailTab.INFO) },
                        showYear = true,
                        showChevron = true,
                        showTile = true,
                    )
                }
            }
            if (event != null && team != null) {
                item(
                    key = "header_divider",
                    contentType = ListItemType.Divider,
                ) { HorizontalDivider() }
            }
            if (team != null) {
                item(key = "header_team", contentType = ListItemType.TeamRow) {
                    TeamRow(
                        team = team,
                        onClick = { onNavigateToTeam(team.key) },
                        showChevron = true,
                        eventYear = eventYear,
                    )
                }
            }

            // Info header (ranking, alliance, pit location)
            val teamAlliance =
                alliances?.firstOrNull { alliance ->
                    teamKey in alliance.picks || teamKey == alliance.backupIn
                }
            if (ranking != null || teamAlliance != null || pitLocation != null) {
                item(key = "summary_info_header", contentType = ListItemType.SectionHeader) {
                    SectionHeader(label = "Info")
                }
            }

            // Ranking
            var infoItemCount = 0
            if (ranking != null) {
                item(key = "summary_ranking", contentType = ListItemType.InfoRow) {
                    val strings = rememberQuantityStrings()
                    InfoRow(
                        label = "Rank ${ranking.rank}",
                        value = "${ranking.wins}-${ranking.losses}-${ranking.ties}",
                        valueDescription =
                            recordDescription(ranking.wins, ranking.losses, ranking.ties, strings),
                        onClickLabel = "View rankings",
                        onClick = {
                            event?.let {
                                onNavigateToEvent(
                                    it.key,
                                    EventDetailTab.RANKINGS,
                                )
                            }
                        },
                    )
                }
                infoItemCount++
            }

            // Alliance
            if (teamAlliance != null) {
                if (infoItemCount > 0) {
                    item(
                        key = "summary_alliance_divider",
                        contentType = ListItemType.Divider,
                    ) { HorizontalDivider() }
                }
                item(key = "summary_alliance", contentType = ListItemType.InfoRow) {
                    val role =
                        when {
                            teamKey == teamAlliance.backupIn -> "Backup"
                            teamAlliance.picks.indexOf(teamKey) == 0 -> "Captain"
                            else -> "Pick ${teamAlliance.picks.indexOf(teamKey)}"
                        }
                    InfoRow(
                        label = "Alliance ${teamAlliance.number}",
                        value = role,
                        onClickLabel = "View alliances",
                        onClick = {
                            event?.let {
                                onNavigateToEvent(
                                    it.key,
                                    EventDetailTab.ALLIANCES,
                                )
                            }
                        },
                    )
                }
                infoItemCount++
            }

            // Pit Location
            if (pitLocation != null) {
                if (infoItemCount > 0) {
                    item(key = "summary_pit_location_divider", contentType = ListItemType.Divider) {
                        HorizontalDivider()
                    }
                }
                item(key = "summary_pit_location", contentType = ListItemType.InfoRow) {
                    InfoRow(
                        label = "Pit location",
                        labelLeadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_nexus_logo),
                                contentDescription = "FRC Nexus",
                                tint = Color.Unspecified,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        value = pitLocation,
                        onClickLabel = "View pit map",
                        onClick = {
                            onNavigateToPitMap(eventKey, listOf(teamKey))
                        },
                    )
                }
            }

            // Awards
            val teamAwards = awards
            if (teamAwards != null && teamAwards.isNotEmpty()) {
                item(key = "summary_awards", contentType = ListItemType.SummarySection) {
                    SummarySection(label = "Awards", mergeContent = true) {
                        teamAwards.forEach { award ->
                            Text(
                                text = award.name,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }

            if (cmpAdvancement != null) {
                item(key = "summary_cmp_header", contentType = ListItemType.SectionHeader) {
                    SectionHeader(label = "Championship qualification")
                }
                item(key = "summary_cmp_detail", contentType = ListItemType.SummarySection) {
                    SummarySection(label = "Status") {
                        val detail = cmpAdvancementSummary(cmpAdvancement)
                        if (detail != null) {
                            Text(text = detail, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            // Last Match / Next Match
            if (matches != null) {
                val sortedMatches =
                    matches.sortedWith(
                        compareBy({ it.compLevel.order }, { it.setNumber }, { it.matchNumber }),
                    )
                val lastPlayed = sortedMatches.lastOrNull { it.redScore >= 0 }
                val nextUnplayed = sortedMatches.firstOrNull { it.redScore < 0 }
                val playoffType = event?.playoffType ?: PlayoffType.OTHER

                if (lastPlayed != null || nextUnplayed != null) {
                    item(key = "summary_match_header", contentType = ListItemType.SectionHeader) {
                        SectionHeader(label = "Recent matches")
                    }
                }

                if (lastPlayed != null) {
                    item(key = "summary_last_match", contentType = ListItemType.SummarySection) {
                        SummarySection(label = "Last match") {
                            MatchItem(
                                match = lastPlayed,
                                playoffType = playoffType,
                                onClick = { onNavigateToMatch(lastPlayed.key) },
                                modifier = Modifier.clip(MaterialTheme.shapes.medium),
                            )
                        }
                    }
                }

                if (nextUnplayed != null) {
                    item(key = "summary_next_match", contentType = ListItemType.SummarySection) {
                        SummarySection(label = "Next match") {
                            MatchItem(
                                match = nextUnplayed,
                                playoffType = playoffType,
                                onClick = { onNavigateToMatch(nextUnplayed.key) },
                                modifier = Modifier.clip(MaterialTheme.shapes.medium),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun cmpAdvancementSummary(advancement: CmpAdvancement): String? =
    when (advancement) {
        is CmpAdvancement.EventQualified -> {
            val eventName = advancement.eventShortName ?: advancement.eventKey.ifBlank { null }
            eventName?.let { "Qualified via $it" }
        }
        is CmpAdvancement.PoolQualified -> "Qualified via Regional Pool (Week ${advancement.week})"
        is CmpAdvancement.Qualified -> "Qualified"
    }

@Composable
private fun SummarySection(
    label: String,
    mergeContent: Boolean = false,
    content: @Composable () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 4.dp).semantics { heading() },
        )
        // The heading stays its own stop; only the content merges.
        if (mergeContent) {
            Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) { content() }
        } else {
            content()
        }
    }
}

@Composable
private fun InfoRow(
    label: String,
    labelLeadingIcon: (@Composable () -> Unit)? = null,
    value: String,
    valueDescription: String? = null,
    onClickLabel: String,
    onClick: () -> Unit,
) {
    // The highlight sits LinkRowInset in from each edge and the label takes the same inset
    // inside it, so the label keeps its 16dp keyline.
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = LinkRowInset)
                .heightIn(min = MinLinkHeight)
                .paddedClickable(
                    MaterialTheme.shapes.small,
                    horizontal = LinkRowInset,
                    vertical = 8.dp,
                    role = null,
                    onClickLabel = onClickLabel,
                    onClick = onClick,
                ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (labelLeadingIcon != null) {
                labelLeadingIcon()
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier =
                if (valueDescription != null) {
                    Modifier.clearAndSetSemantics { contentDescription = valueDescription }
                } else {
                    Modifier
                },
        )
        Icon(
            imageVector = TbaIcons.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StatsTab(
    teamKey: String,
    event: Event?,
    oprs: EventOPRs?,
    advancementPoints: EventAdvancementPoints?,
    innerPadding: PaddingValues = PaddingValues.Zero,
) {
    val opr = oprs?.oprs?.get(teamKey)
    val dpr = oprs?.dprs?.get(teamKey)
    val ccwm = oprs?.ccwms?.get(teamKey)
    val hasOprData = opr != null || dpr != null || ccwm != null
    val hasPointsData = event != null && advancementPoints != null

    if (oprs == null && !hasPointsData) {
        LoadingBox(modifier = Modifier.padding(innerPadding))
        return
    }
    if (!hasOprData && !hasPointsData) {
        EmptyBox(
            modifier = Modifier.padding(innerPadding),
            message = "No stats available",
        )
        return
    }
    val context = LocalContext.current
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .readingWidth()
                .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (hasOprData) {
            if (opr != null) StatRow("OPR", opr)
            if (dpr != null) StatRow("DPR", dpr)
            if (ccwm != null) StatRow("CCWM", ccwm)
            Text(
                text = "Learn more about OPR",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .paddedClickable(
                            MaterialTheme.shapes.small,
                            vertical = 4.dp,
                            keepContentInPlace = true,
                            onClickLabel = "Open in browser",
                        ) {
                            context.openUrl(
                                "https://www.thebluealliance.com/opr",
                            )
                        },
            )
        }

        if (hasPointsData) {
            if (hasOprData) {
                // As wide as the stat rows it separates, not the reading column.
                HorizontalDivider(modifier = Modifier.statRowWidth().padding(vertical = 8.dp))
            }
            val isDistrictEvent = event.district != null
            val points = advancementPoints
            Column(Modifier.semantics(mergeDescendants = true) { heading() }) {
                Text(
                    text = if (isDistrictEvent) "District points" else "Regional points",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = pluralStringResource(R.plurals.points_short, points.total, points.total),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            // The rows' own 2.dp vertical padding spaces them.
            Column {
                advancementBreakdownRows(points, isDistrictEvent).forEach { (label, value) ->
                    AdvancementBreakdownRow(label, value, Modifier.statRowWidth())
                }
            }
        }
        Spacer(modifier = Modifier.weight(1f))
    }
}

@Composable
private fun StatRow(
    label: String,
    value: Double,
) {
    Row(
        modifier =
            Modifier
                .statRowWidth()
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            text = "%.2f".format(value),
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun AwardsTab(
    awards: List<Award>?,
    event: Event?,
    eventYear: Int,
    team: Team?,
    onNavigateToEvent: (eventKey: String, initialTab: EventDetailTab) -> Unit,
    onNavigateToTeam: (String) -> Unit,
    innerPadding: PaddingValues = PaddingValues.Zero,
) {
    if (awards == null) {
        LoadingBox(
            modifier = Modifier.padding(innerPadding),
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
            if (event != null) {
                item(key = "header_event", contentType = ListItemType.EventRow) {
                    EventRow(
                        event = event,
                        onClick = { onNavigateToEvent(event.key, EventDetailTab.INFO) },
                        showYear = true,
                        showChevron = true,
                        showTile = true,
                    )
                }
            }
            if (event != null && team != null) {
                item(
                    key = "header_divider",
                    contentType = ListItemType.Divider,
                ) { HorizontalDivider() }
            }
            if (team != null) {
                item(key = "header_team", contentType = ListItemType.TeamRow) {
                    TeamRow(
                        team = team,
                        onClick = { onNavigateToTeam(team.key) },
                        showChevron = true,
                        eventYear = eventYear,
                    )
                }
            }
            if (awards.isEmpty()) {
                item {
                    Box(
                        Modifier.fillMaxWidth().padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("No awards", style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            items(awards, key = { "${it.awardType}_${it.awardee.orEmpty()}" }) { award ->
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = award.name,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (award.awardee != null) {
                        Text(
                            text = award.awardee,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
