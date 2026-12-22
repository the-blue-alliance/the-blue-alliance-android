package com.thebluealliance.android.data.repository

import com.thebluealliance.android.data.local.TBADatabase
import com.thebluealliance.android.data.local.dao.EventTeamDao
import com.thebluealliance.android.data.local.dao.MediaDao
import com.thebluealliance.android.data.local.dao.TeamDao
import com.thebluealliance.android.data.local.dao.TeamEventStatusDao
import com.thebluealliance.android.data.local.entity.TeamEntity
import com.thebluealliance.android.data.mappers.toEntity
import com.thebluealliance.android.data.remote.TbaApi
import com.thebluealliance.android.data.remote.dto.TeamDto
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException

class TeamRepositoryTest {
    private val api: TbaApi = mockk()
    private val db: TBADatabase = mockk(relaxed = true)
    private val teamDao: TeamDao = mockk(relaxUnitFun = true)
    private val mediaDao: MediaDao = mockk(relaxUnitFun = true)
    private val eventTeamDao: EventTeamDao = mockk(relaxUnitFun = true)
    private val teamEventStatusDao: TeamEventStatusDao = mockk(relaxUnitFun = true)

    private val repo = TeamRepository(api, db, teamDao, mediaDao, eventTeamDao, teamEventStatusDao)

    private fun teams(count: Int): List<TeamDto> =
        List(count) { TeamDto(key = "frc$it", teamNumber = it) }

    @Test
    fun `refreshAllTeams pages until the API returns an empty page`() =
        runTest {
            coEvery { api.getTeams(0) } returns teams(500)
            coEvery { api.getTeams(1) } returns teams(500)
            coEvery { api.getTeams(2) } returns teams(7)
            coEvery { api.getTeams(3) } returns emptyList()

            repo.refreshAllTeams()

            coVerify(exactly = 1) { api.getTeams(3) }
            coVerify(exactly = 0) { api.getTeams(4) }
        }

    @Test
    fun `refreshAllTeams writes every page at once`() =
        runTest {
            (0 until 9).forEach { page ->
                coEvery { api.getTeams(page) } returns
                    List(
                        500,
                    ) { TeamDto(key = "frc${page * 500 + it}", teamNumber = page * 500 + it) }
            }
            coEvery { api.getTeams(9) } returns teams(14)
            coEvery { api.getTeams(match { it > 9 }) } returns emptyList()
            val written = slot<List<TeamEntity>>()
            coEvery { teamDao.replaceThroughHighest(capture(written)) } returns Unit

            repo.refreshAllTeams()

            coVerify(exactly = 1) { teamDao.replaceThroughHighest(any()) }
            assertEquals(9 * 500 + 14, written.captured.size)
        }

    @Test
    fun `refreshAllTeams writes nothing when a page fails`() =
        runTest {
            coEvery { api.getTeams(any()) } returns teams(500)
            coEvery { api.getTeams(5) } throws IOException("network down")

            assertTrue(runCatching { repo.refreshAllTeams() }.exceptionOrNull() is IOException)

            coVerify(exactly = 0) { teamDao.replaceThroughHighest(any()) }
        }

    @Test
    fun `hasTeams counts rows instead of loading them`() =
        runTest {
            coEvery { teamDao.getCount() } returns 9514

            assertTrue(repo.hasTeams())
            verify(exactly = 0) { teamDao.observeAll() }
        }

    @Test
    fun `hasTeams is false for an empty table`() =
        runTest {
            coEvery { teamDao.getCount() } returns 0

            assertFalse(repo.hasTeams())
        }

    @Test
    fun `refreshAllTeams removes cached teams the server no longer returns`() =
        runTest {
            val dao = FakeTeamDao(0, 2, 254, 9930)
            returnPages(listOf(1, 254), listOf(604, 10000))

            repoWith(dao).refreshAllTeams()

            assertEquals(listOf(1, 254, 604, 10000), dao.numbers)
        }

    @Test
    fun `refreshAllTeams keeps cached teams above an empty page in the middle`() =
        runTest {
            val dao = FakeTeamDao(2, 254, 9999)
            returnPages(listOf(1, 254), emptyList(), listOf(9999))

            repoWith(dao).refreshAllTeams()

            assertEquals(listOf(1, 254, 9999), dao.numbers)
        }

    @Test
    fun `refreshAllTeams keeps cached teams when the server returns none`() =
        runTest {
            val dao = FakeTeamDao(2, 254)
            returnPages(emptyList())

            repoWith(dao).refreshAllTeams()

            assertEquals(listOf(2, 254), dao.numbers)
        }

    @Test
    fun `refreshAllTeams keeps cached teams when a page fails`() =
        runTest {
            val dao = FakeTeamDao(2, 254)
            returnPages(listOf(1, 254))
            coEvery { api.getTeams(1) } throws IOException("network down")

            assertTrue(runCatching { repoWith(dao).refreshAllTeams() }.isFailure)

            assertEquals(listOf(2, 254), dao.numbers)
        }

    private fun repoWith(dao: TeamDao) =
        TeamRepository(api, db, dao, mediaDao, eventTeamDao, teamEventStatusDao)

    private fun returnPages(vararg pages: List<Int>) {
        coEvery { api.getTeams(any()) } returns emptyList()
        pages.forEachIndexed { page, numbers ->
            coEvery { api.getTeams(page) } returns
                numbers.map { TeamDto(key = "frc$it", teamNumber = it) }
        }
    }
}

/** Keeps teams in memory, so tests can check what a refresh leaves cached. */
private class FakeTeamDao(
    vararg cached: Int,
) : TeamDao {
    private val teams =
        cached.associateWith { TeamDto(key = "frc$it", teamNumber = it).toEntity() }.toMutableMap()

    val numbers: List<Int> get() = teams.keys.sorted()

    override suspend fun insertAll(teams: List<TeamEntity>) {
        teams.forEach { this.teams[it.number] = it }
    }

    override suspend fun deleteThrough(number: Int) {
        teams.keys.removeAll { it <= number }
    }

    override suspend fun getCount(): Int = teams.size

    override fun observeAll() = throw NotImplementedError()

    override fun observe(key: String) = throw NotImplementedError()

    override fun observeByKeys(keys: List<String>) = throw NotImplementedError()

    override fun search(query: String) = throw NotImplementedError()
}
