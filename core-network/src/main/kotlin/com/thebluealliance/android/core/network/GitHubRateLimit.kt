package com.thebluealliance.android.core.network

import retrofit2.HttpException

/**
 * Whether GitHub refused the call for rate limiting. Without a token GitHub allows 60 calls an
 * hour per IP, which a shared IP (office Wi-Fi, carrier NAT, a VPN) can use up for everyone on
 * it. GitHub answers 429, or 403 with `x-ratelimit-remaining: 0` or a `retry-after` header:
 * https://docs.github.com/en/rest/using-the-rest-api/rate-limits-for-the-rest-api
 *
 * While rate-limited GitHub also refuses revalidation (`If-None-Match`), so OkHttp's normal
 * cache path can't serve a saved copy: read it with `CacheControl.FORCE_CACHE` instead.
 */
fun Throwable.isGitHubRateLimit(): Boolean {
    val response = (this as? HttpException)?.response() ?: return false
    val headers = response.headers()
    return when (response.code()) {
        429 -> true
        403 -> headers["x-ratelimit-remaining"] == "0" || headers["retry-after"] != null
        else -> false
    }
}
