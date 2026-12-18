package com.cosmos.unreddit.data.remote.api.redlib

import com.cosmos.unreddit.data.model.Sort
import com.cosmos.unreddit.data.remote.api.reddit.model.AboutChild
import com.cosmos.unreddit.data.remote.api.reddit.model.AboutUserChild
import com.cosmos.unreddit.data.remote.api.reddit.model.CommentChild
import com.cosmos.unreddit.data.remote.api.reddit.model.MoreChild
import com.cosmos.unreddit.data.remote.api.reddit.model.PostChild
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Reads a real Redlib instance through the app's parser, to catch template changes the
 * hand-written fixtures don't have. Use an instance you run or may use:
 *
 *     STEALTH_REDLIB_INSTANCE=redlib.example.org ./gradlew testDebugUnitTest --tests '*LiveRedlibTest' --rerun
 */
class LiveRedlibTest {

    @Test
    fun readingPathWorks() = runBlocking {
        val instance = System.getenv("STEALTH_REDLIB_INSTANCE").orEmpty()
        assumeTrue("Set STEALTH_REDLIB_INSTANCE to run", instance.isNotBlank())

        val source = RedlibSource(OkHttpClient(), RedlibInstances({ flowOf(instance) }), Dispatchers.IO)
        fun log(message: String) = println("[live-redlib] $message")

        // Each step runs on its own. An instance or upstream refusal is logged, not a
        // failure: it says nothing about the parser. Anything else (unreadable markup) fails.
        val parseProblems = mutableListOf<String>()
        suspend fun step(name: String, block: suspend () -> Unit) {
            try {
                block()
            } catch (e: RedlibInstanceException) {
                log("$name: instance refused or unavailable (${e.message})")
            } catch (e: retrofit2.HttpException) {
                log("$name: HTTP ${e.code()} for the content")
            } catch (e: Throwable) {
                parseProblems += "$name: $e"
                log("$name: FAILED $e")
            }
        }

        var posts = emptyList<com.cosmos.unreddit.data.remote.api.reddit.model.PostData>()
        step("feed") {
            val feed = source.getSubreddit("AskReddit", Sort.HOT, null)
            posts = feed.data.children.filterIsInstance<PostChild>().map { it.data }
            log("feed: ${posts.size} posts, after=${feed.data.after}")
            assertTrue(posts.size >= 10)
            assertTrue(posts.all { it.name.startsWith("t3_") && it.permalink.startsWith("/r/") })
        }

        step("about") {
            val about = source.getSubredditInfo("AskReddit") as AboutChild
            log("about: ${about.data.displayName}, ${about.data.subscribers} members")
        }

        fun findMore(children: List<com.cosmos.unreddit.data.remote.api.reddit.model.Child>): MoreChild? =
            children.firstNotNullOfOrNull { child ->
                when (child) {
                    is MoreChild -> child
                    is CommentChild -> findMore(child.data.replies?.data?.children.orEmpty())
                    else -> null
                }
            }

        posts.maxByOrNull { it.commentsNumber }?.let { post ->
            step("thread") {
                val comments = source.getPost(post.permalink, sort = Sort.BEST)[1].data.children
                log("thread: ${comments.count { it is CommentChild }} top-level comments")
                assertTrue(comments.any { it is CommentChild })
                findMore(comments)?.let { more ->
                    val loaded = source.getMoreChildren(more.data.children.single(), post.name)
                    log("more replies: ${loaded.json.data.things.size}")
                }
            }
        }

        posts.map { it.author }.firstOrNull { it != "[deleted]" && it != "AutoModerator" }?.let { author ->
            step("user") {
                val user = source.getUserInfo(author) as AboutUserChild
                val comments = source.getUserComments(author, Sort.NEW, null).data.children
                    .filterIsInstance<CommentChild>()
                log("user ${user.data.name}: karma ${user.data.totalKarma}, ${comments.size} comments")
                assertTrue(comments.all { it.data.bodyHtml.isNotBlank() })
            }
        }

        step("search") {
            log("search: ${source.searchPost("android", Sort.RELEVANCE, null).data.children.size} results")
        }

        assertTrue(parseProblems.joinToString("\n"), parseProblems.isEmpty())
    }
}
