package com.thebluealliance.android.ui.events.detail.tabs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.thebluealliance.android.R
import com.thebluealliance.android.domain.model.CmpAdvancement
import com.thebluealliance.android.domain.model.Event
import com.thebluealliance.android.domain.model.EventAdvancementPoints
import com.thebluealliance.android.domain.model.Team
import com.thebluealliance.android.ui.common.EmptyBox
import com.thebluealliance.android.ui.common.LoadingBox
import com.thebluealliance.android.ui.components.TableColumnGutter
import com.thebluealliance.android.ui.components.TableIconWidth
import com.thebluealliance.android.ui.components.TableRankWidth
import com.thebluealliance.android.ui.components.TableRowDivider
import com.thebluealliance.android.ui.components.TableRowPadding
import com.thebluealliance.android.ui.components.expandableRow
import com.thebluealliance.android.ui.components.paddedClickable
import com.thebluealliance.android.ui.components.tableDetailPadding
import com.thebluealliance.android.ui.components.tableRankLabel
import com.thebluealliance.android.ui.components.tableWidth
import com.thebluealliance.android.ui.components.verticalScrollbar
import com.thebluealliance.android.ui.components.viewTeamClickLabel
import com.thebluealliance.android.ui.theme.TBAMotionTokens
import com.thebluealliance.android.ui.theme.TbaIcons
import com.thebluealliance.android.util.teamNumber

internal fun advancementBreakdownRows(
    points: EventAdvancementPoints,
    isDistrictEvent: Boolean,
): List<Pair<String, Int>> =
    buildList {
        add("Qualification" to points.qualPoints)
        add((if (isDistrictEvent) "Elimination" else "Playoff") to points.elimPoints)
        add("Alliance" to points.alliancePoints)
        add("Awards" to points.awardPoints)
        if (!isDistrictEvent) {
            add("Team age" to points.rookieBonus)
        }
    }

@Composable
fun EventAdvancementTab(
    advancementPoints: List<EventAdvancementPoints>?,
    event: Event?,
    teams: List<Team>?,
    regionalCmpAdvancementByTeam: Map<String, CmpAdvancement> = emptyMap(),
    onTeamClick: (String) -> Unit = {},
    innerPadding: PaddingValues = PaddingValues.Zero,
) {
    if (advancementPoints == null) {
        LoadingBox(
            modifier = Modifier.padding(innerPadding),
        )
        return
    }
    if (advancementPoints.isEmpty()) {
        EmptyBox(
            modifier = Modifier.padding(innerPadding),
            message = if (event?.district != null) "No district points" else "No regional points",
        )
        return
    }
    val isDistrictEvent = event?.district != null
    val teamsByKey = remember(teams) { teams?.associateBy { it.key } ?: emptyMap() }
    val scrollbarState = rememberLazyListState()
    LazyColumn(
        state = scrollbarState,
        modifier = Modifier.fillMaxSize().verticalScrollbar(scrollbarState, innerPadding),
        contentPadding = innerPadding,
    ) {
        itemsIndexed(advancementPoints, key = { _, points -> points.teamKey }) { index, points ->
            val rank = index + 1
            val teamName = teamsByKey[points.teamKey]?.nickname
            Box(modifier = Modifier.tableWidth()) {
                AdvancementPointsItem(
                    rank = rank,
                    points = points,
                    teamName = teamName,
                    isDistrictEvent = isDistrictEvent,
                    cmpAdvancement =
                        if (isDistrictEvent) {
                            null
                        } else {
                            regionalCmpAdvancementByTeam[points.teamKey]
                        },
                    onTeamClick = onTeamClick,
                )
            }
        }
    }
}

@Composable
private fun AdvancementPointsItem(
    rank: Int,
    points: EventAdvancementPoints,
    teamName: String?,
    isDistrictEvent: Boolean,
    cmpAdvancement: CmpAdvancement?,
    onTeamClick: (String) -> Unit,
) {
    var expanded by rememberSaveable(points.teamKey) { mutableStateOf(false) }
    val rotationAngle by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = TBAMotionTokens.fastSpatialSpec(),
        label = "advancement_chevron_rotation",
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .expandableRow(expanded) { expanded = !expanded }
                    // 8.dp here + 2.dp inside the team-number tap target below keeps the
                    // row's overall height unchanged while the nested target grows. Each cell
                    // adds TableColumnGutter, so the text lands on the 16.dp margin.
                    .padding(horizontal = TableRowPadding, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = tableRankLabel(rank),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.width(TableRankWidth).padding(horizontal = TableColumnGutter),
            )
            Column(modifier = Modifier.weight(1f).padding(horizontal = TableColumnGutter)) {
                Text(
                    text = points.teamKey.teamNumber,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier =
                        Modifier.paddedClickable(
                            MaterialTheme.shapes.small,
                            vertical = 2.dp,
                            keepContentInPlace = true,
                            onClickLabel = viewTeamClickLabel(points.teamKey),
                        ) { onTeamClick(points.teamKey) },
                )
                if (teamName != null) {
                    Text(
                        text = teamName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            // Badge to the LEFT of the points total
            if (cmpAdvancement != null) {
                CmpAdvancementBadge(cmpAdvancement)
                Spacer(modifier = Modifier.width(TableColumnGutter))
            }
            Text(
                text = pluralStringResource(R.plurals.points_short, points.total, points.total),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = TableColumnGutter),
            )
            Icon(
                imageVector = TbaIcons.KeyboardArrowDown,
                // The row's stateDescription and click label already say this.
                contentDescription = null,
                modifier =
                    Modifier
                        .rotate(rotationAngle)
                        .padding(horizontal = TableColumnGutter)
                        .size(TableIconWidth),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter =
                expandVertically(
                    animationSpec = TBAMotionTokens.defaultSpatialSpec(),
                ) + fadeIn(TBAMotionTokens.defaultEffectsSpec()),
            exit =
                shrinkVertically(
                    animationSpec = TBAMotionTokens.defaultSpatialSpec(),
                ) + fadeOut(TBAMotionTokens.fastEffectsSpec()),
        ) {
            // Labels start on the rank's edge and values end on the total's, inside the table.
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(
                            tableDetailPadding(trailingIcon = true, leadingCell = TableRankWidth),
                        ).padding(bottom = 8.dp),
            ) {
                advancementBreakdownRows(points, isDistrictEvent).forEach { (label, value) ->
                    AdvancementBreakdownRow(label, value)
                }
                Spacer(modifier = Modifier.height(4.dp))
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Total",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = points.total.toString(),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                // Qualification detail row
                if (cmpAdvancement != null) {
                    val detail = cmpAdvancementDetail(cmpAdvancement)
                    if (detail != null) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "CMP qualification",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = detail,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }

        TableRowDivider()
    }
}

/** Returns a human-readable detail string describing how the team qualified, or null. */
private fun cmpAdvancementDetail(advancement: CmpAdvancement): String? =
    when (advancement) {
        is CmpAdvancement.EventQualified -> {
            val name = advancement.eventShortName ?: advancement.eventKey.ifBlank { null }
            name?.let { "via $it" }
        }
        is CmpAdvancement.PoolQualified -> "via Week ${advancement.week} pool"
        is CmpAdvancement.Qualified -> null
    }

@Composable
private fun CmpAdvancementBadge(advancement: CmpAdvancement) {
    Text(
        text = "CMP",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier =
            Modifier
                .background(
                    MaterialTheme.colorScheme.primaryContainer,
                    MaterialTheme.shapes.extraSmall,
                ).padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
internal fun AdvancementBreakdownRow(
    label: String,
    value: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp)
                .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}
