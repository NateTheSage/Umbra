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

    /** @param onVpn the device is on a VPN: Reddit blocks many VPN addresses, so say so. */
    fun describe(error: Throwable?, onVpn: Boolean = false): LoadErrorMessage = when (error) {
        is AllSourcesFailedException -> summary(error, onVpn)
        is NoRedlibInstanceException -> LoadErrorMessage(R.string.error_no_redlib_title, R.string.error_no_redlib_detail)
        is UnsupportedBySourceException -> LoadErrorMessage(R.string.error_unsupported_title, R.string.error_unsupported_detail)
        is HttpException -> when (error.code()) {
            403 -> LoadErrorMessage(R.string.error_forbidden_title, R.string.error_forbidden_detail)
            404 -> LoadErrorMessage(R.string.error_not_found_title, null)
            else -> forKind(kindOf(error), redlibHint = null, onVpn)
        }
        null -> generic()
        else -> forKind(kindOf(error), redlibHint = null, onVpn)
    }

    private fun summary(error: AllSourcesFailedException, onVpn: Boolean): LoadErrorMessage {
        val kinds = error.failures.mapNotNull { it.reason }.toSet()
        val redlibHint = when {
            error.redlibTurnedOff -> RedlibHint.TURNED_OFF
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
        return forKind(kind, redlibHint, onVpn)
    }

    private enum class RedlibHint { NOT_SET_UP, TURNED_OFF, FAILED, NONE }

    private fun forKind(kind: FailureKind, redlibHint: RedlibHint?, onVpn: Boolean): LoadErrorMessage = when (kind) {
        FailureKind.REFUSED -> LoadErrorMessage(
            R.string.error_refused_title,
            when {
                // Redlib was tried: its failure is the more useful thing to say.
                redlibHint == RedlibHint.FAILED -> R.string.error_refused_redlib_failed
                redlibHint == RedlibHint.TURNED_OFF -> R.string.error_refused_redlib_off
                redlibHint == RedlibHint.NOT_SET_UP && onVpn -> R.string.error_refused_vpn_add_redlib
                redlibHint == RedlibHint.NOT_SET_UP -> R.string.error_refused_add_redlib
                onVpn -> R.string.error_refused_vpn
                else -> R.string.error_refused_detail
            }
        )
        FailureKind.RATE_LIMITED -> LoadErrorMessage(
            R.string.error_rate_limited_title,
            when {
                redlibHint == RedlibHint.TURNED_OFF -> R.string.error_rate_limited_redlib_off
                redlibHint == RedlibHint.NOT_SET_UP && onVpn -> R.string.error_rate_limited_vpn_add_redlib
                redlibHint == RedlibHint.NOT_SET_UP -> R.string.error_rate_limited_add_redlib
                onVpn -> R.string.error_rate_limited_vpn
                else -> R.string.error_rate_limited_detail
            }
        )
        FailureKind.UNREACHABLE -> LoadErrorMessage(R.string.error_unreachable_title, R.string.error_unreachable_detail)
        FailureKind.SERVER_ERROR -> LoadErrorMessage(R.string.error_server_title, R.string.error_server_detail)
        FailureKind.OTHER -> generic()
    }

    private fun generic() = LoadErrorMessage(R.string.error_generic_title, R.string.error_generic_detail)

    private fun kindOf(error: Throwable): FailureKind = SourceDiagnostics.failureKind(error)

    /** For screens that only kept a status code (older code paths). */
    fun describe(error: Resource.Error<*>, onVpn: Boolean = false): LoadErrorMessage =
        error.throwable?.let { describe(it, onVpn) } ?: when (error.code) {
            403 -> LoadErrorMessage(R.string.error_forbidden_title, R.string.error_forbidden_detail)
            404 -> LoadErrorMessage(R.string.error_not_found_title, null)
            else -> generic()
        }

    fun text(context: Context, error: Throwable?): CharSequence =
        text(context, describe(error, context.isOnVpn()))

    fun text(context: Context, error: Resource.Error<*>): CharSequence =
        text(context, describe(error, context.isOnVpn()))

    /** One block of text: the title in bold, the detail on the next line. */
    fun text(context: Context, message: LoadErrorMessage): CharSequence {
        val builder = SpannableStringBuilder(context.getString(message.title))
        builder.setSpan(StyleSpan(Typeface.BOLD), 0, builder.length, 0)
        message.detail?.let { builder.append('\n').append(context.getString(it)) }
        return builder
    }
}
