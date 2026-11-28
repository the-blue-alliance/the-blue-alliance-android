package com.thebluealliance.android.ui.events.detail.tabs

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import com.thebluealliance.android.domain.INFO_SEPARATOR
import com.thebluealliance.android.domain.model.EventCOPRs
import com.thebluealliance.android.domain.model.EventInsights
import com.thebluealliance.android.domain.model.EventOPRs
import com.thebluealliance.android.ui.common.EmptyBox
import com.thebluealliance.android.ui.common.LoadingBox
import com.thebluealliance.android.ui.components.SectionHeader
import com.thebluealliance.android.ui.components.SectionHeaderInfo
import com.thebluealliance.android.ui.components.blocksRowsBeneath
import com.thebluealliance.android.ui.components.handCursor
import com.thebluealliance.android.ui.components.inPlaceStickyHeader
import com.thebluealliance.android.ui.components.paddedClickable
import com.thebluealliance.android.ui.components.readingBand
import com.thebluealliance.android.ui.components.rememberStickyHeaderFocusOrder
import com.thebluealliance.android.ui.components.returnsFocus
import com.thebluealliance.android.ui.components.selectedIfCurrent
import com.thebluealliance.android.ui.components.sortableHeader
import com.thebluealliance.android.ui.components.stickyHeaderFocusOrder
import com.thebluealliance.android.ui.components.tabOrderedStickyHeader
import com.thebluealliance.android.ui.components.tableCellTarget
import com.thebluealliance.android.ui.components.tableWidth
import com.thebluealliance.android.ui.components.verticalScrollbar
import com.thebluealliance.android.ui.theme.BrandBandContainer
import com.thebluealliance.android.ui.theme.BrandFocusRing
import com.thebluealliance.android.ui.theme.BrandHeaderContainer
import com.thebluealliance.android.ui.theme.OnBrand
import com.thebluealliance.android.ui.theme.OnBrandOutline
import com.thebluealliance.android.ui.theme.OnBrandRipple
import com.thebluealliance.android.ui.theme.SurfaceFocusRing
import com.thebluealliance.android.ui.theme.TbaIcons
import com.thebluealliance.android.util.openUrl
import com.thebluealliance.android.util.teamNumber
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.int

/**
 * Half of the gutter between two table columns, applied inside every cell of both the header and
 * the data rows so the columns stay aligned. The rows carry [TABLE_ROW_PADDING] instead of the
 * usual 16.dp so the outermost cells' content still lands on the screen's 16.dp margin.
 */
private val COLUMN_GUTTER = 4.dp

/** Row inset that, plus [COLUMN_GUTTER] inside the end cells, restores the 16.dp screen margin. */
private val TABLE_ROW_PADDING = 12.dp

/** How far the team cell's target reaches into the row's vertical padding: 48dp tall in all. */
private val TEAM_TARGET_BLEED = 12.dp

/** Lays the content out [bleed] taller on each side but reports its own height, so it overhangs. */
private fun Modifier.bleedVertically(bleed: Dp): Modifier =
    layout { measurable, constraints ->
        val px = bleed.roundToPx()
        val placeable = measurable.measure(constraints.offset(vertical = px * 2))
        layout(placeable.width, constraints.constrainHeight(placeable.height - px * 2)) {
            placeable.placeRelative(0, -px)
        }
    }

/**
 * One column of an insights table.
 *
 * The header cell and the data cells of a column are driven by the same [TableColumn], so a
 * column's width and alignment are decided in one place instead of being duplicated between the
 * two rows. A [numeric] column sets its values in tabular figures and right-aligns them so they
 * stack on the decimal point, and right-aligns its header label onto that same right edge (see
 * [TableHeaderCell] for why). A text column stays start-aligned throughout.
 */
private data class TableColumn(
    val weight: Float,
    val numeric: Boolean = false,
)

/** Every numeric cell shows two decimals, so right-aligned values line up digit for digit. */
private fun formatStatValue(value: Double): String = "%.2f".format(value)

/** Spoken summary of an OPR table row; the header labels are not in focus order. */
internal fun oprRowDescription(
    team: String,
    opr: Double,
    dpr: Double,
    ccwm: Double,
): String =
    "Team $team, OPR ${formatStatValue(opr)}, DPR ${formatStatValue(dpr)}, " +
        "CCWM ${formatStatValue(ccwm)}"

/** Spoken summary of a COPR table row. */
internal fun coprRowDescription(
    team: String,
    statName: String,
    value: Double,
): String = "Team $team, $statName ${formatStatValue(value)}"

/** What activating a team cell does, read after its number: the same as the rankings table. */
internal fun teamCellClickLabel(teamKey: String): String = "View team ${teamKey.teamNumber}"

/** OpenType tabular figures: every digit takes the same advance, so the columns grid up. */
private const val TABULAR_FIGURES = "tnum"

private val OPR_TEAM_COLUMN = TableColumn(weight = 1.2f)
private val OPR_VALUE_COLUMN = TableColumn(weight = 1f, numeric = true)

private val COPR_TEAM_COLUMN = TableColumn(weight = 1.2f)
private val COPR_VALUE_COLUMN = TableColumn(weight = 2f, numeric = true)

sealed class StatType {
    object StandardOPRs : StatType()

    object QualInsights : StatType()

    object PlayoffInsights : StatType()

    data class COPR(
        val statName: String,
    ) : StatType()
}

enum class OprSortColumn {
    TEAM,
    OPR,
    DPR,
    CCWM,
}

enum class CoprSortColumn {
    TEAM,
    VALUE,
}

private val StatTypeSaver =
    listSaver<StatType, String>(
        save = {
            when (it) {
                StatType.StandardOPRs -> listOf("StandardOPRs")
                StatType.QualInsights -> listOf("QualInsights")
                StatType.PlayoffInsights -> listOf("PlayoffInsights")
                is StatType.COPR -> listOf("COPR", it.statName)
            }
        },
        restore = {
            when (it[0]) {
                "QualInsights" -> StatType.QualInsights
                "PlayoffInsights" -> StatType.PlayoffInsights
                "COPR" -> StatType.COPR(it[1])
                else -> StatType.StandardOPRs
            }
        },
    )

private inline fun <reified T : Enum<T>> enumSaver(): Saver<T, String> =
    Saver(
        save = { it.name },
        restore = { enumValueOf<T>(it) },
    )

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EventInsightsTab(
    oprs: EventOPRs?,
    coprs: EventCOPRs?,
    insights: EventInsights?,
    isRefreshing: Boolean = false,
    innerPadding: PaddingValues = PaddingValues.Zero,
    onTeamClick: (String) -> Unit = {},
) {
    val hasOprData = oprs != null && oprs.oprs.isNotEmpty()
    val hasCoprData = coprs != null && coprs.coprs.isNotEmpty()
    val hasInsightsData = insights?.qual != null || insights?.playoff != null
    val hasAnyData = hasOprData || hasCoprData || hasInsightsData

    if (!hasAnyData) {
        if (isRefreshing) {
            LoadingBox(modifier = Modifier.padding(innerPadding))
        } else {
            EmptyBox("No insights", modifier = Modifier.padding(innerPadding))
        }
        return
    }

    val context = LocalContext.current
    var oprSortColumn by rememberSaveable(stateSaver = enumSaver<OprSortColumn>()) {
        mutableStateOf(OprSortColumn.OPR)
    }
    var oprSortAscending by rememberSaveable { mutableStateOf(false) }
    var coprSortColumn by rememberSaveable(stateSaver = enumSaver<CoprSortColumn>()) {
        mutableStateOf(CoprSortColumn.VALUE)
    }
    var coprSortAscending by rememberSaveable { mutableStateOf(false) }
    var selectedStatType by rememberSaveable(stateSaver = StatTypeSaver) {
        mutableStateOf(defaultStatType(oprs, coprs, insights))
    }

    // Get available COPR stat names
    val coprStatNames =
        remember(coprs) {
            coprs?.coprs?.keys?.sorted() ?: emptyList()
        }

    val onSelectStatType: (StatType) -> Unit = { statType ->
        selectedStatType = statType
        if (statType is StatType.COPR) {
            coprSortColumn = CoprSortColumn.VALUE
            coprSortAscending = false
        }
    }

    val layoutDirection = LocalLayoutDirection.current
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(
                    top = innerPadding.calculateTopPadding(),
                    start = innerPadding.calculateStartPadding(layoutDirection),
                    end = innerPadding.calculateEndPadding(layoutDirection),
                ),
    ) {
        StatTypeSelector(
            current = selectedStatType,
            availableCoprStats = coprStatNames,
            onSelect = onSelectStatType,
        )
        Box(modifier = Modifier.weight(1f)) {
            when (val statType = selectedStatType) {
                is StatType.StandardOPRs -> {
                    StandardOPRsView(
                        oprs = oprs ?: EventOPRs(),
                        sortColumn = oprSortColumn,
                        sortAscending = oprSortAscending,
                        onSortChange = { column, ascending ->
                            oprSortColumn = column
                            oprSortAscending = ascending
                        },
                        innerPadding = innerPadding,
                        onOpenOprLink = { context.openUrl("https://www.thebluealliance.com/opr") },
                        onTeamClick = onTeamClick,
                    )
                }
                is StatType.QualInsights -> {
                    InsightsView(
                        statType = statType,
                        insightsData = insights?.qual,
                        innerPadding = innerPadding,
                        onOpenOprLink = { context.openUrl("https://www.thebluealliance.com/opr") },
                    )
                }
                is StatType.PlayoffInsights -> {
                    InsightsView(
                        statType = statType,
                        insightsData = insights?.playoff,
                        innerPadding = innerPadding,
                        onOpenOprLink = { context.openUrl("https://www.thebluealliance.com/opr") },
                    )
                }
                is StatType.COPR -> {
                    val coprData = coprs?.coprs?.get(statType.statName) ?: emptyMap()
                    COPRView(
                        statName = statType.statName,
                        coprData = coprData,
                        sortColumn = coprSortColumn,
                        sortAscending = coprSortAscending,
                        onSortChange = { column, ascending ->
                            coprSortColumn = column
                            coprSortAscending = ascending
                        },
                        innerPadding = innerPadding,
                        onOpenOprLink = { context.openUrl("https://www.thebluealliance.com/opr") },
                        onTeamClick = onTeamClick,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun InsightsView(
    statType: StatType,
    insightsData: String?,
    innerPadding: PaddingValues,
    onOpenOprLink: () -> Unit,
) {
    val insightHeader =
        when (statType) {
            StatType.QualInsights -> "Qual insight"
            StatType.PlayoffInsights -> "Playoff insight"
            else -> "Insight"
        }

    if (insightsData == null) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Text("No ${statTypeLabel(statType).lowercase()} data available")
        }
        return
    }

    val insightsList =
        remember(insightsData) {
            try {
                val jsonElement = Json.parseToJsonElement(insightsData)
                val jsonObject = jsonElement as? JsonObject ?: return@remember emptyList()
                parseInsightsData(jsonObject)
            } catch (_: Exception) {
                emptyList()
            }
        }

    val scrollbarState = rememberLazyListState()
    LazyColumn(
        state = scrollbarState,
        modifier =
            Modifier.fillMaxSize().verticalScrollbar(
                scrollbarState,
                PaddingValues(bottom = innerPadding.calculateBottomPadding()),
            ),
        contentPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding()),
    ) {
        // Left as it was: both of this table's columns hold prose, not figures, and they are
        // wide enough that spending COLUMN_GUTTER on each edge would wrap values that fit today.
        inPlaceStickyHeader {
            Row(
                modifier =
                    Modifier
                        .tableWidth()
                        .blocksRowsBeneath()
                        .background(BrandHeaderContainer)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        // Every insights header is the same height, whether or not it sorts.
                        .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = insightHeader,
                    style = MaterialTheme.typography.titleSmall,
                    color = OnBrand,
                    modifier = Modifier.weight(1.5f),
                )
                Text(
                    text = "Value",
                    style = MaterialTheme.typography.titleSmall,
                    color = OnBrand,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        items(insightsList) { insight ->
            Column(modifier = Modifier.tableWidth()) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .semantics(mergeDescendants = true) {}
                            .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = insight.name,
                        modifier = Modifier.weight(1.5f),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = insight.value,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                HorizontalDivider()
            }
        }

        item {
            OprLearnMoreLink(onClick = onOpenOprLink)
        }
    }
}

data class InsightItem(
    val name: String,
    val value: String,
)

private fun parseInsightsData(jsonObject: JsonObject): List<InsightItem> {
    val items = mutableListOf<InsightItem>()

    for ((key, value) in jsonObject) {
        val formattedName = formatStatName(key)

        when (value) {
            is JsonArray -> {
                if ((key.endsWith("_count") || key.endsWith("_conversion")) && value.size >= 3) {
                    // Format as: success / opportunities (percentage%)
                    val success = (value[0] as? JsonPrimitive)?.int ?: 0
                    val opportunities = (value[1] as? JsonPrimitive)?.int ?: 0
                    val percentage = (value[2] as? JsonPrimitive)?.doubleOrNull ?: 0.0
                    items.add(
                        InsightItem(
                            formattedName,
                            "$success / $opportunities (%.1f%%)".format(percentage),
                        ),
                    )
                } else if (key == "high_score" && value.size >= 3) {
                    // Format as: score (match)
                    val score = (value[0] as? JsonPrimitive)?.int ?: 0
                    val matchName = (value[2] as? JsonPrimitive)?.content ?: ""
                    items.add(InsightItem(formattedName, "$score ($matchName)"))
                } else if (value.size == 3) {
                    // Format as: event total · alliance avg · team avg
                    val total = (value[0] as? JsonPrimitive)?.doubleOrNull ?: 0.0
                    val allianceAvg = (value[1] as? JsonPrimitive)?.doubleOrNull ?: 0.0
                    val teamAvg = (value[2] as? JsonPrimitive)?.doubleOrNull ?: 0.0
                    val totalStr =
                        if (total % 1.0 ==
                            0.0
                        ) {
                            total.toInt().toString()
                        } else {
                            "%.2f".format(total)
                        }
                    items.add(
                        InsightItem(
                            formattedName,
                            listOf(
                                "$totalStr total",
                                "%.2f alliance".format(allianceAvg),
                                "%.2f team".format(teamAvg),
                            ).joinToString(INFO_SEPARATOR),
                        ),
                    )
                } else {
                    // Generic array formatting
                    items.add(InsightItem(formattedName, value.toString()))
                }
            }
            is JsonPrimitive -> {
                val formattedValue =
                    when {
                        value.isString -> value.content
                        else -> {
                            val num = value.doubleOrNull ?: 0.0
                            if (num % 1.0 == 0.0) {
                                num.toInt().toString()
                            } else {
                                "%.2f".format(num)
                            }
                        }
                    }
                items.add(InsightItem(formattedName, formattedValue))
            }
            else -> {
                // Skip JsonObject and other types
            }
        }
    }

    return items
}

private fun formatStatName(key: String): String =
    key
        .replace("_", " ")
        .split(" ")
        .joinToString(" ") { word ->
            word.replaceFirstChar { it.uppercase() }
        }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StandardOPRsView(
    oprs: EventOPRs,
    sortColumn: OprSortColumn,
    sortAscending: Boolean,
    onSortChange: (OprSortColumn, Boolean) -> Unit,
    innerPadding: PaddingValues,
    onOpenOprLink: () -> Unit,
    onTeamClick: (String) -> Unit,
) {
    val teamKeys =
        oprs.oprs.keys
            .union(oprs.dprs.keys)
            .union(oprs.ccwms.keys)
            .toList()

    val sortedTeams =
        remember(oprs, sortColumn, sortAscending) {
            teamKeys.sortedWith { a, b ->
                val result =
                    when (sortColumn) {
                        OprSortColumn.TEAM -> {
                            val teamA = a.teamNumber.toIntOrNull() ?: 0
                            val teamB = b.teamNumber.toIntOrNull() ?: 0
                            teamA.compareTo(teamB)
                        }
                        OprSortColumn.OPR -> (oprs.oprs[a] ?: 0.0).compareTo(oprs.oprs[b] ?: 0.0)
                        OprSortColumn.DPR -> (oprs.dprs[a] ?: 0.0).compareTo(oprs.dprs[b] ?: 0.0)
                        OprSortColumn.CCWM -> (oprs.ccwms[a] ?: 0.0).compareTo(oprs.ccwms[b] ?: 0.0)
                    }
                if (sortAscending) result else -result
            }
        }

    // Numeric columns all sort descending first — the interesting end of an OPR is the top.
    val onValueSortClick: (OprSortColumn) -> Unit = { column ->
        if (sortColumn == column) {
            onSortChange(column, !sortAscending)
        } else {
            onSortChange(column, false)
        }
    }

    // Team numbers are links, so Tab needs the header ordered before them.
    val headerFocus = rememberStickyHeaderFocusOrder()
    val scrollbarState = rememberLazyListState()
    LazyColumn(
        state = scrollbarState,
        modifier =
            Modifier
                .fillMaxSize()
                .stickyHeaderFocusOrder(headerFocus)
                .verticalScrollbar(
                    scrollbarState,
                    PaddingValues(bottom = innerPadding.calculateBottomPadding()),
                ),
        contentPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding()),
    ) {
        tabOrderedStickyHeader(headerFocus) {
            InsightsTableHeaderRow {
                TableHeaderCell(
                    text = "Team",
                    column = OPR_TEAM_COLUMN,
                    sorted = sortColumn == OprSortColumn.TEAM,
                    ascending = sortAscending,
                    onSortClick = {
                        if (sortColumn == OprSortColumn.TEAM) {
                            onSortChange(OprSortColumn.TEAM, !sortAscending)
                        } else {
                            onSortChange(OprSortColumn.TEAM, true)
                        }
                    },
                )
                TableHeaderCell(
                    text = "OPR",
                    column = OPR_VALUE_COLUMN,
                    sorted = sortColumn == OprSortColumn.OPR,
                    ascending = sortAscending,
                    onSortClick = { onValueSortClick(OprSortColumn.OPR) },
                )
                TableHeaderCell(
                    text = "DPR",
                    column = OPR_VALUE_COLUMN,
                    sorted = sortColumn == OprSortColumn.DPR,
                    ascending = sortAscending,
                    onSortClick = { onValueSortClick(OprSortColumn.DPR) },
                )
                TableHeaderCell(
                    text = "CCWM",
                    column = OPR_VALUE_COLUMN,
                    sorted = sortColumn == OprSortColumn.CCWM,
                    ascending = sortAscending,
                    onSortClick = { onValueSortClick(OprSortColumn.CCWM) },
                )
            }
        }

        items(sortedTeams) { teamKey ->
            Column(modifier = Modifier.tableWidth()) {
                val opr = oprs.oprs[teamKey] ?: 0.0
                val dpr = oprs.dprs[teamKey] ?: 0.0
                val ccwm = oprs.ccwms[teamKey] ?: 0.0
                InsightsTableDataRow(
                    description = oprRowDescription(teamKey.teamNumber, opr, dpr, ccwm),
                ) {
                    TableTeamCell(teamKey, OPR_TEAM_COLUMN, onTeamClick)
                    TableDataCell(text = formatStatValue(opr), column = OPR_VALUE_COLUMN)
                    TableDataCell(text = formatStatValue(dpr), column = OPR_VALUE_COLUMN)
                    TableDataCell(text = formatStatValue(ccwm), column = OPR_VALUE_COLUMN)
                }
                HorizontalDivider()
            }
        }

        item {
            OprLearnMoreLink(onClick = onOpenOprLink)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun COPRView(
    statName: String,
    coprData: Map<String, Double>,
    sortColumn: CoprSortColumn,
    sortAscending: Boolean,
    onSortChange: (CoprSortColumn, Boolean) -> Unit,
    innerPadding: PaddingValues,
    onOpenOprLink: () -> Unit,
    onTeamClick: (String) -> Unit,
) {
    val teamKeys = coprData.keys.toList()

    val sortedTeams =
        remember(coprData, sortColumn, sortAscending) {
            teamKeys.sortedWith { a, b ->
                val result =
                    when (sortColumn) {
                        CoprSortColumn.TEAM -> {
                            val teamA = a.teamNumber.toIntOrNull() ?: 0
                            val teamB = b.teamNumber.toIntOrNull() ?: 0
                            teamA.compareTo(teamB)
                        }
                        CoprSortColumn.VALUE -> (coprData[a] ?: 0.0).compareTo(coprData[b] ?: 0.0)
                    }
                if (sortAscending) result else -result
            }
        }

    // Team numbers are links, so Tab needs the header ordered before them.
    val headerFocus = rememberStickyHeaderFocusOrder()
    val scrollbarState = rememberLazyListState()
    LazyColumn(
        state = scrollbarState,
        modifier =
            Modifier
                .fillMaxSize()
                .stickyHeaderFocusOrder(headerFocus)
                .verticalScrollbar(
                    scrollbarState,
                    PaddingValues(bottom = innerPadding.calculateBottomPadding()),
                ),
        contentPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding()),
    ) {
        tabOrderedStickyHeader(headerFocus) {
            InsightsTableHeaderRow {
                TableHeaderCell(
                    text = "Team",
                    column = COPR_TEAM_COLUMN,
                    sorted = sortColumn == CoprSortColumn.TEAM,
                    ascending = sortAscending,
                    onSortClick = {
                        if (sortColumn == CoprSortColumn.TEAM) {
                            onSortChange(CoprSortColumn.TEAM, !sortAscending)
                        } else {
                            onSortChange(CoprSortColumn.TEAM, true)
                        }
                    },
                )
                TableHeaderCell(
                    text = statName,
                    column = COPR_VALUE_COLUMN,
                    sorted = sortColumn == CoprSortColumn.VALUE,
                    ascending = sortAscending,
                    onSortClick = {
                        if (sortColumn == CoprSortColumn.VALUE) {
                            onSortChange(CoprSortColumn.VALUE, !sortAscending)
                        } else {
                            onSortChange(CoprSortColumn.VALUE, false)
                        }
                    },
                )
            }
        }

        items(sortedTeams) { teamKey ->
            Column(modifier = Modifier.tableWidth()) {
                val value = coprData[teamKey] ?: 0.0
                InsightsTableDataRow(
                    description = coprRowDescription(teamKey.teamNumber, statName, value),
                ) {
                    TableTeamCell(teamKey, COPR_TEAM_COLUMN, onTeamClick)
                    TableDataCell(text = formatStatValue(value), column = COPR_VALUE_COLUMN)
                }
                HorizontalDivider()
            }
        }

        item {
            OprLearnMoreLink(onClick = onOpenOprLink)
        }
    }
}

/** The "Learn more about OPR" link under each table; it leaves the app for the browser. */
@Composable
private fun OprLearnMoreLink(onClick: () -> Unit) {
    Text(
        text = "Learn more about OPR",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.primary,
        modifier =
            Modifier
                .tableWidth()
                .wrapContentWidth(Alignment.Start)
                .paddedClickable(
                    MaterialTheme.shapes.small,
                    horizontal = 16.dp,
                    vertical = 16.dp,
                    onClickLabel = "Open in browser",
                    onClick = onClick,
                ),
    )
}

/** The header row shared by the OPR and COPR tables: the indigo band and the row's own inset. */
@Composable
private fun InsightsTableHeaderRow(cells: @Composable RowScope.() -> Unit) {
    // The sort bands sit on the header blue, so their focus ring uses brand colors.
    BrandFocusRing(BrandHeaderContainer) {
        Row(
            modifier =
                Modifier
                    .tableWidth()
                    .blocksRowsBeneath()
                    .background(BrandHeaderContainer)
                    .padding(horizontal = TABLE_ROW_PADDING, vertical = 8.dp)
                    // Every insights header is the same height, whether or not it sorts.
                    .heightIn(min = 48.dp)
                    // Header cells fill this height, so every sort band matches the tallest cell.
                    .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            cells()
        }
    }
}

/**
 * A data row of an insights table. It is one focus stop read as [description], since focus skips
 * the sticky header's column labels.
 */
@Composable
private fun InsightsTableDataRow(
    description: String,
    cells: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                // The plain cells clear their own semantics, so the row reads as one stop; the team
                // cell stays a separate target.
                .semantics(mergeDescendants = true) { contentDescription = description }
                .padding(horizontal = TABLE_ROW_PADDING, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        cells()
    }
}

/**
 * A column's header cell. Pass [onSortClick] to make the column sortable.
 *
 * The sort target is a rounded band spanning the whole column. It bleeds past the label's edge so
 * the label keeps 8dp of room inside it while staying [COLUMN_GUTTER] from the column edge, in
 * line with the data cells below. The header row's height is set by its 48.dp minimum, so the
 * vertical padding does not change the header's layout, and every cell fills that height.
 *
 * A numeric column right-aligns its label onto the values' shared right edge (matching the data
 * cells below) and leads it with the sort carat, so the carat sits to the label's left and does not
 * disrupt that right edge. A text column keeps a start-aligned label with a trailing sort carat.
 *
 * Why right-align numerics but not the team column: Material 3 ships no data-table component, so
 * the governing spec is Material 2 — Data tables, "Text alignment": right-align numeric columns,
 * left-align text (https://m2.material.io/components/data-tables). The team number is left-aligned
 * because it is an identifier (nominal — a label made of digits, like a jersey number), not a
 * measured quantity scanned by magnitude, so the numeric rule does not apply to it. Leading the
 * sort carat on a right-aligned header follows Material Components' numeric header-cell + sort
 * handling (material-components-web `2139200`).
 */
@Composable
private fun RowScope.TableHeaderCell(
    text: String,
    column: TableColumn,
    sorted: Boolean = false,
    ascending: Boolean = false,
    onSortClick: (() -> Unit)? = null,
) {
    val sortTarget =
        if (onSortClick == null) {
            Modifier.padding(horizontal = COLUMN_GUTTER)
        } else {
            Modifier.sortableHeader(
                shape = MaterialTheme.shapes.small,
                label = text,
                sorted = sorted,
                ascending = ascending,
                gutter = COLUMN_GUTTER,
                labelAtEnd = column.numeric,
                onClick = onSortClick,
            )
        }
    Row(
        modifier =
            Modifier
                .weight(column.weight)
                .fillMaxHeight()
                .then(sortTarget)
                .padding(vertical = 8.dp),
        horizontalArrangement = if (column.numeric) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (sorted && column.numeric) {
            SortIndicator(ascending)
        }
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            color = OnBrand,
        )
        if (sorted && !column.numeric) {
            SortIndicator(ascending)
        }
    }
}

/** A column's data cell, aligned and styled from the same [TableColumn] as its header. */
@Composable
private fun RowScope.TableDataCell(
    text: String,
    column: TableColumn,
) {
    val style = MaterialTheme.typography.bodyLarge
    Text(
        text = text,
        modifier =
            Modifier
                .weight(column.weight)
                .padding(horizontal = COLUMN_GUTTER)
                .clearAndSetSemantics {},
        style = if (column.numeric) style.copy(fontFeatureSettings = TABULAR_FIGURES) else style,
        textAlign = if (column.numeric) TextAlign.End else TextAlign.Start,
    )
}

/** A data row's team number, a link to the team at this event like the rankings table's. */
@Composable
private fun RowScope.TableTeamCell(
    teamKey: String,
    column: TableColumn,
    onTeamClick: (String) -> Unit,
) {
    Text(
        text = teamKey.teamNumber,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier =
            Modifier
                .weight(column.weight)
                .bleedVertically(TEAM_TARGET_BLEED)
                .tableCellTarget(
                    shape = MaterialTheme.shapes.small,
                    gutter = COLUMN_GUTTER,
                    labelAtEnd = false,
                    interaction =
                        Modifier.returnsFocus().handCursor().clickable(
                            onClickLabel = teamCellClickLabel(teamKey),
                            role = Role.Button,
                        ) { onTeamClick(teamKey) },
                ).padding(vertical = TEAM_TARGET_BLEED),
    )
}

@Composable
private fun SortIndicator(ascending: Boolean) {
    Icon(
        imageVector = if (ascending) TbaIcons.ArrowDropUp else TbaIcons.ArrowDropDown,
        // The header cell's stateDescription announces the sort.
        contentDescription = null,
        tint = OnBrand,
    )
}

/** What the stat type menu and band call [statType], in sentence case. */
internal fun statTypeLabel(statType: StatType): String =
    when (statType) {
        StatType.StandardOPRs -> "OPRs"
        StatType.QualInsights -> "Qual insights"
        StatType.PlayoffInsights -> "Playoff insights"
        is StatType.COPR -> statType.statName
    }

/** Every view the stat type menu offers, in order: the three fixed views, then each component OPR. */
internal fun statTypeOptions(availableCoprStats: List<String>): List<StatType> =
    listOf(StatType.StandardOPRs, StatType.QualInsights, StatType.PlayoffInsights) +
        availableCoprStats.map { StatType.COPR(it) }

/** The stat type menu's entries for [options], each labelled as the band would name it. */
internal fun statTypeMenuEntries(options: List<StatType>): List<SectionHeaderInfo> =
    options.mapIndexed { index, type ->
        SectionHeaderInfo(key = statTypeLabel(type), label = statTypeLabel(type), itemIndex = index)
    }

/** The view the menu entry [entry] picks out of [options]. */
internal fun statTypeForEntry(
    options: List<StatType>,
    entry: SectionHeaderInfo,
): StatType = options[entry.itemIndex]

/** The view the tab opens on: the first of OPRs, qual insights, playoff insights and COPRs with data. */
internal fun defaultStatType(
    oprs: EventOPRs?,
    coprs: EventCOPRs?,
    insights: EventInsights?,
): StatType =
    when {
        oprs != null && oprs.oprs.isNotEmpty() -> StatType.StandardOPRs
        insights?.qual != null -> StatType.QualInsights
        insights?.playoff != null -> StatType.PlayoffInsights
        coprs != null && coprs.coprs.isNotEmpty() -> StatType.COPR(coprs.coprs.keys.first())
        else -> StatType.StandardOPRs
    }

/** Whether [info] is the menu entry for the view labelled [label], which the menu marks. */
internal fun isCurrentStatEntry(
    info: SectionHeaderInfo,
    label: String,
): Boolean = info.label == label

/**
 * The band above every insights table that names the current view and opens a menu of every view,
 * marking the current one. It stays put while the table under it swaps, so keyboard focus stays on
 * it.
 *
 * The band is [BrandBandContainer], a step between the tab row's blue and the header row's, and the
 * view's name is an outlined chip with a dropdown arrow, so it reads as a control rather than a
 * third header row. The whole band is the click target, as a [SectionHeader] is.
 */
@Composable
private fun StatTypeSelector(
    current: StatType,
    availableCoprStats: List<String>,
    onSelect: (StatType) -> Unit,
) {
    val options = remember(availableCoprStats) { statTypeOptions(availableCoprStats) }
    val entries = remember(options) { statTypeMenuEntries(options) }
    val label = statTypeLabel(current)
    var menuExpanded by remember { mutableStateOf(false) }

    BrandFocusRing(BrandBandContainer) {
        Box(
            modifier =
                Modifier
                    .tableWidth()
                    .readingBand(BrandBandContainer)
                    .handCursor()
                    .clickable(
                        interactionSource = null,
                        indication = OnBrandRipple,
                        onClickLabel = "Change stat type",
                        role = Role.DropdownList,
                    ) { menuExpanded = true },
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Drawn, not a chip of its own: the band is the one click target and focus stop.
                Row(
                    modifier =
                        Modifier
                            .weight(1f, fill = false)
                            .heightIn(min = 32.dp)
                            .border(1.dp, OnBrandOutline, MaterialTheme.shapes.small)
                            .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        // OnBrandMuted, the week chips' label, is under 4.5:1 on this blue.
                        color = OnBrand,
                        modifier = Modifier.weight(1f, fill = false).semantics { heading() },
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = TbaIcons.ArrowDropDown,
                        contentDescription = null,
                        tint = OnBrand,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
            ) {
                SurfaceFocusRing {
                    entries.forEach { info ->
                        val isSelected = isCurrentStatEntry(info, label)
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = info.label,
                                    fontWeight =
                                        if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color =
                                        if (isSelected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onSelect(statTypeForEntry(options, info))
                            },
                            modifier = Modifier.handCursor().selectedIfCurrent(isSelected),
                        )
                    }
                }
            }
        }
    }
}
