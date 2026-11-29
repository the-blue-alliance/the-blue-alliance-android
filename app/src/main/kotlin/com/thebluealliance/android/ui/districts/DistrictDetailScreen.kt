package com.thebluealliance.android.ui.districts

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thebluealliance.android.R
import com.thebluealliance.android.domain.NO_VALUE
import com.thebluealliance.android.domain.model.DistrictEventPoints
import com.thebluealliance.android.domain.model.DistrictRanking
import com.thebluealliance.android.ui.common.EmptyBox
import com.thebluealliance.android.ui.common.ErrorBox
import com.thebluealliance.android.ui.common.LoadingBox
import com.thebluealliance.android.ui.common.QuantityStrings
import com.thebluealliance.android.ui.common.TouchPullToRefreshBox
import com.thebluealliance.android.ui.common.rememberQuantityStrings
import com.thebluealliance.android.ui.components.EventRow
import com.thebluealliance.android.ui.components.ListItemType
import com.thebluealliance.android.ui.components.ReadingWidthBox
import com.thebluealliance.android.ui.components.ScreenContentWindowInsets
import com.thebluealliance.android.ui.components.SectionHeader
import com.thebluealliance.android.ui.components.SectionHeaderInfo
import com.thebluealliance.android.ui.components.TBATab
import com.thebluealliance.android.ui.components.TBATabRow
import com.thebluealliance.android.ui.components.TBATopAppBar
import com.thebluealliance.android.ui.components.TableColumnGutter
import com.thebluealliance.android.ui.components.TableHeaderBand
import com.thebluealliance.android.ui.components.TableHeaderFocus
import com.thebluealliance.android.ui.components.TableHeaderLabel
import com.thebluealliance.android.ui.components.TableRankCell
import com.thebluealliance.android.ui.components.TableRow
import com.thebluealliance.android.ui.components.TableRowDivider
import com.thebluealliance.android.ui.components.TableScope
import com.thebluealliance.android.ui.components.TableValueCell
import com.thebluealliance.android.ui.components.TbaTable
import com.thebluealliance.android.ui.components.TooltipIconButton
import com.thebluealliance.android.ui.components.TopBarAction
import com.thebluealliance.android.ui.components.TopBarYearPicker
import com.thebluealliance.android.ui.components.handCursor
import com.thebluealliance.android.ui.components.pageBackground
import com.thebluealliance.android.ui.components.pagerPageFocus
import com.thebluealliance.android.ui.components.rememberStickyHeaderFocusOrder
import com.thebluealliance.android.ui.components.rememberTableTextWidths
import com.thebluealliance.android.ui.components.returnsFocus
import com.thebluealliance.android.ui.components.stickyHeaderFocusOrder
import com.thebluealliance.android.ui.components.tabOrderedStickyHeader
import com.thebluealliance.android.ui.components.tableRankLabel
import com.thebluealliance.android.ui.components.tableValue
import com.thebluealliance.android.ui.components.tableWidth
import com.thebluealliance.android.ui.components.verticalScrollbar
import com.thebluealliance.android.ui.components.viewTeamClickLabel
import com.thebluealliance.android.ui.events.EventSection
import com.thebluealliance.android.ui.events.computeThisWeekEvents
import com.thebluealliance.android.ui.theme.TbaIcons
import com.thebluealliance.android.util.teamNumber
import kotlinx.coroutines.launch
import java.time.LocalDate

enum class DistrictDetailTab(
    val readableName: String,
) {
    EVENTS("Events"),
    RANKINGS("Rankings"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DistrictDetailScreen(
    onNavigateUp: () -> Unit,
    onNavigateToEvent: (String) -> Unit,
    onNavigateToTeam: (String) -> Unit,
    onNavigateToSearch: () -> Unit,
    viewModel: DistrictDetailViewModel,
    initialTab: DistrictDetailTab = DistrictDetailTab.EVENTS,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val selectedYear by viewModel.selectedYear.collectAsStateWithLifecycle()
    val availableYears by viewModel.availableYears.collectAsStateWithLifecycle()
    val pagerState =
        rememberPagerState(
            initialPage = initialTab.ordinal,
            pageCount = { DistrictDetailTab.entries.size },
        )
    val coroutineScope = rememberCoroutineScope()

    Scaffold(
        contentWindowInsets = ScreenContentWindowInsets,
        topBar = {
            Column {
                TBATopAppBar(
                    onRefresh = {
                        viewModel.refreshTab(
                            DistrictDetailTab.entries[pagerState.currentPage],
                        )
                    },
                    isRefreshing =
                        isRefreshing && uiState.eventSections != null && uiState.rankings != null,
                    title = {
                        TopBarYearPicker(
                            selectedYear = selectedYear,
                            years = availableYears,
                            onYearSelected = viewModel::selectYear,
                            title = {
                                Text(
                                    text = uiState.district?.displayName ?: "District",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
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
                    DistrictDetailTab.entries.forEach { tab ->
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
                    .padding(top = innerPadding.calculateTopPadding())
                    .pageBackground(),
        ) { page ->
            val tab = DistrictDetailTab.entries[page]
            // Until a tab has loaded, or once it failed, its own box shows the progress.
            val tabLoaded =
                when (tab) {
                    DistrictDetailTab.EVENTS -> uiState.eventSections != null
                    DistrictDetailTab.RANKINGS -> uiState.rankings != null
                }
            TouchPullToRefreshBox(
                isRefreshing = isRefreshing && tabLoaded && !uiState.loadFailed(tab),
                onRefresh = { viewModel.refreshTab(tab) },
                modifier = Modifier.fillMaxSize().pagerPageFocus(pagerState, page),
            ) {
                if (uiState.loadFailed(tab)) {
                    // The pull spinner is hidden over an error, so show the retry in progress here.
                    if (isRefreshing) {
                        LoadingBox(modifier = Modifier.padding(bottomPadding))
                    } else {
                        ErrorBox(
                            modifier = Modifier.padding(bottomPadding),
                            message = "Couldn't load ${tab.readableName.lowercase()}",
                            onRetry = { viewModel.refreshTab(tab) },
                        )
                    }
                    return@TouchPullToRefreshBox
                }
                when (tab) {
                    DistrictDetailTab.EVENTS ->
                        EventsTab(
                            sections = uiState.eventSections,
                            onNavigateToEvent = onNavigateToEvent,
                            innerPadding = bottomPadding,
                        )
                    DistrictDetailTab.RANKINGS ->
                        RankingsTab(
                            rankings = uiState.rankings,
                            onNavigateToTeam = onNavigateToTeam,
                            innerPadding = bottomPadding,
                        )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EventsTab(
    sections: List<EventSection>?,
    onNavigateToEvent: (String) -> Unit,
    innerPadding: PaddingValues = PaddingValues.Zero,
) {
    if (sections == null) {
        LoadingBox()
        return
    }
    if (sections.isEmpty()) {
        EmptyBox("No events")
        return
    }

    val allEvents = sections.flatMap { it.events }
    val today = remember { LocalDate.now() }
    val thisWeekResult =
        remember(allEvents, today) {
            computeThisWeekEvents(allEvents, today, today.year)
        }

    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    val headerInfos =
        remember(sections, thisWeekResult) {
            buildList {
                var index = 0
                if (thisWeekResult != null) {
                    add(SectionHeaderInfo("this_week_header", thisWeekResult.label, index))
                    index += 1 + thisWeekResult.events.size + 1 // header + items + divider
                }
                sections.forEach { section ->
                    val headerKey = "header_${section.label}"
                    add(SectionHeaderInfo(headerKey, section.label, index))
                    index += 1 + section.events.size // header + items
                }
            }
        }

    val headerKeys = remember(headerInfos) { headerInfos.map { it.key }.toSet() }

    val stuckHeaderKey by remember {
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

    ReadingWidthBox(innerPadding, Modifier.fillMaxSize()) { readingPadding ->
        val headerFocus = rememberStickyHeaderFocusOrder()
        LazyColumn(
            state = listState,
            modifier =
                Modifier
                    .fillMaxSize()
                    .stickyHeaderFocusOrder(headerFocus)
                    .verticalScrollbar(listState, readingPadding),
            contentPadding = readingPadding,
        ) {
            if (thisWeekResult != null) {
                tabOrderedStickyHeader(
                    headerFocus,
                    key = "this_week_header",
                    contentType = ListItemType.SectionHeader,
                ) {
                    SectionHeader(
                        label = thisWeekResult.label,
                        isStuck = stuckHeaderKey == "this_week_header",
                        allHeaders = headerInfos,
                        onHeaderSelected = { info ->
                            coroutineScope.launch {
                                listState.animateScrollToItem(info.itemIndex)
                            }
                        },
                    )
                }
                items(
                    thisWeekResult.events,
                    key = { "thisweek_${it.key}" },
                    contentType = { ListItemType.EventRow },
                ) { event ->
                    EventRow(event = event, onClick = { onNavigateToEvent(event.key) })
                }
                item(key = "this_week_divider", contentType = ListItemType.Divider) {
                    HorizontalDivider()
                }
            }
            sections.forEach { section ->
                val headerKey = "header_${section.label}"
                tabOrderedStickyHeader(
                    headerFocus,
                    key = headerKey,
                    contentType = ListItemType.SectionHeader,
                ) {
                    SectionHeader(
                        label = section.label,
                        isStuck = stuckHeaderKey == headerKey,
                        allHeaders = headerInfos,
                        onHeaderSelected = { info ->
                            coroutineScope.launch {
                                listState.animateScrollToItem(info.itemIndex)
                            }
                        },
                    )
                }
                items(
                    section.events,
                    key = { it.key },
                    contentType = { ListItemType.EventRow },
                ) { event ->
                    EventRow(event = event, onClick = { onNavigateToEvent(event.key) })
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RankingsTab(
    rankings: List<DistrictRanking>?,
    onNavigateToTeam: (String) -> Unit,
    innerPadding: PaddingValues = PaddingValues.Zero,
) {
    if (rankings == null) {
        LoadingBox(
            modifier = Modifier.padding(innerPadding),
        )
        return
    }
    if (rankings.isEmpty()) {
        EmptyBox(
            modifier = Modifier.padding(innerPadding),
            message = "No rankings",
        )
        return
    }
    val strings = rememberQuantityStrings()
    val minWidths = districtColumnMinWidths(rankings)
    TbaTable(
        weights = DISTRICT_COLUMN_WEIGHTS,
        minWidths = minWidths,
        frozenColumns = DISTRICT_FROZEN_COLUMNS,
        contentPadding = innerPadding,
        headerFocus = TableHeaderFocus.None,
        header = { DistrictRankingsHeader() },
    ) { table ->
        items(rankings, key = { "${it.districtKey}_${it.teamKey}" }) { ranking ->
            table.DistrictRankingRow(
                ranking = ranking,
                onNavigateToTeam = onNavigateToTeam,
                strings = strings,
            )
        }
    }
}

/** Rank, Team, Event 1, Event 2, DCMP, Rookie bonus, Total points. */
private val DISTRICT_COLUMN_WEIGHTS = listOf(0.10f, 0.15f, 0.15f, 0.15f, 0.15f, 0.15f, 0.15f)

/** Rank and Team, which stay put while a row's other columns scroll sideways. */
private const val DISTRICT_FROZEN_COLUMNS = 2

private val DISTRICT_HEADER_LABELS =
    listOf("Rank", "Team", "Event 1", "Event 2", "DCMP", "Rookie bonus", "Total points")

/** A ranking's cell values, in column order after Rank and Team; null is an empty cell. */
private data class DistrictRowValues(
    val event1: Int?,
    val event2: Int?,
    val dcmp: Int?,
    val rookieBonus: Int,
    val total: Int,
)

private fun districtRowValues(ranking: DistrictRanking): DistrictRowValues {
    val eventPoints = ranking.eventPoints.filterNot { it.districtCmp }.map { it.total.toInt() }
    return DistrictRowValues(
        event1 = eventPoints.getOrNull(0),
        event2 = eventPoints.getOrNull(1),
        dcmp = dcmpPoints(ranking.eventPoints),
        rookieBonus = ranking.rookieBonus.toInt(),
        total = ranking.pointTotal.toInt(),
    )
}

private fun rookieBonusLabel(rookieBonus: Int): String? =
    rookieBonus
        .takeIf {
            it > 0
        }?.let { "+$it" }

/**
 * Narrowest each column can be without breaking a header word or any row's value, at the current
 * font scale.
 */
@Composable
private fun districtColumnMinWidths(rankings: List<DistrictRanking>): List<Dp> {
    val widths = rememberTableTextWidths()
    val typography = MaterialTheme.typography
    return remember(rankings, typography, widths) {
        val rows = rankings.map(::districtRowValues)

        fun points(values: List<Int?>) = values.map { it?.toString() ?: NO_VALUE } + NO_VALUE
        val values =
            listOf(
                widths.widestValue(rankings.map { tableRankLabel(it.rank) }, typography.labelLarge),
                widths.widestValue(rankings.map { it.teamKey.teamNumber }, typography.titleMedium),
                widths.widestValue(points(rows.map { it.event1 }), typography.bodyMedium),
                widths.widestValue(points(rows.map { it.event2 }), typography.bodyMedium),
                widths.widestValue(points(rows.map { it.dcmp }), typography.bodyMedium),
                widths.widestValue(
                    rows.map { tableValue(rookieBonusLabel(it.rookieBonus)) },
                    typography.bodyMedium,
                ),
                widths.widestValue(
                    rows.map { districtTotalLabel(it.total) },
                    typography.labelLarge,
                ),
            )
        values.mapIndexed { i, value ->
            maxOf(widths.widestWord(DISTRICT_HEADER_LABELS[i], typography.titleSmall), value) +
                TableColumnGutter * 2
        }
    }
}

@Composable
private fun TableScope.DistrictRankingsHeader() {
    @Composable
    fun RowScope.label(index: Int) {
        TableHeaderLabel(
            text = DISTRICT_HEADER_LABELS[index],
            modifier = Modifier.tableColumn(this, index).padding(horizontal = TableColumnGutter),
        )
    }
    TableHeaderBand(
        verticalPadding = 12.dp,
        frozen = { (0 until DISTRICT_FROZEN_COLUMNS).forEach { label(it) } },
    ) {
        (DISTRICT_FROZEN_COLUMNS until DISTRICT_HEADER_LABELS.size).forEach { label(it) }
    }
}

@Composable
private fun TableScope.DistrictRankingRow(
    ranking: DistrictRanking,
    onNavigateToTeam: (String) -> Unit,
    strings: QuantityStrings,
) {
    val row = districtRowValues(ranking)
    val description =
        districtRowDescription(
            rank = ranking.rank,
            teamNumber = ranking.teamKey.teamNumber,
            event1 = row.event1,
            event2 = row.event2,
            dcmp = row.dcmp,
            rookieBonus = row.rookieBonus,
            total = row.total,
            strings = strings,
        )
    Column(modifier = Modifier.tableWidth()) {
        TableRow(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .returnsFocus()
                    .handCursor()
                    .clickable(onClickLabel = viewTeamClickLabel(ranking.teamKey)) {
                        onNavigateToTeam(ranking.teamKey)
                    }
                    // The cells clear their own semantics, so the row reads as one stop with
                    // column names.
                    .semantics { contentDescription = description },
            frozen = {
                TableRankCell(ranking.rank, Modifier.tableColumn(this, 0))
                TableValueCell(
                    value = ranking.teamKey.teamNumber,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.tableColumn(this, 1),
                )
            },
        ) {
            listOf(row.event1, row.event2, row.dcmp).forEachIndexed { i, points ->
                TableValueCell(
                    value = points?.toString(),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.tableColumn(this, 2 + i),
                )
            }
            TableValueCell(
                value = rookieBonusLabel(row.rookieBonus),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.tableColumn(this, 5),
            )
            TableValueCell(
                value = districtTotalLabel(row.total),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.tableColumn(this, 6),
            )
        }
        TableRowDivider()
    }
}

/** A Total points cell: the bare number, since the column header already says points. */
internal fun districtTotalLabel(total: Int): String = total.toString()

/** DCMPs with divisions report division + finals as separate districtCmp entries; sum them. */
internal fun dcmpPoints(eventPoints: List<DistrictEventPoints>): Int? {
    val dcmpEntries = eventPoints.filter { it.districtCmp }
    if (dcmpEntries.isEmpty()) return null
    return dcmpEntries.sumOf { it.total }.toInt()
}

/** One spoken summary of a district rankings row; a null value is an empty cell. */
internal fun districtRowDescription(
    rank: Int,
    teamNumber: String,
    event1: Int?,
    event2: Int?,
    dcmp: Int?,
    rookieBonus: Int,
    total: Int,
    strings: QuantityStrings,
): String =
    buildList {
        add("Rank $rank")
        add("Team $teamNumber")
        add(event1?.let { "Event 1: ${strings.get(R.plurals.points, it)}" } ?: "Event 1 none")
        add(event2?.let { "Event 2: ${strings.get(R.plurals.points, it)}" } ?: "Event 2 none")
        add(dcmp?.let { "DCMP: ${strings.get(R.plurals.points, it)}" } ?: "DCMP none")
        add(if (rookieBonus > 0) "rookie bonus $rookieBonus" else "rookie bonus none")
        add(strings.get(R.plurals.total_points, total))
    }.joinToString(", ")
