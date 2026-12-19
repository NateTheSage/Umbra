package com.cosmos.unreddit.ui.compose.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.cosmos.unreddit.ui.compose.theme.AppShapes
import com.cosmos.unreddit.ui.compose.theme.AppTypography
import com.cosmos.unreddit.ui.compose.theme.StealthColors

/** layout_preference_category.xml: a section title with 16dp around it. */
@Composable
fun PreferenceCategory(title: String, modifier: Modifier = Modifier) {
    SectionHeader(
        text = title,
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp)
    )
}

/**
 * layout_preference.xml: a rounded card fading from the surface into the card color,
 * with a title, an optional summary and an optional control at the end.
 *
 * The old card was a fixed 64dp, which cut off long summaries and large text; this one
 * is at least 64dp and grows.
 */
@Composable
private fun PreferenceCard(
    title: String,
    summary: String?,
    enabled: Boolean,
    interactionModifier: Modifier,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    val colors = StealthColors.app
    Row(
        modifier = modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(AppShapes.card)
            .background(Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.surface, colors.card)))
            .then(interactionModifier)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = AppTypography.preference,
                color = if (enabled) colors.text else colors.textDisabled
            )
            if (!summary.isNullOrEmpty()) {
                Text(
                    text = summary,
                    style = AppTypography.body2,
                    color = colors.textSecondary,
                    maxLines = 10
                )
            }
        }
        trailing?.invoke()
    }
}

/** A setting that opens something: a dialog, another screen. */
@Composable
fun PreferenceItem(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true
) {
    PreferenceCard(
        title = title,
        summary = summary,
        enabled = enabled,
        interactionModifier = Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        modifier = modifier
    )
}

/**
 * An on/off setting. [summaryOff], when given, replaces [summary] while the switch is
 * off, as SwitchPreferenceCompat does.
 */
@Composable
fun SwitchPreferenceItem(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    summaryOff: String? = null,
    enabled: Boolean = true
) {
    PreferenceCard(
        title = title,
        summary = if (!checked && summaryOff != null) summaryOff else summary,
        enabled = enabled,
        interactionModifier = Modifier.toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = onCheckedChange
        ),
        modifier = modifier
    ) {
        AppSwitch(checked = checked, enabled = enabled, modifier = Modifier.padding(start = 12.dp))
    }
}
