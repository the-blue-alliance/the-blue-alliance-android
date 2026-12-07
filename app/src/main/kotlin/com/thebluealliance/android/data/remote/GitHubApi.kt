package com.thebluealliance.android.data.remote

import com.thebluealliance.android.data.remote.dto.GitHubContributorDto
import retrofit2.HttpException
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query

interface GitHubApi {
    /**
     * Pass [cacheControl] `CacheControl.FORCE_CACHE` to read the copy OkHttp saved from the
     * last successful load, without touching the network (HTTP 504 if there is none).
     */
    @GET("repos/{owner}/{repo}/contributors")
    suspend fun getContributors(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("per_page") perPage: Int = 100,
        @Header("Cache-Control") cacheControl: String? = null,
    ): List<GitHubContributorDto>
}

/**
 * Whether GitHub refused the call for rate limiting. Without a token GitHub allows 60 calls an
 * hour per IP, which a shared IP (office Wi-Fi, carrier NAT, a VPN) can use up for everyone on
 * it. GitHub answers 429, or 403 with `x-ratelimit-remaining: 0` or a `retry-after` header:
 * https://docs.github.com/en/rest/using-the-rest-api/rate-limits-for-the-rest-api
 */
internal fun Throwable.isGitHubRateLimit(): Boolean {
    val response = (this as? HttpException)?.response() ?: return false
    val headers = response.headers()
    return when (response.code()) {
        429 -> true
        403 -> headers["x-ratelimit-remaining"] == "0" || headers["retry-after"] != null
        else -> false
    }
}
