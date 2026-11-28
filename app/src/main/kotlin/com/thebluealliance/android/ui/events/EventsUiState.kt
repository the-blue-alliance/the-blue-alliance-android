package com.thebluealliance.android.ui.events

import com.thebluealliance.android.domain.INFO_SEPARATOR
import com.thebluealliance.android.domain.model.Event
import com.thebluealliance.android.domain.model.EventType
import com.thebluealliance.android.ui.components.SectionHeaderInfo
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

data class EventSubSection(
    val label: String,
    val events: List<Event>,
)

data class EventSection(
    val label: String,
    val subSections: List<EventSubSection>,
) {
    val events: List<Event> get() = subSections.flatMap { it.events }
}

data class EventsData(
    val sections: List<EventSection>,
    val favoriteEventKeys: Set<String> = emptySet(),
    val districtNames: Map<String, String> = emptyMap(),
)

/**
 * Coarse ordering buckets for event sections. Within [DATED], sections sort
 * chronologically by their earliest event, so a delayed "Week 17" lands after
 * Championship just like on the website.
 */
private enum class SectionRank {
    ACTIVE_PRESEASON,
    DATED,
    FINISHED_PRESEASON,
    OFFSEASON,
    OTHER,
}

private data class SectionKey(
    val rank: SectionRank,
    val label: String,
)

/** The API's week field is 0-indexed; humans say "Week 1", except for special years. */
fun weekLabel(
    year: Int,
    week: Int,
): String =
    when (year) {
        2016 -> "Week ${if (week == 0) "0.5" else week.toString()}"
        2021 ->
            when (week) {
                0 -> "Participation"
                6 -> "FIRST Innovation Challenge"
                7 -> "INFINITE RECHARGE At Home Challenge"
                8 -> "Game Design Challenge"
                else -> "Awards"
            }
        else -> "Week ${week + 1}"
    }

private fun eventSectionKey(
    event: Event,
    preseasonOver: Boolean,
): SectionKey {
    return when (event.type) {
        EventType.PRESEASON ->
            if (preseasonOver) {
                SectionKey(SectionRank.FINISHED_PRESEASON, "Preseason")
            } else {
                SectionKey(SectionRank.ACTIVE_PRESEASON, "Preseason")
            }
        EventType.REGIONAL, EventType.DISTRICT, EventType.DISTRICT_CHAMPIONSHIP,
        EventType.DISTRICT_CHAMPIONSHIP_DIVISION,
        -> {
            val week = event.week ?: return SectionKey(SectionRank.OTHER, "Other events")
            SectionKey(SectionRank.DATED, weekLabel(event.year, week))
        }
        EventType.CHAMPIONSHIP_DIVISION, EventType.CHAMPIONSHIP_FINALS ->
            SectionKey(SectionRank.DATED, "Championship")
        EventType.OFFSEASON -> SectionKey(SectionRank.OFFSEASON, OFFSEASON_LABEL)
        else -> {
            // Unknown type but has a week — group with regular weeks
            if (event.week != null) {
                SectionKey(SectionRank.DATED, weekLabel(event.year, event.week))
            } else {
                SectionKey(SectionRank.OTHER, "Other events")
            }
        }
    }
}

private val eventComparator: Comparator<Event> =
    compareBy({ it.startDate }, { it.district }, { it.name })

fun buildEventSections(
    events: List<Event>,
    today: LocalDate = LocalDate.now(),
    districtNames: Map<String, String> = emptyMap(),
): List<EventSection> {
    val lastPreseasonEnd =
        events
            .filter { it.type == EventType.PRESEASON }
            .mapNotNull { it.endDate?.let { d -> runCatching { LocalDate.parse(d) }.getOrNull() } }
            .maxOrNull()
    val preseasonOver = lastPreseasonEnd != null && today.isAfter(lastPreseasonEnd)

    return events
        .groupBy { eventSectionKey(it, preseasonOver) }
        .entries
        .sortedWith(
            compareBy(
                { it.key.rank },
                { entry ->
                    entry.value.mapNotNull { parseDate(it.startDate) }.minOrNull() ?: LocalDate.MAX
                },
            ),
        ).map { (key, sectionEvents) ->
            val sortedEvents = sectionEvents.sortedWith(eventComparator)
            val subSections = buildSubSections(sortedEvents, districtNames)
            EventSection(key.label, subSections)
        }
}

private fun buildSubSections(
    events: List<Event>,
    districtNames: Map<String, String>,
): List<EventSubSection> =
    buildList {
        val regionals =
            events
                .filter { it.district == null && it.type == EventType.REGIONAL }
                .sortedBy { it.name }
        if (regionals.isNotEmpty()) {
            add(EventSubSection("Regional events", regionals))
        }

        val others = events.filter { it.district == null && it.type != EventType.REGIONAL }
        if (others.isNotEmpty()) {
            val offseasons = others.filter { it.type == EventType.OFFSEASON }
            val nonOffseasonOthers = others.filter { it.type != EventType.OFFSEASON }

            if (offseasons.isNotEmpty()) {
                offseasons
                    .groupBy {
                        it.startDate
                            ?.let { s ->
                                runCatching { LocalDate.parse(s) }.getOrNull()
                            }?.month
                    }.forEach { (month, monthEvents) ->
                        val monthName =
                            month?.name?.lowercase()?.replaceFirstChar {
                                it.uppercase()
                            }
                        val label =
                            if (monthName !=
                                null
                            ) {
                                "$monthName offseason events"
                            } else {
                                "Offseason events"
                            }
                        add(EventSubSection(label, monthEvents))
                    }
            }

            if (nonOffseasonOthers.isNotEmpty()) {
                add(EventSubSection("", nonOffseasonOthers))
            }
        }

        val districts = events.filter { it.district != null }
        if (districts.isNotEmpty()) {
            districts
                .groupBy { it.district!! }
                .map { (districtKey, districtEvents) ->
                    val abbrev = districtKey.replace(Regex("^\\d{4}"), "").lowercase()
                    val name = districtNames[districtKey.lowercase()] ?: districtNames[abbrev]

                    var label = name ?: abbrev.uppercase()
                    if (label.isBlank()) label = districtKey

                    // Append "District" if we're falling back to a code/abbreviation
                    if (name == null && !label.contains("District", ignoreCase = true)) {
                        label = "$label District" // sentence-case-exempt: a district name
                    }

                    EventSubSection(label, districtEvents)
                }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
                .let { addAll(it) }
        }
    }

fun buildHeaderInfos(
    sections: List<EventSection>,
    favoriteEventKeys: Set<String>,
): List<SectionHeaderInfo> =
    buildList {
        var index = 0
        // Top-level Favorites section
        val totalFavorites =
            sections.sumOf { section ->
                section.events.count { it.key in favoriteEventKeys }
            }
        if (totalFavorites > 0) {
            add(SectionHeaderInfo("favorites_header", "Favorites", index))
            index += 1 + totalFavorites // header + favorite items
        }
        // Week sections
        sections.forEach { section ->
            val headerKey = "header_${section.label}"
            add(SectionHeaderInfo(headerKey, section.label, index))
            index += 1 // header item
            // Per-week favorites sub-section
            val favCount = section.events.count { it.key in favoriteEventKeys }
            if (favCount > 0) {
                index += 1 + favCount // sub-header + favorite items
            }
            // Regular sub-sections
            index +=
                section.subSections.sumOf {
                    (if (it.label.isNotEmpty()) 1 else 0) + it.events.size
                }
        }
    }

/** Where the app-open autoscroll lands: a list item, and the chip highlighted while it scrolls. */
data class AutoscrollTarget(
    val chipLabel: String,
    val itemIndex: Int,
)

/**
 * The app-open autoscroll (and tab reselect) target: the current week's section header, or in the
 * offseason the sub-header for this month's offseason events. A month with none falls forward to the
 * next month that has some, else back to the latest past one. [today] is the device's local date.
 * Returns null for other years and when there is no current week.
 */
fun autoscrollTarget(
    sections: List<EventSection>,
    favoriteEventKeys: Set<String>,
    today: LocalDate,
    selectedYear: Int,
): AutoscrollTarget? {
    val label =
        currentWeekChipLabel(sections.flatMap { it.events }, today, selectedYear) ?: return null
    val header =
        buildHeaderInfos(sections, favoriteEventKeys).find { it.key == "header_$label" }
            ?: return null
    val section = sections.first { it.label == label }
    val monthLabel =
        (if (label == OFFSEASON_LABEL) offseasonMonthLabel(section, today) else null)
            ?: return AutoscrollTarget(label, header.itemIndex)

    // Skip the section header and its favorites block, then every sub-section before the month's.
    var index = header.itemIndex + 1
    val favCount = section.events.count { it.key in favoriteEventKeys }
    if (favCount > 0) index += 1 + favCount
    for (subSection in section.subSections) {
        if (subSection.label == monthLabel) return AutoscrollTarget(label, index)
        index += (if (subSection.label.isNotEmpty()) 1 else 0) + subSection.events.size
    }
    return AutoscrollTarget(label, header.itemIndex)
}

private const val OFFSEASON_LABEL = "Offseason"

/** The label of the offseason month sub-section the autoscroll should land on, if any. */
internal fun offseasonMonthLabel(
    section: EventSection,
    today: LocalDate,
): String? {
    val months =
        section.subSections.mapNotNull { subSection ->
            if (subSection.label.isEmpty() ||
                subSection.events.any { it.type != EventType.OFFSEASON || it.district != null }
            ) {
                return@mapNotNull null
            }
            val month =
                subSection.events
                    .mapNotNull { parseDate(it.startDate)?.let(YearMonth::from) }
                    .distinct()
                    .singleOrNull() ?: return@mapNotNull null
            month to subSection.label
        }
    val now = YearMonth.from(today)
    return (
        months.firstOrNull { it.first == now }
            ?: months.filter { it.first.isAfter(now) }.minByOrNull { it.first }
            ?: months.filter { it.first.isBefore(now) }.maxByOrNull { it.first }
    )?.second
}

data class ThisWeekResult(
    val label: String,
    val subSections: List<EventSubSection>,
) {
    val events: List<Event> get() = subSections.flatMap { it.events }
}

/**
 * Computes "This Week" events using a hybrid approach:
 * - During regular season: uses the `week` field to find the current competition week
 * - During offseason/preseason: falls back to calendar-week overlap (Monday-Sunday)
 *
 * Returns null if no events match or if viewing a non-current year.
 */
fun computeThisWeekEvents(
    allEvents: List<Event>,
    today: LocalDate,
    selectedYear: Int,
    districtNames: Map<String, String> = emptyMap(),
): ThisWeekResult? {
    if (selectedYear != today.year) return null

    val currentWeek = findCurrentCompetitionWeek(allEvents, today)

    val label: String
    val rawEvents: List<Event>

    if (currentWeek != null) {
        val weekEvents = allEvents.filter { it.week == currentWeek }

        // Include championship events (types 3,4) whose dates overlap the week's date range
        val weekStartDate = weekEvents.mapNotNull { parseDate(it.startDate) }.minOrNull()
        val weekEndDate = weekEvents.mapNotNull { parseDate(it.endDate) }.maxOrNull()

        val championshipEvents =
            if (weekStartDate != null && weekEndDate != null) {
                allEvents.filter { event ->
                    event.type in EventType.CHAMPIONSHIP_TYPES &&
                        event.week == null &&
                        datesOverlap(event, weekStartDate, weekEndDate)
                }
            } else {
                emptyList()
            }

        rawEvents = (weekEvents + championshipEvents).distinctBy { it.key }
        label = "Upcoming this week$INFO_SEPARATOR${weekLabel(selectedYear, currentWeek)}"
    } else {
        // Offseason fallback: calendar week overlap (Monday-Sunday)
        val monday = today.with(DayOfWeek.MONDAY)
        val sunday = monday.plusDays(6)
        rawEvents = allEvents.filter { datesOverlap(it, monday, sunday) }
        label = "Upcoming this week"
    }

    // Remove events that have already ended
    val activeEvents =
        rawEvents.filter { event ->
            val end = parseDate(event.endDate)
            end == null || !end.isBefore(today)
        }

    if (activeEvents.isEmpty()) return null

    val sortedActiveEvents = activeEvents.sortedWith(eventComparator)
    val subSections = buildSubSections(sortedActiveEvents, districtNames)

    return ThisWeekResult(label, subSections)
}

/** Returns the chip label for the current competition week, championship, or offseason. */
internal fun currentWeekChipLabel(
    allEvents: List<Event>,
    today: LocalDate,
    selectedYear: Int,
): String? {
    if (selectedYear != today.year) return null

    val week = findCurrentCompetitionWeek(allEvents, today)
    if (week != null) return weekLabel(selectedYear, week)

    // Championship events (types 3/4) have week == null, so check by date overlap.
    val championshipActive =
        allEvents.any { event ->
            event.type in EventType.CHAMPIONSHIP_TYPES &&
                parseDate(event.startDate)?.let { !today.isBefore(it) } == true &&
                parseDate(event.endDate)?.let { !today.isAfter(it) } == true
        }
    if (championshipActive) return "Championship"

    // Past the end of every official event → time for offseason.
    val latestOfficialEnd =
        allEvents
            .filter { it.type in EventType.OFFICIAL_TYPES }
            .mapNotNull { parseDate(it.endDate) }
            .maxOrNull()
    if (latestOfficialEnd != null && today.isAfter(latestOfficialEnd)) return OFFSEASON_LABEL

    return null
}

internal fun findCurrentCompetitionWeek(
    allEvents: List<Event>,
    today: LocalDate,
): Int? {
    val weekedEvents = allEvents.filter { it.week != null }

    // 1. If any event with a week is happening today → use that week
    val happeningToday =
        weekedEvents.filter { event ->
            val start = parseDate(event.startDate)
            val end = parseDate(event.endDate)
            start != null && end != null && !today.isBefore(start) && !today.isAfter(end)
        }
    if (happeningToday.isNotEmpty()) {
        return happeningToday.first().week
    }

    // Steps 2 and 3 only apply once the season has started — at least one weeked event
    // must have already ended. This prevents reaching forward from preseason into Week 1.
    val recentlyEnded =
        weekedEvents
            .filter { event -> parseDate(event.endDate)?.isBefore(today) == true }
            .maxByOrNull { parseDate(it.endDate) ?: LocalDate.MIN }

    val seasonHasStarted = recentlyEnded != null

    // 2. Upcoming event with a week within 7 days → use that week (bridges gap between weeks)
    if (seasonHasStarted) {
        val upcoming =
            weekedEvents
                .filter { event -> parseDate(event.startDate)?.isAfter(today) == true }
                .minByOrNull { parseDate(it.startDate) ?: LocalDate.MAX }

        if (upcoming != null) {
            val upcomingStart = parseDate(upcoming.startDate)
            if (upcomingStart != null && ChronoUnit.DAYS.between(today, upcomingStart) <= 7) {
                return upcoming.week
            }
        }
    }

    // 3. Recently-ended event with a week within 3 days → use that week
    if (recentlyEnded != null) {
        val endedDate = parseDate(recentlyEnded.endDate)
        if (endedDate != null && ChronoUnit.DAYS.between(endedDate, today) <= 3) {
            return recentlyEnded.week
        }
    }

    return null
}

private fun parseDate(dateStr: String?): LocalDate? =
    dateStr?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

private fun datesOverlap(
    event: Event,
    rangeStart: LocalDate,
    rangeEnd: LocalDate,
): Boolean {
    val eventStart = parseDate(event.startDate) ?: return false
    val eventEnd = parseDate(event.endDate) ?: return false
    return !eventEnd.isBefore(rangeStart) && !eventStart.isAfter(rangeEnd)
}
