package com.thebluealliance.android.data.repository

import app.cash.turbine.test
import com.thebluealliance.android.data.local.TBADatabase
import com.thebluealliance.android.data.local.dao.MatchDao
import com.thebluealliance.android.data.local.entity.MatchEntity
import com.thebluealliance.android.data.remote.TbaApi
import com.thebluealliance.android.domain.AllianceRpBonuses
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MatchRepositoryTest {
    private val api: TbaApi = mockk()
    private val db: TBADatabase = mockk(relaxed = true)
    private val matchDao: MatchDao = mockk()
    private val repo = MatchRepository(api, db, matchDao)

    private fun entity(
        matchNumber: Int,
        scoreBreakdown: String? = BREAKDOWN,
    ) = MatchEntity(
        key = "2025casj_qm$matchNumber",
        eventKey = "2025casj",
        compLevel = "qm",
        matchNumber = matchNumber,
        setNumber = 1,
        time = null,
        actualTime = null,
        predictedTime = null,
        redTeamKeys = "frc1,frc2,frc3",
        redSurrogateTeamKeys = "",
        redScore = 100,
        blueTeamKeys = "frc4,frc5,frc6",
        blueSurrogateTeamKeys = "",
        blueScore = 90,
        winningAlliance = "red",
        scoreBreakdown = scoreBreakdown,
        videos = null,
    )

    @Test
    fun `event matches carry rp bonuses parsed during mapping`() =
        runTest {
            every { matchDao.observeByEvent("2025casj") } returns flowOf(listOf(entity(1)))

            repo.observeEventMatches("2025casj").test {
                assertEquals(
                    AllianceRpBonuses(
                        red = listOf(true, false, true),
                        blue = listOf(false, false, false),
                    ),
                    awaitItem().single().rpBonuses,
                )
                awaitComplete()
            }
        }

    @Test
    fun `equal re-emissions from room are dropped`() =
        runTest {
            every { matchDao.observeByEvent("2025casj") } returns
                flowOf(listOf(entity(1)), listOf(entity(1)), listOf(entity(1), entity(2)))

            repo.observeEventMatches("2025casj").test {
                assertEquals(1, awaitItem().size)
                assertEquals(2, awaitItem().size)
                awaitComplete()
            }
        }

    @Test
    fun `mapping runs off the collector thread`() =
        runTest {
            var mappedOn: String? = null
            every { matchDao.observeByKeys(listOf("2025casj_qm1")) } returns
                flow {
                    mappedOn = Thread.currentThread().name
                    emit(listOf(entity(1)))
                }

            repo.observeMatches(listOf("2025casj_qm1")).test {
                awaitItem()
                awaitComplete()
            }

            assertTrue(mappedOn!!.startsWith("DefaultDispatcher"), mappedOn)
        }

    @Test
    fun `single match maps rp bonuses and drops repeats`() =
        runTest {
            every { matchDao.observe("2025casj_qm1") } returns flowOf(entity(1), entity(1), null)

            repo.observeMatch("2025casj_qm1").test {
                assertEquals(listOf(true, false, true), awaitItem()?.rpBonuses?.red)
                assertEquals(null, awaitItem())
                awaitComplete()
            }
        }

    private companion object {
        const val BREAKDOWN =
            """{"red": {"autoBonusAchieved": true, "coralBonusAchieved": false, "bargeBonusAchieved": true}, "blue": {}}"""
    }
}
