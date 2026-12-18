package com.cosmos.unreddit.data.remote.api.reddit.oauth

import com.squareup.moshi.JsonClass

/**
 * An anonymous app token. [loid] and [session] are the `x-reddit-loid` and
 * `x-reddit-session` values Reddit returns with it; the app sends them back on later
 * requests and on the next token request.
 */
@JsonClass(generateAdapter = true)
data class RedditToken(
    val accessToken: String,
    val expiresAtMillis: Long,
    val loid: String? = null,
    val session: String? = null
) {
    fun isUsableAt(nowMillis: Long): Boolean = nowMillis + REFRESH_MARGIN_MILLIS < expiresAtMillis

    /** Never log or show the token itself. */
    override fun toString(): String =
        "RedditToken(expiresAtMillis=$expiresAtMillis, loid=${loid != null}, session=${session != null})"

    companion object {
        /** Ask for a new token this long before the old one expires, as the app does. */
        const val REFRESH_MARGIN_MILLIS = 2 * 60 * 1000L
    }
}
