package com.cosmos.unreddit.data.remote

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ProxySelector
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket

class BrowserTlsTest {

    @Test
    fun socketsOfferFirefoxSuitesInFirefoxOrder() {
        val factory = OrderedSuitesSocketFactory(
            SSLContext.getDefault().socketFactory,
            BrowserTls.CIPHER_SUITES.map { it.javaName }
        )
        val socket = factory.createSocket() as SSLSocket
        socket.use {
            val expected = BrowserTls.CIPHER_SUITES.map { it.javaName }
                .filter { name -> name in it.supportedCipherSuites }
            val enabled = it.enabledCipherSuites.toList()
            // TLS 1.2 suites keep Firefox's order. Conscrypt (Android's TLS) puts the TLS 1.3
            // ones in its own fixed order, so for those only the set is checked.
            fun tls12(list: List<String>) = list.filter { name -> name.startsWith("TLS_ECDHE_") }
            assertEquals(tls12(expected), tls12(enabled))
            assertEquals(expected.toSet(), enabled.toSet())
            // No suite without forward secrecy, no CBC.
            assertTrue(it.enabledCipherSuites.none { name -> "_RSA_WITH_" in name && "ECDHE" !in name })
            assertTrue(it.enabledCipherSuites.none { name -> "CBC" in name })
        }
    }

    @Test
    fun keepsTheClientsSettingsWithItsOwnPool() {
        val interceptor = Interceptor { it.proceed(it.request()) }
        val proxy = ProxySelector.getDefault()
        val base = OkHttpClient.Builder().addInterceptor(interceptor).proxySelector(proxy).build()

        val browser = BrowserTls.apply(base)

        assertEquals(listOf(interceptor), browser.interceptors)
        assertSame(proxy, browser.proxySelector)
        assertEquals(listOf(BrowserTls.CONNECTION_SPEC), browser.connectionSpecs)
        assertNotSame(base.connectionPool, browser.connectionPool)
        assertTrue(browser.sslSocketFactory is OrderedSuitesSocketFactory)
    }
}
