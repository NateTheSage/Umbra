package com.cosmos.unreddit.data.remote.api.redgifs

import com.cosmos.unreddit.data.remote.api.redgifs.model.Gif
import com.cosmos.unreddit.data.remote.api.redgifs.model.Item
import com.cosmos.unreddit.data.remote.api.redgifs.model.Token
import com.cosmos.unreddit.data.remote.api.redgifs.model.Urls
import com.cosmos.unreddit.data.repository.RedgifsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

class RedgifsTokenTest {

    private class FakeApi : RedgifsApi {
        var tokens = 0
        var failTokens = false
        val rejected = mutableSetOf<String>()
        var item: Item? = null

        override suspend fun getTemporaryToken(): Token {
            if (failTokens) throw IOException("offline")
            tokens++
            return Token("t$tokens", null, null, null)
        }

        override suspend fun getGif(authorization: String, id: String): Item {
            if (authorization.removePrefix("Bearer ") in rejected) {
                throw HttpException(Response.error<Any>(401, "".toResponseBody()))
            }
            return item ?: throw IOException("no item")
        }
    }

    private var now = 0L
    private val api = FakeApi()
    private val token = RedgifsToken(api) { now }

    @Test
    fun tokenIsReusedThenRenewed() = runTest {
        assertEquals("Bearer t1", token.getAuthorization())
        now += 60 * 60 * 1000L
        assertEquals("Bearer t1", token.getAuthorization())
        now += 20 * 60 * 60 * 1000L
        assertEquals("Bearer t2", token.getAuthorization())
        assertEquals("Bearer t3", token.getAuthorization(forceRefresh = true))
    }

    @Test
    fun failedTokenIsAnErrorNotAnEmptyToken() = runTest {
        api.failTokens = true
        try {
            token.getAuthorization()
            fail("Expected IOException")
        } catch (e: IOException) {
            // Expected.
        }
    }

    @Test
    fun rejectedTokenIsReplacedOnce() = runTest {
        val item = Item(
            Gif(
                "x", 0, true, 640, 360, 4.0,
                Urls(null, null, null, "https://media.redgifs.com/x-sd.mp4")
            )
        )
        api.item = item
        api.rejected += "t1"
        val result = RedgifsRepository(api, token).getRedgifsGif("x").first()
        assertEquals(item, result)
        assertEquals(2, api.tokens)
    }
}
