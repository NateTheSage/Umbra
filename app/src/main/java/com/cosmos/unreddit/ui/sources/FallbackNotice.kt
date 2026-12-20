package com.cosmos.unreddit.ui.sources

import androidx.annotation.StringRes
import com.cosmos.unreddit.R
import com.cosmos.unreddit.data.remote.api.reddit.source.SourceDiagnostics.Fallback
import com.cosmos.unreddit.data.remote.api.reddit.source.SourceDiagnostics.FailureKind
import com.cosmos.unreddit.data.remote.api.reddit.source.SourceKind

/**
 * The short notice shown when Automatic mode had to use another source, e.g. "Reddit is
 * limiting requests. Loaded through Redlib instead." The same situation is announced at
 * most once every [QUIET_MILLIS], so browsing on a fallback doesn't keep interrupting.
 */
class FallbackNotice(private val clock: () -> Long = System::currentTimeMillis) {

    data class Text(@StringRes val reason: Int, @StringRes val source: Int, @StringRes val servedBy: Int)

    private val lastShown = mutableMapOf<Fallback, Long>()

    /** The text to show for [fallback], or null if it was announced recently. */
    fun next(fallback: Fallback): Text? {
        val now = clock()
        val last = lastShown[fallback]
        if (last != null && now - last < QUIET_MILLIS) return null
        lastShown[fallback] = now
        return Text(reason(fallback.reason), sourceName(fallback.failed), servedBy(fallback.servedBy))
    }

    companion object {
        const val QUIET_MILLIS = 3 * 60_000L

        @StringRes
        private fun reason(kind: FailureKind) = when (kind) {
            FailureKind.RATE_LIMITED -> R.string.fallback_reason_rate_limited
            FailureKind.REFUSED -> R.string.fallback_reason_refused
            FailureKind.UNREACHABLE -> R.string.fallback_reason_unreachable
            FailureKind.SERVER_ERROR -> R.string.fallback_reason_server_error
            FailureKind.OTHER -> R.string.fallback_reason_other
        }

        @StringRes
        private fun sourceName(kind: SourceKind) = when (kind) {
            SourceKind.REDDIT_APP, SourceKind.REDDIT_APP_BROWSER, SourceKind.REDDIT_JSON -> R.string.fallback_source_reddit
            SourceKind.REDLIB -> R.string.fallback_source_redlib
            SourceKind.SCRAPER -> R.string.fallback_source_old_reddit
        }

        @StringRes
        private fun servedBy(kind: SourceKind) = when (kind) {
            SourceKind.REDDIT_APP, SourceKind.REDDIT_APP_BROWSER -> R.string.fallback_served_reddit
            SourceKind.REDLIB -> R.string.fallback_served_redlib
            SourceKind.REDDIT_JSON -> R.string.fallback_served_public_pages
            SourceKind.SCRAPER -> R.string.fallback_served_old_reddit
        }
    }
}
