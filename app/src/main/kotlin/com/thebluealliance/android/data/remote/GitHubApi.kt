package com.thebluealliance.android.data.remote

import com.thebluealliance.android.data.remote.dto.GitHubContributorDto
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
