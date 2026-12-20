package com.cosmos.unreddit.data.remote.api.reddit.source

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import retrofit2.HttpException

/** The sources the router can use, for status and diagnostics. */
enum class SourceKind {
    REDDIT_APP,
    /** The same API and token, over a handshake closer to Firefox's (BrowserTls). */
    REDDIT_APP_BROWSER,
    REDLIB,
    REDDIT_JSON,
    SCRAPER
}

/**
 * Remembers what the source router did: the last [MAX_RECORDS] attempts and, per source,
 * when it last worked or failed. Kept in memory only, so it is gone when the app closes.
 *
 * Nothing secret is stored: error texts go through [redact], and no request URL, header
 * or token is recorded.
 */
class SourceDiagnostics(private val clock: () -> Long = System::currentTimeMillis) {

    enum class Outcome {
        /** The source answered. */
        OK,

        /** The source failed; the router moved on or gave up. */
        FAILED,

        /** Not found, private, banned…: about the content, shown to the user as-is. */
        CONTENT_ERROR,

        /** The source can't do this (e.g. no Redlib instance added); skipped. */
        UNSUPPORTED
    }

    data class Attempt(
        val atMillis: Long,
        val source: SourceKind,
        val operation: String,
        val outcome: Outcome,
        val durationMillis: Long,
        val detail: String?
    )

    data class Status(
        val lastSuccessAtMillis: Long? = null,
        val lastFailureAtMillis: Long? = null,
        val lastError: String? = null,
        /**
         * Per operation ("post", "subreddit"…): while in the future, the router skips this
         * source for that kind of request unless nothing else is left.
         */
        val pausedUntil: Map<String, Long> = emptyMap()
    ) {
        /** The latest pause, whatever the operation. */
        val pausedUntilMillis: Long? get() = pausedUntil.values.maxOrNull()
    }

    /** Why a source was passed over, in terms a user can act on. */
    enum class FailureKind { RATE_LIMITED, REFUSED, UNREACHABLE, SERVER_ERROR, OTHER }

    /** A request that one source failed and another answered. */
    data class Fallback(val failed: SourceKind, val reason: FailureKind, val servedBy: SourceKind)

    private val _fallbacks = MutableSharedFlow<Fallback>(
        extraBufferCapacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    /** For the "Reddit is limiting requests; loaded through Redlib" notice. */
    val fallbacks: SharedFlow<Fallback> = _fallbacks.asSharedFlow()

    fun reportFallback(failed: SourceKind, error: Throwable, servedBy: SourceKind) {
        _fallbacks.tryEmit(Fallback(failed, failureKind(error), servedBy))
    }

    private val _attempts = MutableStateFlow<List<Attempt>>(emptyList())

    /** Newest first. */
    val attempts: StateFlow<List<Attempt>> = _attempts.asStateFlow()

    private val _status = MutableStateFlow<Map<SourceKind, Status>>(emptyMap())
    val status: StateFlow<Map<SourceKind, Status>> = _status.asStateFlow()

    fun record(
        source: SourceKind,
        operation: String,
        outcome: Outcome,
        durationMillis: Long,
        error: Throwable? = null,
        pausedUntilMillis: Long? = null
    ) {
        val now = clock()
        val detail = error?.let(::describe)
        _attempts.update { (listOf(Attempt(now, source, operation, outcome, durationMillis, detail)) + it).take(MAX_RECORDS) }

        if (outcome == Outcome.UNSUPPORTED) return
        _status.update { all ->
            val previous = all[source] ?: Status()
            val updated = when (outcome) {
                Outcome.FAILED -> previous.copy(
                    lastFailureAtMillis = now,
                    lastError = detail,
                    pausedUntil = if (pausedUntilMillis != null) {
                        previous.pausedUntil + (operation to pausedUntilMillis)
                    } else {
                        previous.pausedUntil - operation
                    }
                )
                // Content errors prove the source itself works.
                else -> previous.copy(lastSuccessAtMillis = now, pausedUntil = previous.pausedUntil - operation)
            }
            all + (source to updated)
        }
    }

    fun clear() {
        _attempts.value = emptyList()
        _status.value = emptyMap()
    }

    companion object {
        const val MAX_RECORDS = 100
        private const val MAX_DETAIL = 160

        fun failureKind(error: Throwable): FailureKind = when {
            error is HttpException && error.code() == 429 -> FailureKind.RATE_LIMITED
            error is HttpException && error.code() in setOf(401, 403) -> FailureKind.REFUSED
            error is HttpException && error.code() >= 500 -> FailureKind.SERVER_ERROR
            error.message?.contains("rate limit", ignoreCase = true) == true -> FailureKind.RATE_LIMITED
            error is java.net.UnknownHostException || error is java.net.ConnectException ||
                error is java.net.SocketTimeoutException -> FailureKind.UNREACHABLE
            else -> FailureKind.OTHER
        }

        private fun describe(error: Throwable): String {
            val text = when (error) {
                is HttpException -> "HTTP ${error.code()}"
                else -> "${error.javaClass.simpleName}: ${error.message.orEmpty()}"
            }
            return redact(text).take(MAX_DETAIL)
        }

        private val REDACTIONS = listOf(
            Regex("""(?i)bearer\s+\S+""") to "Bearer [redacted]",
            Regex("""(?i)basic\s+\S+""") to "Basic [redacted]",
            // JWTs, which Reddit's tokens are.
            Regex("""eyJ[\w-]+\.[\w-]+\.[\w-]*""") to "[token]",
            Regex("""(?i)(access_token|token|loid|session|x-reddit-loid|x-reddit-session|device[_-]?id|client-vendor-id)(["']?\s*[:=]\s*["']?)[^\s"',&;]+""") to "$1$2[redacted]",
            Regex("""(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}""") to "[id]"
        )

        /** Removes tokens, session values and device IDs from [text]. */
        fun redact(text: String): String =
            REDACTIONS.fold(text) { acc, (pattern, replacement) -> pattern.replace(acc, replacement) }
    }
}
