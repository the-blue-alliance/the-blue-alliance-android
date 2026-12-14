package com.thebluealliance.android.tv

import com.thebluealliance.android.tv.data.api.GitHubApi
import com.thebluealliance.android.tv.data.api.GitHubContributorDto
import com.thebluealliance.android.tv.data.repository.Contributor
import com.thebluealliance.android.tv.data.repository.NetworkContributorRepository
import com.thebluealliance.android.tv.ui.about.contributorsErrorMessage
import kotlinx.coroutines.runBlocking
import okhttp3.Headers.Companion.headersOf
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import retrofit2.HttpException
import retrofit2.Response
import java.net.UnknownHostException

class ContributorRepositoryTest {
    private val saved =
        listOf(
            GitHubContributorDto("alice", 3),
            GitHubContributorDto("dependabot[bot]", 9, type = "Bot"),
            GitHubContributorDto("bob", 7),
        )

    /** GitHub fails with [networkError]; OkHttp's cache holds [cached], or nothing (a 504). */
    private class FakeApi(
        private val networkError: Exception,
        private val cached: List<GitHubContributorDto>?,
    ) : GitHubApi {
        override suspend fun getContributors(
            owner: String,
            repo: String,
            perPage: Int,
            cacheControl: String?,
        ): List<GitHubContributorDto> =
            when {
                cacheControl == null -> throw networkError
                cached != null -> cached
                else -> throw httpError(504)
            }
    }

    @Test
    fun `a failed load returns the saved list, without bots, most prolific first`() {
        val repo = NetworkContributorRepository(FakeApi(httpError(403, RATE_LIMITED), saved))

        assertEquals(
            listOf(Contributor("bob", 7), Contributor("alice", 3)),
            runBlocking { repo.getContributors() },
        )
    }

    @Test
    fun `with nothing saved, the original failure is thrown`() {
        val rateLimited = httpError(403, RATE_LIMITED)
        val repo = NetworkContributorRepository(FakeApi(rateLimited, cached = null))

        assertSame(
            rateLimited,
            assertThrows<HttpException> { runBlocking { repo.getContributors() } },
        )
    }

    @Test
    fun `GitHub rate limiting gets its own message`() {
        assertEquals(
            R.string.error_contributors_rate_limited,
            contributorsErrorMessage(httpError(403, RATE_LIMITED)),
        )
        assertEquals(
            R.string.error_contributors_rate_limited,
            contributorsErrorMessage(httpError(429)),
        )
    }

    @Test
    fun `other failures keep their messages`() {
        assertEquals(R.string.error_contributors_generic, contributorsErrorMessage(httpError(403)))
        assertEquals(
            R.string.error_contributors_offline,
            contributorsErrorMessage(UnknownHostException("api.github.com")),
        )
    }

    private companion object {
        val RATE_LIMITED = arrayOf("x-ratelimit-remaining", "0")

        fun httpError(
            code: Int,
            headers: Array<String> = emptyArray(),
        ) = HttpException(
            Response.error<Any>(
                "".toResponseBody(),
                okhttp3.Response
                    .Builder()
                    .request(Request.Builder().url("https://api.github.com/").build())
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("")
                    .headers(headersOf(*headers))
                    .build(),
            ),
        )
    }
}
