package com.cosmos.unreddit.data.model.preferences

import org.junit.Assert.assertEquals
import org.junit.Test

class TextScaleTest {

    @Test
    fun appTextSizeMultipliesTheSystemSize() {
        assertEquals(1.0f, UiPreferences.TextScale.fontScale(1.0f, 100), 0.0001f)
        assertEquals(1.3f, UiPreferences.TextScale.fontScale(1.0f, 130), 0.0001f)
        // Respects a large system font: 1.3 x 1.15.
        assertEquals(1.495f, UiPreferences.TextScale.fontScale(1.3f, 115), 0.0001f)
        // An unknown stored value falls back to the default instead of breaking the layout.
        assertEquals(1.0f, UiPreferences.TextScale.fontScale(1.0f, 900), 0.0001f)
    }
}
