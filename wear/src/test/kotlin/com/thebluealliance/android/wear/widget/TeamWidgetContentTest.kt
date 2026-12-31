package com.thebluealliance.android.wear.widget

import com.thebluealliance.android.wear.tracker.Alliance
import com.thebluealliance.android.wear.tracker.TeamTrackerState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

class TeamWidgetContentTest {
    private val now = ZonedDateTime.of(2026, 4, 18, 10, 0, 0, 0, ZoneId.of("America/Chicago"))

    private fun content(state: TeamTrackerState) =
        teamWidgetContent(state, now, use24Hour = false, locale = Locale.US, timeTbd = "TBD")

    private val atEvent =
        TeamTrackerState(
            teamNumber = "1114",
            hasActiveEvent = true,
            lastMatchLabel = "Q28",
            lastMatchRedTeams = "1114, 2056, 4039",
            lastMatchBlueTeams = "254, 971, 1678",
            lastMatchRedScore = 87,
            lastMatchBlueScore = 65,
            lastMatchWinningAlliance = Alliance.RED,
            lastAlliance = Alliance.RED,
            lastMatchBonusRp = 2,
            nextMatchLabel = "Q32",
            nextMatchRedTeams = "118, 148, 3310",
            nextMatchBlueTeams = "1114, 195, 2767",
            // 10:45 AM in Chicago, the same day as [now].
            nextMatchEpochSeconds = now.plusMinutes(45).toEpochSecond(),
            nextMatchTimeIsEstimate = true,
            nextAlliance = Alliance.BLUE,
        )

    @Test
    fun `no tracked team asks for one`() {
        assertEquals(TeamWidgetContent.NoTeam, content(TeamTrackerState()))
    }

    @Test
    fun `a team the API doesn't know says so`() {
        assertEquals(
            TeamWidgetContent.TeamNotFound("99999"),
            content(TeamTrackerState(teamNumber = "99999", teamNotFound = true)),
        )
    }

    @Test
    fun `next match shows its alliances and an estimated time with a tilde`() {
        val next = (content(atEvent) as TeamWidgetContent.Team).next!!
        assertEquals("Q32", next.label)
        assertEquals("~10:45 AM", next.timeText)
        assertEquals(listOf("118", "148", "3310"), next.red.teams)
        assertEquals(listOf("1114", "195", "2767"), next.blue.teams)
        assertNull(next.red.score)
        assertEquals(false, next.blue.isWinner)
    }

    @Test
    fun `an unscheduled next match shows TBD`() {
        val state = atEvent.copy(nextMatchEpochSeconds = null)
        assertEquals("TBD", (content(state) as TeamWidgetContent.Team).next!!.timeText)
    }

    @Test
    fun `last match marks the winner and puts bonus RP only on the tracked team's alliance`() {
        val last = (content(atEvent) as TeamWidgetContent.Team).last!!
        assertEquals("Q28", last.label)
        assertNull(last.timeText)
        assertEquals(87, last.red.score)
        assertEquals(65, last.blue.score)
        assertEquals(true, last.red.isWinner)
        assertEquals(false, last.blue.isWinner)
        assertEquals(2, last.red.bonusRp)
        assertEquals(0, last.blue.bonusRp)
    }

    @Test
    fun `an unreported score is null, not -1`() {
        val state = atEvent.copy(lastMatchRedScore = -1, lastMatchBlueScore = -1)
        val last = (content(state) as TeamWidgetContent.Team).last!!
        assertNull(last.red.score)
        assertNull(last.blue.score)
    }

    @Test
    fun `no labels means no match blocks`() {
        val team = content(TeamTrackerState(teamNumber = "1114")) as TeamWidgetContent.Team
        assertNull(team.next)
        assertNull(team.last)
    }

    @Test
    fun `the upcoming event shows only while the team isn't at an event`() {
        val upcoming = listOf("Mar 27 · Lake Superior", "Apr 3 · Wisconsin")
        val away = TeamTrackerState(teamNumber = "1114", upcomingEvents = upcoming)
        assertEquals(
            "Mar 27 · Lake Superior",
            (content(away) as TeamWidgetContent.Team).upcomingEvent,
        )

        val there = away.copy(hasActiveEvent = true)
        assertNull((content(there) as TeamWidgetContent.Team).upcomingEvent)
    }

    @Test
    fun `the result is from the tracked team's side, with its bonus RP`() {
        val last = (content(atEvent) as TeamWidgetContent.Team).last!!
        assertEquals(MatchResult(Outcome.WIN, 87 to 65, 2), matchResult(last, "1114"))
        // A partner on the losing side would read it as a loss, scores flipped.
        assertEquals(MatchResult(Outcome.LOSS, 65 to 87, 0), matchResult(last, "254"))
    }

    @Test
    fun `equal scores with no winner is a tie`() {
        val state =
            atEvent.copy(
                lastMatchRedScore = 70,
                lastMatchBlueScore = 70,
                lastMatchWinningAlliance = null,
            )
        val last = (content(state) as TeamWidgetContent.Team).last!!
        assertEquals(Outcome.TIE, matchResult(last, "1114")!!.outcome)
    }

    @Test
    fun `no result until both scores are in`() {
        val state = atEvent.copy(lastMatchBlueScore = -1)
        assertNull(matchResult((content(state) as TeamWidgetContent.Team).last!!, "1114"))
    }

    @Test
    fun `a team on neither alliance gets red-blue scores and no outcome`() {
        val last = (content(atEvent) as TeamWidgetContent.Team).last!!
        assertEquals(MatchResult(null, 87 to 65, 0), matchResult(last, "9999"))
    }
}
