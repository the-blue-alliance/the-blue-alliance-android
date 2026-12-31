package com.thebluealliance.android.wear.widget

import com.thebluealliance.android.wear.tracker.Alliance
import com.thebluealliance.android.wear.tracker.TeamTrackerState
import com.thebluealliance.android.wear.worker.MatchLogic
import java.time.ZonedDateTime
import java.util.Locale

/**
 * What the team tracker widget shows, decided from the same [TeamTrackerState] the tracker
 * screen reads. Kept free of Android and of the alpha widget APIs so every choice here is
 * unit-tested; [TeamTrackerWidget] only renders it.
 */
internal sealed interface TeamWidgetContent {
    /** No team is tracked yet. Tapping opens the tracker, which asks for one. */
    data object NoTeam : TeamWidgetContent

    /** The API said the tracked team doesn't exist. */
    data class TeamNotFound(
        val teamNumber: String,
    ) : TeamWidgetContent

    data class Team(
        val teamNumber: String,
        val avatarBase64: String?,
        /** The next match, or null when none is scheduled. */
        val next: WidgetMatch?,
        /** The last played match, or null before the first one. */
        val last: WidgetMatch?,
        /** The first upcoming event ("Mar 27 · Name") while the team isn't at one. */
        val upcomingEvent: String?,
    ) : TeamWidgetContent
}

internal data class WidgetMatch(
    val label: String,
    /** When an upcoming match starts ("2:15 PM", "~2:15 PM" if estimated); null once played. */
    val timeText: String?,
    val red: WidgetAlliance,
    val blue: WidgetAlliance,
)

internal data class WidgetAlliance(
    val alliance: Alliance,
    val teams: List<String>,
    /** Null until the match is played. */
    val score: Int?,
    val isWinner: Boolean,
    /** Bonus ranking points the tracked team earned; shown only on its own alliance. */
    val bonusRp: Int,
)

/**
 * @param timeTbd shown in place of a time when the next match isn't scheduled yet.
 */
internal fun teamWidgetContent(
    state: TeamTrackerState,
    now: ZonedDateTime,
    use24Hour: Boolean,
    locale: Locale,
    timeTbd: String,
): TeamWidgetContent {
    if (state.teamNumber.isBlank()) return TeamWidgetContent.NoTeam
    if (state.teamNotFound) return TeamWidgetContent.TeamNotFound(state.teamNumber)

    val next =
        state.nextMatchLabel.takeIf { it.isNotBlank() }?.let { label ->
            WidgetMatch(
                label = label,
                timeText = nextMatchTime(state, now, use24Hour, locale) ?: timeTbd,
                red = WidgetAlliance(Alliance.RED, teams(state.nextMatchRedTeams), null, false, 0),
                blue =
                    WidgetAlliance(
                        Alliance.BLUE,
                        teams(state.nextMatchBlueTeams),
                        null,
                        false,
                        0,
                    ),
            )
        }
    val last =
        state.lastMatchLabel.takeIf { it.isNotBlank() }?.let { label ->
            fun alliance(
                alliance: Alliance,
                teams: String,
                score: Int,
            ) = WidgetAlliance(
                alliance = alliance,
                teams = teams(teams),
                score = score.takeIf { it >= 0 },
                isWinner = state.lastMatchWinningAlliance == alliance,
                bonusRp = if (state.lastAlliance == alliance) state.lastMatchBonusRp else 0,
            )
            WidgetMatch(
                label = label,
                timeText = null,
                red = alliance(Alliance.RED, state.lastMatchRedTeams, state.lastMatchRedScore),
                blue = alliance(Alliance.BLUE, state.lastMatchBlueTeams, state.lastMatchBlueScore),
            )
        }
    return TeamWidgetContent.Team(
        teamNumber = state.teamNumber,
        avatarBase64 = state.avatarBase64,
        next = next,
        last = last,
        upcomingEvent = state.upcomingEvents.firstOrNull().takeUnless { state.hasActiveEvent },
    )
}

private fun nextMatchTime(
    state: TeamTrackerState,
    now: ZonedDateTime,
    use24Hour: Boolean,
    locale: Locale,
): String? {
    val epochSeconds = state.nextMatchEpochSeconds ?: return null
    val clock = MatchLogic.formatMatchClock(epochSeconds, now, use24Hour, locale)
    return if (state.nextMatchTimeIsEstimate) "~$clock" else clock
}

/** The prefs store an alliance as "1114, 2056, 4039". */
private fun teams(raw: String): List<String> = raw.split(", ").filter { it.isNotBlank() }

/** How the tracked team's alliance did in a played match, for the large widget's one-line result. */
internal enum class Outcome { WIN, LOSS, TIE }

internal data class MatchResult(
    /** Null when the tracked team isn't on either alliance (the prefs are out of step). */
    val outcome: Outcome?,
    /** The tracked team's alliance first; red first when [outcome] is null. */
    val scores: Pair<Int, Int>,
    val bonusRp: Int,
)

/** The [trackedTeam]'s result in [match], or null until both scores are in. */
internal fun matchResult(
    match: WidgetMatch,
    trackedTeam: String,
): MatchResult? {
    val red = match.red.score ?: return null
    val blue = match.blue.score ?: return null
    val onRed = trackedTeam in match.red.teams
    if (!onRed && trackedTeam !in match.blue.teams) return MatchResult(null, red to blue, 0)
    val (ours, theirs) = if (onRed) match.red to match.blue else match.blue to match.red
    val outcome =
        when {
            ours.isWinner -> Outcome.WIN
            theirs.isWinner -> Outcome.LOSS
            else -> Outcome.TIE
        }
    return MatchResult(outcome, if (onRed) red to blue else blue to red, ours.bonusRp)
}
