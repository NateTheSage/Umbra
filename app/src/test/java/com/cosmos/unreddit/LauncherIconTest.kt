package com.cosmos.unreddit

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * Draws the adaptive launcher icon the way Android does and checks the generated
 * vectors (branding/make.py) put the plane, corona and disc where the design has them.
 *
 *     ./gradlew testDebugUnitTest --tests '*LauncherIconTest' -PthemeRenderDir=/tmp/x
 *
 * also writes the rendering, to compare with branding/umbra-icon.svg.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34])
class LauncherIconTest {

    private val context = ApplicationProvider.getApplicationContext<Application>()

    /** The full 108-unit canvas, 4 px per unit. */
    private fun render(): Bitmap {
        val icon = ContextCompat.getDrawable(context, R.mipmap.ic_launcher) as AdaptiveIconDrawable
        assertNotNull("themed icon layer", icon.monochrome)
        val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        listOf(icon.background, icon.foreground).forEach {
            it.setBounds(0, 0, SIZE, SIZE)
            it.draw(canvas)
        }
        System.getProperty("themeRenderDir")?.takeIf { it.isNotBlank() }?.let { dir ->
            File(dir).mkdirs()
            FileOutputStream(File(dir, "launcher-icon.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return bitmap
    }

    private fun Bitmap.at(x: Double, y: Double) = getPixel((x * SCALE).toInt(), (y * SCALE).toInt())

    @Test
    fun planeCoronaAndDiscAreWhereTheDesignPutsThem() {
        val icon = render()

        // The left wing, between the tip, the wing tip and the notch: Stealth's paper colour.
        val paper = icon.at(56.0, 41.0)
        assertTrue("paper ${Integer.toHexString(paper)}", Color.red(paper) > 220 && Color.blue(paper) > 240)

        // The corona at the lower left is the purple end of the gradient.
        val corona = icon.at(54 - 29 * 0.7071, 54 + 29 * 0.7071)
        assertTrue("corona ${Integer.toHexString(corona)}", Color.blue(corona) > Color.green(corona) + 60)

        // The disc, clear of the plane and its shadow, is near black.
        val disc = icon.at(60.0, 34.0)
        assertTrue("disc ${Integer.toHexString(disc)}", Color.red(disc) < 20 && Color.blue(disc) < 24)

        // Outside the corona: the icon background.
        val background = icon.at(8.0, 8.0)
        assertTrue("background ${Integer.toHexString(background)}", background == Color.parseColor("#121212"))
    }

    private companion object {
        const val SCALE = 4
        const val SIZE = 108 * SCALE
    }
}
