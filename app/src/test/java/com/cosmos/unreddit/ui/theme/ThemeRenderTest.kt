package com.cosmos.unreddit.ui.theme

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.coordinatorlayout.widget.CoordinatorLayout
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.tabs.TabLayout
import org.robolectric.Shadows
import androidx.appcompat.app.AppCompatActivity
import androidx.test.core.app.ApplicationProvider
import com.cosmos.unreddit.R
import com.cosmos.unreddit.util.DynamicTheme
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Inflates every layout under each app theme (light, dark, AMOLED).
 *
 * Always checks that the layouts inflate: a widget style that the theme can't satisfy
 * (for example a Material Components style under a Material 3 theme, or the reverse)
 * fails here, not on a device.
 *
 * With -DthemeRenderDir=/some/dir it also draws each layout to a PNG there, so the look
 * can be compared before and after a theme change.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w400dp-h800dp-hdpi")
class ThemeRenderTest {

    private val outDir: File? = System.getProperty("themeRenderDir")
        ?.takeIf { it.isNotBlank() }
        ?.let { File(it).apply { mkdirs() } }

    @Test
    fun layoutsInflateInLightTheme() = renderAll("light", R.style.AppTheme)

    @Test
    fun layoutsInflateInDarkTheme() {
        RuntimeEnvironment.setQualifiers("+night")
        renderAll("dark", R.style.AppTheme)
    }

    @Test
    fun layoutsInflateInAmoledTheme() {
        RuntimeEnvironment.setQualifiers("+night")
        renderAll("amoled", R.style.AmoledAppTheme)
    }

    @Test
    fun componentsRenderInLightTheme() = renderComponents("light", R.style.AppTheme)

    @Test
    fun componentsRenderInDarkTheme() {
        RuntimeEnvironment.setQualifiers("+night")
        renderComponents("dark", R.style.AppTheme)
    }

    @Test
    fun componentsRenderInAmoledTheme() {
        RuntimeEnvironment.setQualifiers("+night")
        renderComponents("amoled", R.style.AmoledAppTheme)
    }

    /** Widgets that only appear from code: dialogs, sheets, snackbars, populated tabs. */
    private fun renderComponents(variant: String, theme: Int, dynamic: Boolean = false) {
        val activity = themedActivity(theme, dynamic)

        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle("Dialog title")
            .setMessage("Dialog message body text.")
            .setPositiveButton("OK", null)
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Later", null)
            .show()
        drawComponent(dialog.window!!.decorView, variant, "dialog")
        dialog.dismiss()

        val choice = MaterialAlertDialogBuilder(activity)
            .setTitle("Choice")
            .setSingleChoiceItems(arrayOf("First", "Second"), 0, null)
            .show()
        drawComponent(choice.window!!.decorView, variant, "dialog_choice")
        choice.dismiss()

        val sheet = BottomSheetDialog(activity).apply {
            setContentView(TextView(activity).apply {
                text = "Bottom sheet content"
                setPadding(48, 48, 48, 48)
            })
            show()
        }
        drawComponent(sheet.window!!.decorView, variant, "bottom_sheet")
        sheet.dismiss()

        val coordinator = CoordinatorLayout(activity)
        activity.setContentView(coordinator)
        Snackbar.make(coordinator, "Snackbar message", Snackbar.LENGTH_INDEFINITE)
            .setAction("Retry") {}
            .show()
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        drawComponent(coordinator, variant, "snackbar")

        val tabs = TabLayout(activity, null, 0).apply {
            addTab(newTab().setText("Posts"))
            addTab(newTab().setText("Comments"))
            addTab(newTab().setText("About"))
        }
        drawComponent(FrameLayout(activity).apply { addView(tabs) }, variant, "tabs")

        // Award badges: default-styled chips built in code (see AwardGroup).
        val awards = com.google.android.material.chip.ChipGroup(activity).apply {
            addView(com.google.android.material.chip.Chip(activity).apply {
                chipIcon = android.graphics.drawable.ColorDrawable(0xFFFFA000.toInt())
                chipEndPadding = 0F
                textSize = 12F
                text = "3"
                setTextColor(androidx.core.content.ContextCompat.getColor(activity, R.color.text_color))
                setChipBackgroundColorResource(R.color.chip_background_color)
            })
            addView(com.google.android.material.chip.Chip(activity).apply { text = "Default chip" })
        }
        drawComponent(FrameLayout(activity).apply { addView(awards) }, variant, "chips_default")

        // The app's own tab style, as the search screen uses it.
        val styledTabs = activity.layoutInflater.inflate(R.layout.fragment_search, null)
            .let { root -> (root as ViewGroup).findTabLayout() }
        if (styledTabs != null) {
            (styledTabs.parent as? ViewGroup)?.removeView(styledTabs)
            styledTabs.addTab(styledTabs.newTab().setText("Posts"))
            styledTabs.addTab(styledTabs.newTab().setText("Subreddits"))
            styledTabs.addTab(styledTabs.newTab().setText("Users"))
            drawComponent(FrameLayout(activity).apply { addView(styledTabs) }, variant, "tabs_app")
        }
    }

    private fun ViewGroup.findTabLayout(): TabLayout? {
        for (i in 0 until childCount) {
            when (val child = getChildAt(i)) {
                is TabLayout -> return child
                is ViewGroup -> child.findTabLayout()?.let { return it }
            }
        }
        return null
    }

    private fun drawComponent(view: View, variant: String, name: String) {
        val dir = outDir ?: return
        val width = view.resources.displayMetrics.widthPixels
        val root = view as? ViewGroup ?: FrameLayout(view.context).apply { addView(view) }
        runCatching { draw(root, File(dir, "${variant}_component_$name.png")) }
            .onFailure { e -> println("ThemeRenderTest: could not draw $variant/$name: $e") }
        check(width > 0)
    }

    // Wallpaper colors (Robolectric supplies Android's default system palette).
    @Test
    fun layoutsInflateWithDynamicColorLight() = renderAll("dynamic_light", R.style.AppTheme, dynamic = true)

    @Test
    fun layoutsInflateWithDynamicColorDark() {
        RuntimeEnvironment.setQualifiers("+night")
        renderAll("dynamic_dark", R.style.AppTheme, dynamic = true)
    }

    @Test
    fun layoutsInflateWithDynamicColorAmoled() {
        RuntimeEnvironment.setQualifiers("+night")
        renderAll("dynamic_amoled", R.style.AmoledAppTheme, dynamic = true)
    }

    @Test
    fun componentsRenderWithDynamicColor() {
        RuntimeEnvironment.setQualifiers("+night")
        renderComponents("dynamic_dark", R.style.AppTheme, dynamic = true)
    }

    private fun themedActivity(theme: Int, dynamic: Boolean): AppCompatActivity =
        Robolectric.buildActivity(AppCompatActivity::class.java)
            .also {
                it.get().setTheme(theme)
                if (dynamic) {
                    DynamicTheme.applyOverlays(it.get().theme, amoled = theme == R.style.AmoledAppTheme)
                }
            }
            .setup()
            .get()

    private fun renderAll(variant: String, theme: Int, dynamic: Boolean = false) {
        val app = ApplicationProvider.getApplicationContext<Application>()
        // A real AppCompatActivity, so its inflater turns <Button>, <EditText> and the
        // like into their Material widgets exactly as on a device.
        val activity = themedActivity(theme, dynamic)
        val context: Context = activity
        val failures = mutableListOf<String>()
        var inflated = 0

        for (field in R.layout::class.java.fields) {
            val name = field.name
            val id = field.getInt(null)
            if (name !in appLayouts) continue
            val view = try {
                val parent = FrameLayout(context)
                val inflater = if (name in fragmentHosts) {
                    hostInflater(
                        // The activity's theme (dynamic overlays included), without its
                        // inflater factory, which can't be replaced.
                        android.view.ContextThemeWrapper(
                            app,
                            app.resources.newTheme().apply { setTo(activity.theme) }
                        )
                    )
                } else {
                    activity.layoutInflater
                }
                if (name in mergeLayouts) {
                    inflater.inflate(id, parent, true)
                } else {
                    parent.addView(inflater.inflate(id, parent, false))
                }
                parent
            } catch (e: Exception) {
                val cause = generateSequence<Throwable>(e) { it.cause }.last()
                failures += "$name: ${cause.javaClass.simpleName}: ${cause.message}"
                continue
            }
            inflated++
            outDir?.let {
                // Some layouts only lay out with data bound (constraint chains to views
                // that start gone); a drawing failure is reported, not failed.
                runCatching { draw(view, File(it, "${variant}_$name.png")) }
                    .onFailure { e -> println("ThemeRenderTest: could not draw $variant/$name: $e") }
            }
        }

        assertTrue("layouts failed to inflate under $variant:\n" + failures.joinToString("\n"),
            failures.isEmpty())
        assertTrue("no layouts found", inflated > 20)
    }

    /** Stands a plain FrameLayout in for fragment hosts, whose fragments need Hilt. */
    private fun hostInflater(context: Context): LayoutInflater =
        LayoutInflater.from(context).cloneInContext(context).apply {
            factory2 = object : LayoutInflater.Factory2 {
                override fun onCreateView(
                    parent: View?, name: String, context: Context, attrs: AttributeSet
                ): View? = onCreateView(name, context, attrs)

                override fun onCreateView(name: String, context: Context, attrs: AttributeSet): View? =
                    if (name == "androidx.fragment.app.FragmentContainerView") {
                        FrameLayout(context, attrs)
                    } else {
                        null
                    }
            }
        }

    private fun draw(root: ViewGroup, file: File) {
        val width = root.resources.displayMetrics.widthPixels
        val widthSpec = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY)
        try {
            root.measure(widthSpec, View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        } catch (_: IllegalArgumentException) {
            // DrawerLayout and friends only accept an exact height: use the screen's.
            val screen = root.resources.displayMetrics.heightPixels
            root.measure(widthSpec, View.MeasureSpec.makeMeasureSpec(screen, View.MeasureSpec.EXACTLY))
        }
        val height = root.measuredHeight.coerceIn(1, 3000)
        root.layout(0, 0, width, height)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val background = root.context.obtainStyledAttributes(intArrayOf(android.R.attr.colorBackground))
        canvas.drawColor(background.getColor(0, 0))
        background.recycle()
        root.draw(canvas)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private companion object {
        // R.layout also holds every library layout; only this module's own are checked.
        // Unit tests run from the module directory.
        val appLayouts: Set<String> = File("src/main/res/layout")
            .listFiles { f -> f.extension == "xml" }
            .orEmpty()
            .map { it.nameWithoutExtension }
            .toSet()

        val fragmentHosts: Set<String> = File("src/main/res/layout")
            .listFiles { f -> f.extension == "xml" && "FragmentContainerView" in f.readText() }
            .orEmpty()
            .map { it.nameWithoutExtension }
            .toSet()

        val mergeLayouts: Set<String> = File("src/main/res/layout")
            .listFiles { f -> f.extension == "xml" && "<merge" in f.readText() }
            .orEmpty()
            .map { it.nameWithoutExtension }
            .toSet()
    }
}
