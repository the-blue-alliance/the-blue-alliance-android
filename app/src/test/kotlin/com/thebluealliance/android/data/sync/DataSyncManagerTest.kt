package com.thebluealliance.android.data.sync

import com.thebluealliance.android.data.local.dao.EventDao
import com.thebluealliance.android.data.local.dao.TeamDao
import com.thebluealliance.android.data.repository.EventRepository
import com.thebluealliance.android.data.repository.SeasonRepository
import com.thebluealliance.android.data.repository.TeamRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DataSyncManagerTest {
    private val seasons: SeasonRepository = mockk()
    private val eventDao: EventDao = mockk()
    private val teamDao: TeamDao = mockk()
    private val events: EventRepository = mockk(relaxed = true)
    private val teams: TeamRepository = mockk(relaxed = true)

    private val sync = DataSyncManager(seasons, eventDao, teamDao, events, teams)

    @BeforeEach
    fun setUp() {
        mockkStatic(android.util.Log::class)
        every { android.util.Log.d(any(), any()) } returns 0
        every { android.util.Log.w(any(), any<String>()) } returns 0
        coEvery { seasons.maxSeason() } returns 1993
        coEvery { eventDao.getLoadedYears() } returns listOf(1992)
        coEvery { teamDao.getCount() } returns 9514
    }

    @AfterEach
    fun tearDown() {
        unmockkStatic(android.util.Log::class)
    }

    @Test
    fun `takes the max season from the shared season repository`() =
        runTest {
            sync.syncIfNeeded()

            coVerify(exactly = 1) { events.refreshEventsForYear(1993) }
            coVerify(exactly = 0) { events.refreshEventsForYear(1992) }
        }

    @Test
    fun `a second call in the same process does nothing`() =
        runTest {
            sync.syncIfNeeded()
            sync.syncIfNeeded()

            coVerify(exactly = 1) { seasons.maxSeason() }
            coVerify(exactly = 1) { events.refreshEventsForYear(1993) }
        }

    @Test
    fun `a call while one is running does nothing`() =
        runTest {
            val season = CompletableDeferred<Int>()
            coEvery { seasons.maxSeason() } coAnswers { season.await() }
            val first = launch(UnconfinedTestDispatcher(testScheduler)) { sync.syncIfNeeded() }

            sync.syncIfNeeded()
            season.complete(1993)
            first.join()

            coVerify(exactly = 1) { seasons.maxSeason() }
        }

    @Test
    fun `a cancelled sync runs again`() =
        runTest {
            coEvery { seasons.maxSeason() } coAnswers { CompletableDeferred<Int>().await() }
            val first = launch(UnconfinedTestDispatcher(testScheduler)) { sync.syncIfNeeded() }
            first.cancel()
            coEvery { seasons.maxSeason() } returns 1993

            sync.syncIfNeeded()

            coVerify(exactly = 1) { events.refreshEventsForYear(1993) }
        }

    @Test
    fun `without a season it skips the sync and tries again next time`() =
        runTest {
            coEvery { seasons.maxSeason() } returns null andThen 1993

            sync.syncIfNeeded()
            coVerify(exactly = 0) { events.refreshEventsForYear(any()) }
            coVerify(exactly = 0) { teamDao.getCount() }

            sync.syncIfNeeded()
            coVerify(exactly = 1) { events.refreshEventsForYear(1993) }
        }
}
