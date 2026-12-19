package com.cosmos.unreddit.ui.theme

import android.app.Application
import android.graphics.Bitmap
import android.os.Looper
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import com.cosmos.unreddit.R
import com.cosmos.unreddit.data.model.preferences.DataPreferences.RedditSource
import androidx.compose.foundation.lazy.rememberLazyListState
import com.cosmos.unreddit.data.model.Comment
import com.cosmos.unreddit.data.model.Resource
import com.cosmos.unreddit.ui.compose.theme.StealthTheme
import com.cosmos.unreddit.ui.postdetails.CommentList
import com.cosmos.unreddit.ui.postdetails.CommentListActions
import com.cosmos.unreddit.ui.postdetails.CommentRow
import com.cosmos.unreddit.ui.postdetails.comment
import com.cosmos.unreddit.ui.postdetails.more
import com.cosmos.unreddit.ui.preferences.SettingsActions
import com.cosmos.unreddit.ui.preferences.SettingsScreen
import com.cosmos.unreddit.ui.preferences.SettingsState
import com.cosmos.unreddit.ui.sources.SourcesActions
import com.cosmos.unreddit.ui.sources.SourcesScreen
import com.cosmos.unreddit.ui.sources.SourcesSnapshot
import com.cosmos.unreddit.util.DynamicTheme
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Draws the Compose screens in each theme, next to ThemeRenderTest's View renders, so a
 * migrated screen can be compared with the layout it replaced. Without -PthemeRenderDir
 * it only checks that each screen composes and draws something.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w400dp-h800dp-hdpi")
class ComposeRenderTest {

    private val outDir: File? = System.getProperty("themeRenderDir")
        ?.takeIf { it.isNotBlank() }
        ?.let { File(it).apply { mkdirs() } }

    @Test
    fun light() = renderScreens("light", R.style.AppTheme)

    @Test
    fun dark() {
        RuntimeEnvironment.setQualifiers("+night")
        renderScreens("dark", R.style.AppTheme)
    }

    @Test
    fun amoled() {
        RuntimeEnvironment.setQualifiers("+night")
        renderScreens("amoled", R.style.AmoledAppTheme)
    }

    @Test
    fun dynamicLight() = renderScreens("dynamic_light", R.style.AppTheme, dynamic = true)

    @Test
    fun dynamicDark() {
        RuntimeEnvironment.setQualifiers("+night")
        renderScreens("dynamic_dark", R.style.AppTheme, dynamic = true)
    }

    private fun renderScreens(variant: String, theme: Int, dynamic: Boolean = false) {
        screens.forEach { (name, content) -> render(variant, theme, dynamic, name, content) }
    }

    private fun render(
        variant: String,
        theme: Int,
        dynamic: Boolean,
        name: String,
        content: @Composable () -> Unit
    ) {
        val controller = Robolectric.buildActivity(AppCompatActivity::class.java).also {
            it.get().setTheme(theme)
            if (dynamic) DynamicTheme.applyOverlays(it.get().theme, amoled = theme == R.style.AmoledAppTheme)
        }.setup()
        val activity = controller.get()
        val view = ComposeView(activity).apply { setContent { StealthTheme(content) } }
        activity.setContentView(view)
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val background = activity.obtainStyledAttributes(intArrayOf(android.R.attr.colorBackground))
        canvas.drawColor(background.getColor(0, 0))
        background.recycle()
        view.draw(canvas)

        val distinct = IntArray(bitmap.width * bitmap.height).also {
            bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        }.distinct().size
        assertTrue("$variant/$name drew nothing", distinct > 2 && view.visibility == View.VISIBLE)

        outDir?.let { dir ->
            File(dir, "${variant}_compose_$name.png").outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
        controller.pause().stop().destroy()
    }

    private companion object {
        val noActions = object : SourcesActions {
            override fun onBack() = Unit
            override fun onLegacyInAutoChange(enabled: Boolean) = Unit
            override fun onScraperInAutoChange(enabled: Boolean) = Unit
            override fun onChooseRotation() = Unit
            override fun onResetIdentity() = Unit
            override fun onCopyReport() = Unit
            override fun onCopyCrashLog() = Unit
            override fun onClearLog() = Unit
        }

        val sampleSnapshot = SourcesSnapshot(
            nowMillis = 1_766_000_000_000,
            appVersion = "test",
            choice = RedditSource.AUTO,
            legacyInAuto = true,
            scraperInAuto = false,
            redlibInAuto = true,
            imagesViaRedlib = false,
            videosViaRedlib = false,
            status = emptyMap(),
            rateLimit = null,
            identityAppVersion = null,
            identityAndroidVersion = null,
            identityCreatedAtMillis = null,
            identityRotationDays = 0,
            tokenExpiresAtMillis = null,
            redlib = emptyList(),
            attempts = emptyList()
        )

        val sampleSettings = SettingsState(
            nightModeSummary = "Follow system",
            leftHandedMode = false,
            textScaleSummary = "Default",
            dynamicColorAvailable = true,
            dynamicColor = true,
            showNsfw = false,
            showNsfwPreview = false,
            showSpoilerPreview = true
        )

        val noSettingsActions: SettingsActions = java.lang.reflect.Proxy.newProxyInstance(
            SettingsActions::class.java.classLoader,
            arrayOf(SettingsActions::class.java)
        ) { _, _, _ -> null } as SettingsActions

        val sampleComments: List<Comment> by lazy {
            val deep = comment("c3", depth = 2, text = "A reply to a reply.")
            val reply = comment("c2", depth = 1, replies = listOf(deep), text = "A reply, with its own reply below.")
                .apply { isExpanded = true }
            val first = comment(
                "c1", replies = listOf(reply), author = "original_poster", isSubmitter = true,
                text = "Top comment from the person who posted."
            ).apply { isExpanded = true }
            val collapsed = comment(
                "c4", replies = listOf(comment("c5", depth = 1), comment("c6", depth = 1)),
                text = "Collapsed: its two replies are hidden."
            )
            listOf(first, reply, deep, collapsed, more("m1", depth = 0, parent = "t3_post", children = listOf("a", "b", "c")))
        }

        val noCommentActions = object : CommentListActions {
            override fun onToggle(key: String) = Unit
            override fun onLoadMore(key: String) = Unit
            override fun onCommentLongPress(comment: Comment.CommentEntity) = Unit
            override fun onRetry() = Unit
        }

        val screens: List<Pair<String, @Composable () -> Unit>> = listOf(
            "sources" to { SourcesScreen(snapshot = sampleSnapshot, hasCrashLog = true, actions = noActions) },
            "settings" to { SettingsScreen(state = sampleSettings, actions = noSettingsActions) },
            "comments" to {
                CommentList(
                    header = {},
                    status = Resource.Success(sampleComments),
                    rows = sampleComments.map(CommentRow::of),
                    linkListener = null,
                    actions = noCommentActions,
                    state = rememberLazyListState()
                )
            }
        )
    }
}
