package com.cosmos.unreddit.data.remote.api.reddit.oauth

import okhttp3.Response

/**
 * Remembers the last `x-ratelimit-*` values Reddit sent, for throttling and for the
 * diagnostics screen.
 */
class RateLimitTracker(private val clock: () -> Long = System::currentTimeMillis) {

    data class State(
        val remaining: Double,
        val used: Int?,
        val resetSeconds: Int?,
        val updatedAtMillis: Long
    )

    @Volatile
    var state: State? = null
        private set

    fun update(response: Response) {
        val remaining = response.header(HEADER_REMAINING)?.toDoubleOrNull() ?: return
        state = State(
            remaining = remaining,
            used = response.header(HEADER_USED)?.toDoubleOrNull()?.toInt(),
            resetSeconds = response.header(HEADER_RESET)?.toDoubleOrNull()?.toInt(),
            updatedAtMillis = clock()
        )
    }

    /** True when the current token has nearly used up its allowance for this window. */
    val isLow: Boolean
        get() = state?.let { it.remaining < LOW_REMAINING } == true

    companion object {
        const val HEADER_REMAINING = "x-ratelimit-remaining"
        const val HEADER_USED = "x-ratelimit-used"
        const val HEADER_RESET = "x-ratelimit-reset"

        const val LOW_REMAINING = 10.0
    }
}
