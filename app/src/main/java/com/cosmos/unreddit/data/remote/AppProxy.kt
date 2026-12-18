package com.cosmos.unreddit.data.remote

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI

/** The user's proxy setting, stored as text: `""`, `socks:host:port` or `http:host:port`. */
data class ProxyConfig(val type: Type, val host: String = "", val port: Int = 0) {

    enum class Type { NONE, SOCKS, HTTP }

    fun format(): String = when (type) {
        Type.NONE -> ""
        Type.SOCKS -> "socks:$host:$port"
        Type.HTTP -> "http:$host:$port"
    }

    companion object {
        val NONE = ProxyConfig(Type.NONE)

        /** Orbot's SOCKS port on the phone. */
        val ORBOT = ProxyConfig(Type.SOCKS, "127.0.0.1", 9050)

        private val HOST = Regex("""^[A-Za-z0-9.\-]{1,253}$|^\[[0-9A-Fa-f:]+]$""")

        fun parse(stored: String): ProxyConfig {
            val parts = stored.split(':')
            if (parts.size < 3) return NONE
            val type = when (parts[0]) {
                "socks" -> Type.SOCKS
                "http" -> Type.HTTP
                else -> return NONE
            }
            val port = parts.last().toIntOrNull() ?: return NONE
            val host = parts.subList(1, parts.size - 1).joinToString(":")
            return of(type, host, port) ?: NONE
        }

        /** Null if the host or port is invalid. */
        fun of(type: Type, host: String, port: Int): ProxyConfig? {
            if (type == Type.NONE) return NONE
            if (!HOST.matches(host.trim()) || port !in 1..65535) return null
            return ProxyConfig(type, host.trim(), port)
        }
    }
}

/**
 * Sends every app connection through the user's proxy (or Tor through Orbot). All OkHttp
 * clients use this selector, so images, video, downloads, Reddit and Redlib all go the
 * same way, and a change applies to the next connection without a restart.
 *
 * Nothing connects before the setting is known: the first lookup waits for it. If the
 * proxy can't be reached, requests fail instead of going out directly.
 *
 * With SOCKS, OkHttp hands the proxy unresolved host names, so DNS goes through the proxy
 * too (Tor resolves names itself).
 */
class AppProxySelector(private val settings: () -> Flow<String>) : ProxySelector() {

    @Volatile
    private var config: ProxyConfig? = null

    /** Keeps [config] current; call once from an application-lifetime scope. */
    fun follow(scope: CoroutineScope) {
        scope.launch {
            settings().collect { config = ProxyConfig.parse(it) }
        }
    }

    fun current(): ProxyConfig =
        config ?: runBlocking { ProxyConfig.parse(settings().first()) }.also { config = it }

    override fun select(uri: URI?): List<Proxy> {
        val current = current()
        val type = when (current.type) {
            ProxyConfig.Type.NONE -> return listOf(Proxy.NO_PROXY)
            ProxyConfig.Type.SOCKS -> Proxy.Type.SOCKS
            ProxyConfig.Type.HTTP -> Proxy.Type.HTTP
        }
        return listOf(Proxy(type, InetSocketAddress.createUnresolved(current.host, current.port)))
    }

    override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) {
        // No fallback to a direct connection: that would bypass the user's proxy.
    }
}
