package com.cosmos.unreddit

import android.app.Application
import android.content.ComponentName
import android.content.pm.PackageManager
import androidx.startup.AppInitializer
import androidx.startup.InitializationProvider
import androidx.startup.Initializer
import androidx.test.core.app.ApplicationProvider
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Upstream removed AndroidX Startup's provider altogether. OkHttp 5 initializes through it,
 * and without that every response that sets a cookie crashed the app ("Unable to load
 * PublicSuffixDatabase.list resource"). Checks the merged manifest keeps the provider with
 * OkHttp's initializer, and still leaves out the ones the app replaces or doesn't want.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class StartupInitializersTest {

    private val context = ApplicationProvider.getApplicationContext<Application>()

    private fun initializers(): Set<String> {
        val info = context.packageManager.getProviderInfo(
            ComponentName(context, InitializationProvider::class.java),
            PackageManager.GET_META_DATA
        )
        return info.metaData?.keySet().orEmpty()
    }

    @Test
    fun okHttpInitializerRuns() {
        assertTrue(initializers().contains(OKHTTP_INITIALIZER))
    }

    @Test
    fun replacedInitializersStayOff() {
        val names = initializers()
        assertFalse(names.contains("androidx.work.WorkManagerInitializer"))
        assertFalse(names.contains("androidx.emoji2.text.EmojiCompatInitializer"))
    }

    @Test
    fun cookieWithDomainParsesOnceStartupHasRun() {
        // Robolectric doesn't start the provider itself, so run OkHttp's initializer from the
        // merged manifest, as InitializationProvider does on a device. This also checks the
        // APK's assets hold the list it reads.
        assertTrue(initializers().contains(OKHTTP_INITIALIZER))
        @Suppress("UNCHECKED_CAST")
        val cls = Class.forName(OKHTTP_INITIALIZER) as Class<out Initializer<Any>>
        AppInitializer.getInstance(context).initializeComponent(cls)

        // The call that crashed: a domain cookie needs the public suffix list.
        val cookie = Cookie.parse(
            "https://www.reddit.com/".toHttpUrl(),
            "loid=abc; Domain=reddit.com; Path=/; Secure"
        )
        assertNotNull(cookie)
        assertEquals("reddit.com", cookie!!.domain)
    }

    private companion object {
        const val OKHTTP_INITIALIZER = "okhttp3.internal.platform.PlatformInitializer"
    }
}
