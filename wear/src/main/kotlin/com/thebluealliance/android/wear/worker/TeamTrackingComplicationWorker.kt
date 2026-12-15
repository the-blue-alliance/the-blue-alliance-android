package com.thebluealliance.android.wear.worker

import android.content.ComponentName
import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.thebluealliance.android.data.remote.dto.EventDto
import com.thebluealliance.android.data.remote.dto.MatchDto
import com.thebluealliance.android.wear.complication.TeamTrackingComplicationService
import com.thebluealliance.android.wear.data.WearTbaApi
import com.thebluealliance.android.wear.tracker.Alliance
import com.thebluealliance.android.wear.tracker.TeamTrackerPreferences
import com.thebluealliance.android.wear.widget.TeamTrackerWidget
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException

@HiltWorker
class TeamTrackingComplicationWorker
    @AssistedInject
    constructor(
        @Assisted appContext: Context,
        @Assisted workerParams: WorkerParameters,
        private val api: WearTbaApi,
    ) : CoroutineWorker(appContext, workerParams) {
        companion object {
            private const val TAG = "ComplicationRefresh"
            internal const val WORK_NAME = "complication_refresh"
            internal const val FAST_WORK_NAME = "complication_fast_refresh"
            internal const val IMMEDIATE_WORK_NAME = "complication_immediate_refresh"

            private val networkConstraints =
                Constraints
                    .Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()

            fun enqueuePeriodicRefresh(context: Context) {
                val request =
                    PeriodicWorkRequestBuilder<TeamTrackingComplicationWorker>(
                        6,
                        TimeUnit.HOURS,
                    ).setConstraints(
                        Constraints
                            .Builder()
                            .setRequiredNetworkType(NetworkType.CONNECTED)
                            .setRequiresBatteryNotLow(true)
                            .build(),
                    ).build()
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request,
                )
            }

            fun cancelPeriodicRefresh(context: Context) {
                val wm = WorkManager.getInstance(context)
                wm.cancelUniqueWork(WORK_NAME)
                wm.cancelUniqueWork(FAST_WORK_NAME)
            }

            private fun enqueueFastRefresh(context: Context) {
                val request =
                    OneTimeWorkRequestBuilder<TeamTrackingComplicationWorker>()
                        .setInitialDelay(15, TimeUnit.MINUTES)
                        .setConstraints(networkConstraints)
                        .build()
                WorkManager.getInstance(context).enqueueUniqueWork(
                    FAST_WORK_NAME,
                    ExistingWorkPolicy.REPLACE,
                    request,
                )
            }

            fun enqueueImmediateRefresh(context: Context) {
                val request =
                    OneTimeWorkRequestBuilder<TeamTrackingComplicationWorker>()
                        .setConstraints(networkConstraints)
                        // Unique-work names aren't visible on WorkInfo; the tag lets the tracker
                        // tell this "refresh now" request apart from the scheduled ones.
                        .addTag(IMMEDIATE_WORK_NAME)
                        .build()
                WorkManager.getInstance(context).enqueueUniqueWork(
                    IMMEDIATE_WORK_NAME,
                    ExistingWorkPolicy.REPLACE,
                    request,
                )
            }
        }

        /** Intermediate result of fetching a team's event/match data. */
        private data class TeamEventData(
            val events: List<EventDto>,
            val currentEvent: EventDto?,
            val teamMatches: List<MatchDto>,
            val avatarBase64: String?,
        )

        override suspend fun doWork(): Result {
            val trackerPrefs = TeamTrackerPreferences(applicationContext)
            val result = refresh(trackerPrefs)
            // The widget also shows "team not found", so refresh it after a failure too.
            requestWidgetUpdate()
            return result
        }

        private suspend fun refresh(trackerPrefs: TeamTrackerPreferences): Result =
            try {
                val trackerTeam = trackerPrefs.teamNumber
                var anyActiveEvent = false

                if (trackerTeam.isNotBlank()) {
                    val teamKey = "frc$trackerTeam"
                    val data = fetchTeamEventData(teamKey)

                    // Update app-level team tracker
                    try {
                        val hasActive = updateAppTracker(trackerPrefs, trackerTeam, data)
                        if (hasActive) anyActiveEvent = true
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to update app tracker", e)
                    }
                } else {
                    // No team is tracked anymore — cancel the periodic refresh so the
                    // worker stops waking every 6h to do nothing. It gets re-enqueued
                    // when a team is set again.
                    cancelPeriodicRefresh(applicationContext)
                }

                if (anyActiveEvent) {
                    enqueueFastRefresh(applicationContext)
                }

                // The complication reads the tracker prefs just written; ask the watch face for it.
                requestComplicationUpdate()

                trackerPrefs.lastRefreshFailed = false
                trackerPrefs.teamNotFound = false
                if (trackerPrefs.teamNumber.isNotBlank()) {
                    trackerPrefs.lastSuccessAtMillis = System.currentTimeMillis()
                }
                Result.success()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to update complications", e)
                trackerPrefs.lastRefreshFailed = true
                when (RefreshFailure.of(e)) {
                    RefreshFailure.TEAM_NOT_FOUND -> {
                        // Retrying a team that doesn't exist only wastes wakeups. Stop until the
                        // user picks another team, which re-enqueues the refresh.
                        trackerPrefs.teamNotFound = true
                        cancelPeriodicRefresh(applicationContext)
                        Result.failure()
                    }
                    RefreshFailure.TRANSIENT -> Result.retry()
                }
            } finally {
                // Close any batch a failed updateAppTracker left open.
                trackerPrefs.applyBatch()
            }

        /**
         * Glance Wear is alpha: if its update call fails (say, on a host without widgets), log it
         * rather than let it change the data refresh's result.
         */
        private suspend fun requestWidgetUpdate() {
            try {
                TeamTrackerWidget().triggerUpdateAll(applicationContext)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to update the widget", e)
            }
        }

        private fun requestComplicationUpdate() {
            val requester =
                ComplicationDataSourceUpdateRequester.create(
                    applicationContext,
                    ComponentName(applicationContext, TeamTrackingComplicationService::class.java),
                )
            requester.requestUpdateAll()
        }

        // region Data fetching

        /** Fetch events, current event matches, and avatar for a team. */
        private suspend fun fetchTeamEventData(teamKey: String): TeamEventData {
            val year = LocalDate.now().year

            // Let this throw — doWork() catches it and returns Result.retry(),
            // preserving cached data instead of overwriting with empty values.
            val events = api.getTeamEvents(teamKey, year)

            val currentEvent = findCurrentEvent(events, teamKey)

            val teamMatches =
                if (currentEvent != null) {
                    try {
                        api
                            .getEventMatches(currentEvent.key)
                            .filter { match ->
                                val red = match.alliances?.red?.teamKeys ?: emptyList()
                                val blue = match.alliances?.blue?.teamKeys ?: emptyList()
                                teamKey in red || teamKey in blue
                            }.sortedWith(
                                compareBy(
                                    { MatchLogic.compLevelOrder(it.compLevel) },
                                    { it.setNumber },
                                    { it.matchNumber },
                                ),
                            )
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed to fetch matches for ${currentEvent.key}", e)
                        emptyList()
                    }
                } else {
                    emptyList()
                }

            val avatarBase64 = fetchAvatar(teamKey, year)

            return TeamEventData(events, currentEvent, teamMatches, avatarBase64)
        }

        private suspend fun fetchAvatar(
            teamKey: String,
            year: Int,
        ): String? =
            try {
                val media = api.getTeamMedia(teamKey, year)
                val avatar =
                    media.firstOrNull { it.type == "avatar" }
                        ?: api.getTeamMedia(teamKey, year - 1).firstOrNull { it.type == "avatar" }
                avatar?.base64Image
            } catch (e: Exception) {
                Log.w(TAG, "Failed to fetch avatar for $teamKey", e)
                null
            }

        // endregion

        // region App tracker update

        /** Returns true if the team has an active event. */
        private suspend fun updateAppTracker(
            prefs: TeamTrackerPreferences,
            teamNumber: String,
            data: TeamEventData,
        ): Boolean {
            val teamKey = "frc$teamNumber"

            prefs.beginBatch()
            if (data.avatarBase64 != null) prefs.avatarBase64 = data.avatarBase64

            if (data.currentEvent == null) {
                prefs.hasActiveEvent = false
                prefs.eventName = ""
                prefs.record = ""
                clearLastMatch(prefs)
                clearNextMatch(prefs)

                val upcoming = findAllUpcomingEvents(data.events)
                prefs.upcomingEventName =
                    upcoming.firstOrNull()?.let { it.shortName ?: it.name } ?: ""
                prefs.upcomingEventDate =
                    upcoming.firstOrNull()?.startDate?.let {
                        LocalDate.parse(it).format(DateTimeFormatter.ofPattern("MMM d"))
                    } ?: ""
                prefs.upcomingEvents =
                    if (upcoming.isNotEmpty()) {
                        upcoming.joinToString("|") { event ->
                            val name = event.shortName ?: event.name
                            val date =
                                event.startDate?.let {
                                    LocalDate.parse(it).format(DateTimeFormatter.ofPattern("MMM d"))
                                } ?: ""
                            upcomingEventRow(date, name)
                        }
                    } else {
                        ""
                    }
                prefs.applyBatch()
                return false
            }

            prefs.hasActiveEvent = true
            prefs.eventName = data.currentEvent.shortName ?: data.currentEvent.name
            prefs.upcomingEvents = ""
            prefs.upcomingEventName = ""
            prefs.upcomingEventDate = ""

            prefs.record = MatchLogic.qualRecord(data.teamMatches, teamKey)

            // Last played match
            val lastMatch = data.teamMatches.lastOrNull { (it.alliances?.red?.score ?: -1) >= 0 }
            if (lastMatch != null) {
                prefs.lastMatchLabel = MatchLogic.getShortLabel(lastMatch)
                prefs.lastMatchRedTeams = teamKeysToNumbers(lastMatch.alliances?.red?.teamKeys)
                prefs.lastMatchBlueTeams = teamKeysToNumbers(lastMatch.alliances?.blue?.teamKeys)
                prefs.lastMatchRedScore = lastMatch.alliances?.red?.score ?: -1
                prefs.lastMatchBlueScore = lastMatch.alliances?.blue?.score ?: -1
                prefs.lastMatchWinningAlliance = lastMatch.winningAlliance ?: ""
                val lastAlliance = Alliance.of(lastMatch, teamKey)
                prefs.lastAlliance = lastAlliance?.key ?: ""
                prefs.lastMatchBonusRp = MatchLogic.extractBonusRp(lastMatch, lastAlliance)
            } else {
                clearLastMatch(prefs)
            }

            // Next unplayed match
            val nextMatch = data.teamMatches.firstOrNull { (it.alliances?.red?.score ?: -1) < 0 }
            if (nextMatch != null) {
                prefs.nextMatchLabel = MatchLogic.getShortLabel(nextMatch)
                prefs.nextMatchRedTeams = teamKeysToNumbers(nextMatch.alliances?.red?.teamKeys)
                prefs.nextMatchBlueTeams = teamKeysToNumbers(nextMatch.alliances?.blue?.teamKeys)
                prefs.nextMatchTimeIsEstimate = nextMatch.predictedTime != null
                prefs.nextMatchEpochSeconds = nextMatch.predictedTime ?: nextMatch.time
                prefs.nextAlliance = Alliance.of(nextMatch, teamKey)?.key ?: ""
            } else {
                clearNextMatch(prefs)
            }

            prefs.applyBatch()
            return true
        }

        private fun clearLastMatch(prefs: TeamTrackerPreferences) {
            prefs.lastMatchLabel = ""
            prefs.lastMatchRedTeams = ""
            prefs.lastMatchBlueTeams = ""
            prefs.lastMatchRedScore = -1
            prefs.lastMatchBlueScore = -1
            prefs.lastMatchWinningAlliance = ""
            prefs.lastAlliance = ""
            prefs.lastMatchBonusRp = 0
        }

        private fun clearNextMatch(prefs: TeamTrackerPreferences) {
            prefs.nextMatchLabel = ""
            prefs.nextMatchRedTeams = ""
            prefs.nextMatchBlueTeams = ""
            prefs.nextMatchEpochSeconds = null
            prefs.nextMatchTimeIsEstimate = false
            prefs.nextAlliance = ""
        }

        // endregion

        // region Helpers

        private fun teamKeysToNumbers(keys: List<String>?): String =
            keys?.joinToString(", ") { it.removePrefix("frc") } ?: ""

        private fun findAllUpcomingEvents(events: List<EventDto>): List<EventDto> {
            val today = LocalDate.now()
            return events
                .filter { event ->
                    val start = event.startDate?.let { LocalDate.parse(it) } ?: return@filter false
                    !start.isBefore(today)
                }.sortedBy { it.startDate ?: "" }
        }

        /**
         * Find the current event: running today > recently ended (within 3 days).
         * Among concurrent events, prefer the one with unplayed matches.
         */
        private suspend fun findCurrentEvent(
            events: List<EventDto>,
            teamKey: String,
        ): EventDto? {
            if (events.isEmpty()) return null
            val today = LocalDate.now()

            val currentEvents =
                events.filter { event ->
                    val start = event.startDate?.let { LocalDate.parse(it) } ?: return@filter false
                    val end = event.endDate?.let { LocalDate.parse(it) } ?: start
                    today in start..end
                }

            if (currentEvents.size > 1) {
                for (event in currentEvents) {
                    try {
                        val matches = api.getEventMatches(event.key)
                        val hasUnplayed =
                            matches.any { match ->
                                val red = match.alliances?.red?.teamKeys ?: emptyList()
                                val blue = match.alliances?.blue?.teamKeys ?: emptyList()
                                (teamKey in red || teamKey in blue) &&
                                    (match.alliances?.red?.score ?: -1) < 0
                            }
                        if (hasUnplayed) return event
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed to check matches for ${event.key}", e)
                    }
                }
                return currentEvents.maxByOrNull { it.eventType ?: 0 }
            }

            if (currentEvents.isNotEmpty()) return currentEvents.first()

            // Most recently ended (within 3 days)
            val recentPast =
                events
                    .filter { event ->
                        val end = event.endDate?.let { LocalDate.parse(it) } ?: return@filter false
                        end.isBefore(today) && end.isAfter(today.minusDays(4))
                    }.maxByOrNull { it.endDate ?: "" }

            return recentPast
        }

        // endregion
    }

/** One upcoming-event row, "Mar 20 · Hartford", or just the name when the date is unknown. */
internal fun upcomingEventRow(
    date: String,
    name: String,
): String = if (date.isNotBlank()) "$date · $name" else name
