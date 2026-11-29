package com.thebluealliance.android.ui.components

/**
 * Lazy list `contentType`s, named for the composable an item holds, so a list only reuses a
 * scrolled-off item's composition for an item of the same kind (a header for a header, a row for
 * a row) instead of rebuilding it.
 */
enum class ListItemType {
    SectionHeader,
    SubSectionHeader,
    Divider,
    EventRow,
    TeamRow,
    MatchRow,
    InfoRow,
    SummarySection,
}
