package com.thebluealliance.android.ui.more

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thebluealliance.android.core.network.isGitHubRateLimit
import com.thebluealliance.android.data.remote.GitHubApi
import com.thebluealliance.android.data.remote.dto.GitHubContributorDto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import okhttp3.CacheControl
import javax.inject.Inject

@HiltViewModel
class ThanksViewModel
    @Inject
    constructor(
        private val gitHubApi: GitHubApi,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow<ThanksUiState>(ThanksUiState.Loading)
        val uiState: StateFlow<ThanksUiState> = _uiState

        init {
            loadContributors()
        }

        fun retry() {
            loadContributors()
        }

        private fun loadContributors() {
            _uiState.value = ThanksUiState.Loading
            viewModelScope.launch {
                _uiState.value =
                    try {
                        ThanksUiState.Success(gitHubApi.getContributors(OWNER, REPO))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Couldn't load contributors", e)
                        // The list barely changes, so a saved copy beats an error.
                        savedContributors()?.let { ThanksUiState.Success(it) }
                            ?: ThanksUiState.Error(
                                if (e.isGitHubRateLimit()) RATE_LIMITED_MESSAGE else FAILED_MESSAGE,
                            )
                    }
            }
        }

        /** The list from the last successful load, from OkHttp's disk cache; null if none. */
        private suspend fun savedContributors(): List<GitHubContributorDto>? =
            try {
                gitHubApi.getContributors(
                    OWNER,
                    REPO,
                    cacheControl = CacheControl.FORCE_CACHE.toString(),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }

        internal companion object {
            private const val TAG = "ThanksViewModel"
            private const val OWNER = "the-blue-alliance"
            private const val REPO = "the-blue-alliance-android"
            const val FAILED_MESSAGE = "Couldn't load contributors"
            const val RATE_LIMITED_MESSAGE =
                "This IP has hit its GitHub rate limit, please try again later"
        }
    }

sealed interface ThanksUiState {
    data object Loading : ThanksUiState

    data class Success(
        val contributors: List<GitHubContributorDto>,
    ) : ThanksUiState

    data class Error(
        val message: String,
    ) : ThanksUiState
}
