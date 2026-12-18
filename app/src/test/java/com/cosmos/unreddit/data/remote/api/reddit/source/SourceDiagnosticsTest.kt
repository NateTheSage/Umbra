package com.cosmos.unreddit.data.remote.api.reddit.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class SourceDiagnosticsTest {

    @Test
    fun secretsAreRedacted() {
        val jwt = "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJsb2lkIn0.c2lnbmF0dXJl"
        val text = SourceDiagnostics.redact(
            "Authorization: Bearer $jwt; token=$jwt x-reddit-loid: 000000002tabc.2.17 " +
                "session=cgncofhpplxyz device_id=abc123 client-vendor-id: 3f2b1c4d-1111-4abc-9def-0123456789ab " +
                "Basic b2hYcG9xclpZdWIxa2c6"
        )
        assertFalse(text, text.contains(jwt))
        assertFalse(text, text.contains("000000002tabc"))
        assertFalse(text, text.contains("cgncofhpplxyz"))
        assertFalse(text, text.contains("abc123"))
        assertFalse(text, text.contains("3f2b1c4d"))
        assertFalse(text, text.contains("b2hYcG9xclpZdWIxa2c6"))
        assertTrue(text, text.contains("Bearer [redacted]"))
    }

    @Test
    fun ordinaryTextIsKept() {
        assertEquals("HTTP 403 from safereddit.com", SourceDiagnostics.redact("HTTP 403 from safereddit.com"))
    }

    @Test
    fun errorDetailsAreRedactedAndShort() {
        val diagnostics = SourceDiagnostics { 0 }
        diagnostics.record(
            SourceKind.REDDIT_APP, "post", SourceDiagnostics.Outcome.FAILED, 12,
            IOException("failed with Bearer secret-token " + "x".repeat(500))
        )
        val detail = diagnostics.attempts.value.single().detail!!
        assertFalse(detail.contains("secret-token"))
        assertTrue(detail.length <= 160)
    }

    @Test
    fun logIsCapped() {
        val diagnostics = SourceDiagnostics { 0 }
        repeat(SourceDiagnostics.MAX_RECORDS + 20) {
            diagnostics.record(SourceKind.REDLIB, "subreddit", SourceDiagnostics.Outcome.OK, 1)
        }
        assertEquals(SourceDiagnostics.MAX_RECORDS, diagnostics.attempts.value.size)
    }
}
