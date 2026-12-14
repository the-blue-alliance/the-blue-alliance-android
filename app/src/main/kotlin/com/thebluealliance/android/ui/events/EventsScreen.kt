package com.thebluealliance.android.ui.events

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thebluealliance.android.ui.common.EmptyBox
import com.thebluealliance.android.ui.common.SidewaysBringIntoView
import com.thebluealliance.android.ui.common.StateContent
import com.thebluealliance.android.ui.common.UiState
import com.thebluealliance.android.ui.components.EventRow
import com.thebluealliance.android.ui.components.FastScrollbar
import com.thebluealliance.android.ui.components.ListItemType
import com.thebluealliance.android.ui.components.LocalNavigationRailShown
import com.thebluealliance.android.ui.components.ReadingWidthBox
import com.thebluealliance.android.ui.components.SectionHeader
import com.thebluealliance.android.ui.components.TBATopAppBar
import com.thebluealliance.android.ui.components.TopBarAction
import com.thebluealliance.android.ui.components.TopBarYearPicker
import com.thebluealliance.android.ui.components.TopLevelContentWindowInsets
import com.thebluealliance.android.ui.components.handCursor
import com.thebluealliance.android.ui.components.onlyBottom
import com.thebluealliance.android.ui.components.pageBackground
import com.thebluealliance.android.ui.components.readingBand
import com.thebluealliance.android.ui.components.verticalWheelScrollsSideways
import com.thebluealliance.android.ui.components.withoutBottom
import com.thebluealliance.android.ui.theme.OnBrand
import com.thebluealliance.android.ui.theme.OnBrandMuted
import com.thebluealliance.android.ui.theme.OnBrandOutline
import com.thebluealliance.android.ui.theme.TbaIcons
import com.thebluealliance.android.ui.theme.brandFocusRing
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Sentinel for [scrollOverride] indicating a scroll-to-favorites is in progress. */
private const val SCROLL_TO_FAVORITES = "\u0000"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventsScreen(
    viewModel: EventsViewModel,
    onNavigateToEvent: (String) -> Unit,
    onNavigateToSearch: () -> Unit,
    reselectFlow: Flow<Unit>,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedYear by viewModel.selectedYear.collectAsStateWithLifecycle()
    val maxYear by viewModel.maxYear.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    var yearDropdownExpanded by remember { mutableStateOf(false) }
    LaunchedEffect(reselectFlow) {
        reselectFlow.collect {
            listState.animateScrollToItem(0)
        }
    }

    Scaffold(
        contentWindowInsets = TopLevelContentWindowInsets,
        topBar = {
            TBATopAppBar(
                onRefresh = viewModel::refreshEvents,
                isRefreshing = isRefreshing && uiState !is UiState.Loading,
                title = {
                    TopBarYearPicker(
                        selectedYear = selectedYear,
                        years = (maxYear downTo 1992).toList(),
                        onYearSelected = viewModel::selectYear,
                        title = { Text("Events") },
                    )
                },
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
            onRefresh = viewModel::refreshEvents,
            modifier =
                Modifier
                    .pageBackground()
                    .padding(innerPadding.withoutBottom())
                    .fillMaxSize(),
            empty = { EmptyBox("No events found for $selectedYear") },
        ) { data ->
            EventsList(
                sections = data.sections,
                favoriteEventKeys = data.favoriteEventKeys,
                selectedYear = selectedYear,
                onNavigateToEvent = onNavigateToEvent,
                listState = listState,
                reselectFlow = reselectFlow,
                contentPadding = innerPadding.onlyBottom(),
            )
        }
    }
}

@Composable
private fun EventsList(
    sections: List<EventSection>,
    favoriteEventKeys: Set<String>,
    selectedYear: Int,
    onNavigateToEvent: (String) -> Unit,
    listState: LazyListState,
    reselectFlow: Flow<Unit>,
    contentPadding: PaddingValues,
) {
    val allEvents = remember(sections) { sections.flatMap { it.events } }
    val today = remember { LocalDate.now() }

    val favoriteEvents =
        remember(allEvents, favoriteEventKeys) {
            if (favoriteEventKeys.isEmpty()) {
                emptyList()
            } else {
                allEvents.filter { it.key in favoriteEventKeys }
            }
        }
    val hasFavorites = favoriteEvents.isNotEmpty()

    val weekChipLabels =
        remember(sections) {
            sections.map { it.label }
        }

    val currentTarget =
        remember(sections, favoriteEventKeys, today, selectedYear) {
            autoscrollTarget(sections, favoriteEventKeys, today, selectedYear)
        }
    val latestTarget by rememberUpdatedState(currentTarget)

    val headerInfos =
        remember(sections, favoriteEventKeys) {
            buildHeaderInfos(sections, favoriteEventKeys)
        }

    val weekChipLabelSet = remember(weekChipLabels) { weekChipLabels.toSet() }

    // Programmatic scroll override — locks chip highlight to prevent flickering.
    // SCROLL_TO_FAVORITES sentinel means "star is selected, no week chip".
    // Any other non-null value is the week label override.
    // null means "use scroll-position tracking".
    var scrollOverride by remember { mutableStateOf<String?>(null) }

    val effectiveLabel by remember(headerInfos, weekChipLabelSet, weekChipLabels) {
        derivedStateOf {
            scrollOverride?.let {
                return@derivedStateOf if (it == SCROLL_TO_FAVORITES) null else it
            }
            if (!listState.canScrollForward && weekChipLabels.isNotEmpty()) {
                return@derivedStateOf weekChipLabels.last()
            }
            val firstVisible = listState.firstVisibleItemIndex
            val currentHeader = headerInfos.lastOrNull { it.itemIndex <= firstVisible }
            val label = currentHeader?.label
            if (label != null && label in weekChipLabelSet) label else null
        }
    }
    val effectiveFavoritesSelected by remember(favoriteEvents) {
        derivedStateOf {
            if (scrollOverride == SCROLL_TO_FAVORITES) return@derivedStateOf true
            if (scrollOverride != null) return@derivedStateOf false
            favoriteEvents.isNotEmpty() &&
                listState.firstVisibleItemIndex <= favoriteEvents.size
        }
    }
    val coroutineScope = rememberCoroutineScope()

    // Scrolls list to a section header and locks chip highlight until animation completes.
    suspend fun animateToHeader(label: String) {
        scrollOverride = label
        val targetKey = "header_$label"
        val target = headerInfos.find { it.key == targetKey }
        if (target != null) {
            try {
                listState.animateScrollToItem(target.itemIndex)
            } finally {
                scrollOverride = null
            }
        } else {
            scrollOverride = null
        }
    }

    // Scrolls to the current week (or this month's offseason events), keeping its chip lit.
    suspend fun animateToTarget(target: AutoscrollTarget) {
        scrollOverride = target.chipLabel
        try {
            listState.animateScrollToItem(target.itemIndex)
        } finally {
            scrollOverride = null
        }
    }

    // Reset scroll position when year changes (but not on initial composition/back navigation)
    var previousYear by rememberSaveable { mutableIntStateOf(selectedYear) }
    LaunchedEffect(selectedYear) {
        if (selectedYear != previousYear) {
            previousYear = selectedYear
            listState.scrollToItem(0)
        }
    }

    // Auto-select current week on first load
    var hasAutoSelected by rememberSaveable(selectedYear) { mutableStateOf(false) }
    // Keyed on whether there is a target, not on the target: favorites and fresh events loading
    // during the scroll move its index, and restarting here would cancel the scroll partway.
    val hasTarget = currentTarget != null
    LaunchedEffect(selectedYear, hasTarget) {
        val target = latestTarget
        if (!hasAutoSelected && target != null) {
            hasAutoSelected = true
            animateToTarget(target)
        }
    }

    // Tab reselect: scroll to current week (or top if no current week)
    LaunchedEffect(reselectFlow) {
        reselectFlow.collect {
            val target = latestTarget
            if (target != null) {
                animateToTarget(target)
            } else {
                scrollOverride = SCROLL_TO_FAVORITES
                try {
                    listState.animateScrollToItem(0)
                } finally {
                    scrollOverride = null
                }
            }
        }
    }

    fun scrollToWeek(label: String) {
        coroutineScope.launch { animateToHeader(label) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        WeekFilterChips(
            weekLabels = weekChipLabels,
            selectedLabel = effectiveLabel,
            onWeekSelected = ::scrollToWeek,
            hasFavorites = hasFavorites,
            isFavoritesSelected = effectiveFavoritesSelected,
            onFavoritesSelected = {
                coroutineScope.launch {
                    scrollOverride = SCROLL_TO_FAVORITES
                    try {
                        listState.animateScrollToItem(0)
                    } finally {
                        scrollOverride = null
                    }
                }
            },
        )

        FastScrollbar(
            listState = listState,
            modifier = Modifier.weight(1f),
            contentPadding = contentPadding,
        ) {
            ReadingWidthBox(contentPadding, Modifier.fillMaxSize()) { readingPadding ->
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = readingPadding,
                ) {
                    // Top-level Favorites section
                    if (favoriteEvents.isNotEmpty()) {
                        item(key = "favorites_header", contentType = ListItemType.SectionHeader) {
                            SectionHeader(label = "Favorites")
                        }
                        items(
                            favoriteEvents,
                            key = { "fav_top_${it.key}" },
                            contentType = { ListItemType.EventRow },
                        ) { event ->
                            EventRow(event = event, onClick = { onNavigateToEvent(event.key) })
                        }
                    }
                    // Week sections
                    sections.forEach { section ->
                        val headerKey = "header_${section.label}"
                        item(key = headerKey, contentType = ListItemType.SectionHeader) {
                            SectionHeader(label = section.label)
                        }
                        // Per-week favorites sub-section
                        val sectionFavorites = section.events.filter { it.key in favoriteEventKeys }
                        if (sectionFavorites.isNotEmpty()) {
                            item(
                                key = "${headerKey}_sub_Favorites",
                                contentType = ListItemType.SubSectionHeader,
                            ) {
                                SubSectionHeader(label = "Favorites")
                            }
                            items(
                                sectionFavorites,
                                key = { "fav_${section.label}_${it.key}" },
                                contentType = { ListItemType.EventRow },
                            ) { event ->
                                EventRow(event = event, onClick = { onNavigateToEvent(event.key) })
                            }
                        }
                        section.subSections.forEach { subSection ->
                            if (subSection.label.isNotEmpty()) {
                                item(
                                    key = "${headerKey}_sub_${subSection.label}",
                                    contentType = ListItemType.SubSectionHeader,
                                ) {
                                    SubSectionHeader(label = subSection.label)
                                }
                            }
                            items(
                                subSection.events,
                                key = { it.key },
                                contentType = { ListItemType.EventRow },
                            ) { event ->
                                EventRow(event = event, onClick = { onNavigateToEvent(event.key) })
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Where the first chip starts: the app bar's 16dp start inset, which the list's text shares.
 * Beside the navigation rail that puts it under the title; on phones, under the lamp.
 */
private val ChipRowStartInset = 16.dp

@Composable
private fun WeekFilterChips(
    weekLabels: List<String>,
    selectedLabel: String?,
    onWeekSelected: (String) -> Unit,
    hasFavorites: Boolean = false,
    isFavoritesSelected: Boolean = false,
    onFavoritesSelected: () -> Unit = {},
) {
    if (weekLabels.isEmpty()) return

    val chipRowState = rememberLazyListState()

    // Scroll chip row: to selected chip, or to start when favorites is active
    LaunchedEffect(selectedLabel, isFavoritesSelected, weekLabels) {
        if (isFavoritesSelected) {
            chipRowState.animateScrollToItem(0)
        } else if (selectedLabel != null) {
            val index = weekLabels.indexOf(selectedLabel)
            if (index >= 0) {
                chipRowState.animateScrollToItem(maxOf(0, index - 1))
            }
        }
    }

    // Flat chips drawn straight onto the primaryContainer app bar. Their transparent container has two
    // consequences the call sites below opt out of:
    //  - a shadow shows through it, so the chips pass `elevation = null` — M3's default 1.dp
    //    hover elevation otherwise renders as a dark blotch across the chip;
    //  - `contentColorFor(Color.Transparent)` is unspecified, so the hover/press state layers
    //    inherit the ambient content color (near-black onSurface) and darken the chip. The
    //    OnBrand LocalContentColor below makes them lighten it, as TBATabRow's tabs do.
    // Read here: the fade below draws in a DrawScope, which can't read the theme.
    val barColor = MaterialTheme.colorScheme.primaryContainer
    val weekChipColors =
        FilterChipDefaults.filterChipColors(
            containerColor = Color.Transparent,
            labelColor = OnBrandMuted,
            selectedContainerColor = OnBrand,
            selectedLabelColor = MaterialTheme.colorScheme.primaryContainer,
        )
    val weekChipBorder =
        FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = false,
            borderColor = OnBrandOutline,
            selectedBorderColor = Color.Transparent,
        )

    CompositionLocalProvider(
        LocalContentColor provides OnBrand,
        LocalRippleConfiguration provides brandFocusRing(barColor),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        val overlapPx = 4.dp.roundToPx()
                        layout(placeable.width, (placeable.height - overlapPx).coerceAtLeast(0)) {
                            placeable.placeRelative(0, -overlapPx)
                        }
                    },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (hasFavorites) {
                FilterChip(
                    selected = isFavoritesSelected,
                    onClick = onFavoritesSelected,
                    label = {
                        Icon(
                            TbaIcons.Star,
                            contentDescription = "Favorites",
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    modifier =
                        Modifier.handCursor().padding(
                            start = ChipRowStartInset,
                            bottom = 4.dp,
                        ),
                    colors = weekChipColors,
                    elevation = null,
                    border = weekChipBorder,
                )
                // Vertical divider between pinned star and scrollable chips
                Box(
                    modifier =
                        Modifier
                            .padding(start = 8.dp, bottom = 4.dp)
                            .height(24.dp)
                            .width(1.dp)
                            .background(
                                OnBrand.copy(alpha = 0.3f),
                            ),
                )
            }
            val fadeWidth = 24.dp
            // Beside the rail a chip scrolled part-way off the start reads as cut by the rail's
            // edge, so the start fades there as it does under the pinned star.
            val fadeStart = hasFavorites || LocalNavigationRailShown.current
            // Chips scroll into the whole row: the Retry snackbar covers the screen's bottom.
            SidewaysBringIntoView {
                LazyRow(
                    state = chipRowState,
                    modifier =
                        Modifier
                            .weight(1f)
                            .verticalWheelScrollsSideways(chipRowState)
                            .then(
                                if (fadeStart) {
                                    Modifier.drawWithContent {
                                        drawContent()
                                        if (chipRowState.canScrollBackward) {
                                            val solidZone = 4.dp.toPx()
                                            val totalWidth = fadeWidth.toPx()
                                            drawRect(
                                                brush =
                                                    Brush.horizontalGradient(
                                                        colorStops =
                                                            arrayOf(
                                                                0f to barColor,
                                                                solidZone / totalWidth to barColor,
                                                                1f to Color.Transparent,
                                                            ),
                                                        endX = totalWidth,
                                                    ),
                                                size = size.copy(width = totalWidth),
                                            )
                                        }
                                    }
                                } else {
                                    Modifier
                                },
                            ),
                    contentPadding =
                        PaddingValues(
                            // After the star, the divider already spaces the first chip.
                            start = if (hasFavorites) 8.dp else ChipRowStartInset,
                            end = 12.dp,
                            bottom = 4.dp,
                        ),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(weekLabels.size) { index ->
                        val label = weekLabels[index]
                        FilterChip(
                            selected = selectedLabel == label && !isFavoritesSelected,
                            onClick = { onWeekSelected(label) },
                            label = { Text(label) },
                            colors = weekChipColors,
                            elevation = null,
                            border = weekChipBorder,
                            modifier = Modifier.handCursor(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SubSectionHeader(label: String) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .readingBand(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
