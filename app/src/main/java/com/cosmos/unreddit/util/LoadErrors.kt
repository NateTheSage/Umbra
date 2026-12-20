package com.cosmos.unreddit.util

import android.content.Context
import com.cosmos.unreddit.data.model.Resource
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.style.StyleSpan
import androidx.annotation.StringRes
import com.cosmos.unreddit.R
import com.cosmos.unreddit.data.remote.api.reddit.source.AllSourcesFailedException
import com.cosmos.unreddit.data.remote.api.reddit.source.NoRedlibInstanceException
import com.cosmos.unreddit.data.remote.api.reddit.source.SourceDiagnostics
import com.cosmos.unreddit.data.remote.api.reddit.source.SourceDiagnostics.FailureKind
import com.cosmos.unreddit.data.remote.api.reddit.source.UnsupportedBySourceException
import retrofit2.HttpException

/**
 * What to tell the user when something didn't load: a short [title] and, when there is
 * something they can do, a [detail]. Replaces the bare "Something went wrong".
 */
data class LoadErrorMessage(@StringRes val title: Int, @StringRes val detail: Int?)

object LoadErrors {

    fun describe(error: Throwable?): LoadErrorMessage = when (error) {
        is AllSourcesFailedException -> summary(error)
        is NoRedlibInstanceException -> LoadErrorMessage(R.string.error_no_redlib_title, R.string.error_no_redlib_detail)
        is UnsupportedBySourceException -> LoadErrorMessage(R.string.error_unsupported_title, R.string.error_unsupported_detail)
        is HttpException -> when (error.code()) {
            403 -> LoadErrorMessage(R.string.error_forbidden_title, R.string.error_forbidden_detail)
            404 -> LoadErrorMessage(R.string.error_not_found_title, null)
            else -> forKind(kindOf(error), redlibHint = null)
        }
        null -> generic()
        else -> forKind(kindOf(error), redlibHint = null)
    }

    private fun summary(error: AllSourcesFailedException): LoadErrorMessage {
        val kinds = error.failures.mapNotNull { it.reason }.toSet()
        val redlibHint = when {
            error.redlibNotSetUp -> RedlibHint.NOT_SET_UP
            error.redlibFailed -> RedlibHint.FAILED
            else -> RedlibHint.NONE
        }
        val kind = when {
            kinds.isEmpty() -> null
            FailureKind.REFUSED in kinds -> FailureKind.REFUSED
            FailureKind.RATE_LIMITED in kinds -> FailureKind.RATE_LIMITED
            kinds.all { it == FailureKind.UNREACHABLE } -> FailureKind.UNREACHABLE
            FailureKind.SERVER_ERROR in kinds -> FailureKind.SERVER_ERROR
            FailureKind.UNREACHABLE in kinds -> FailureKind.UNREACHABLE
            else -> FailureKind.OTHER
        }
        if (kind == null) {
            // Nothing failed: every source in the chain can't do this one.
            return if (error.redlibNotSetUp) {
                LoadErrorMessage(R.string.error_no_redlib_title, R.string.error_no_redlib_detail)
            } else {
                LoadErrorMessage(R.string.error_unsupported_title, R.string.error_unsupported_detail)
            }
        }
        return forKind(kind, redlibHint)
    }

    private enum class RedlibHint { NOT_SET_UP, FAILED, NONE }

    private fun forKind(kind: FailureKind, redlibHint: RedlibHint?): LoadErrorMessage = when (kind) {
        FailureKind.REFUSED -> LoadErrorMessage(
            R.string.error_refused_title,
            when (redlibHint) {
                RedlibHint.NOT_SET_UP -> R.string.error_refused_add_redlib
                RedlibHint.FAILED -> R.string.error_refused_redlib_failed
                else -> R.string.error_refused_detail
            }
        )
        FailureKind.RATE_LIMITED -> LoadErrorMessage(
            R.string.error_rate_limited_title,
            if (redlibHint == RedlibHint.NOT_SET_UP) R.string.error_rate_limited_add_redlib
            else R.string.error_rate_limited_detail
        )
        FailureKind.UNREACHABLE -> LoadErrorMessage(R.string.error_unreachable_title, R.string.error_unreachable_detail)
        FailureKind.SERVER_ERROR -> LoadErrorMessage(R.string.error_server_title, R.string.error_server_detail)
        FailureKind.OTHER -> generic()
    }

    private fun generic() = LoadErrorMessage(R.string.error_generic_title, R.string.error_generic_detail)

    private fun kindOf(error: Throwable): FailureKind = SourceDiagnostics.failureKind(error)

    /** For screens that only kept a status code (older code paths). */
    fun describe(error: Resource.Error<*>): LoadErrorMessage = error.throwable?.let(::describe)
        ?: when (error.code) {
            403 -> LoadErrorMessage(R.string.error_forbidden_title, R.string.error_forbidden_detail)
            404 -> LoadErrorMessage(R.string.error_not_found_title, null)
            else -> generic()
        }

    fun text(context: Context, error: Throwable?): CharSequence = text(context, describe(error))

    fun text(context: Context, error: Resource.Error<*>): CharSequence = text(context, describe(error))

    /** One block of text: the title in bold, the detail on the next line. */
    fun text(context: Context, message: LoadErrorMessage): CharSequence {
        val builder = SpannableStringBuilder(context.getString(message.title))
        builder.setSpan(StyleSpan(Typeface.BOLD), 0, builder.length, 0)
        message.detail?.let { builder.append('\n').append(context.getString(it)) }
        return builder
    }
}
