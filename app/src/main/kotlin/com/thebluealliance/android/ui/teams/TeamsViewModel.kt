package com.thebluealliance.android.ui.teams

import androidx.lifecycle.viewModelScope
import com.thebluealliance.android.data.repository.AuthRepository
import com.thebluealliance.android.data.repository.MyTBARepository
import com.thebluealliance.android.data.repository.SeasonRepository
import com.thebluealliance.android.data.repository.TeamRepository
import com.thebluealliance.android.domain.model.ModelType
import com.thebluealliance.android.domain.model.Team
import com.thebluealliance.android.ui.common.RefreshOutcome
import com.thebluealliance.android.ui.common.RefreshableViewModel
import com.thebluealliance.android.ui.common.UiState
import com.thebluealliance.android.ui.common.UserMessageBus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TeamsData(
    val teams: List<Team>,
    val favoriteTeamKeys: Set<String>,
    // The season whose team avatars to show; null until known.
    val season: Int? = null,
)

@HiltViewModel
class TeamsViewModel
    @Inject
    constructor(
        private val teamRepository: TeamRepository,
        private val myTBARepository: MyTBARepository,
        private val authRepository: AuthRepository,
        private val seasons: SeasonRepository,
        private val userMessages: UserMessageBus,
    ) : RefreshableViewModel() {
        private val refreshOutcome = MutableStateFlow(RefreshOutcome.PENDING)

        // Which season's team avatars to show; null until TBA's current season is known.
        private val season: Flow<Int?> =
            flow {
                emit(null)
                emit(seasons.defaultSeason())
            }

        val uiState: StateFlow<UiState<TeamsData>> =
            combine(
                teamRepository.observeAllTeams(),
                myTBARepository.observeFavorites(),
                refreshOutcome,
                season,
            ) { teams, favorites, outcome, season ->
                val state: UiState<TeamsData> =
                    when {
                        teams.isNotEmpty() -> {
                            val favoriteTeamKeys =
                                favorites
                                    .filter { it.modelType == ModelType.TEAM }
                                    .map { it.modelKey }
                                    .toSet()
                            UiState.Success(TeamsData(teams, favoriteTeamKeys, season))
                        }
                        outcome == RefreshOutcome.PENDING -> UiState.Loading
                        outcome == RefreshOutcome.FAILED -> UiState.Error("Couldn't load teams")
                        else -> UiState.Empty
                    }
                state
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Loading)

        init {
            refreshTeams()
            refreshFavorites()
        }

        private fun refreshFavorites() {
            viewModelScope.launch {
                if (!authRepository.isSignedIn()) return@launch
                try {
                    myTBARepository.refreshFavorites()
                } catch (_: Exception) {
                }
            }
        }

        fun refreshTeams() {
            refreshingTracked(
                refreshOutcome,
                ::reportFailedRefresh,
                { teamRepository.refreshAllTeams() },
            )
        }

        // With nothing cached, the error screen says it instead.
        private suspend fun reportFailedRefresh() {
            val cached = uiState.value is UiState.Success || teamRepository.hasTeams()
            if (cached) {
                userMessages.showRetry("Couldn't refresh teams", ::refreshTeams)
            }
        }
    }
