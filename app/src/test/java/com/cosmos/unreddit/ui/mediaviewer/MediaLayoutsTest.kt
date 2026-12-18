package com.cosmos.unreddit.ui.mediaviewer

import android.app.Application
import android.content.Context
import android.view.LayoutInflater
import android.widget.ImageButton
import androidx.appcompat.view.ContextThemeWrapper
import androidx.media3.ui.DefaultTimeBar
import androidx.test.core.app.ApplicationProvider
import com.cosmos.unreddit.R
import com.cosmos.unreddit.databinding.ItemImageBinding
import com.cosmos.unreddit.databinding.ItemVideoBinding
import com.cosmos.unreddit.thirdparty.touchview.TouchImageView
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The media viewer layouts use the vendored TouchImageView and Media3's PlayerView
 * with a custom controller. A wrong class name or controller id fails here, not at runtime.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class MediaLayoutsTest {

    private val context: Context = ContextThemeWrapper(
        ApplicationProvider.getApplicationContext(),
        R.style.AppTheme
    )

    @Test
    fun imageLayoutUsesVendoredTouchImageView() {
        val binding = ItemImageBinding.inflate(LayoutInflater.from(context))
        assertTrue(binding.image is TouchImageView)
        assertTrue(binding.image.isZoomEnabled)
    }

    @Test
    fun videoLayoutInflatesMedia3ControllerWithCustomButtons() {
        val binding = ItemVideoBinding.inflate(LayoutInflater.from(context))
        val playPause = binding.video.findViewById<ImageButton>(androidx.media3.ui.R.id.exo_play_pause)
        assertNotNull("custom controller should provide exo_play_pause", playPause)
        assertNotNull(binding.video.findViewById<DefaultTimeBar>(androidx.media3.ui.R.id.exo_progress))
    }
}
