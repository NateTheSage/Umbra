package com.cosmos.unreddit.ui.sources

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cosmos.unreddit.R
import com.cosmos.unreddit.ui.compose.AppInsets
import com.cosmos.unreddit.ui.compose.components.AppBar
import com.cosmos.unreddit.ui.compose.components.AppButton
import com.cosmos.unreddit.ui.compose.components.AppOutlinedButton
import com.cosmos.unreddit.ui.compose.components.AppTextButton
import com.cosmos.unreddit.ui.compose.components.SectionHeader
import com.cosmos.unreddit.ui.compose.components.SwitchRow
import com.cosmos.unreddit.ui.compose.theme.AppTypography
import com.cosmos.unreddit.ui.compose.theme.StealthColors

/** What the Sources screen asks its host to do. */
interface SourcesActions {
    fun onBack()
    fun onBrowserInAutoChange(enabled: Boolean) = Unit
    fun onLegacyInAutoChange(enabled: Boolean)
    fun onScraperInAutoChange(enabled: Boolean)
    fun onChooseRotation()
    fun onResetIdentity()
    fun onCopyReport()
    fun onCopyCrashLog()
    fun onClearLog()
}

/**
 * Settings → Sources & diagnostics: routing status, Automatic's extra fallbacks, the
 * device identity, and the request log for bug reports.
 */
@Composable
fun SourcesScreen(
    snapshot: SourcesSnapshot?,
    hasCrashLog: Boolean,
    actions: SourcesActions
) {
    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(AppInsets.safeTopAndSides)
    ) {
        AppBar(title = stringResource(R.string.fragment_sources_label), onBack = actions::onBack)

        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(AppInsets.safeBottom.asPaddingValues())
                .padding(16.dp)
        ) {
            SectionHeader(stringResource(R.string.sources_section_status))
            Spacer(Modifier.height(8.dp))
            SelectionContainer {
                Text(
                    text = snapshot?.let(SourcesReport::status).orEmpty(),
                    style = Monospace.copy(fontSize = 12.sp),
                    color = StealthColors.app.text
                )
            }

            Spacer(Modifier.height(24.dp))
            SectionHeader(stringResource(R.string.sources_section_fallbacks))
            Spacer(Modifier.height(8.dp))
            SwitchRow(
                text = stringResource(R.string.sources_fallback_legacy),
                checked = snapshot?.legacyInAuto ?: false,
                enabled = snapshot != null,
                onCheckedChange = actions::onLegacyInAutoChange
            )
            SwitchRow(
                text = stringResource(R.string.sources_fallback_scraper),
                checked = snapshot?.scraperInAuto ?: false,
                enabled = snapshot != null,
                onCheckedChange = actions::onScraperInAutoChange
            )
            Note(stringResource(R.string.sources_fallbacks_note), Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(12.dp))
            SwitchRow(
                text = stringResource(R.string.sources_fallback_browser),
                checked = snapshot?.browserInAuto ?: false,
                enabled = snapshot != null,
                onCheckedChange = actions::onBrowserInAutoChange
            )
            Note(stringResource(R.string.sources_fallback_browser_note), Modifier.padding(top = 4.dp))

            Spacer(Modifier.height(24.dp))
            SectionHeader(stringResource(R.string.sources_section_identity))
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.sources_identity_note),
                style = AppTypography.preference,
                color = StealthColors.app.text
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(
                    R.string.sources_identity_rotation,
                    stringResource(rotationLabel(snapshot?.identityRotationDays ?: 0))
                ),
                style = AppTypography.preference,
                color = StealthColors.app.text,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClick = actions::onChooseRotation)
                    .padding(vertical = 12.dp)
            )
            AppOutlinedButton(
                text = stringResource(R.string.sources_identity_reset),
                onClick = actions::onResetIdentity
            )

            Spacer(Modifier.height(24.dp))
            SectionHeader(stringResource(R.string.sources_section_log))
            Note(stringResource(R.string.sources_log_note), Modifier.padding(top = 4.dp))
            Row(
                modifier = Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppButton(
                    text = stringResource(R.string.sources_copy_report),
                    onClick = actions::onCopyReport,
                    enabled = snapshot != null
                )
                if (hasCrashLog) {
                    AppTextButton(
                        text = stringResource(R.string.sources_copy_crash),
                        onClick = actions::onCopyCrashLog
                    )
                }
                AppTextButton(
                    text = stringResource(R.string.sources_clear_log),
                    onClick = actions::onClearLog
                )
            }
            SelectionContainer(
                Modifier
                    .padding(top = 8.dp)
                    .horizontalScroll(rememberScrollState())
            ) {
                Text(
                    text = snapshot?.let(SourcesReport::log).orEmpty(),
                    style = Monospace.copy(fontSize = 11.sp),
                    color = StealthColors.app.text,
                    softWrap = false
                )
            }
        }
    }
}

private val Monospace = TextStyle(fontFamily = FontFamily.Monospace)

@Composable
private fun Note(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = AppTypography.note,
        color = StealthColors.app.textSecondary,
        modifier = modifier
    )
}

internal fun rotationLabel(days: Int) = when (days) {
    7 -> R.string.sources_identity_rotation_weekly
    30 -> R.string.sources_identity_rotation_monthly
    else -> R.string.sources_identity_rotation_never
}
