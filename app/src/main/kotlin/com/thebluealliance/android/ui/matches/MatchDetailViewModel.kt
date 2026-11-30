package com.thebluealliance.android.ui.matches

import androidx.lifecycle.viewModelScope
import com.thebluealliance.android.data.repository.EventRepository
import com.thebluealliance.android.data.repository.MatchRepository
import com.thebluealliance.android.domain.PLAYOFF_COMP_LEVELS
import com.thebluealliance.android.domain.getFullLabel
import com.thebluealliance.android.domain.model.Match
import com.thebluealliance.android.domain.model.PlayoffType
import com.thebluealliance.android.domain.model.withPlayoffAlliances
import com.thebluealliance.android.domain.qualLabelFromKey
import com.thebluealliance.android.navigation.Screen
import com.thebluealliance.android.ui.common.RefreshOutcome
import com.thebluealliance.android.ui.common.RefreshableViewModel
import com.thebluealliance.android.ui.common.UserMessageBus
import com.thebluealliance.android.ui.common.isNotFound
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

@HiltViewModel(assistedFactory = MatchDetailViewModel.Factory::class)
class MatchDetailViewModel
    @AssistedInject
    constructor(
        @Assisted val navKey: Screen.MatchDetail,
        private val matchRepository: MatchRepository,
        private val eventRepository: EventRepository,
        private val userMessages: UserMessageBus,
    ) : RefreshableViewModel() {
        private val matchKey: String = navKey.matchKey
        private val eventKey: String = matchKey.substringBeforeLast("_")
        private val year: Int = matchKey.substring(0, 4).toIntOrNull() ?: 0

        private val refreshOutcome = MutableStateFlow(RefreshOutcome.PENDING)

        private val matchMissing = MutableStateFlow(false)

        // Set only on failure: a fetch that works shows up as the cached event itself, so a
        // playoff title never draws for the default playoff type before the event arrives.
        private val eventFetchFailed = MutableStateFlow(false)

        // Known from the key alone, so the title never changes as the match loads.
        private val initialTitle: String? = qualLabelFromKey(matchKey)

        private val timeFormatter =
            DateTimeFormatter.ofPattern(
                "EEE, MMM d, yyyy 'at' h:mm a",
                Locale.US,
            )

        val uiState: StateFlow<MatchDetailUiState> =
            combine(
                // Keeps the last match shown if its row drops out of the cache (say, an event's
                // match list refresh replacing its rows), so the screen and title never go back
                // to loading.
                matchRepository
                    .observeMatch(matchKey)
                    .runningFold(null as Match?) { last, match -> match ?: last },
                eventRepository.observeEvent(eventKey),
                eventRepository.observeEventAlliances(eventKey),
                refreshOutcome,
                combine(matchMissing, eventFetchFailed, ::Pair),
            ) { match, event, alliances, outcome, (missing, eventFailed) ->
                val breakdown = match?.scoreBreakdown?.let { parseScoreBreakdown(it) }
                val videos = match?.videos?.let { parseVideos(it) } ?: emptyList()
                val timeToDisplay = match?.actualTime ?: match?.predictedTime ?: match?.time
                val isEstimate =
                    match?.actualTime == null &&
                        match?.predictedTime != null &&
                        match.time != null &&
                        kotlin.math.abs(match.predictedTime - match.time) > 60
                val formattedTime =
                    formatMatchTime(timeToDisplay)?.let {
                        if (isEstimate) "$it (est.)" else it
                    }
                val playoffType = event?.playoffType ?: PlayoffType.OTHER
                // Only a failed refresh leaves the cache empty: a successful one stores the match,
                // which may reach this combine just after the outcome does.
                val loadFailed = match == null && !missing && outcome == RefreshOutcome.FAILED
                // Shown late rather than changed: blank until it is final.
                val title =
                    when {
                        match == null -> initialTitle
                        // A playoff label depends on the event's playoff type.
                        match.compLevel !in PLAYOFF_COMP_LEVELS || event != null || eventFailed ->
                            match.getFullLabel(playoffType)
                        else -> null
                    }
                MatchDetailUiState(
                    matchKey = matchKey,
                    title = title,
                    match = match?.withPlayoffAlliances(alliances),
                    scoreBreakdown = breakdown,
                    eventName = event?.name,
                    eventKey = event?.key,
                    playoffType = playoffType,
                    formattedTime = formattedTime,
                    videos = videos,
                    year = year,
                    loadFailed = loadFailed,
                    matchMissing = missing,
                )
            }.stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                MatchDetailUiState(matchKey = matchKey, title = initialTitle, year = year),
            )

        init {
            refresh()
            viewModelScope.launch {
                // Fetch event only if not already cached (e.g. deep-linked to match)
                val cached = eventRepository.observeEvent(eventKey).first()
                if (cached == null) {
                    try {
                        eventRepository.refreshEvent(eventKey)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        eventFetchFailed.value = true
                    }
                }
            }
        }

        fun refresh() {
            refreshingTracked(refreshOutcome, ::reportFailedRefresh, { refreshMatch() })
        }

        // With nothing cached, the error screen says it instead.
        private suspend fun reportFailedRefresh() {
            if (matchRepository.observeMatch(matchKey).first() != null) {
                userMessages.showRetry("Couldn't refresh match", ::refresh)
            }
        }

        // Records whether TBA has the match at all, so a 404 shows "not found", not a load error.
        private suspend fun refreshMatch() {
            try {
                matchRepository.refreshMatch(matchKey)
                matchMissing.value = false
            } catch (e: Exception) {
                if (e.isNotFound()) matchMissing.value = true
                throw e
            }
        }

        private fun formatMatchTime(epochSeconds: Long?): String? {
            if (epochSeconds == null) return null
            val instant = Instant.ofEpochSecond(epochSeconds)
            return timeFormatter.format(instant.atZone(ZoneId.systemDefault()))
        }

        private fun parseVideos(jsonString: String): List<MatchVideo> {
            return try {
                val array = Json.decodeFromString<JsonArray>(jsonString)
                array.mapNotNull { element ->
                    val obj = element as? JsonObject ?: return@mapNotNull null
                    val type = obj["type"]?.jsonPrimitive?.content ?: return@mapNotNull null
                    val key = obj["key"]?.jsonPrimitive?.content ?: return@mapNotNull null
                    MatchVideo(type = type, key = key)
                }
            } catch (_: Exception) {
                emptyList()
            }
        }

        @AssistedFactory
        interface Factory {
            fun create(navKey: Screen.MatchDetail): MatchDetailViewModel
        }
    }

/** Per-alliance breakdown values as strings; null values are left out so they show as missing. */
internal fun parseScoreBreakdown(jsonString: String): Map<String, Map<String, String>>? =
    try {
        val obj = Json.decodeFromString<JsonObject>(jsonString)
        val result = mutableMapOf<String, Map<String, String>>()
        for (alliance in listOf("red", "blue")) {
            val allianceObj = obj[alliance] as? JsonObject ?: continue
            result[alliance] =
                allianceObj.entries
                    .filter { (_, v) -> v is JsonPrimitive && v !is JsonNull }
                    .associate { (k, v) -> k to v.jsonPrimitive.content }
        }
        result.ifEmpty { null }
    } catch (_: Exception) {
        null
    }
