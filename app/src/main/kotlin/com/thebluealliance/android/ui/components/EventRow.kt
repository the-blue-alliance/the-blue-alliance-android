package com.thebluealliance.android.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.thebluealliance.android.domain.model.Event
import com.thebluealliance.android.ui.theme.TbaIcons
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A link to [event]. [showTile] starts it with an icon tile, to line up with team rows near it. */
@Composable
fun EventRow(
    event: Event,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showYear: Boolean = false,
    showChevron: Boolean = false,
    showTile: Boolean = false,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .returnsFocus()
                .handCursor()
                .clickable(onClickLabel = "View event", onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showTile) {
            LeadingIconTile(TbaIcons.CalendarMonth)
            Spacer(modifier = Modifier.width(16.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            val name = if (showYear) "${event.year} ${event.name}" else event.name
            Text(
                text = name,
                style = MaterialTheme.typography.titleMedium,
            )
            val location =
                listOfNotNull(event.city, event.state, event.country)
                    .joinToString(", ")
            if (location.isNotEmpty()) {
                Text(
                    text = location,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val dateRange = formatEventDateRange(event.startDate, event.endDate)
            if (dateRange != null) {
                Text(
                    text = dateRange,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (showChevron) {
            Icon(
                imageVector = TbaIcons.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

internal val fullFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.US)
internal val noYearFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)

internal fun formatEventDateRange(
    startDate: String?,
    endDate: String?,
): String? {
    if (startDate == null) return null
    val start = LocalDate.parse(startDate)
    val end = endDate?.let { LocalDate.parse(it) }
    if (end == null || start == end) return start.format(fullFormat)
    return if (start.year == end.year) {
        "${start.format(noYearFormat)} \u2013 ${end.format(fullFormat)}"
    } else {
        "${start.format(fullFormat)} \u2013 ${end.format(fullFormat)}"
    }
}
