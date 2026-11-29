package com.thebluealliance.android.data.repository

import androidx.room.withTransaction
import com.thebluealliance.android.data.local.TBADatabase
import com.thebluealliance.android.data.local.dao.MatchDao
import com.thebluealliance.android.data.mappers.toDomain
import com.thebluealliance.android.data.mappers.toEntity
import com.thebluealliance.android.data.remote.TbaApi
import com.thebluealliance.android.domain.model.Match
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MatchRepository
    @Inject
    constructor(
        private val api: TbaApi,
        private val db: TBADatabase,
        private val matchDao: MatchDao,
    ) {
        // Mapping parses each score breakdown (see Match.rpBonuses), so it runs on Default, not on
        // the collector's main thread. Room re-emits on any write to the table; equal lists are
        // dropped so unrelated writes don't recompose the match list.
        fun observeEventMatches(eventKey: String): Flow<List<Match>> =
            matchDao
                .observeByEvent(eventKey)
                .map { list -> list.map { it.toDomain() } }
                .distinctUntilChanged()
                .flowOn(Dispatchers.Default)

        fun observeMatch(key: String): Flow<Match?> =
            matchDao
                .observe(key)
                .map { it?.toDomain() }
                .distinctUntilChanged()
                .flowOn(Dispatchers.Default)

        fun observeMatches(keys: List<String>): Flow<List<Match>> =
            matchDao
                .observeByKeys(keys)
                .map { list -> list.map { it.toDomain() } }
                .distinctUntilChanged()
                .flowOn(Dispatchers.Default)

        suspend fun refreshMatch(matchKey: String) {
            val dto = api.getMatch(matchKey)
            matchDao.insertAll(listOf(dto.toEntity()))
        }

        suspend fun refreshEventMatches(eventKey: String) {
            val dtos = api.getEventMatches(eventKey)
            db.withTransaction {
                matchDao.deleteByEvent(eventKey)
                matchDao.insertAll(dtos.map { it.toEntity() })
            }
        }
    }
