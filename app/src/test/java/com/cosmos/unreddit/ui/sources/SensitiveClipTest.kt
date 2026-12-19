package com.cosmos.unreddit.ui.sources

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** S-23: the diagnostics report and crash log are copied as sensitive clips. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class SensitiveClipTest {

    @Test
    @Config(sdk = [34])
    fun markedSensitiveOnAndroid13AndLater() = check()

    @Test
    @Config(sdk = [28])
    fun markedWithTheSameKeyOnOlderAndroid() = check()

    private fun check() {
        val clip = sensitiveClip("label", "report text")
        assertEquals("report text", clip.getItemAt(0).text)
        assertTrue(clip.description.extras.getBoolean("android.content.extra.IS_SENSITIVE"))
    }
}
