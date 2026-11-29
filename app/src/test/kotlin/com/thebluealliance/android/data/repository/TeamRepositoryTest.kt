package com.thebluealliance.android.data.repository

import com.thebluealliance.android.data.local.TBADatabase
import com.thebluealliance.android.data.local.dao.EventTeamDao
import com.thebluealliance.android.data.local.dao.MediaDao
import com.thebluealliance.android.data.local.dao.TeamDao
import com.thebluealliance.android.data.local.dao.TeamEventStatusDao
import com.thebluealliance.android.data.local.entity.TeamEntity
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
    fun `refreshAllTeams writes every page in one insert`() =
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
            coEvery { teamDao.insertAll(capture(written)) } returns Unit

            repo.refreshAllTeams()

            coVerify(exactly = 1) { teamDao.insertAll(any()) }
            assertEquals(9 * 500 + 14, written.captured.size)
        }

    @Test
    fun `refreshAllTeams writes nothing when a page fails`() =
        runTest {
            coEvery { api.getTeams(any()) } returns teams(500)
            coEvery { api.getTeams(5) } throws IOException("network down")

            assertTrue(runCatching { repo.refreshAllTeams() }.exceptionOrNull() is IOException)

            coVerify(exactly = 0) { teamDao.insertAll(any()) }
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
}
