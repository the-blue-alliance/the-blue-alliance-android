package com.thebluealliance.android.data.repository

import app.cash.turbine.test
import com.thebluealliance.android.data.local.TBADatabase
import com.thebluealliance.android.data.local.dao.AllianceDao
import com.thebluealliance.android.data.local.dao.AwardDao
import com.thebluealliance.android.data.local.dao.EventAdvancementPointsDao
import com.thebluealliance.android.data.local.dao.EventCOPRsDao
import com.thebluealliance.android.data.local.dao.EventDao
import com.thebluealliance.android.data.local.dao.EventInsightsDao
import com.thebluealliance.android.data.local.dao.EventOPRsDao
import com.thebluealliance.android.data.local.dao.EventRankingSortOrderDao
import com.thebluealliance.android.data.local.dao.EventTeamDao
import com.thebluealliance.android.data.local.dao.RankingDao
import com.thebluealliance.android.data.local.dao.TeamEventStatusDao
import com.thebluealliance.android.data.local.entity.EventAdvancementPointsEntity
import com.thebluealliance.android.data.local.entity.EventEntity
import com.thebluealliance.android.data.local.entity.EventRankingSortOrderEntity
import com.thebluealliance.android.data.local.entity.PointsSource
import com.thebluealliance.android.data.remote.TbaApi
import com.thebluealliance.android.data.remote.dto.EventDistrictPointsEntryDto
import com.thebluealliance.android.data.remote.dto.EventDistrictPointsResponseDto
import com.thebluealliance.android.data.remote.dto.EventDto
import com.thebluealliance.android.data.remote.dto.RankingItemDto
import com.thebluealliance.android.data.remote.dto.RankingResponseDto
import com.thebluealliance.android.data.remote.dto.RankingSortOrderDto
import com.thebluealliance.android.data.remote.dto.TeamRecordDto
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Test

class EventRepositoryTest {
    private val api: TbaApi = mockk()
    private val db: TBADatabase =
        mockk(relaxed = true) {
            val executor =
                java.util.concurrent.Executors
                    .newSingleThreadExecutor()
            every { queryExecutor } returns executor
            every { transactionExecutor } returns executor
        }
    private val eventDao: EventDao = mockk(relaxUnitFun = true)
    private val awardDao: AwardDao = mockk(relaxUnitFun = true)
    private val rankingDao: RankingDao = mockk(relaxUnitFun = true)
    private val allianceDao: AllianceDao = mockk(relaxUnitFun = true)
    private val eventTeamDao: EventTeamDao = mockk(relaxUnitFun = true)
    private val eventAdvancementPointsDao: EventAdvancementPointsDao = mockk(relaxUnitFun = true)
    private val eventOPRsDao: EventOPRsDao = mockk(relaxUnitFun = true)
    private val eventCOPRsDao: EventCOPRsDao = mockk(relaxUnitFun = true)
    private val eventInsightsDao: EventInsightsDao = mockk(relaxUnitFun = true)
    private val eventRankingSortOrderDao: EventRankingSortOrderDao = mockk(relaxUnitFun = true)
    private val teamEventStatusDao: TeamEventStatusDao = mockk(relaxUnitFun = true)

    private val repo =
        EventRepository(
            api,
            db,
            eventDao,
            awardDao,
            rankingDao,
            allianceDao,
            eventTeamDao,
            eventAdvancementPointsDao,
            eventOPRsDao,
            eventCOPRsDao,
            eventInsightsDao,
            eventRankingSortOrderDao,
            teamEventStatusDao,
        )

    @Test
    fun `refresh methods propagate API failures without touching the DAO`() =
        runTest {
            coEvery { api.getEventAwards("2026test") } throws java.io.IOException("network down")

            val thrown = runCatching { repo.refreshEventAwards("2026test") }.exceptionOrNull()

            assertEquals("network down", thrown?.message)
            coVerify(exactly = 0) { awardDao.deleteByEvent(any()) }
        }

    @Test
    fun `refreshEventsForYear fetches from API and inserts into DAO`() =
        runTest {
            val dto =
                EventDto(
                    key = "2024casj",
                    name = "Silicon Valley Regional",
                    eventCode = "casj",
                    year = 2024,
                    city = "San Jose",
                    stateProv = "CA",
                    country = "USA",
                    startDate = "2024-03-27",
                    endDate = "2024-03-30",
                )
            coEvery { api.getEventsForYear(2024) } returns listOf(dto)

            val insertedSlot = slot<List<EventEntity>>()
            coEvery { eventDao.insertAll(capture(insertedSlot)) } returns Unit

            repo.refreshEventsForYear(2024)

            coVerify(exactly = 1) { api.getEventsForYear(2024) }
            coVerify(exactly = 1) { eventDao.deleteByYear(2024) }
            coVerify(exactly = 1) { eventDao.insertAll(any()) }

            val inserted = insertedSlot.captured
            assertEquals(1, inserted.size)
            assertEquals("2024casj", inserted[0].key)
            assertEquals("Silicon Valley Regional", inserted[0].name)
            assertEquals(2024, inserted[0].year)
            assertEquals("CA", inserted[0].state)
        }

    private val casjEntity =
        EventEntity(
            key = "2024casj",
            name = "Silicon Valley Regional",
            eventCode = "casj",
            year = 2024,
            type = null,
            district = null,
            city = "San Jose",
            state = "CA",
            country = "USA",
            startDate = "2024-03-27",
            endDate = "2024-03-30",
            week = 4,
            shortName = "Silicon Valley",
            website = null,
            timezone = null,
            webcasts = null,
            locationName = null,
            address = null,
            gmapsUrl = null,
            playoffType = 8,
        )

    @Test
    fun `observeEventsForYear drops a re-query that returns the same rows`() =
        runTest {
            every { eventDao.observeByYear(2024) } returns
                flowOf(listOf(casjEntity), listOf(casjEntity), listOf(casjEntity.copy(week = 5)))

            repo.observeEventsForYear(2024).test {
                assertEquals(4, awaitItem().single().week)
                assertEquals(5, awaitItem().single().week)
                awaitComplete()
            }
        }

    @Test
    fun `observeEventsForYear maps rows off the collecting thread`() =
        runTest {
            val collector = Thread.currentThread()
            val mappedOn = mutableListOf<Thread>()
            every { eventDao.observeByYear(2024) } returns
                flowOf(listOf(casjEntity)).onEach { mappedOn += Thread.currentThread() }

            repo.observeEventsForYear(2024).first()

            assertNotSame(collector, mappedOn.single())
        }

    @Test
    fun `observeEventsForYear returns domain models from DAO`() =
        runTest {
            every { eventDao.observeByYear(2024) } returns flowOf(listOf(casjEntity))

            repo.observeEventsForYear(2024).test {
                val events = awaitItem()
                assertEquals(1, events.size)
                assertEquals("2024casj", events[0].key)
                assertEquals("Silicon Valley Regional", events[0].name)
                assertEquals("CA", events[0].state)
                awaitComplete()
            }
        }

    @Test
    fun `refreshEventRankings persists rankings and sort order metadata`() =
        runTest {
            val eventKey = "2026test"
            val response =
                RankingResponseDto(
                    rankings =
                        listOf(
                            RankingItemDto(
                                teamKey = "frc254",
                                rank = 1,
                                matchesPlayed = 12,
                                record = TeamRecordDto(wins = 10, losses = 2, ties = 0),
                                sortOrders = listOf(2.5, 1.0),
                                extraStats = listOf(120.0),
                            ),
                        ),
                    sortOrderInfo =
                        listOf(
                            RankingSortOrderDto(name = "Ranking Score", precision = 2),
                            RankingSortOrderDto(name = "Auto Points", precision = 0),
                        ),
                    extraStatsInfo =
                        listOf(
                            RankingSortOrderDto(name = "Cargo Scored", precision = 0),
                        ),
                )
            coEvery { api.getEventRankings(eventKey) } returns response

            val sortOrderEntitySlot = slot<EventRankingSortOrderEntity>()
            coEvery { eventRankingSortOrderDao.insert(capture(sortOrderEntitySlot)) } returns Unit

            repo.refreshEventRankings(eventKey)

            coVerify(exactly = 1) { api.getEventRankings(eventKey) }
            coVerify(exactly = 1) { rankingDao.deleteByEvent(eventKey) }
            coVerify(exactly = 1) { rankingDao.insertAll(any()) }
            coVerify(exactly = 1) { eventRankingSortOrderDao.delete(eventKey) }
            coVerify(exactly = 1) { eventRankingSortOrderDao.insert(any()) }

            val entity = sortOrderEntitySlot.captured
            assertEquals(eventKey, entity.eventKey)
            assertEquals(true, entity.sortOrderInfo.contains("Ranking Score"))
            assertEquals(true, entity.extraStatsInfo?.contains("Cargo Scored") == true)
        }

    @Test
    fun `refreshEventRegionalPoints deletes only the regional source, never district`() =
        runTest {
            val eventKey = "2024onwat"
            coEvery { api.getEventRegionalPoints(eventKey) } returns
                EventDistrictPointsResponseDto(points = emptyMap())

            repo.refreshEventRegionalPoints(eventKey)

            // Regression: an empty regional response must not wipe district rows.
            // Both refreshes used to share deleteByEvent(eventKey) on one table, so
            // whichever ran last (with an empty response) blanked the other's data.
            coVerify(exactly = 1) {
                eventAdvancementPointsDao.deleteByEvent(eventKey, PointsSource.REGIONAL)
            }
            coVerify(exactly = 0) {
                eventAdvancementPointsDao.deleteByEvent(eventKey, PointsSource.DISTRICT)
            }
        }

    @Test
    fun `refreshEventDistrictPoints tags rows with the district source`() =
        runTest {
            val eventKey = "2024onwat"
            coEvery { api.getEventDistrictPoints(eventKey) } returns
                EventDistrictPointsResponseDto(
                    points = mapOf("frc1114" to EventDistrictPointsEntryDto(total = 22)),
                )

            val insertedSlot = slot<List<EventAdvancementPointsEntity>>()
            coEvery { eventAdvancementPointsDao.insertAll(capture(insertedSlot)) } returns Unit

            repo.refreshEventDistrictPoints(eventKey)

            coVerify(exactly = 1) {
                eventAdvancementPointsDao.deleteByEvent(eventKey, PointsSource.DISTRICT)
            }
            coVerify(exactly = 0) {
                eventAdvancementPointsDao.deleteByEvent(eventKey, PointsSource.REGIONAL)
            }
            assertEquals(PointsSource.DISTRICT, insertedSlot.captured.single().source)
            assertEquals("frc1114", insertedSlot.captured.single().teamKey)
        }
}
