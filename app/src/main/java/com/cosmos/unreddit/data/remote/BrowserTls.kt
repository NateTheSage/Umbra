package com.cosmos.unreddit.data.remote

import okhttp3.CipherSuite
import okhttp3.ConnectionPool
import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import okhttp3.TlsVersion
import java.net.InetAddress
import java.net.Socket
import java.security.KeyStore
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * A TLS handshake closer to Firefox's. Reddit refuses some requests based on how the
 * client's handshake looks; Redlib got past that by offering Firefox's cipher suites, in
 * Firefox's order, without the ones lacking forward secrecy (redlib commit 9e1c096).
 *
 * Android fixes the TLS 1.3 suites and their order, and adds its own extensions, so this
 * only gets closer to Firefox: the TLS 1.2 list and order is what changes. OkHttp keeps
 * the socket's order when it applies a [ConnectionSpec], so the order is set on each socket
 * by [OrderedSuitesSocketFactory].
 *
 * Certificates are checked as usual, by the platform's trust manager.
 */
object BrowserTls {

    /** Firefox 145, minus the suites without forward secrecy, in the same order. */
    val CIPHER_SUITES: List<CipherSuite> = listOf(
        CipherSuite.TLS_AES_256_GCM_SHA384,
        CipherSuite.TLS_AES_128_GCM_SHA256,
        CipherSuite.TLS_CHACHA20_POLY1305_SHA256,
        CipherSuite.TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256,
        CipherSuite.TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256,
        CipherSuite.TLS_ECDHE_ECDSA_WITH_CHACHA20_POLY1305_SHA256,
        CipherSuite.TLS_ECDHE_RSA_WITH_CHACHA20_POLY1305_SHA256,
        CipherSuite.TLS_ECDHE_ECDSA_WITH_AES_256_GCM_SHA384,
        CipherSuite.TLS_ECDHE_RSA_WITH_AES_256_GCM_SHA384
    )

    val CONNECTION_SPEC: ConnectionSpec = ConnectionSpec.Builder(ConnectionSpec.RESTRICTED_TLS)
        .cipherSuites(*CIPHER_SUITES.toTypedArray())
        .tlsVersions(TlsVersion.TLS_1_3, TlsVersion.TLS_1_2)
        .build()

    /**
     * [client] with the browser-like handshake. Everything else (interceptors, proxy,
     * timeouts) is kept; connections are pooled apart so the two kinds never mix.
     */
    fun apply(client: OkHttpClient): OkHttpClient {
        val trustManager = platformTrustManager()
        val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trustManager), null) }
        return client.newBuilder()
            .connectionPool(ConnectionPool())
            .connectionSpecs(listOf(CONNECTION_SPEC))
            .sslSocketFactory(
                OrderedSuitesSocketFactory(context.socketFactory, CIPHER_SUITES.map { it.javaName }),
                trustManager
            )
            .build()
    }

    private fun platformTrustManager(): X509TrustManager {
        val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        factory.init(null as KeyStore?)
        return factory.trustManagers.filterIsInstance<X509TrustManager>().first()
    }
}

/**
 * Hands out the platform's own sockets (so ALPN and the rest still work) with [order]
 * as their enabled cipher suites, keeping only those the platform supports.
 */
internal class OrderedSuitesSocketFactory(
    private val delegate: SSLSocketFactory,
    private val order: List<String>
) : SSLSocketFactory() {

    private fun Socket.ordered(): Socket = apply {
        if (this is SSLSocket) {
            val supported = supportedCipherSuites.toSet()
            val suites = order.filter { it in supported }
            if (suites.isNotEmpty()) enabledCipherSuites = suites.toTypedArray()
        }
    }

    override fun getDefaultCipherSuites(): Array<String> = order.toTypedArray()

    override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites

    override fun createSocket(s: Socket?, host: String?, port: Int, autoClose: Boolean): Socket =
        delegate.createSocket(s, host, port, autoClose).ordered()

    override fun createSocket(): Socket = delegate.createSocket().ordered()

    override fun createSocket(host: String?, port: Int): Socket =
        delegate.createSocket(host, port).ordered()

    override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket =
        delegate.createSocket(host, port, localHost, localPort).ordered()

    override fun createSocket(host: InetAddress?, port: Int): Socket =
        delegate.createSocket(host, port).ordered()

    override fun createSocket(address: InetAddress?, port: Int, localAddress: InetAddress?, localPort: Int): Socket =
        delegate.createSocket(address, port, localAddress, localPort).ordered()
}
