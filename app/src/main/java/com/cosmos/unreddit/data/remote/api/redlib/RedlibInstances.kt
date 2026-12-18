package com.cosmos.unreddit.data.remote.api.redlib

import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.InputStream

@JsonClass(generateAdapter = true)
data class RedlibInstance(
    val url: String,
    val country: String? = null,
    val version: String? = null,
    val cloudflare: Boolean = false
)

/**
 * The Redlib instances the user added, in their order of preference. Redlib is only
 * used with instances the user chose: many public instances turn away apps on purpose
 * (bot walls, decoy pages), so the app doesn't pick one for them. Self-hosting, or a
 * friend's instance, works best.
 *
 * The instance that last worked is tried first; one that fails is skipped for a while,
 * with a growing delay, unless no other is left.
 */
class RedlibInstances(
    private val configured: () -> Flow<String>,
    private val clock: () -> Long = System::currentTimeMillis
) {

    private class Health {
        var failures = 0
        var retryAtMillis = 0L
    }

    private val mutex = Mutex()
    private var preferred: HttpUrl? = null
    private val health = mutableMapOf<HttpUrl, Health>()

    /** Whether the user added at least one valid instance. */
    suspend fun isConfigured(): Boolean = configuredList().isNotEmpty()

    /** Instances to try, best first; empty if none is configured. */
    suspend fun candidates(): List<HttpUrl> {
        val all = configuredList()
        return mutex.withLock {
            val now = clock()
            val ordered = listOfNotNull(preferred?.takeIf { it in all }) + all.filter { it != preferred }
            ordered.filter { (health[it]?.retryAtMillis ?: 0) <= now }.ifEmpty { ordered }
        }
    }

    data class InstanceStatus(
        val url: HttpUrl,
        val failures: Int,
        val pausedUntilMillis: Long?,
        val lastWorked: Boolean
    )

    /** The configured instances with their current health, for the Sources screen. */
    suspend fun status(): List<InstanceStatus> {
        val all = configuredList()
        return mutex.withLock {
            val now = clock()
            all.map { url ->
                val entry = health[url]
                InstanceStatus(
                    url = url,
                    failures = entry?.failures ?: 0,
                    pausedUntilMillis = entry?.retryAtMillis?.takeIf { it > now },
                    lastWorked = url == preferred
                )
            }
        }
    }

    suspend fun recordSuccess(instance: HttpUrl) = mutex.withLock {
        health.remove(instance)
        preferred = instance
    }

    suspend fun recordFailure(instance: HttpUrl) = mutex.withLock {
        val entry = health.getOrPut(instance) { Health() }
        entry.failures++
        entry.retryAtMillis = clock() +
            (BASE_BACKOFF_MILLIS shl (entry.failures - 1).coerceAtMost(5)).coerceAtMost(MAX_BACKOFF_MILLIS)
        if (preferred == instance) preferred = null
    }

    private suspend fun configuredList(): List<HttpUrl> = parseList(configured().first())

    companion object {
        /** Bundled list of public instances, offered as suggestions in Settings. */
        const val ASSET = "redlib_instances.json"

        private const val BASE_BACKOFF_MILLIS = 60_000L
        private const val MAX_BACKOFF_MILLIS = 30 * 60_000L

        @JsonClass(generateAdapter = true)
        internal data class InstanceList(val instances: List<RedlibInstance>)

        private val adapter = Moshi.Builder().build().adapter(InstanceList::class.java)

        fun parseBundled(input: InputStream): List<RedlibInstance> = try {
            input.bufferedReader().use { adapter.fromJson(it.readText())?.instances }.orEmpty()
        } catch (e: Exception) {
            emptyList()
        }

        /** The stored setting: instance URLs, one per line. Invalid entries are skipped. */
        fun parseList(stored: String): List<HttpUrl> =
            stored.split('\n', ',', ' ').mapNotNull { it.takeIf(String::isNotBlank)?.let(::normalize) }.distinct()

        fun formatList(instances: List<HttpUrl>): String =
            instances.joinToString("\n") { it.toString().removeSuffix("/") }

        /**
         * Turns what a user typed ("redlib.example.org", "https://redlib.example.org/r/x")
         * into the instance's root URL. HTTPS only, except `.onion` and local addresses,
         * which may use HTTP. Null if invalid.
         */
        fun normalize(input: String): HttpUrl? {
            val trimmed = input.trim()
            val withScheme = if ("://" in trimmed) trimmed else "https://$trimmed"
            val url = withScheme.toHttpUrlOrNull() ?: return null
            if (url.host.isBlank()) return null
            if (!url.isHttps && !isPrivateHost(url.host)) return null
            return url.newBuilder().encodedPath("/").query(null).fragment(null).build()
        }

        private fun isPrivateHost(host: String): Boolean =
            host.endsWith(".onion") || host.endsWith(".local") || host == "localhost" ||
                host.startsWith("10.") || host.startsWith("192.168.") ||
                Regex("""^172\.(1[6-9]|2\d|3[01])\.""").containsMatchIn(host)
    }
}
