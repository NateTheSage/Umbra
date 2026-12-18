package com.cosmos.unreddit.data.remote.api.reddit.oauth

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

/** Keeps the device identity and current token between launches. */
interface RedditAuthStore {
    suspend fun loadIdentity(): DeviceIdentity?
    suspend fun saveIdentity(identity: DeviceIdentity)
    suspend fun loadToken(): RedditToken?
    suspend fun saveToken(token: RedditToken?)
}

/**
 * Hands out a valid anonymous token, fetching a new one when the current one is close
 * to expiry, was rejected, or was marked stale (e.g. its rate limit ran low).
 *
 * Fetching is lazy: the app asks for a token only when it makes a request, so there is
 * no background work. Concurrent callers share one fetch.
 */
class RedditTokenManager(
    private val fetcher: RedditTokenFetcher,
    private val store: RedditAuthStore,
    private val appVersions: suspend () -> List<String>,
    private val clock: () -> Long = System::currentTimeMillis
) {

    private val mutex = Mutex()

    private var loaded = false
    private var identity: DeviceIdentity? = null
    private var token: RedditToken? = null

    /** Token value marked stale outside the lock; refreshed on the next request. */
    @Volatile
    private var staleToken: String? = null

    /** After a failed fetch, fail fast instead of asking Reddit again on every request. */
    private var lastFailureAt = Long.MIN_VALUE / 2
    private var lastFailure: IOException? = null

    suspend fun token(): RedditToken = mutex.withLock {
        ensureLoaded()
        val current = token
        if (current != null && current.isUsableAt(clock()) && current.accessToken != staleToken) {
            current
        } else {
            fetchLocked()
        }
    }

    /**
     * Called after Reddit rejected [rejected]. Fetches a new token unless another request
     * already replaced it.
     */
    suspend fun refreshAfterRejection(rejected: String): RedditToken = mutex.withLock {
        ensureLoaded()
        val current = token
        if (current != null && current.accessToken != rejected && current.isUsableAt(clock())) {
            current
        } else {
            fetchLocked(force = true)
        }
    }

    /** Ask for a new token on the next request, without blocking the caller. */
    fun markStale(accessToken: String) {
        staleToken = accessToken
    }

    suspend fun identity(): DeviceIdentity = mutex.withLock {
        ensureLoaded()
        identity!!
    }

    /** When the stored token expires, without fetching one; null if there is none. */
    suspend fun tokenExpiry(): Long? = mutex.withLock {
        ensureLoaded()
        token?.expiresAtMillis
    }

    /**
     * Makes a new identity if the current one is older than [maxAgeMillis], so Reddit
     * can't link a device's activity across longer periods (S-15). Identities of unknown
     * age count as old. Returns whether it rotated.
     */
    suspend fun rotateIfOlderThan(maxAgeMillis: Long): Boolean {
        val current = identity()
        val known = current.createdAtMillis > 0
        if (known && clock() - current.createdAtMillis < maxAgeMillis) return false
        resetIdentity()
        return true
    }

    /** Becomes a new "device": new identity, no token, no loid or session. */
    suspend fun resetIdentity() = mutex.withLock {
        val newIdentity = DeviceIdentity.generate(appVersions(), nowMillis = clock())
        identity = newIdentity
        token = null
        staleToken = null
        lastFailure = null
        store.saveIdentity(newIdentity)
        store.saveToken(null)
        loaded = true
    }

    private suspend fun ensureLoaded() {
        if (loaded) return
        identity = store.loadIdentity() ?: DeviceIdentity.generate(appVersions(), nowMillis = clock()).also {
            store.saveIdentity(it)
        }
        token = store.loadToken()
        loaded = true
    }

    private suspend fun fetchLocked(force: Boolean = false): RedditToken {
        val now = clock()
        val failure = lastFailure
        if (!force && failure != null && now - lastFailureAt < FAILURE_COOLDOWN_MILLIS) {
            throw failure
        }

        return try {
            fetcher.fetch(identity!!, token).also {
                token = it
                staleToken = null
                lastFailure = null
                store.saveToken(it)
            }
        } catch (e: IOException) {
            lastFailure = e
            lastFailureAt = now
            throw e
        }
    }

    companion object {
        const val FAILURE_COOLDOWN_MILLIS = 30_000L
    }
}
