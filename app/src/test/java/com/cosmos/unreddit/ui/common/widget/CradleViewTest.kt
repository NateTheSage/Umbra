package com.cosmos.unreddit.ui.common.widget

import android.animation.ValueAnimator
import android.app.Activity
import android.app.Application
import android.view.View
import android.widget.FrameLayout
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

/** The cradle animates only while wanted and on screen, and never with animations turned off. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [34])
class CradleViewTest {

    private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val container = FrameLayout(activity).also {
        activity.setContentView(it)
        // What the window does once it is shown; Robolectric doesn't.
        it.dispatchWindowVisibilityChanged(View.VISIBLE)
    }

    private val CradleView.running get() = animating

    @After
    fun restoreAnimations() = setDurationScale(1f)

    @Test
    fun animatesOnScreenAndStopsWhenHidden() {
        val cradle = CradleView(activity).also { container.addView(it) }
        cradle.isVisible = true
        assertTrue(cradle.running)

        cradle.isVisible = false
        assertFalse(cradle.running)
    }

    @Test
    fun stopsWhenRemovedWithoutBeingHidden() {
        // A loading footer that RecyclerView drops once loading ends is never set invisible.
        val cradle = CradleView(activity).also { container.addView(it) }
        cradle.isVisible = true
        assertTrue(cradle.running)

        container.removeView(cradle)
        assertFalse(cradle.running)

        container.addView(cradle)
        // Attaching passes on the window's visibility, which is never "visible" under Robolectric.
        container.dispatchWindowVisibilityChanged(View.VISIBLE)
        assertTrue(cradle.running)
    }

    @Test
    fun stopsWhenTheWindowIsHidden() {
        val cradle = CradleView(activity).also { container.addView(it) }
        cradle.isVisible = true
        container.dispatchWindowVisibilityChanged(View.GONE)
        assertFalse(cradle.running)
    }

    @Test
    fun doesNotAnimateOffScreen() {
        val cradle = CradleView(activity)
        cradle.start()
        assertFalse(cradle.running)
    }

    @Test
    fun showsAStillFrameWithAnimationsOff() {
        setDurationScale(0f)
        val cradle = CradleView(activity).also { container.addView(it) }
        cradle.isVisible = true
        assertFalse(cradle.running)
    }

    /** What "Remove animations" (or the animator duration scale set to off) does. */
    private fun setDurationScale(scale: Float) {
        ValueAnimator::class.java.getDeclaredMethod("setDurationScale", Float::class.javaPrimitiveType)
            .apply { isAccessible = true }
            .invoke(null, scale)
    }
}
