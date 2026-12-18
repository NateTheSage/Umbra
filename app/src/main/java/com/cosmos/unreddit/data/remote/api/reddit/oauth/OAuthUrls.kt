package com.cosmos.unreddit.data.remote.api.reddit.oauth

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/** Maps the app's Reddit URLs onto the API host the official app uses. */
internal object OAuthUrls {

    val API_BASE: HttpUrl = "https://oauth.reddit.com/".toHttpUrl()

    /**
     * Comment-thread routes: `/comments/<id>…` or `/r/<sub>/comments/<id>[/<slug>[/<comment>]]`,
     * with an optional trailing slash and `.json`.
     */
    private val COMMENTS_ROUTE = Regex(
        """^(/r/[^/]+)?/comments/[A-Za-z0-9]+(/[^/]+)?(/[A-Za-z0-9]+)?/?(\.json)?$"""
    )

    fun isRedditHost(host: String): Boolean =
        host == "reddit.com" || host.endsWith(".reddit.com")

    /**
     * Rewrites [url] to the API host, asks for JSON with HTML entities left unescaped
     * (`raw_json=1`), and applies [commentsTransportPath].
     */
    fun toOAuthUrl(url: HttpUrl, apiBase: HttpUrl = API_BASE): HttpUrl {
        val path = url.encodedPath
        // `/r/x/hot` → `/r/x/hot.json`; `/r/x/comments/id/slug/` → `…/slug/.json`.
        val jsonPath = if (path.endsWith(".json")) path else "$path.json"

        return url.newBuilder()
            .scheme(apiBase.scheme)
            .host(apiBase.host)
            .port(apiBase.port)
            .encodedPath(commentsTransportPath(jsonPath))
            .apply {
                if (url.queryParameter("raw_json") == null) addQueryParameter("raw_json", "1")
            }
            .build()
    }

    /**
     * Reddit refuses anonymous requests to comment-thread routes written literally, but
     * serves them when one slash of the route is percent-encoded (the approach Redlib
     * uses). Only the outgoing URL changes; everything else in the app keeps the
     * normal permalink.
     */
    fun commentsTransportPath(encodedPath: String): String {
        val match = COMMENTS_ROUTE.matchEntire(encodedPath) ?: return encodedPath
        val subredditPrefix = match.groupValues[1]
        return if (subredditPrefix.isNotEmpty()) {
            // /r/<sub>/comments/… → /r/<sub>%2Fcomments/…
            subredditPrefix + "%2F" + encodedPath.substring(subredditPrefix.length + 1)
        } else {
            // /comments/<id>… → /comments%2F<id>…
            "/comments%2F" + encodedPath.substring("/comments/".length)
        }
    }

    /** Undoes [commentsTransportPath] for a path Reddit reflects back in a redirect. */
    fun logicalPath(encodedPath: String): String =
        encodedPath.replace("%2Fcomments/", "/comments/", ignoreCase = true)
            .replace("/comments%2F", "/comments/", ignoreCase = true)
}
