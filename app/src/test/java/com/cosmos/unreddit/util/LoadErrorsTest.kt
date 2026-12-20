package com.cosmos.unreddit.util

import com.cosmos.unreddit.R
import com.cosmos.unreddit.data.model.Resource
import com.cosmos.unreddit.data.remote.api.reddit.source.AllSourcesFailedException
import com.cosmos.unreddit.data.remote.api.reddit.source.AllSourcesFailedException.Attempt
import com.cosmos.unreddit.data.remote.api.reddit.source.NoRedlibInstanceException
import com.cosmos.unreddit.data.remote.api.reddit.source.SourceDiagnostics.FailureKind
import com.cosmos.unreddit.data.remote.api.reddit.source.SourceKind
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.net.UnknownHostException

class LoadErrorsTest {

    private fun failed(vararg attempts: Attempt) = AllSourcesFailedException("post", attempts.toList(), null)

    private val appRefused = Attempt(SourceKind.REDDIT_APP, FailureKind.REFUSED)
    private val noRedlib = Attempt(SourceKind.REDLIB, null, skippedForNoInstance = true)

    @Test
    fun blockedWithoutRedlibSuggestsAddingOne() {
        val message = LoadErrors.describe(failed(appRefused, noRedlib, Attempt(SourceKind.REDDIT_JSON, FailureKind.REFUSED)))
        assertEquals(LoadErrorMessage(R.string.error_refused_title, R.string.error_refused_add_redlib), message)
    }

    @Test
    fun blockedWithRedlibFailingSaysBoth() {
        val message = LoadErrors.describe(failed(appRefused, Attempt(SourceKind.REDLIB, FailureKind.UNREACHABLE)))
        assertEquals(LoadErrorMessage(R.string.error_refused_title, R.string.error_refused_redlib_failed), message)
    }

    @Test
    fun blockedWithRedlibTurnedOffGivesGeneralAdvice() {
        assertEquals(R.string.error_refused_detail, LoadErrors.describe(failed(appRefused)).detail)
    }

    @Test
    fun onAVpnWithoutRedlibNamesTheVpn() {
        val blocked = failed(appRefused, noRedlib)
        assertEquals(R.string.error_refused_vpn_add_redlib, LoadErrors.describe(blocked, onVpn = true).detail)
        assertEquals(R.string.error_refused_vpn, LoadErrors.describe(failed(appRefused), onVpn = true).detail)
        val limited = failed(Attempt(SourceKind.REDDIT_APP, FailureKind.RATE_LIMITED), noRedlib)
        assertEquals(R.string.error_rate_limited_vpn_add_redlib, LoadErrors.describe(limited, onVpn = true).detail)
    }

    @Test
    fun onAVpnWithRedlibFailingTalksAboutRedlib() {
        val message = LoadErrors.describe(
            failed(appRefused, Attempt(SourceKind.REDLIB, FailureKind.SERVER_ERROR)), onVpn = true
        )
        assertEquals(R.string.error_refused_redlib_failed, message.detail)
    }

    @Test
    fun redlibSwitchedOffInAutomaticSaysSo() {
        val blocked = AllSourcesFailedException("post", listOf(appRefused), null, redlibTurnedOff = true)
        assertEquals(R.string.error_refused_redlib_off, LoadErrors.describe(blocked, onVpn = true).detail)
    }

    @Test
    fun rateLimitBeatsServerErrors() {
        val message = LoadErrors.describe(
            failed(Attempt(SourceKind.REDDIT_APP, FailureKind.RATE_LIMITED), Attempt(SourceKind.SCRAPER, FailureKind.SERVER_ERROR))
        )
        assertEquals(R.string.error_rate_limited_title, message.title)
    }

    @Test
    fun offlineEverywhereIsAConnectionProblem() {
        val message = LoadErrors.describe(
            failed(Attempt(SourceKind.REDDIT_APP, FailureKind.UNREACHABLE), Attempt(SourceKind.REDDIT_JSON, FailureKind.UNREACHABLE))
        )
        assertEquals(R.string.error_unreachable_title, message.title)
        assertEquals(R.string.error_unreachable_title, LoadErrors.describe(UnknownHostException("x")).title)
    }

    @Test
    fun onlyRedlibChosenAndNoneAdded() {
        assertEquals(R.string.error_no_redlib_title, LoadErrors.describe(failed(noRedlib)).title)
        assertEquals(R.string.error_no_redlib_title, LoadErrors.describe(NoRedlibInstanceException()).title)
    }

    @Test
    fun contentErrorsKeepTheirMeaning() {
        fun http(code: Int) = HttpException(Response.error<Any>(code, "".toResponseBody()))
        assertEquals(R.string.error_not_found_title, LoadErrors.describe(http(404)).title)
        assertEquals(R.string.error_forbidden_title, LoadErrors.describe(http(403)).title)
        assertEquals(R.string.error_forbidden_title, LoadErrors.describe(Resource.Error<Any>(code = 403)).title)
        assertEquals(R.string.error_generic_title, LoadErrors.describe(Resource.Error<Any>()).title)
    }
}
