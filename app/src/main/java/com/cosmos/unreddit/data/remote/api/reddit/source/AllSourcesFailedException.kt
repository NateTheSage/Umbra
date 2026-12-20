package com.cosmos.unreddit.data.remote.api.reddit.source

import java.io.IOException

/**
 * Thrown by [SourceRouter] when no source could answer, with what each one did, so the
 * screen can say why ("Reddit refused it; add a Redlib instance") rather than "Something
 * went wrong". [cause] is the last failure.
 *
 * It's an [IOException] like the errors it replaces, so code that treats network errors
 * as "show retry" keeps doing so. Content errors (not found, private…) are never wrapped.
 */
class AllSourcesFailedException(
    val operation: String,
    val attempts: List<Attempt>,
    cause: Throwable?,
    /** Automatic mode, with "Use Redlib as a fallback" switched off. */
    val redlibTurnedOff: Boolean = false
) : IOException("No source could load $operation", cause) {

    /** [reason] is null when the source was skipped because it can't do this. */
    data class Attempt(
        val source: SourceKind,
        val reason: SourceDiagnostics.FailureKind?,
        val skippedForNoInstance: Boolean = false
    )

    val failures: List<Attempt> get() = attempts.filter { it.reason != null }

    /** Redlib was skipped only because no instance has been added. */
    val redlibNotSetUp: Boolean
        get() = attempts.any { it.source == SourceKind.REDLIB && it.skippedForNoInstance }

    val redlibFailed: Boolean
        get() = attempts.any { it.source == SourceKind.REDLIB && it.reason != null }
}
