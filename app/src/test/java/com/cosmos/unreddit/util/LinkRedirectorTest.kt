package com.cosmos.unreddit.util

import com.cosmos.unreddit.data.model.ServiceExternal
import com.cosmos.unreddit.data.model.db.Redirect
import com.cosmos.unreddit.data.model.db.Redirect.RedirectMode
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

/** Privacy-enhancer rules: which links get moved to an alternative front-end, and how. */
class LinkRedirectorTest {

    /** The rules the app ships (res/raw/instances.json), each pointed at a fixed instance. */
    private val bundled: List<ServiceExternal> by lazy {
        val type = Types.newParameterizedType(List::class.java, ServiceExternal::class.java)
        Moshi.Builder().build().adapter<List<ServiceExternal>>(type)
            .fromJson(File("src/main/res/raw/instances.json").readText())!!
    }

    private fun rules(mode: RedirectMode = RedirectMode.ON, only: String? = null) =
        bundled.filter { only == null || it.service == only }
            .associate { Regex(it.pattern) to Redirect(it.pattern, "alt.example", it.service, mode) }

    private fun redirect(link: String, rules: Map<Regex, Redirect> = rules()) =
        LinkRedirector.findRedirect(link.toHttpUrl(), rules)

    @Test
    fun movesOnlyTheHostAndKeepsPathAndQuery() {
        val result = redirect("https://www.youtube.com/watch?v=abc&t=10")!!
        assertEquals("https://alt.example/watch?v=abc&t=10", result.redirect.toString())
    }

    @Test
    fun everyBundledServiceMatchesItsOwnHosts() {
        val hosts = mapOf(
            "youtube" to listOf("youtube.com", "www.youtube.com", "youtu.be"),
            "youtubeMusic" to listOf("music.youtube.com"),
            "twitter" to listOf("twitter.com", "mobile.twitter.com", "x.com", "www.x.com"),
            "instagram" to listOf("instagram.com", "www.instagram.com"),
            "imgur" to listOf("imgur.com", "i.imgur.com"),
            "medium" to listOf("medium.com", "blog.medium.com"),
            "wikipedia" to listOf("en.wikipedia.org"),
            "fandom" to listOf("minecraft.fandom.com"),
            "imdb" to listOf("www.imdb.com"),
            "quora" to listOf("www.quora.com"),
            "reuters" to listOf("www.reuters.com"),
            "tiktok" to listOf("www.tiktok.com"),
            "reddit" to listOf("www.reddit.com", "redd.it")
        )
        for ((service, list) in hosts) for (host in list) {
            assertEquals(host, "https://alt.example/", redirect("https://$host/", rules(only = service))?.redirect?.toString())
        }
    }

    @Test
    fun lookalikeHostsAreNotRedirected() {
        listOf(
            "https://youtube.com.evil.example/watch",
            "https://notyoutube.com/",
            "https://evil-twitter.com/",
            "https://medium.com.evil.example/",
            "https://wikipedia.org.evil.example/",
            "https://imgur.com.evil.example/a",
            "https://box.com/",
            "https://x.com.evil.example/"
        ).forEach { assertNull(it, redirect(it)) }
    }

    /** S-24: every bundled instance is a plain host the redirect can move a link to. */
    @Test
    fun everyBundledInstanceIsAUsableHost() {
        val instances = bundled.flatMap { service -> service.redirect.flatMap { it.instances } }
        assert(instances.isNotEmpty())
        for (instance in instances) {
            val redirect = Redirect("", instance, "test", RedirectMode.ON)
            assertEquals(
                instance,
                "https://$instance/a?b=c",
                LinkRedirector.findRedirect("https://example.com/a?b=c".toHttpUrl(), mapOf(Regex("example\\.com") to redirect))
                    ?.redirect?.toString()
            )
        }
    }

    @Test
    fun disabledRulesAreSkippedAndAskStillOffersTheRedirect() {
        assertNull(redirect("https://youtu.be/x", rules(RedirectMode.OFF)))
        assertEquals(RedirectMode.ALWAYS_ASK, redirect("https://youtu.be/x", rules(RedirectMode.ALWAYS_ASK))!!.mode)
    }

    @Test
    fun anInvalidInstanceIsIgnoredInsteadOfCrashing() {
        val broken = mapOf(Regex("youtu\\.be") to Redirect("youtu\\.be", "not a host", "youtube", RedirectMode.ON))
        assertNull(redirect("https://youtu.be/x", broken))
    }
}
