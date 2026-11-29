package com.thebluealliance.android.data.sync

import android.database.sqlite.SQLiteException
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
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class DataSyncManagerTest {
    private val seasons: SeasonRepository = mockk()
    private val eventDao: EventDao = mockk()
    private val teamDao: TeamDao = mockk()
    private val events: EventRepository = mockk(relaxed = true)
    private val teams: TeamRepository = mockk(relaxed = true)

    // backgroundScope stands in for the app scope; an exception escaping the sync fails the test.
    private fun TestScope.manager() =
        DataSyncManager(seasons, eventDao, teamDao, events, teams, backgroundScope)

    @BeforeEach
    fun setUp() {
        mockkStatic(android.util.Log::class)
        every { android.util.Log.d(any(), any()) } returns 0
        every { android.util.Log.w(any(), any<String>()) } returns 0
        every { android.util.Log.w(any(), any<String>(), any()) } returns 0
        every { android.util.Log.e(any(), any(), any()) } returns 0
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
            manager().syncIfNeeded()

            coVerify(exactly = 1) { events.refreshEventsForYear(1993) }
            coVerify(exactly = 0) { events.refreshEventsForYear(1992) }
        }

    @Test
    fun `a second call in the same process does nothing`() =
        runTest {
            val sync = manager()
            sync.syncIfNeeded()
            sync.syncIfNeeded()

            coVerify(exactly = 1) { seasons.maxSeason() }
            coVerify(exactly = 1) { events.refreshEventsForYear(1993) }
        }

    @Test
    fun `a call while one is running waits for it instead of starting another`() =
        runTest {
            val sync = manager()
            val season = CompletableDeferred<Int>()
            coEvery { seasons.maxSeason() } coAnswers { season.await() }
            val first = launch(UnconfinedTestDispatcher(testScheduler)) { sync.syncIfNeeded() }
            val second = launch(UnconfinedTestDispatcher(testScheduler)) { sync.syncIfNeeded() }

            season.complete(1993)
            first.join()
            second.join()

            coVerify(exactly = 1) { seasons.maxSeason() }
            coVerify(exactly = 1) { events.refreshEventsForYear(1993) }
        }

    @Test
    fun `cancelling the caller mid-sync still completes the sync for the next caller`() =
        runTest {
            val sync = manager()
            val season = CompletableDeferred<Int>()
            // Models a Room call that finishes before its coroutine sees the cancellation.
            coEvery { seasons.maxSeason() } coAnswers {
                withContext(NonCancellable) { season.await() }.also { yield() }
            }
            val first = launch(UnconfinedTestDispatcher(testScheduler)) { sync.syncIfNeeded() }
            val second = launch(UnconfinedTestDispatcher(testScheduler)) { sync.syncIfNeeded() }

            first.cancel()
            season.complete(1993)
            second.join()

            coVerify(exactly = 1) { events.refreshEventsForYear(1993) }
        }

    @Test
    fun `without a season it skips the sync and tries again next time`() =
        runTest {
            val sync = manager()
            coEvery { seasons.maxSeason() } returns null andThen 1993

            sync.syncIfNeeded()
            coVerify(exactly = 0) { events.refreshEventsForYear(any()) }
            coVerify(exactly = 0) { teamDao.getCount() }

            sync.syncIfNeeded()
            coVerify(exactly = 1) { events.refreshEventsForYear(1993) }
        }

    @Test
    fun `a failed year does not stop the other years or the teams`() =
        runTest {
            coEvery { seasons.maxSeason() } returns 1994
            coEvery { events.refreshEventsForYear(1993) } throws IOException("offline")
            coEvery { teamDao.getCount() } returns 0

            manager().syncIfNeeded()

            coVerify(exactly = 1) { events.refreshEventsForYear(1994) }
            coVerify(exactly = 1) { teams.refreshAllTeams() }
        }

    @Test
    fun `after every year fails the next call fetches them again`() =
        runTest {
            val sync = manager()
            coEvery { events.refreshEventsForYear(1993) } throws IOException("offline") andThen Unit

            sync.syncIfNeeded()
            sync.syncIfNeeded()
            sync.syncIfNeeded()

            coVerify(exactly = 2) { events.refreshEventsForYear(1993) }
        }

    @Test
    fun `after the teams fail the next call fetches them again`() =
        runTest {
            val sync = manager()
            coEvery { teamDao.getCount() } returns 0
            coEvery { teams.refreshAllTeams() } throws IOException("offline") andThen Unit

            sync.syncIfNeeded()
            sync.syncIfNeeded()
            sync.syncIfNeeded()

            coVerify(exactly = 2) { teams.refreshAllTeams() }
        }

    @Test
    fun `a database error is logged, not thrown, and the next call retries`() =
        runTest {
            val sync = manager()
            coEvery { eventDao.getLoadedYears() } throws SQLiteException("disk I/O error") andThen
                listOf(1992)

            sync.syncIfNeeded()
            sync.syncIfNeeded()

            coVerify(exactly = 1) { events.refreshEventsForYear(1993) }
        }
}
