package com.thebluealliance.android.data.repository

import androidx.room.withTransaction
import com.thebluealliance.android.data.local.TBADatabase
import com.thebluealliance.android.data.local.dao.EventTeamDao
import com.thebluealliance.android.data.local.dao.MediaDao
import com.thebluealliance.android.data.local.dao.TeamDao
import com.thebluealliance.android.data.local.dao.TeamEventStatusDao
import com.thebluealliance.android.data.local.entity.EventTeamEntity
import com.thebluealliance.android.data.local.entity.TeamEventStatusEntity
import com.thebluealliance.android.data.mappers.toDomain
import com.thebluealliance.android.data.mappers.toEntity
import com.thebluealliance.android.data.remote.TbaApi
import com.thebluealliance.android.data.remote.dto.TeamDto
import com.thebluealliance.android.domain.model.Media
import com.thebluealliance.android.domain.model.Team
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TeamRepository
    @Inject
    constructor(
        private val api: TbaApi,
        private val db: TBADatabase,
        private val teamDao: TeamDao,
        private val mediaDao: MediaDao,
        private val eventTeamDao: EventTeamDao,
        private val teamEventStatusDao: TeamEventStatusDao,
    ) {
        fun searchTeams(query: String): Flow<List<Team>> =
            teamDao.search(query).map { list -> list.map { it.toDomain() } }.mappedOffMain()

        fun observeAllTeams(): Flow<List<Team>> =
            teamDao.observeAll().map { list -> list.map { it.toDomain() } }.mappedOffMain()

        fun observeTeam(key: String): Flow<Team?> =
            teamDao
                .observe(key)
                .map {
                    it?.toDomain()
                }.mappedOffMain()

        fun observeTeams(keys: List<String>): Flow<List<Team>> =
            teamDao.observeByKeys(keys).map { list -> list.map { it.toDomain() } }.mappedOffMain()

        fun observeTeamMedia(
            teamKey: String,
            year: Int,
        ): Flow<List<Media>> =
            mediaDao
                .observeByTeamYear(teamKey, year)
                .map { list ->
                    list.map { it.toDomain() }
                }.mappedOffMain()

        /** Whether any team is cached, without loading the list. */
        suspend fun hasTeams(): Boolean = teamDao.getCount() > 0

        /**
         * Pages through the full teams list until an empty page. The API pages by 500
         * team numbers, so a fixed page range goes stale as rookie numbers grow.
         *
         * Every page is fetched before one write, so the list observers re-query once, not once
         * per page. A failed page writes nothing and leaves the cached teams as they were.
         *
         * Cached teams the server no longer returns are removed.
         */
        suspend fun refreshAllTeams() {
            val dtos = mutableListOf<TeamDto>()
            var firstPage = 0
            while (true) {
                val pages =
                    coroutineScope {
                        (firstPage until firstPage + TEAM_PAGES_IN_FLIGHT)
                            .map { page -> async { api.getTeams(page) } }
                            .awaitAll()
                    }
                val filled = pages.takeWhile { it.isNotEmpty() }
                filled.forEach { dtos += it }
                if (filled.size < pages.size) break
                firstPage += TEAM_PAGES_IN_FLIGHT
            }
            if (dtos.isEmpty()) return
            val entities = withContext(Dispatchers.Default) { dtos.map { it.toEntity() } }
            teamDao.replaceThroughHighest(entities)
        }

        fun observeEventTeamKeys(eventKey: String): Flow<List<String>> =
            eventTeamDao
                .observeByEvent(eventKey)
                .map { list ->
                    list.map { it.teamKey }
                }.mappedOffMain()

        suspend fun refreshEventTeams(eventKey: String) {
            val dtos = api.getEventTeams(eventKey)
            db.withTransaction {
                teamDao.insertAll(dtos.map { it.toEntity() })
                eventTeamDao.deleteByEvent(eventKey)
                eventTeamDao.insertAll(
                    dtos.map { EventTeamEntity(eventKey = eventKey, teamKey = it.key) },
                )
            }
        }

        suspend fun refreshTeam(teamKey: String) {
            val dto = api.getTeam(teamKey)
            teamDao.insertAll(listOf(dto.toEntity()))
        }

        suspend fun refreshTeamMedia(
            teamKey: String,
            year: Int,
        ) {
            val dtos = api.getTeamMedia(teamKey, year)
            db.withTransaction {
                mediaDao.deleteByTeamYear(teamKey, year)
                mediaDao.insertAll(dtos.map { it.toEntity(teamKey, year) })
            }
        }

        fun observeTeamEventPitLocation(
            teamKey: String,
            eventKey: String,
        ): Flow<String?> =
            teamEventStatusDao
                .observe(teamKey, eventKey)
                .map {
                    it?.pitLocation
                }.mappedOffMain()

        suspend fun refreshTeamEventPitLocation(
            teamKey: String,
            eventKey: String,
        ) {
            val pitLocation = api.getTeamEventStatus(teamKey, eventKey)?.pitLocation
            teamEventStatusDao.insert(TeamEventStatusEntity(teamKey, eventKey, pitLocation))
        }

        private companion object {
            /** Pages fetched at once: the 27 requests (26 pages and the empty end) take 7 rounds. */
            const val TEAM_PAGES_IN_FLIGHT = 4
        }
    }
