package com.cosmos.unreddit.ui.common.widget

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.drawable.Drawable
import android.os.Build
import android.provider.Settings
import android.util.AttributeSet
import android.view.View
import androidx.annotation.VisibleForTesting
import androidx.appcompat.widget.AppCompatImageView
import androidx.vectordrawable.graphics.drawable.Animatable2Compat
import androidx.vectordrawable.graphics.drawable.AnimatedVectorDrawableCompat
import com.cosmos.unreddit.R

/**
 * The looping cradle loading animation.
 *
 * It runs only while it is wanted ([start], or [isVisible] set to true) and actually on screen:
 * attached, visible, in a visible window. When the system has animations turned off, it shows a
 * still frame. The loop restarts the animation each time it ends, so without these checks a
 * cradle in a recycled list item, or one with animations off, restarted forever: frames
 * every vsync, which kept the main thread from ever going idle and wasted battery.
 */
class CradleView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : AppCompatImageView(context, attrs, defStyleAttr) {

    var isVisible: Boolean
        get() = visibility == View.VISIBLE
        set(value) {
            wanted = value
            visibility = if (value) View.VISIBLE else View.GONE
            update()
        }

    // Initialized after the superclass constructor, which may already call the overrides below.
    private var wanted = false

    private val cradleDrawable = AnimatedVectorDrawableCompat.create(
        context,
        R.drawable.cradle_anim
    )

    private val callback = object : Animatable2Compat.AnimationCallback() {
        override fun onAnimationEnd(drawable: Drawable?) {
            post { if (shouldAnimate()) cradleDrawable?.start() }
        }
    }

    private var callbackRegistered = false

    // From onWindowVisibilityChanged, which Android calls on attach and when the window is
    // shown or hidden (the app goes to the background, another activity covers it).
    private var windowShown = true

    // Tracked here: isAttachedToWindow is still true during onDetachedFromWindow.
    private var attached = false

    /** Whether the animation is meant to be running now (for tests: the drawable can't say). */
    @VisibleForTesting
    internal var animating = false
        private set

    init {
        setImageDrawable(cradleDrawable)
    }

    fun start() {
        wanted = true
        update()
    }

    fun stop() {
        wanted = false
        update()
    }

    fun reset() {
        cradleDrawable?.setVisible(isVisible, true)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
        update()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        attached = false
        update()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        update()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        windowShown = visibility == View.VISIBLE
        update()
    }

    private fun shouldAnimate(): Boolean =
        wanted && windowShown && attached && isShown && animatorsEnabled()

    private fun update() {
        val drawable = cradleDrawable ?: return
        animating = shouldAnimate()
        if (animating) {
            if (!callbackRegistered) {
                drawable.registerAnimationCallback(callback)
                callbackRegistered = true
            }
            if (!drawable.isRunning) drawable.start()
        } else {
            if (callbackRegistered) {
                drawable.unregisterAnimationCallback(callback)
                callbackRegistered = false
            }
            drawable.stop()
        }
    }

    private fun animatorsEnabled(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ValueAnimator.areAnimatorsEnabled()
        } else {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
        }
}
