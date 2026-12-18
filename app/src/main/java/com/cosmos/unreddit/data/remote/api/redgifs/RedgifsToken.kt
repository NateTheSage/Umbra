package com.cosmos.unreddit.data.remote.api.redgifs

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Redgifs' anonymous temporary token. It is reused until it is about a day old, or
 * until Redgifs rejects it, then fetched again. A failed fetch is reported instead of
 * sending an empty token.
 */
@Singleton
class RedgifsToken internal constructor(
    private val redgifsApi: RedgifsApi,
    private val clock: () -> Long
) {

    @Inject
    constructor(redgifsApi: RedgifsApi) : this(redgifsApi, System::currentTimeMillis)

    private val mutex = Mutex()
    private var token: String? = null
    private var fetchedAtMillis = 0L

    suspend fun getAuthorization(forceRefresh: Boolean = false): String = mutex.withLock {
        val current = token
        val now = clock()
        val value = if (current != null && !forceRefresh && now - fetchedAtMillis < MAX_AGE_MILLIS) {
            current
        } else {
            redgifsApi.getTemporaryToken().token.also {
                token = it
                fetchedAtMillis = now
            }
        }
        "Bearer $value"
    }

    companion object {
        /** Tokens last about 24 hours; renew a bit earlier. */
        private const val MAX_AGE_MILLIS = 20 * 60 * 60 * 1000L
    }
}
