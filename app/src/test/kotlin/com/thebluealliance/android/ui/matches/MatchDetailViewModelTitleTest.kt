package com.thebluealliance.android.ui.matches

import com.thebluealliance.android.data.repository.EventRepository
import com.thebluealliance.android.data.repository.MatchRepository
import com.thebluealliance.android.domain.model.CompLevel
import com.thebluealliance.android.domain.model.Event
import com.thebluealliance.android.domain.model.Match
import com.thebluealliance.android.domain.model.PlayoffType
import com.thebluealliance.android.navigation.Screen
import com.thebluealliance.android.ui.common.UserMessageBus
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MatchDetailViewModelTitleTest {
    private val matches: MatchRepository = mockk(relaxed = true)
    private val events: EventRepository = mockk(relaxed = true)

    private val semifinal =
        Match(
            key = "2025notreal_sf1m1",
            eventKey = "2025notreal",
            compLevel = CompLevel.SEMIFINAL,
            matchNumber = 1,
            setNumber = 1,
            time = null,
            predictedTime = null,
            actualTime = null,
            redTeamKeys = emptyList(),
            redScore = -1,
            blueTeamKeys = emptyList(),
            blueScore = -1,
            winningAlliance = null,
        )

    private val doubleElimEvent =
        Event(
            key = "2025notreal",
            name = "Not Real Regional",
            eventCode = "notreal",
            year = 2025,
            type = null,
            district = null,
            city = null,
            state = null,
            country = null,
            startDate = null,
            endDate = null,
            week = null,
            shortName = null,
            website = null,
            timezone = null,
            locationName = null,
            address = null,
            gmapsUrl = null,
            webcasts = emptyList(),
            playoffType = PlayoffType.DOUBLE_ELIM_8_TEAM,
        )

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        // Nothing loads unless a test says so.
        every { matches.observeMatch(any()) } returns MutableSharedFlow()
        every { events.observeEvent(any()) } returns flowOf(null)
        every { events.observeEventAlliances(any()) } returns flowOf(emptyList())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.state(matchKey: String): MatchDetailUiState {
        val viewModel =
            MatchDetailViewModel(
                navKey = Screen.MatchDetail(matchKey),
                matchRepository = matches,
                eventRepository = events,
                userMessages = UserMessageBus(),
            )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        return viewModel.uiState.value
    }

    @Test
    fun `a qual match is titled from its key before it loads`() =
        runTest { assertEquals("Qual 12", state("2025notreal_qm12").title) }

    // Its label depends on the event's playoff type, so nothing shows until that's known.
    @Test
    fun `a playoff match has no title before it loads`() =
        runTest { assertNull(state("2025notreal_sf1m1").title) }

    @Test
    fun `a loaded playoff match is titled for its event's playoff type`() =
        runTest {
            every { matches.observeMatch(any()) } returns flowOf(semifinal)
            every { events.observeEvent(any()) } returns flowOf(doubleElimEvent)
            assertEquals("Match 1 (Round 1)", state("2025notreal_sf1m1").title)
        }

    @Test
    fun `a playoff match waits for its event before taking a title`() =
        runTest {
            every { matches.observeMatch(any()) } returns flowOf(semifinal)
            coEvery { events.refreshEvent(any()) } coAnswers { awaitCancellation() }
            assertNull(state("2025notreal_sf1m1").title)
        }

    @Test
    fun `a playoff match whose event can't load is titled anyway`() =
        runTest {
            every { matches.observeMatch(any()) } returns flowOf(semifinal)
            coEvery { events.refreshEvent(any()) } throws IllegalStateException()
            assertEquals("Semis 1-1", state("2025notreal_sf1m1").title)
        }

    @Test
    fun `a match can be shared before it loads`() =
        runTest {
            assertEquals(
                "https://www.thebluealliance.com/match/2025notreal_sf1m1",
                state("2025notreal_sf1m1").shareUrl,
            )
        }
}
