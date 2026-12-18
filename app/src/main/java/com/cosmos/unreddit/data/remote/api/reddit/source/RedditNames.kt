package com.cosmos.unreddit.data.remote.api.reddit.source

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.HttpException
import retrofit2.Response

/**
 * Checks names and paths before they become part of a request URL. They can come from
 * links in posts and from other apps (deep links), so a crafted value must not steer a
 * request to another path on the host (S-09). Anything invalid is reported as "not
 * found", like content that doesn't exist.
 */
object RedditNames {

    // Subreddits, multireddits ("a+b") and profile subreddits ("u_name").
    private val SUBREDDIT = Regex("^[A-Za-z0-9_+-]{1,200}$")
    private val USER = Regex("^[A-Za-z0-9_-]{1,40}$")
    private val PERMALINK = Regex("^/[A-Za-z0-9_+\\-/]*$")
    private val LINK_ID = Regex("^t3_[A-Za-z0-9]{1,20}$")
    private val CHILDREN = Regex("^[A-Za-z0-9_:,]{1,4000}$")

    fun subreddit(name: String): String = name.also { require(SUBREDDIT.matches(it)) }

    fun user(name: String): String = name.also { require(USER.matches(it)) }

    fun permalink(path: String): String {
        val withoutQuery = path.substringBefore('?')
        require(PERMALINK.matches(withoutQuery) && "//" !in withoutQuery)
        return path
    }

    fun moreChildren(children: String, linkId: String) {
        require(CHILDREN.matches(children) && LINK_ID.matches(linkId))
    }

    private fun require(valid: Boolean) {
        if (!valid) {
            throw HttpException(
                Response.error<Any>(404, """{"error": 404}""".toResponseBody("application/json".toMediaType()))
            )
        }
    }
}
