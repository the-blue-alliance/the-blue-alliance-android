package com.thebluealliance.android.data.sync

import android.util.Log
import com.thebluealliance.android.data.local.dao.EventDao
import com.thebluealliance.android.data.local.dao.TeamDao
import com.thebluealliance.android.data.repository.EventRepository
import com.thebluealliance.android.data.repository.SeasonRepository
import com.thebluealliance.android.data.repository.TeamRepository
import com.thebluealliance.android.di.ApplicationScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DataSyncManager
    @Inject
    constructor(
        private val seasons: SeasonRepository,
        private val eventDao: EventDao,
        private val teamDao: TeamDao,
        private val eventRepository: EventRepository,
        private val teamRepository: TeamRepository,
        @param:ApplicationScope private val appScope: CoroutineScope,
    ) {
        companion object {
            private const val TAG = "DataSyncManager"
            private const val FIRST_EVENT_YEAR = 1992
            private const val TEAM_COUNT_THRESHOLD = 500
        }

        private val lock = Any()

        private var job: Job? = null

        @Volatile private var synced = false

        /**
         * Syncs once per process. The sync runs in [appScope], so cancelling the caller (an
         * Activity destroyed by rotation) leaves it running; a caller that arrives meanwhile waits
         * for it. A call after a run that got no season, or where a fetch failed, runs it again.
         * The season comes from [SeasonRepository], so this shares the one status fetch the season
         * pickers make.
         */
        suspend fun syncIfNeeded() {
            val current =
                synchronized(lock) {
                    if (synced) return
                    job?.takeIf { it.isActive }
                        ?: appScope.launch { synced = sync() }.also { job = it }
                }
            current.join()
        }

        /** True when every missing year and the teams were fetched. */
        private suspend fun sync(): Boolean =
            try {
                val maxSeason = seasons.maxSeason()
                if (maxSeason == null) {
                    Log.w(TAG, "Sync skipped: no API status")
                    false
                } else {
                    val eventsSynced = syncEvents(maxSeason)
                    val teamsSynced = syncTeams()
                    eventsSynced && teamsSynced
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Sync failed", e)
                false
            }

        /** True when no year failed. */
        private suspend fun syncEvents(maxSeason: Int): Boolean {
            val loadedYears = eventDao.getLoadedYears().toSet()
            val allYears = FIRST_EVENT_YEAR..maxSeason
            val missingYears = allYears.filter { it !in loadedYears }

            if (missingYears.isEmpty()) {
                Log.d(TAG, "All event years already loaded")
                return true
            }

            Log.d(TAG, "Syncing ${missingYears.size} missing event years")
            var allSynced = true
            for (year in missingYears) {
                try {
                    eventRepository.refreshEventsForYear(year)
                    Log.d(TAG, "Synced events for $year")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to sync events for $year", e)
                    allSynced = false
                }
            }
            return allSynced
        }

        /** True when the teams were already loaded or the refresh succeeded. */
        private suspend fun syncTeams(): Boolean {
            val teamCount = teamDao.getCount()
            if (teamCount >= TEAM_COUNT_THRESHOLD) {
                Log.d(TAG, "Teams already loaded ($teamCount)")
                return true
            }

            Log.d(TAG, "Syncing teams ($teamCount below threshold)")
            return try {
                teamRepository.refreshAllTeams()
                Log.d(TAG, "Teams sync complete")
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to sync teams", e)
                false
            }
        }
    }
