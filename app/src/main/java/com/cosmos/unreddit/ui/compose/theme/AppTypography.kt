package com.cosmos.unreddit.ui.compose.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.cosmos.unreddit.R

/**
 * The text appearances of the View screens, for Compose.
 *
 * Sizes, fonts and letter spacing are copied from the XML `TextAppearance*` styles and
 * the Material Components ones the app pins (Body2, Subtitle1, Button), so a migrated
 * screen reads the same as before. Text that the XML sets in all caps is upper-cased at
 * the call site: Compose has no all-caps style.
 */
object AppTypography {

    val latoLight = FontFamily(Font(R.font.lato_light))

    // Declared at normal weight on purpose: like a TextView with textStyle="bold", asking
    // for bold then synthesizes it on top of the semibold face.
    val latoSemibold = FontFamily(Font(R.font.lato_semibold))

    /** TextAppearanceAppBarLabel (all caps). */
    val appBarLabel = TextStyle(fontFamily = latoLight, fontSize = 20.sp)

    /** TextAppearanceCategory (all caps, colorPrimary). */
    val category = TextStyle(fontFamily = latoSemibold, fontWeight = FontWeight.Bold, fontSize = 20.sp)

    /** TextAppearancePreference. */
    val preference = TextStyle(fontSize = 16.sp)

    /** Material Components Body2: preference summaries and secondary text. */
    val body2 = TextStyle(fontSize = 14.sp, letterSpacing = 0.0178571.em)

    /** Material Components Body1. */
    val body1 = TextStyle(fontSize = 16.sp, letterSpacing = 0.03125.em)

    /** Material Components Subtitle1. */
    val subtitle1 = TextStyle(fontSize = 16.sp, letterSpacing = 0.009375.em)

    /** Material Components Button (all caps). */
    val button = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.0892857.em)

    /** Small notes under a setting (12sp, appColorTextSecondary). */
    val note = TextStyle(fontSize = 12.sp)

    /** Material 3's slots, filled with the app's styles where it has one. */
    val material: Typography = Typography().let { base ->
        base.copy(
            bodyLarge = body1,
            bodyMedium = body2,
            titleMedium = subtitle1,
            labelLarge = button
        )
    }
}

/** Material Components' 4dp corners for small components (M3 uses larger ones). */
object AppShapes {
    val small = RoundedCornerShape(4.dp)
    val card = RoundedCornerShape(15.dp)

    val material = Shapes(
        extraSmall = RoundedCornerShape(4.dp),
        small = small,
        medium = RoundedCornerShape(8.dp)
    )
}
