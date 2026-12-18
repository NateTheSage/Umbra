package com.cosmos.unreddit.data.remote.api.reddit.oauth

import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import java.io.InputStream

/**
 * Official Reddit Android app versions, shipped as `assets/reddit_android_versions.json`.
 * A new device identity picks one of them for its user agent.
 */
object RedditAppVersions {

    const val ASSET = "reddit_android_versions.json"

    /** Used if the asset can't be read, so the app still works. */
    private const val FALLBACK = "Version 2024.47.0/Build 2029755"

    @JsonClass(generateAdapter = true)
    internal data class VersionList(val versions: List<String>)

    private val adapter = Moshi.Builder().build().adapter(VersionList::class.java)

    fun parse(input: InputStream): List<String> {
        val versions = try {
            input.bufferedReader().use { adapter.fromJson(it.readText())?.versions }
        } catch (e: Exception) {
            null
        }
        return versions
            ?.filter { VERSION_PATTERN.matches(it) }
            ?.takeIf { it.isNotEmpty() }
            ?: listOf(FALLBACK)
    }

    private val VERSION_PATTERN = Regex("""Version \d{4}\.\d+\.\d+/Build \d+""")
}
