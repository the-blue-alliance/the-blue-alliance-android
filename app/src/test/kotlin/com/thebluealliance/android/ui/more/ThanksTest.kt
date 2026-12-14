package com.thebluealliance.android.ui.more

import android.util.Log
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import com.thebluealliance.android.core.network.TbaClientFactory
import com.thebluealliance.android.data.remote.GitHubApi
import com.thebluealliance.android.data.remote.dto.GitHubContributorDto
import com.thebluealliance.android.ui.common.ResourceQuantityStrings
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.Cache
import okhttp3.Headers.Companion.headersOf
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import retrofit2.Retrofit
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class ThanksTest {
    private val strings = ResourceQuantityStrings

    private val server = MockWebServer()

    @TempDir
    lateinit var cacheDir: File

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        mockkStatic(Log::class)
        every { Log.w(any(), any<String>(), any()) } returns 0
        server.start()
    }

    @AfterEach
    fun tearDown() {
        server.close()
        Dispatchers.resetMain()
        unmockkStatic(Log::class)
    }

    @Test
    fun `one contribution is singular`() {
        assertEquals("1 contribution", contributionsLabel(1, strings))
    }

    @Test
    fun `other counts are plural`() {
        assertEquals("0 contributions", contributionsLabel(0, strings))
        assertEquals("2 contributions", contributionsLabel(2, strings))
    }

    @Test
    fun `a failed load shows a friendly message, not the exception`() {
        answerWith { MockResponse(code = 500, body = "") }

        assertEquals(ThanksUiState.Error(ThanksViewModel.FAILED_MESSAGE), settledState())
    }

    @Test
    fun `a 403 with no calls left says the IP hit GitHub's rate limit`() {
        answerWith { rateLimited }

        assertEquals(ThanksUiState.Error(ThanksViewModel.RATE_LIMITED_MESSAGE), settledState())
    }

    @Test
    fun `a 429 says the IP hit GitHub's rate limit`() {
        answerWith { MockResponse(code = 429, body = "") }

        assertEquals(ThanksUiState.Error(ThanksViewModel.RATE_LIMITED_MESSAGE), settledState())
    }

    @Test
    fun `a 403 with retry-after (a secondary limit) says the IP hit GitHub's rate limit`() {
        answerWith { MockResponse(code = 403, headers = headersOf("retry-after", "60")) }

        assertEquals(ThanksUiState.Error(ThanksViewModel.RATE_LIMITED_MESSAGE), settledState())
    }

    @Test
    fun `a 403 that isn't rate limiting gets the general message`() {
        answerWith { MockResponse(code = 403, headers = headersOf("x-ratelimit-remaining", "12")) }

        assertEquals(ThanksUiState.Error(ThanksViewModel.FAILED_MESSAGE), settledState())
    }

    @Test
    fun `a rate-limited load shows the list saved from the last good load`() {
        val requests = AtomicInteger()
        // Like GitHub: cacheable, with an ETag and Vary; then refused, revalidation included.
        answerWith {
            if (requests.getAndIncrement() == 0) {
                MockResponse(
                    code = 200,
                    headers =
                        headersOf(
                            "Cache-Control",
                            "public, max-age=0",
                            "ETag",
                            "\"v1\"",
                            "Vary",
                            "Accept, Accept-Encoding, X-Requested-With",
                        ),
                    body = CONTRIBUTORS_JSON,
                )
            } else {
                rateLimited
            }
        }
        val api = gitHubApi()
        val expected = ThanksUiState.Success(listOf(CONTRIBUTOR))
        assertEquals(expected, settledState(api))

        assertEquals(expected, settledState(api))
        assertEquals(2, requests.get(), "the second load should try GitHub before the cache")
    }

    private val rateLimited =
        MockResponse(
            code = 403,
            headers = headersOf("x-ratelimit-remaining", "0"),
            body = """{"message":"API rate limit exceeded for 192.0.2.1."}""",
        )

    private fun answerWith(response: () -> MockResponse) {
        server.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest) = response()
            }
    }

    // Built like NetworkModule's GitHub client: a disk cache and the canonical JSON.
    private fun gitHubApi(): GitHubApi =
        Retrofit
            .Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient.Builder().cache(Cache(cacheDir, 1024 * 1024)).build())
            .addConverterFactory(
                TbaClientFactory.json.asConverterFactory("application/json".toMediaType()),
            ).build()
            .create(GitHubApi::class.java)

    private fun settledState(api: GitHubApi = gitHubApi()): ThanksUiState {
        val viewModel = ThanksViewModel(api)
        return runBlocking {
            withTimeout(5_000) { viewModel.uiState.first { it != ThanksUiState.Loading } }
        }
    }

    private companion object {
        val CONTRIBUTOR =
            GitHubContributorDto(
                login = "octocat",
                avatarUrl = "https://avatars.githubusercontent.com/u/1",
                contributions = 3,
                htmlUrl = "https://github.com/octocat",
            )
        const val CONTRIBUTORS_JSON =
            """[{"login":"octocat","avatar_url":"https://avatars.githubusercontent.com/u/1",""" +
                """"contributions":3,"html_url":"https://github.com/octocat"}]"""
    }
}
