package com.thebluealliance.android.ui.matches

import android.util.Log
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
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import retrofit2.HttpException
import retrofit2.Response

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
        mockkStatic(Log::class)
        every { Log.w(any(), any<String>(), any()) } returns 0
        // Nothing loads unless a test says so.
        every { matches.observeMatch(any()) } returns MutableSharedFlow()
        every { events.observeEvent(any()) } returns flowOf(null)
        every { events.observeEventAlliances(any()) } returns flowOf(emptyList())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkStatic(Log::class)
    }

    private fun TestScope.viewModel(matchKey: String): MatchDetailViewModel =
        MatchDetailViewModel(
            navKey = Screen.MatchDetail(matchKey),
            matchRepository = matches,
            eventRepository = events,
            userMessages = UserMessageBus(),
        )

    /** Every state the screen would see, with Room emitting fetched rows after each fetch returns. */
    private fun TestScope.statesWithUncachedRoom(
        matchKey: String,
        loaded: Match = semifinal,
    ): List<MatchDetailUiState> {
        val matchRow = MutableStateFlow<Match?>(null)
        val eventRow = MutableStateFlow<Event?>(null)
        every { matches.observeMatch(any()) } returns matchRow
        every { events.observeEvent(any()) } returns eventRow
        // Background tasks don't count for advanceUntilIdle, so the late emissions go in this scope.
        val scope: TestScope = this
        val later = StandardTestDispatcher(testScheduler)
        coEvery { matches.refreshMatch(any()) } coAnswers {
            scope.launch(later) { matchRow.value = loaded }
        }
        coEvery { events.refreshEvent(any()) } coAnswers {
            scope.launch(later) { eventRow.value = doubleElimEvent }
        }
        val vm = viewModel(matchKey)
        val states = mutableListOf<MatchDetailUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect { states += it }
        }
        advanceUntilIdle()
        return states
    }

    private fun TestScope.state(matchKey: String): MatchDetailUiState {
        val viewModel = viewModel(matchKey)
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

    @Test
    fun `an uncached playoff match takes one title, for its event's playoff type`() =
        runTest {
            assertEquals(
                listOf(null, "Match 1 (Round 1)"),
                statesWithUncachedRoom("2025notreal_sf1m1").titleSequence(),
            )
        }

    @Test
    fun `an uncached qual keeps its title through load`() =
        runTest {
            val qual =
                semifinal.copy(key = "2025notreal_qm5", compLevel = CompLevel.QUAL, matchNumber = 5)
            assertEquals(
                listOf("Qual 5"),
                statesWithUncachedRoom("2025notreal_qm5", loaded = qual).titleSequence(),
            )
        }

    @Test
    fun `a loaded match that drops out of the cache stays shown`() =
        runTest {
            val matchRow = MutableStateFlow<Match?>(semifinal)
            every { matches.observeMatch(any()) } returns matchRow
            every { events.observeEvent(any()) } returns flowOf(doubleElimEvent)
            val vm = viewModel("2025notreal_sf1m1")
            val states = mutableListOf<MatchDetailUiState>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                vm.uiState.collect { states += it }
            }
            matchRow.value = null
            assertEquals(listOf(null, "Match 1 (Round 1)"), states.titleSequence())
            assertEquals(semifinal.key, states.last().match?.key)
        }

    @Test
    fun `an uncached match is never a load error on its way in`() =
        runTest {
            assertFalse(statesWithUncachedRoom("2025notreal_sf1m1").any { it.loadFailed })
        }

    @Test
    fun `a playoff match that failed to load has a blank title`() =
        runTest {
            every { matches.observeMatch(any()) } returns flowOf(null)
            coEvery { matches.refreshMatch(any()) } throws IllegalStateException()
            val state = state("2025notreal_sf1m1")
            assertEquals(true, state.loadFailed)
            assertNull(state.title)
        }

    @Test
    fun `a match shares its link alone before it loads`() =
        runTest { assertEquals("", state("2025notreal_qm12").shareTitle) }

    @Test
    fun `a loaded match shares its event and title`() =
        runTest {
            every { matches.observeMatch(any()) } returns flowOf(semifinal)
            every { events.observeEvent(any()) } returns flowOf(doubleElimEvent)
            assertEquals(
                "2025 Not Real Regional · Match 1 (Round 1)",
                state("2025notreal_sf1m1").shareTitle,
            )
        }

    @Test
    fun `a missing match can't be shared`() =
        runTest {
            every { matches.observeMatch(any()) } returns flowOf(null)
            coEvery { matches.refreshMatch(any()) } throws
                HttpException(Response.error<Any>(404, "".toResponseBody()))
            assertFalse(state("2025notreal_sf1m1").canShare)
        }

    @Test
    fun `a match that failed to load can still be shared`() =
        runTest {
            every { matches.observeMatch(any()) } returns flowOf(null)
            coEvery { matches.refreshMatch(any()) } throws IllegalStateException()
            assertEquals(true, state("2025notreal_sf1m1").canShare)
        }
}

/** Titles in the order the screen would draw them, repeats of the same title collapsed. */
private fun List<MatchDetailUiState>.titleSequence(): List<String?> =
    map { it.title }.fold(mutableListOf()) { acc, title ->
        if (acc.isEmpty() || acc.last() != title) acc += title
        acc
    }
