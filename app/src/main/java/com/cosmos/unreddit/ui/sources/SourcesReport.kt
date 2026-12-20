package com.cosmos.unreddit.ui.sources

import com.cosmos.unreddit.data.model.preferences.DataPreferences.RedditSource
import com.cosmos.unreddit.data.remote.api.reddit.oauth.RateLimitTracker
import com.cosmos.unreddit.data.remote.api.reddit.source.SourceDiagnostics
import com.cosmos.unreddit.data.remote.api.reddit.source.SourceKind
import com.cosmos.unreddit.data.remote.api.redlib.RedlibInstances
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Everything the Sources screen shows, read at one moment. */
data class SourcesSnapshot(
    val nowMillis: Long,
    val appVersion: String,
    val choice: RedditSource,
    val legacyInAuto: Boolean,
    val scraperInAuto: Boolean,
    val redlibInAuto: Boolean,
    val browserInAuto: Boolean = false,
    val imagesViaRedlib: Boolean,
    val videosViaRedlib: Boolean,
    val status: Map<SourceKind, SourceDiagnostics.Status>,
    val rateLimit: RateLimitTracker.State?,
    val identityAppVersion: String?,
    val identityAndroidVersion: Int?,
    val identityCreatedAtMillis: Long?,
    val identityRotationDays: Int,
    val tokenExpiresAtMillis: Long?,
    val redlib: List<RedlibInstances.InstanceStatus>,
    val attempts: List<SourceDiagnostics.Attempt>
)

/**
 * Plain-text status and request log, shown on the Sources screen and copied for bug
 * reports. English on purpose: it is read by whoever fixes the bug.
 *
 * It never contains a token, the loid or session values, or the device ID. Redlib
 * instances are named by host, since the user chose them.
 */
object SourcesReport {

    fun status(snapshot: SourcesSnapshot): String = buildString {
        val now = snapshot.nowMillis
        appendLine("Mode: ${snapshot.choice.reportName}")
        if (snapshot.choice == RedditSource.AUTO) {
            appendLine(
                "Automatic falls back to: " + listOfNotNull(
                    "Redlib".takeIf { snapshot.redlibInAuto },
                    "legacy JSON".takeIf { snapshot.legacyInAuto },
                    "scraping".takeIf { snapshot.scraperInAuto },
                    "browser-like connection".takeIf { snapshot.browserInAuto }
                ).ifEmpty { listOf("nothing") }.joinToString(", ")
            )
        }

        fun via(redlib: Boolean) = if (redlib) "through Redlib" else "from Reddit's CDN"
        appendLine("Images: ${via(snapshot.imagesViaRedlib)}; videos: ${via(snapshot.videosViaRedlib)}")

        SourceKind.entries.forEach { kind ->
            val status = snapshot.status[kind]
            appendLine()
            appendLine(kind.reportName)
            appendLine("  last worked: ${ago(status?.lastSuccessAtMillis, now)}")
            if (status?.lastFailureAtMillis != null) {
                appendLine("  last failed: ${ago(status.lastFailureAtMillis, now)} (${status.lastError ?: "?"})")
            }
            status?.pausedUntil?.filterValues { it > now }?.toSortedMap()?.forEach { (operation, until) ->
                appendLine("  $operation paused for ${seconds(until - now)}")
            }
            when (kind) {
                SourceKind.REDDIT_APP -> {
                    snapshot.rateLimit?.let {
                        appendLine(
                            "  rate limit: ${it.remaining.toInt()} left" +
                                (it.resetSeconds?.let { reset -> ", resets in ${reset}s" } ?: "") +
                                " (as of ${ago(it.updatedAtMillis, now)})"
                        )
                    }
                    if (snapshot.identityAppVersion != null) {
                        appendLine(
                            "  identity: ${snapshot.identityAppVersion}, Android ${snapshot.identityAndroidVersion}"
                        )
                        val age = snapshot.identityCreatedAtMillis?.takeIf { it > 0 }
                            ?.let { "made ${seconds(now - it)} ago" } ?: "age unknown"
                        val rotation = if (snapshot.identityRotationDays > 0) {
                            "renewed every ${snapshot.identityRotationDays} days"
                        } else {
                            "renewed only by hand"
                        }
                        appendLine("  identity $age, $rotation")
                    }
                    appendLine(
                        "  token: " + when (val expiry = snapshot.tokenExpiresAtMillis) {
                            null -> "none yet"
                            else -> if (expiry > now) "valid for ${seconds(expiry - now)}" else "expired"
                        }
                    )
                }
                SourceKind.REDLIB -> {
                    if (snapshot.redlib.isEmpty()) {
                        appendLine("  no instance added")
                    }
                    snapshot.redlib.forEach { instance ->
                        val state = when {
                            instance.pausedUntilMillis != null ->
                                "paused for ${seconds(instance.pausedUntilMillis - now)} after ${instance.failures} failure(s)"
                            instance.lastWorked -> "last worked"
                            else -> "ok"
                        }
                        appendLine("  ${instance.url.host}: $state")
                    }
                }
                else -> Unit
            }
        }
    }.trimEnd()

    fun log(snapshot: SourcesSnapshot): String =
        if (snapshot.attempts.isEmpty()) {
            "No requests yet."
        } else {
            snapshot.attempts.joinToString("\n") { attempt ->
                buildString {
                    append(format("HH:mm:ss", attempt.atMillis))
                    append("  ").append(attempt.source.shortName.padEnd(6))
                    append(' ').append(attempt.outcome.name.padEnd(13))
                    append(' ').append("${attempt.durationMillis}ms".padStart(7))
                    append("  ").append(attempt.operation)
                    attempt.detail?.let { append(" — ").append(it) }
                }
            }
        }

    /** The text "Copy report" puts on the clipboard. */
    fun full(snapshot: SourcesSnapshot): String = buildString {
        appendLine("Umbra ${snapshot.appVersion} — sources report")
        appendLine("Generated ${format("yyyy-MM-dd HH:mm:ss", snapshot.nowMillis)} UTC")
        appendLine()
        appendLine(status(snapshot))
        appendLine()
        appendLine("Recent requests (newest first, times UTC):")
        append(SourceDiagnostics.redact(log(snapshot)))
    }

    private fun ago(atMillis: Long?, now: Long): String =
        if (atMillis == null) "never" else "${seconds(now - atMillis)} ago"

    private fun seconds(millis: Long): String {
        val s = (millis / 1000).coerceAtLeast(0)
        return when {
            s < 60 -> "${s}s"
            s < 3600 -> "${s / 60}m ${s % 60}s"
            else -> "${s / 3600}h ${(s % 3600) / 60}m"
        }
    }

    private val RedditSource.reportName
        get() = when (this) {
            RedditSource.AUTO -> "Automatic"
            RedditSource.REDDIT_APP -> "Reddit app API only"
            RedditSource.REDLIB -> "Redlib only"
            RedditSource.REDDIT -> "Legacy JSON only"
            RedditSource.REDDIT_SCRAP -> "Scraping only"
        }

    private val SourceKind.reportName
        get() = when (this) {
            SourceKind.REDDIT_APP -> "Reddit app API (anonymous token)"
            SourceKind.REDDIT_APP_BROWSER -> "Reddit app API, browser-like connection"
            SourceKind.REDLIB -> "Redlib"
            SourceKind.REDDIT_JSON -> "Legacy JSON (www.reddit.com)"
            SourceKind.SCRAPER -> "Scraping (old.reddit.com)"
        }

    private val SourceKind.shortName
        get() = when (this) {
            SourceKind.REDDIT_APP -> "app"
            SourceKind.REDDIT_APP_BROWSER -> "app-b"
            SourceKind.REDLIB -> "redlib"
            SourceKind.REDDIT_JSON -> "json"
            SourceKind.SCRAPER -> "scrape"
        }

    // SimpleDateFormat isn't thread-safe; make one per use.
    private fun format(pattern: String, millis: Long): String =
        SimpleDateFormat(pattern, Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(millis))
}
