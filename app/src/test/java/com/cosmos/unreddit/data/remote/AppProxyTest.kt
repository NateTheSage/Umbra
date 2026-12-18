package com.cosmos.unreddit.data.remote

import kotlinx.coroutines.flow.MutableStateFlow
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.net.Proxy
import java.net.ServerSocket
import java.net.URI

class AppProxyTest {

    @Test
    fun settingRoundTrip() {
        assertEquals(ProxyConfig.NONE, ProxyConfig.parse(""))
        assertEquals(ProxyConfig.ORBOT, ProxyConfig.parse("socks:127.0.0.1:9050"))
        assertEquals(ProxyConfig(ProxyConfig.Type.HTTP, "proxy.lan", 3128), ProxyConfig.parse("http:proxy.lan:3128"))
        assertEquals("socks:[::1]:9050", ProxyConfig(ProxyConfig.Type.SOCKS, "[::1]", 9050).format())
        assertEquals(ProxyConfig(ProxyConfig.Type.SOCKS, "[::1]", 9050), ProxyConfig.parse("socks:[::1]:9050"))
        assertEquals(ProxyConfig.NONE, ProxyConfig.parse("ftp:host:21"))
        assertEquals(ProxyConfig.NONE, ProxyConfig.parse("socks:host:99999"))
        assertNull(ProxyConfig.of(ProxyConfig.Type.SOCKS, "bad host!", 9050))
        assertNull(ProxyConfig.of(ProxyConfig.Type.HTTP, "proxy.lan", 0))
    }

    @Test
    fun selectorFollowsTheSetting() {
        val setting = MutableStateFlow("")
        val selector = AppProxySelector { setting }
        assertEquals(listOf(Proxy.NO_PROXY), selector.select(URI("https://www.reddit.com/")))

        val socks = AppProxySelector { MutableStateFlow("socks:127.0.0.1:9050") }
        val proxy = socks.select(URI("https://www.reddit.com/")).single()
        assertEquals(Proxy.Type.SOCKS, proxy.type())
        // Unresolved: the proxy (Tor) resolves host names, not the phone.
        assertTrue((proxy.address() as java.net.InetSocketAddress).isUnresolved)
    }

    @Test
    fun requestsGoThroughTheHttpProxy() {
        val proxy = MockWebServer().apply { start() }
        proxy.enqueue(MockResponse.Builder().code(200).body("via proxy").build())
        val selector = AppProxySelector { MutableStateFlow("http:${proxy.hostName}:${proxy.port}") }
        val client = OkHttpClient.Builder().proxySelector(selector).build()

        val body = client.newCall(Request.Builder().url("http://example.invalid/page").build())
            .execute().use { it.body.string() }

        assertEquals("via proxy", body)
        assertEquals("http://example.invalid/page", proxy.takeRequest().target)
        proxy.close()
    }

    @Test
    fun unreachableProxyFailsInsteadOfGoingDirect() {
        val target = MockWebServer().apply { start() }
        val closedPort = ServerSocket(0).use { it.localPort }
        val selector = AppProxySelector { MutableStateFlow("http:127.0.0.1:$closedPort") }
        val client = OkHttpClient.Builder().proxySelector(selector).build()

        try {
            client.newCall(Request.Builder().url(target.url("/")).build()).execute()
            fail("Expected the request to fail")
        } catch (e: IOException) {
            // Expected.
        }
        assertEquals(0, target.requestCount)
        target.close()
    }
}
