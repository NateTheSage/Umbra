package com.cosmos.unreddit.ui.sources

import com.cosmos.unreddit.R
import com.cosmos.unreddit.data.remote.api.reddit.source.SourceDiagnostics
import com.cosmos.unreddit.data.remote.api.reddit.source.SourceDiagnostics.FailureKind
import com.cosmos.unreddit.data.remote.api.reddit.source.SourceKind
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.net.UnknownHostException

class FallbackNoticeTest {

    private var now = 0L
    private val notice = FallbackNotice { now }
    private val rateLimited = SourceDiagnostics.Fallback(SourceKind.REDDIT_APP, FailureKind.RATE_LIMITED, SourceKind.REDLIB)

    @Test
    fun textNamesWhatHappenedAndWhatAnswered() {
        assertEquals(
            FallbackNotice.Text(
                R.string.fallback_reason_rate_limited,
                R.string.fallback_source_reddit,
                R.string.fallback_served_redlib
            ),
            notice.next(rateLimited)
        )
    }

    @Test
    fun sameSituationIsAnnouncedAtMostOnceEveryFewMinutes() {
        assertNotNull(notice.next(rateLimited))
        now += 60_000
        assertNull(notice.next(rateLimited))
        // A different situation is still announced.
        assertNotNull(notice.next(rateLimited.copy(reason = FailureKind.UNREACHABLE)))
        now += FallbackNotice.QUIET_MILLIS
        assertNotNull(notice.next(rateLimited))
    }

    @Test
    fun failuresAreClassified() {
        fun http(code: Int) = HttpException(Response.error<Any>(code, "".toResponseBody()))
        assertEquals(FailureKind.RATE_LIMITED, SourceDiagnostics.failureKind(http(429)))
        assertEquals(FailureKind.REFUSED, SourceDiagnostics.failureKind(http(403)))
        assertEquals(FailureKind.SERVER_ERROR, SourceDiagnostics.failureKind(http(503)))
        assertEquals(FailureKind.UNREACHABLE, SourceDiagnostics.failureKind(UnknownHostException("x")))
        assertEquals(FailureKind.RATE_LIMITED, SourceDiagnostics.failureKind(IOException("Reddit rate limit exceeded")))
        assertEquals(FailureKind.OTHER, SourceDiagnostics.failureKind(IOException("odd")))
    }
}
