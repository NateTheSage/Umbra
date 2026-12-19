package com.cosmos.unreddit.ui.compose.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.cosmos.unreddit.R
import com.cosmos.unreddit.ui.compose.theme.AppShapes
import com.cosmos.unreddit.ui.compose.theme.AppTypography
import com.cosmos.unreddit.ui.compose.theme.StealthColors

/**
 * The 56dp bar at the top of secondary screens (layout_appbar_privacy_enhancer.xml): an
 * optional raised back button and an all-caps label.
 */
@Composable
fun AppBar(title: String, modifier: Modifier = Modifier, onBack: (() -> Unit)? = null) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(MaterialTheme.colorScheme.surface),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            // The 32dp card sits 16dp from the edge as before; its touch target is 48dp.
            Spacer(Modifier.width(8.dp))
            CardIconButton(
                icon = R.drawable.ic_arrow_back,
                contentDescription = stringResource(R.string.a11y_back),
                onClick = onBack
            )
            Spacer(Modifier.width(8.dp))
        } else {
            Spacer(Modifier.width(16.dp))
        }
        Text(
            text = title.uppercase(),
            style = AppTypography.appBarLabel,
            color = StealthColors.app.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(end = 16.dp)
        )
    }
}

/** CardButton: a small raised card with a primary-colored icon. */
@Composable
fun CardIconButton(
    @DrawableRes icon: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.size(32.dp),
        shape = AppShapes.small,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp,
        shadowElevation = 8.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(icon),
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

/** TextAppearanceCategory: an all-caps, primary-colored section title. */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = AppTypography.category,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
    )
}

/**
 * The app's switch (SwitchStyle): a 40×20dp pill with a round thumb that turns into an
 * accent-to-primary gradient when on. Material 3's larger switch would change the look.
 */
@Composable
fun AppSwitch(checked: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val colors = StealthColors.app
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val position by animateFloatAsState(if (checked) 1f else 0f, label = "thumb")
    Canvas(modifier.size(width = 40.dp, height = 20.dp)) {
        val track = when {
            !enabled -> colors.primaryFaint
            checked -> colors.accentSoft
            else -> colors.switchTrack
        }
        drawRoundRect(track, cornerRadius = CornerRadius(16.dp.toPx()))

        val diameter = size.height
        val travel = (size.width - diameter) * position
        val left = if (rtl) size.width - diameter - travel else travel
        val center = Offset(left + diameter / 2, diameter / 2)
        when {
            !enabled -> drawCircle(colors.primarySoft, diameter / 2, center)
            checked -> drawCircle(
                // GradientDrawable at 45°: from the bottom-left corner to the top-right one.
                Brush.linearGradient(
                    listOf(colors.accent, colors.primaryLight),
                    start = Offset(left, diameter),
                    end = Offset(left + diameter, 0f)
                ),
                diameter / 2,
                center
            )
            else -> drawCircle(colors.primaryLight, diameter / 2, center)
        }
    }
}

/** A label with an [AppSwitch] at the end; the whole row toggles. */
@Composable
fun SwitchRow(
    text: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: TextStyle = AppTypography.preference
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            style = style,
            color = if (enabled) StealthColors.app.text else StealthColors.app.textDisabled,
            modifier = Modifier
                .weight(1f)
                .padding(end = 16.dp)
        )
        AppSwitch(checked = checked, enabled = enabled)
    }
}

private val ButtonPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)
private val TextButtonPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)

/** Widget.App.Button: filled, 4dp corners, raised, all-caps label. 36dp tall, 48dp to touch. */
@Composable
fun AppButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = AppShapes.small,
    containerColor: Color = MaterialTheme.colorScheme.primary
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 36.dp).widthIn(min = 64.dp),
        enabled = enabled,
        shape = shape,
        colors = ButtonDefaults.buttonColors(containerColor = containerColor),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp, pressedElevation = 8.dp),
        contentPadding = ButtonPadding
    ) {
        Text(text.uppercase(), style = AppTypography.button)
    }
}

/** Widget.App.Button.TextButton. */
@Composable
fun AppTextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    TextButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 36.dp).widthIn(min = 64.dp),
        enabled = enabled,
        shape = AppShapes.small,
        contentPadding = TextButtonPadding
    ) {
        Text(text.uppercase(), style = AppTypography.button)
    }
}

/** Widget.App.Button.OutlinedButton: a faint 1dp outline in the light primary color. */
@Composable
fun AppOutlinedButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 36.dp).widthIn(min = 64.dp),
        enabled = enabled,
        shape = AppShapes.small,
        border = BorderStroke(1.dp, StealthColors.app.primaryLight.copy(alpha = 0.12f)),
        contentPadding = ButtonPadding
    ) {
        Text(text.uppercase(), style = AppTypography.button)
    }
}

/** ButtonStyle: the pill-shaped button in the light primary color (Retry, Next...). */
@Composable
fun AppPillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    AppButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = RoundedCornerShape(percent = 50),
        containerColor = StealthColors.app.primaryLight
    )
}
