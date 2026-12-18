package com.cosmos.unreddit.util

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Turns Reddit links that other apps open or share with this one into the form the
 * navigation graph's deep links understand (`https://www.reddit.com/r/…`,
 * `/user/…`, `/r/…/comments/…`, `redd.it/…`).
 */
object IncomingLinks {

    private val REDDIT_HOSTS = setOf(
        "reddit.com", "www.reddit.com", "old.reddit.com", "new.reddit.com", "np.reddit.com",
        "m.reddit.com", "i.reddit.com", "amp.reddit.com", "sh.reddit.com"
    )

    private val SUBREDDIT_SORTS = setOf("hot", "new", "top", "rising", "controversial", "best")
    private val USER_TABS = setOf("overview", "submitted", "comments", "posts")

    private val URL_IN_TEXT = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)

    sealed interface Result {
        /** Open this link in the app. */
        data class Open(val url: String) : Result

        /** A short share link (`/r/x/s/abc`); ask Reddit where it leads, then open that. */
        data class Resolve(val url: String) : Result

        /** Not something the app shows; open it in the browser. */
        data class Browser(val url: String) : Result
    }

    fun isRedditHost(host: String) = host.lowercase() in REDDIT_HOSTS || host.lowercase() == "redd.it"

    /** The first web link in shared text, e.g. "Look at this https://reddit.com/r/x/…". */
    fun fromSharedText(text: String): String? =
        URL_IN_TEXT.find(text)?.value?.trimEnd('.', ',', ')', ']', '!', '?')

    fun classify(link: String): Result? {
        val url = link.trim().toHttpUrlOrNull() ?: return null
        val host = url.host.lowercase()
        if (!isRedditHost(host)) return Result.Browser(LinkUtil.stripTracking(url.toString()))

        if (host == "redd.it") {
            val id = url.pathSegments.firstOrNull { it.isNotEmpty() } ?: return null
            return Result.Open("https://redd.it/$id")
        }

        val segments = url.pathSegments.filter { it.isNotEmpty() }.toMutableList()
        if (segments.firstOrNull() == "u") segments[0] = "user"

        val canonical = HttpUrl.Builder()
            .scheme("https")
            .host("www.reddit.com")
            .apply { segments.forEach { addPathSegment(it) } }
            .build()
            .toString()

        fun page(vararg parts: String) = HttpUrl.Builder().scheme("https").host("www.reddit.com")
            .apply { parts.forEach { addPathSegment(it) } }.build().toString()

        val first = segments.getOrNull(0)
        val third = segments.getOrNull(2)
        return when {
            // /r/<sub>/s/<code>: Reddit's short share links.
            segments.size == 4 && first == "r" && third == "s" -> Result.Resolve(canonical)
            // A post or comment: /r/<sub>/comments/<id>[/<slug>[/<comment>]]
            segments.size in 4..6 && first == "r" && third == "comments" -> Result.Open(canonical)
            // A subreddit, possibly with a sort: /r/<sub>[/hot|new|top…]
            first == "r" && segments.size >= 2 && (segments.size == 2 || third in SUBREDDIT_SORTS) ->
                Result.Open(page("r", segments[1]))
            // A user, possibly on a tab: /user/<name>[/submitted|comments…]
            first == "user" && segments.size >= 2 && (segments.size == 2 || third in USER_TABS) ->
                Result.Open(page("user", segments[1]))
            first == "gallery" && segments.size == 2 -> Result.Open(canonical)
            // Front page, wiki, messages… open where they work: the browser.
            else -> Result.Browser(LinkUtil.stripTracking(url.toString()))
        }
    }

    /**
     * Where a share link leads, from the `Location` of Reddit's redirect, if it's a
     * permalink the app can open; null otherwise.
     */
    fun fromRedirect(location: String?, base: String): String? {
        val target = location?.let { base.toHttpUrlOrNull()?.resolve(it) } ?: return null
        return (classify(target.toString()) as? Result.Open)?.url
    }
}
