// RemoteCompose's creation APIs are still restricted to their library group (alpha), the same
// suppression the official Wear widget sample uses.
@file:SuppressLint("RestrictedApi")

package com.thebluealliance.android.wear.widget

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import androidx.compose.remote.creation.compose.action.PendingIntentAction
import androidx.compose.remote.creation.compose.layout.RemoteAlignment
import androidx.compose.remote.creation.compose.layout.RemoteArrangement
import androidx.compose.remote.creation.compose.layout.RemoteBox
import androidx.compose.remote.creation.compose.layout.RemoteColumn
import androidx.compose.remote.creation.compose.layout.RemoteComposable
import androidx.compose.remote.creation.compose.layout.RemoteImage
import androidx.compose.remote.creation.compose.layout.RemoteOffset
import androidx.compose.remote.creation.compose.layout.RemoteRow
import androidx.compose.remote.creation.compose.layout.RemoteSize
import androidx.compose.remote.creation.compose.modifier.RemoteModifier
import androidx.compose.remote.creation.compose.modifier.clickable
import androidx.compose.remote.creation.compose.modifier.drawWithContent
import androidx.compose.remote.creation.compose.modifier.fillMaxSize
import androidx.compose.remote.creation.compose.modifier.padding
import androidx.compose.remote.creation.compose.modifier.size
import androidx.compose.remote.creation.compose.state.RemoteColor
import androidx.compose.remote.creation.compose.state.RemoteFloat
import androidx.compose.remote.creation.compose.state.RemoteImageBitmap
import androidx.compose.remote.creation.compose.state.RemotePaint
import androidx.compose.remote.creation.compose.state.rc
import androidx.compose.remote.creation.compose.state.rdp
import androidx.compose.remote.creation.compose.state.rs
import androidx.compose.remote.creation.compose.text.RemoteFontWeight
import androidx.compose.remote.creation.compose.text.RemoteTextOverflow
import androidx.compose.remote.creation.compose.text.RemoteTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.glance.wear.AssociateWithGlanceWearWidget
import androidx.glance.wear.GlanceWearWidget
import androidx.glance.wear.GlanceWearWidgetService
import androidx.glance.wear.WearWidgetBrush
import androidx.glance.wear.WearWidgetData
import androidx.glance.wear.WearWidgetDocument
import androidx.glance.wear.color
import androidx.glance.wear.core.ContainerInfo
import androidx.glance.wear.core.WearWidgetParams
import androidx.wear.compose.remote.material3.RemoteColorScheme
import androidx.wear.compose.remote.material3.RemoteMaterialTheme
import androidx.wear.compose.remote.material3.RemoteText
import com.thebluealliance.android.core.theme.TbaAllianceColors
import com.thebluealliance.android.wear.R
import com.thebluealliance.android.wear.complication.AvatarConverter
import com.thebluealliance.android.wear.tracker.Alliance
import com.thebluealliance.android.wear.tracker.TeamTrackerActivity
import com.thebluealliance.android.wear.tracker.TeamTrackerPreferences
import com.thebluealliance.android.wear.tracker.readState
import com.thebluealliance.android.wear.ui.TbaWearColorScheme
import java.time.ZonedDateTime

/** Binds [TeamTrackerWidget] for the Wear OS 7 widget host (and the tile carousel before 7). */
@AssociateWithGlanceWearWidget(TeamTrackerWidget::class)
class TeamTrackerWidgetService : GlanceWearWidgetService() {
    override val widget: GlanceWearWidget = TeamTrackerWidget()
}

/**
 * The tracked team's next match (or its last, once nothing is scheduled); the large size adds the
 * team header and the last match's result. Reads the same [TeamTrackerPreferences] as the tracker
 * screen and the complication.
 * [com.thebluealliance.android.wear.worker.TeamTrackingComplicationWorker] refreshes it with the
 * complication. Tapping anywhere opens [TeamTrackerActivity].
 */
class TeamTrackerWidget : GlanceWearWidget() {
    override suspend fun provideWidgetData(
        context: Context,
        params: WearWidgetParams,
    ): WearWidgetData {
        val content =
            teamWidgetContent(
                state = TeamTrackerPreferences(context).readState(),
                now = ZonedDateTime.now(),
                use24Hour = DateFormat.is24HourFormat(context),
                locale = context.resources.configuration.locales[0],
                timeTbd = context.getString(R.string.time_tbd),
            )
        // Hosts before Wear OS 7 bind this as a tile (TILE_COMPAT), a whole screen, so it gets the
        // large layout too. Not checked on such a host yet.
        val large = params.containerType != ContainerInfo.CONTAINER_TYPE_SMALL
        val avatar =
            (content as? TeamWidgetContent.Team)
                ?.avatarBase64
                ?.takeIf { large }
                ?.let { AvatarConverter.decodeBoundedBitmap(it)?.asImageBitmap() }
        val strings =
            WidgetStrings(
                last = context.getString(R.string.widget_last),
                outcomes =
                    mapOf(
                        Outcome.WIN to context.getString(R.string.widget_win),
                        Outcome.LOSS to context.getString(R.string.widget_loss),
                        Outcome.TIE to context.getString(R.string.widget_tie),
                    ),
                setTeam = context.getString(R.string.set_tracked_team),
                noUpcomingEvents = context.getString(R.string.no_upcoming_events),
                teamNotFound =
                    (content as? TeamWidgetContent.TeamNotFound)
                        ?.let {
                            context.getString(R.string.team_not_found, it.teamNumber)
                        }.orEmpty(),
            )
        val openTracker =
            PendingIntent.getActivity(
                context,
                0,
                Intent(context, TeamTrackerActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        return WearWidgetDocument(
            background = WearWidgetBrush.color(TbaWearColorScheme.surfaceContainer.rc),
        ) {
            TeamTrackerWidgetContent(content, large, avatar, strings, openTracker)
        }
    }
}

internal data class WidgetStrings(
    val last: String,
    val outcomes: Map<Outcome, String>,
    val setTeam: String,
    val noUpcomingEvents: String,
    val teamNotFound: String,
)

@RemoteComposable
@Composable
private fun TeamTrackerWidgetContent(
    content: TeamWidgetContent,
    large: Boolean,
    avatar: ImageBitmap?,
    strings: WidgetStrings,
    openTracker: PendingIntent,
) {
    RemoteMaterialTheme(colorScheme = RemoteColorScheme(TbaWearColorScheme)) {
        RemoteColumn(
            modifier =
                RemoteModifier
                    .fillMaxSize()
                    .clickable(PendingIntentAction({ openTracker }))
                    .padding(horizontal = 8.rdp),
            verticalArrangement = RemoteArrangement.Center,
            horizontalAlignment = RemoteAlignment.CenterHorizontally,
        ) {
            when (content) {
                TeamWidgetContent.NoTeam -> Message(strings.setTeam)
                is TeamWidgetContent.TeamNotFound -> Message(strings.teamNotFound)
                is TeamWidgetContent.Team -> {
                    val team = content.teamNumber
                    if (large) TeamHeader(team, avatar)
                    // Both sizes show the next match, or the last one once nothing is scheduled.
                    // The large size adds the last match as a one-line result: three lines would
                    // not fit under the header and the next match. Only a main-block last match is
                    // labeled "Last": the next match has a time and the result has a W/L/T, and the
                    // large container can be as narrow as ~150dp, too narrow for the label as well.
                    val next = content.next
                    val last = content.last
                    when {
                        next != null -> MatchBlock(null, next, team)
                        last != null -> MatchBlock(strings.last, last, team)
                        else -> Message(content.upcomingEvent ?: strings.noUpcomingEvents)
                    }
                    if (large && next != null && last != null) ResultLine(strings, last, team)
                }
            }
        }
    }
}

@RemoteComposable
@Composable
private fun Message(text: String) {
    RemoteText(
        text = text.rs,
        color = RemoteMaterialTheme.colorScheme.onSurface,
        style = RemoteMaterialTheme.typography.bodyMedium,
        maxLines = 2,
        overflow = RemoteTextOverflow.Ellipsis,
    )
}

@RemoteComposable
@Composable
private fun TeamHeader(
    teamNumber: String,
    avatar: ImageBitmap?,
) {
    RemoteRow(
        modifier = RemoteModifier.padding(bottom = 2.rdp),
        verticalAlignment = RemoteAlignment.CenterVertically,
    ) {
        if (avatar != null) {
            RemoteImage(
                bitmap = RemoteImageBitmap(avatar),
                contentDescription = null,
                modifier = RemoteModifier.size(16.rdp).padding(end = 4.rdp),
            )
        }
        RemoteText(
            text = teamNumber.rs,
            color = RemoteMaterialTheme.colorScheme.primary,
            style = RemoteMaterialTheme.typography.titleSmall,
            maxLines = 1,
        )
    }
}

/** "Q32 · ~10:45 AM" or "Last · Q28", then a row per alliance: the tracker screen's MatchCard. */
@RemoteComposable
@Composable
private fun MatchBlock(
    title: String?,
    match: WidgetMatch,
    trackedTeam: String,
) {
    val heading = listOfNotNull(title, match.label, match.timeText).joinToString(" · ")
    RemoteText(
        text = heading.rs,
        color = RemoteMaterialTheme.colorScheme.onSurfaceVariant,
        style = RemoteMaterialTheme.typography.labelSmall,
        maxLines = 1,
        overflow = RemoteTextOverflow.Ellipsis,
        modifier = RemoteModifier.padding(top = 2.rdp),
    )
    AllianceRow(match.red, trackedTeam)
    AllianceRow(match.blue, trackedTeam)
}

/** "Q28 · W 87–65 ●●": the tracked team's side first, with its bonus RP. */
@RemoteComposable
@Composable
private fun ResultLine(
    strings: WidgetStrings,
    match: WidgetMatch,
    trackedTeam: String,
) {
    val result =
        matchResult(match, trackedTeam)?.let { r ->
            listOfNotNull(
                r.outcome?.let { strings.outcomes.getValue(it) },
                "${r.scores.first}–${r.scores.second}",
                "●".repeat(r.bonusRp).ifEmpty { null },
            ).joinToString(" ")
        }
    RemoteText(
        text = listOfNotNull(match.label, result).joinToString(" · ").rs,
        color = RemoteMaterialTheme.colorScheme.onSurfaceVariant,
        style = RemoteMaterialTheme.typography.labelSmall,
        maxLines = 1,
        overflow = RemoteTextOverflow.Ellipsis,
        modifier = RemoteModifier.padding(top = 2.rdp),
    )
}

/** Teams in alliance color with the tracked one underlined, and the score; a winner is bold. */
@RemoteComposable
@Composable
private fun AllianceRow(
    alliance: WidgetAlliance,
    trackedTeam: String,
) {
    val color: RemoteColor =
        when (alliance.alliance) {
            Alliance.RED -> TbaAllianceColors.Dark.Red.rc
            Alliance.BLUE -> TbaAllianceColors.Dark.Blue.rc
        }
    val style: RemoteTextStyle =
        RemoteMaterialTheme.typography.bodySmall.copy(
            fontWeight = if (alliance.isWinner) RemoteFontWeight.Bold else RemoteFontWeight.Normal,
        )
    RemoteRow(
        horizontalArrangement = RemoteArrangement.Center,
        verticalAlignment = RemoteAlignment.CenterVertically,
    ) {
        alliance.teams.forEach { team ->
            RemoteBox(
                modifier =
                    RemoteModifier
                        .padding(horizontal = 2.rdp)
                        .then(
                            if (team ==
                                trackedTeam
                            ) {
                                RemoteModifier.underline(color)
                            } else {
                                RemoteModifier
                            },
                        ),
            ) {
                RemoteText(text = team.rs, color = color, style = style, maxLines = 1)
            }
        }
        val score = alliance.score?.toString()
        if (score != null) {
            val dots = "●".repeat(alliance.bonusRp)
            RemoteText(
                text = listOf(dots, score).filter { it.isNotEmpty() }.joinToString(" ").rs,
                color = color,
                style = style,
                maxLines = 1,
                modifier = RemoteModifier.padding(start = 4.rdp),
            )
        }
    }
}

/**
 * The tracked team's underline, as on the tracker screen. Drawn by hand because the Wear OS 7
 * renderer ignores RemoteTextDecoration.Underline, and draws nothing from drawWithContent on a
 * RemoteText itself (both checked on the API 37 emulator), so it goes on a box around the text.
 */
private fun RemoteModifier.underline(lineColor: RemoteColor): RemoteModifier =
    drawWithContent {
        drawContent()
        val paint = RemotePaint { color = lineColor }
        drawRect(
            paint,
            RemoteOffset(RemoteFloat(0f), height - UNDERLINE_PX),
            RemoteSize(width, RemoteFloat(UNDERLINE_PX)),
        )
    }

private const val UNDERLINE_PX = 2f
