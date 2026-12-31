package com.thebluealliance.android.ui.events.detail.tabs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.thebluealliance.android.domain.NO_VALUE
import com.thebluealliance.android.domain.model.Ranking
import com.thebluealliance.android.domain.model.RankingSortOrder
import com.thebluealliance.android.ui.common.EmptyBox
import com.thebluealliance.android.ui.common.LoadingBox
import com.thebluealliance.android.ui.common.rememberQuantityStrings
import com.thebluealliance.android.ui.components.SortableHeaderCell
import com.thebluealliance.android.ui.components.TABULAR_FIGURES
import com.thebluealliance.android.ui.components.TableCellPadding
import com.thebluealliance.android.ui.components.TableColumnGutter
import com.thebluealliance.android.ui.components.TableHeaderBand
import com.thebluealliance.android.ui.components.TableHeaderLabel
import com.thebluealliance.android.ui.components.TableIconWidth
import com.thebluealliance.android.ui.components.TableRankCell
import com.thebluealliance.android.ui.components.TableRow
import com.thebluealliance.android.ui.components.TableRowDivider
import com.thebluealliance.android.ui.components.TableScope
import com.thebluealliance.android.ui.components.TableTeamCell
import com.thebluealliance.android.ui.components.TableValueCell
import com.thebluealliance.android.ui.components.TbaTable
import com.thebluealliance.android.ui.components.expandableRow
import com.thebluealliance.android.ui.components.rankingRowDescription
import com.thebluealliance.android.ui.components.recordDescription
import com.thebluealliance.android.ui.components.rememberTableTextWidths
import com.thebluealliance.android.ui.components.statRowWidth
import com.thebluealliance.android.ui.components.tableColumnLayout
import com.thebluealliance.android.ui.components.tableRankLabel
import com.thebluealliance.android.ui.components.tableWidth
import com.thebluealliance.android.ui.theme.TBAMotionTokens
import com.thebluealliance.android.ui.theme.TbaIcons
import com.thebluealliance.android.util.teamNumber
import java.util.Locale

/** Rank, Team, Record, primary sort, secondary sort, chevron. */
private val COLUMN_WEIGHTS = listOf(0.11f, 0.22f, 0.15f, 0.23f, 0.19f, 0.10f)

private const val TEAM_COLUMN = 1

/** Rank and Team, which stay put while a row's other columns scroll sideways. */
private const val FROZEN_COLUMNS = 2

private const val PRIMARY_COLUMN = 3
private const val SECONDARY_COLUMN = 4

/** Widest a 5-digit team number, in the team column's style, is likely to be. */
private const val WIDEST_TEAM_NUMBER = "88888"

enum class RankingSortColumn {
    RANK,
    TEAM,
    PRIMARY,
    SECONDARY,
}

/** Sorted by official rank until a header is tapped. */
internal data class RankingSortState(
    val column: RankingSortColumn = RankingSortColumn.RANK,
    val ascending: Boolean = true,
)

private val RankingSortStateSaver =
    listSaver<RankingSortState, Any>(
        save = { listOf(it.column.name, it.ascending) },
        restore = {
            RankingSortState(
                column = RankingSortColumn.valueOf(it[0] as String),
                ascending = it[1] as Boolean,
            )
        },
    )

private val ExpandedTeamsSaver =
    listSaver<Set<String>, String>(save = { it.toList() }, restore = { it.toSet() })

/**
 * Where the first visible row's team lands once [old] is re-sorted into [new], so a sort keeps
 * that team in place the way a list keyed by team would. [firstVisibleItemIndex] counts the
 * table's sticky header as item 0. Null when the header is first or the team is gone: the list
 * then keeps its position.
 */
internal fun rankingAnchorIndex(
    firstVisibleItemIndex: Int,
    old: List<Ranking>,
    new: List<Ranking>,
): Int? {
    val team = old.getOrNull(firstVisibleItemIndex - 1)?.teamKey ?: return null
    val index = new.indexOfFirst { it.teamKey == team }
    return if (index < 0) null else index + 1
}

internal fun rankingHeaderLabels(rankingSortOrders: List<RankingSortOrder>?): Pair<String, String> {
    val primaryLabel = rankingSortOrders?.getOrNull(0)?.name?.takeIf { it.isNotBlank() } ?: "RS"
    val secondaryLabel =
        rankingSortOrders?.getOrNull(1)?.name?.takeIf { it.isNotBlank() } ?: "Sort 2"
    return primaryLabel to secondaryLabel
}

internal fun nextRankingSortState(
    current: RankingSortState,
    selectedColumn: RankingSortColumn,
): RankingSortState {
    if (current.column == selectedColumn) {
        return current.copy(ascending = !current.ascending)
    }
    val ascending =
        when (selectedColumn) {
            RankingSortColumn.RANK, RankingSortColumn.TEAM -> true
            RankingSortColumn.PRIMARY, RankingSortColumn.SECONDARY -> false
        }
    return RankingSortState(column = selectedColumn, ascending = ascending)
}

internal fun sortRankings(
    rankings: List<Ranking>,
    sortState: RankingSortState,
): List<Ranking> =
    rankings.sortedWith { a, b ->
        val result =
            when (sortState.column) {
                RankingSortColumn.RANK -> a.rank.compareTo(b.rank)
                RankingSortColumn.TEAM -> {
                    val teamA = a.teamKey.teamNumber.toIntOrNull() ?: 0
                    val teamB = b.teamKey.teamNumber.toIntOrNull() ?: 0
                    teamA.compareTo(teamB)
                }
                RankingSortColumn.PRIMARY -> {
                    val valA = a.sortOrders.getOrNull(0) ?: 0.0
                    val valB = b.sortOrders.getOrNull(0) ?: 0.0
                    valA.compareTo(valB)
                }
                RankingSortColumn.SECONDARY -> {
                    val valA = a.sortOrders.getOrNull(1) ?: 0.0
                    val valB = b.sortOrders.getOrNull(1) ?: 0.0
                    valA.compareTo(valB)
                }
            }
        if (sortState.ascending) result else -result
    }

@Composable
fun EventRankingsTab(
    rankings: List<Ranking>?,
    rankingSortOrders: List<RankingSortOrder>?,
    rankingExtraStatsInfo: List<RankingSortOrder>?,
    onTeamClick: (String) -> Unit = {},
    isRefreshing: Boolean = false,
    innerPadding: PaddingValues = PaddingValues.Zero,
) {
    if (rankings == null) {
        LoadingBox(
            modifier = Modifier.padding(innerPadding),
        )
        return
    }
    if (rankings.isEmpty()) {
        // An empty list while the first fetch is still in flight is loading, not empty.
        if (isRefreshing) {
            LoadingBox(modifier = Modifier.padding(innerPadding))
        } else {
            EmptyBox(modifier = Modifier.padding(innerPadding), message = "No rankings")
        }
        return
    }

    val (primaryLabel, secondaryLabel) = rankingHeaderLabels(rankingSortOrders)

    var sortState by rememberSaveable(stateSaver = RankingSortStateSaver) {
        mutableStateOf(RankingSortState())
    }

    val sortedRankings =
        remember(rankings, sortState) {
            sortRankings(rankings, sortState)
        }
    var expandedTeams by rememberSaveable(stateSaver = ExpandedTeamsSaver) {
        mutableStateOf(emptySet<String>())
    }
    val listState = rememberLazyListState()

    // Narrow windows widen the columns whose header words would otherwise break, and scroll
    // sideways if even that doesn't fit.
    val minWidths =
        rankingColumnMinWidths(
            primaryLabel,
            secondaryLabel,
            sortState.column,
            rankings,
            rankingSortOrders,
        )
    TbaTable(
        weights = COLUMN_WEIGHTS,
        minWidths = minWidths,
        frozenColumns = FROZEN_COLUMNS,
        listState = listState,
        contentPadding = innerPadding,
        header = {
            RankingHeaderRow(
                primaryLabel = primaryLabel,
                secondaryLabel = secondaryLabel,
                sortState = sortState,
                onSortSelected = { selectedColumn ->
                    val next = nextRankingSortState(sortState, selectedColumn)
                    keepFirstVisibleTeam(listState, sortedRankings, sortRankings(rankings, next))
                    sortState = next
                },
            )
        },
    ) { table ->
        // Rows are keyed by position, not team, so a sort hands each on-screen row its new team
        // instead of composing a fresh row for every team that sorts into view.
        items(sortedRankings.size) { index ->
            val ranking = sortedRankings[index]
            table.RankingItem(
                ranking = ranking,
                sortOrders = rankingSortOrders,
                extraStatsInfo = rankingExtraStatsInfo,
                onTeamClick = onTeamClick,
                expanded = ranking.teamKey in expandedTeams,
                onToggleExpanded = { team ->
                    expandedTeams =
                        if (team in expandedTeams) expandedTeams - team else expandedTeams + team
                },
            )
        }
    }
}

private fun chevronAngle(expanded: Boolean) = if (expanded) 180f else 0f

/**
 * A rankings row's chevron turn and details reveal. Rows are keyed by position, so a sort can hand
 * a row another team: if that team's expanded state differs, [show] starts both afresh at it
 * instead of animating, and only a tap animates. A team that sorts into a row in the same state
 * reuses the row's animations, so a sort creates none for most rows.
 */
private class RankingRowMotion(
    private var team: String,
    expanded: Boolean,
) {
    var details = MutableTransitionState(expanded)
        private set
    var chevron = Animatable(chevronAngle(expanded))
        private set

    fun show(
        team: String,
        expanded: Boolean,
    ) {
        if (team != this.team) {
            this.team = team
            // A slot handed a new team snaps, even mid-animation; only a tap animates.
            if (details.currentState != expanded ||
                details.targetState != expanded ||
                chevron.value != chevronAngle(expanded)
            ) {
                details = MutableTransitionState(expanded)
                chevron = Animatable(chevronAngle(expanded))
            }
        }
        details.targetState = expanded
    }
}

/** Scrolls so the first visible row's team stays put through a re-sort (see [rankingAnchorIndex]). */
private fun keepFirstVisibleTeam(
    listState: LazyListState,
    old: List<Ranking>,
    new: List<Ranking>,
) {
    val index = rankingAnchorIndex(listState.firstVisibleItemIndex, old, new) ?: return
    listState.requestScrollToItem(index, listState.firstVisibleItemScrollOffset)
}

/** The rankings table's layout in a [windowWidth]-wide window (see [tableColumnLayout]). */
internal fun rankingColumnLayout(
    windowWidth: Dp,
    minWidths: List<Dp>,
) = tableColumnLayout(windowWidth, COLUMN_WEIGHTS, minWidths, FROZEN_COLUMNS)

/**
 * Narrowest each column can be without breaking a header word, the team number or any row's value,
 * at the current font scale.
 */
@Composable
private fun rankingColumnMinWidths(
    primaryLabel: String,
    secondaryLabel: String,
    sortColumn: RankingSortColumn,
    rankings: List<Ranking>,
    sortOrders: List<RankingSortOrder>?,
): List<Dp> {
    val widths = rememberTableTextWidths()
    val headerStyle = MaterialTheme.typography.titleSmall
    val teamStyle = MaterialTheme.typography.titleMedium
    val rankStyle = MaterialTheme.typography.labelLarge
    val recordStyle = MaterialTheme.typography.bodyMedium
    val valueStyle = rankStyle.copy(fontFeatureSettings = TABULAR_FIGURES)
    // Row values don't depend on the sort, so a sort tap only re-measures the header carets.
    val valueWidths =
        remember(rankings, sortOrders, rankStyle, recordStyle, widths) {
            fun sortValues(index: Int) =
                rankings.map {
                    sortOrderValue(it, index, sortOrders)
                        ?: NO_VALUE
                }
            listOf(
                widths.widestValue(rankings.map { tableRankLabel(it.rank) }, rankStyle),
                widths.widestValue(rankings.map { recordLabel(it) }, recordStyle),
                widths.widestValue(sortValues(0), valueStyle),
                widths.widestValue(sortValues(1), valueStyle),
            )
        }
    return remember(
        primaryLabel,
        secondaryLabel,
        sortColumn,
        valueWidths,
        headerStyle,
        teamStyle,
        widths,
    ) {
        val gutters = TableColumnGutter * 2
        val (rankValues, recordValues, primaryValues, secondaryValues) = valueWidths

        fun caret(column: RankingSortColumn) = if (sortColumn == column) TableIconWidth else 0.dp

        listOf(
            maxOf(
                widths.widestWord("Rank", headerStyle) + caret(RankingSortColumn.RANK),
                rankValues,
            ) + gutters,
            maxOf(
                widths.widestWord("Team", headerStyle) + caret(RankingSortColumn.TEAM),
                widths.widestWord(WIDEST_TEAM_NUMBER, teamStyle),
            ) + gutters,
            maxOf(widths.widestWord("Record", headerStyle), recordValues) + gutters,
            maxOf(
                widths.widestWord(primaryLabel, headerStyle) + caret(RankingSortColumn.PRIMARY),
                primaryValues,
            ) + gutters,
            maxOf(
                widths.widestWord(secondaryLabel, headerStyle) +
                    caret(RankingSortColumn.SECONDARY),
                secondaryValues,
            ) + gutters,
            TableIconWidth + gutters,
        )
    }
}

private fun recordLabel(ranking: Ranking): String =
    "${ranking.wins}-${ranking.losses}-${ranking.ties}"

/** Sort order [index] of [ranking], formatted to its declared precision, or null if missing. */
private fun sortOrderValue(
    ranking: Ranking,
    index: Int,
    sortOrders: List<RankingSortOrder>?,
): String? =
    ranking.sortOrders.getOrNull(index)?.let { value ->
        val precision = sortOrders?.getOrNull(index)?.precision ?: 2
        String.format(Locale.US, "%.${precision}f", value)
    }

@Composable
private fun TableScope.RankingHeaderRow(
    primaryLabel: String,
    secondaryLabel: String,
    sortState: RankingSortState,
    onSortSelected: (RankingSortColumn) -> Unit,
) {
    // 6.dp here + 6.dp inside each sortable cell below: the sort targets get a full-height hover
    // band without changing the header's height.
    TableHeaderBand(
        verticalPadding = 6.dp,
        frozen = {
            SortableHeaderCell(
                text = "Rank",
                sorted = sortState.column == RankingSortColumn.RANK,
                ascending = sortState.ascending,
                onClick = { onSortSelected(RankingSortColumn.RANK) },
                modifier = Modifier.tableColumn(this, 0),
            )
            SortableHeaderCell(
                text = "Team",
                sorted = sortState.column == RankingSortColumn.TEAM,
                ascending = sortState.ascending,
                onClick = { onSortSelected(RankingSortColumn.TEAM) },
                modifier = Modifier.tableColumn(this, TEAM_COLUMN),
            )
        },
    ) {
        TableHeaderLabel(
            text = "Record",
            modifier =
                Modifier
                    .tableColumn(this, 2)
                    .padding(horizontal = TableColumnGutter),
        )
        SortableHeaderCell(
            text = primaryLabel,
            sorted = sortState.column == RankingSortColumn.PRIMARY,
            ascending = sortState.ascending,
            onClick = { onSortSelected(RankingSortColumn.PRIMARY) },
            modifier = Modifier.tableColumn(this, PRIMARY_COLUMN),
            numeric = true,
        )
        SortableHeaderCell(
            text = secondaryLabel,
            sorted = sortState.column == RankingSortColumn.SECONDARY,
            ascending = sortState.ascending,
            onClick = { onSortSelected(RankingSortColumn.SECONDARY) },
            modifier = Modifier.tableColumn(this, SECONDARY_COLUMN),
            numeric = true,
        )
        // Spacer for chevron alignment
        Spacer(modifier = Modifier.tableColumn(this, 5))
    }
}

@Composable
private fun TableScope.RankingItem(
    ranking: Ranking,
    sortOrders: List<RankingSortOrder>?,
    extraStatsInfo: List<RankingSortOrder>?,
    onTeamClick: (String) -> Unit,
    expanded: Boolean,
    onToggleExpanded: (String) -> Unit,
) {
    val motion = remember { RankingRowMotion(ranking.teamKey, expanded) }
    motion.show(ranking.teamKey, expanded)
    LaunchedEffect(motion.chevron, expanded) {
        motion.chevron.animateTo(chevronAngle(expanded), TBAMotionTokens.fastSpatialSpec())
    }

    val strings = rememberQuantityStrings()
    // The first two sort order values, without labels (the header has them).
    val (primaryValue, secondaryValue) = (0..1).map { i -> sortOrderValue(ranking, i, sortOrders) }
    val rowDescription =
        rankingRowDescription(
            rank = ranking.rank,
            teamNumber = ranking.teamKey.teamNumber,
            record = recordDescription(ranking.wins, ranking.losses, ranking.ties, strings),
            sortLabels = rankingHeaderLabels(sortOrders).toList(),
            sortValues = listOf(primaryValue, secondaryValue),
        )

    Column(
        modifier = Modifier.tableWidth(),
    ) {
        // Vertical padding lives in the cells: TableCellPadding on each plain cell and 4.dp more
        // inside the team cell, so the row keeps its height while the team target spans 48dp.
        TableRow(
            modifier =
                Modifier
                    .fillMaxWidth()
                    // The cells below clear their own semantics, so the row reads as one stop with
                    // column names; the team cell stays a separate target.
                    .semantics { contentDescription = rowDescription }
                    .expandableRow(expanded) { onToggleExpanded(ranking.teamKey) },
            frozen = {
                TableRankCell(ranking.rank, Modifier.tableColumn(this, 0))
                TableTeamCell(
                    teamKey = ranking.teamKey,
                    onClick = onTeamClick,
                    modifier = Modifier.tableColumn(this, TEAM_COLUMN),
                )
            },
        ) {
            TableValueCell(
                value = recordLabel(ranking),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.tableColumn(this, 2),
            )
            TableValueCell(
                value = primaryValue,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.tableColumn(this, PRIMARY_COLUMN),
                numeric = true,
            )
            TableValueCell(
                value = secondaryValue,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.tableColumn(this, SECONDARY_COLUMN),
                numeric = true,
            )

            Icon(
                imageVector = TbaIcons.KeyboardArrowDown,
                // The row's stateDescription and click label already say this.
                contentDescription = null,
                modifier =
                    Modifier
                        .rotate(motion.chevron.value)
                        .tableColumn(this, 5)
                        .padding(horizontal = TableColumnGutter, vertical = TableCellPadding),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        AnimatedVisibility(
            visibleState = motion.details,
            enter =
                expandVertically(
                    animationSpec = TBAMotionTokens.defaultSpatialSpec(),
                ) + fadeIn(TBAMotionTokens.defaultEffectsSpec()),
            exit =
                shrinkVertically(
                    animationSpec = TBAMotionTokens.defaultSpatialSpec(),
                ) + fadeOut(TBAMotionTokens.fastEffectsSpec()),
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .padding(start = 8.dp),
            ) {
                // Show all other sort orders (tiebreakers)
                if (sortOrders != null && ranking.sortOrders.size > 2) {
                    Text(
                        text = "Tiebreakers",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(bottom = 4.dp).semantics { heading() },
                    )

                    for (i in 2 until minOf(ranking.sortOrders.size, sortOrders.size)) {
                        val sortOrder = sortOrders[i]
                        val value = ranking.sortOrders[i]
                        // null = a missing component kept in place to preserve column alignment.
                        val formattedValue =
                            value?.let {
                                String.format(Locale.US, "%.${sortOrder.precision}f", it)
                            } ?: NO_VALUE

                        Row(
                            modifier =
                                Modifier
                                    .statRowWidth()
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp)
                                    .semantics(mergeDescendants = true) {},
                        ) {
                            Text(
                                // Blank when a null sort_order_info element was coalesced to a
                                // placeholder; fall back like the header/extra-stats rows.
                                text = sortOrder.name.ifBlank { "Sort ${i + 1}" },
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = formattedValue,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }

                // Show extra stats if available
                if (ranking.extraStats.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(
                        modifier = Modifier.statRowWidth().padding(vertical = 4.dp),
                    )
                    Text(
                        text = "Additional stats",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(bottom = 4.dp).semantics { heading() },
                    )
                    ranking.extraStats.forEachIndexed { index, value ->
                        val info = extraStatsInfo?.getOrNull(index)
                        val statName = info?.name ?: "Stat ${index + 1}"
                        val precision = info?.precision ?: 2
                        Row(
                            modifier =
                                Modifier
                                    .statRowWidth()
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp)
                                    .semantics(mergeDescendants = true) {},
                        ) {
                            Text(
                                text = statName,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text =
                                    value?.let { String.format(Locale.US, "%.${precision}f", it) }
                                        ?: NO_VALUE,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }
        }

        TableRowDivider()
    }
}
