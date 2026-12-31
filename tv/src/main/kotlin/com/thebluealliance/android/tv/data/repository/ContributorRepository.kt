package com.thebluealliance.android.tv.data.repository

import com.thebluealliance.android.tv.data.api.GitHubApi
import kotlinx.coroutines.CancellationException
import okhttp3.CacheControl

/** A person we want to thank, reduced to what the 10-foot Thanks list shows. */
data class Contributor(
    val login: String,
    val contributions: Int,
)

interface ContributorRepository {
    /**
     * Contributors to thank, most prolific first. If GitHub can't be reached or refuses (it
     * rate-limits by IP), returns the list saved from the last good load; throws the original
     * failure only when there is none.
     */
    suspend fun getContributors(): List<Contributor>
}

class NetworkContributorRepository(
    private val api: GitHubApi,
    private val owner: String = "the-blue-alliance",
    // This TV app has no public repo yet, so we thank the people who built the sibling
    // the-blue-alliance-android phone app this one descends from.
    private val repo: String = "the-blue-alliance-android",
) : ContributorRepository {
    override suspend fun getContributors(): List<Contributor> {
        val contributors =
            try {
                api.getContributors(owner, repo)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The list barely changes, so a saved copy beats an error.
                savedContributors() ?: throw e
            }
        return contributors
            .filter { it.type != "Bot" }
            .map { Contributor(it.login, it.contributions) }
            .sortedByDescending { it.contributions }
    }

    /** The list from the last successful load, from OkHttp's disk cache; null if none. */
    private suspend fun savedContributors() =
        try {
            api.getContributors(owner, repo, cacheControl = CacheControl.FORCE_CACHE.toString())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
}
