package com.thebluealliance.android.data.sync

import android.util.Log
import com.thebluealliance.android.data.local.dao.EventDao
import com.thebluealliance.android.data.local.dao.TeamDao
import com.thebluealliance.android.data.repository.EventRepository
import com.thebluealliance.android.data.repository.SeasonRepository
import com.thebluealliance.android.data.repository.TeamRepository
import java.util.concurrent.atomic.AtomicBoolean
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
    ) {
        companion object {
            private const val TAG = "DataSyncManager"
            private const val FIRST_EVENT_YEAR = 1992
            private const val TEAM_COUNT_THRESHOLD = 500
        }

        private val running = AtomicBoolean(false)

        @Volatile private var synced = false

        /**
         * Runs once per process: a later call (a rotation's new Activity) returns at once, unless
         * the earlier sync was cancelled or never got a season. The season comes from
         * [SeasonRepository], so this shares the one status fetch the season pickers make.
         */
        suspend fun syncIfNeeded() {
            if (synced || !running.compareAndSet(false, true)) return
            try {
                val maxSeason = seasons.maxSeason()
                if (maxSeason == null) {
                    Log.w(TAG, "Sync skipped: no API status")
                    return
                }
                syncEvents(maxSeason)
                syncTeams()
                synced = true
            } finally {
                running.set(false)
            }
        }

        private suspend fun syncEvents(maxSeason: Int) {
            val loadedYears = eventDao.getLoadedYears().toSet()
            val allYears = FIRST_EVENT_YEAR..maxSeason
            val missingYears = allYears.filter { it !in loadedYears }

            if (missingYears.isEmpty()) {
                Log.d(TAG, "All event years already loaded")
                return
            }

            Log.d(TAG, "Syncing ${missingYears.size} missing event years")
            for (year in missingYears) {
                try {
                    eventRepository.refreshEventsForYear(year)
                    Log.d(TAG, "Synced events for $year")
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to sync events for $year", e)
                }
            }
        }

        private suspend fun syncTeams() {
            val teamCount = teamDao.getCount()
            if (teamCount >= TEAM_COUNT_THRESHOLD) {
                Log.d(TAG, "Teams already loaded ($teamCount)")
                return
            }

            Log.d(TAG, "Syncing teams ($teamCount below threshold)")
            try {
                teamRepository.refreshAllTeams()
                Log.d(TAG, "Teams sync complete")
            } catch (e: Exception) {
                Log.w(TAG, "Failed to sync teams", e)
            }
        }
    }
