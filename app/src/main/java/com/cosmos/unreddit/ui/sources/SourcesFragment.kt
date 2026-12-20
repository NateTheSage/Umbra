package com.cosmos.unreddit.ui.sources

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cosmos.unreddit.R
import com.cosmos.unreddit.ui.base.BaseFragment
import com.cosmos.unreddit.ui.compose.composeScreen
import com.cosmos.unreddit.util.CrashLogs
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import dagger.hilt.android.AndroidEntryPoint

/** Settings → Sources & diagnostics. */
@AndroidEntryPoint
class SourcesFragment : BaseFragment() {

    private val sourcesViewModel: SourcesViewModel by viewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = composeScreen {
        val snapshot by sourcesViewModel.snapshot.collectAsStateWithLifecycle()
        val hasCrashLog = remember { CrashLogs.latest(requireContext()) != null }
        SourcesScreen(snapshot = snapshot, hasCrashLog = hasCrashLog, actions = actions)
    }

    // The screen pads for the system bars itself.
    override fun applyInsets(view: View) = Unit

    private val actions = object : SourcesActions {
        override fun onBack() = onBackPressed()
        override fun onBrowserInAutoChange(enabled: Boolean) = sourcesViewModel.setBrowserInAuto(enabled)
        override fun onLegacyInAutoChange(enabled: Boolean) = sourcesViewModel.setLegacyInAuto(enabled)
        override fun onScraperInAutoChange(enabled: Boolean) = sourcesViewModel.setScraperInAuto(enabled)
        override fun onChooseRotation() = chooseRotation()
        override fun onResetIdentity() = confirmReset()
        override fun onCopyReport() = copyReport()
        override fun onCopyCrashLog() = copyCrashLog()
        override fun onClearLog() = sourcesViewModel.clearLog()
    }

    private fun chooseRotation() {
        val choices = listOf(0, 7, 30)
        val current = sourcesViewModel.snapshot.value?.identityRotationDays ?: 0
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.sources_identity_rotation_title)
            .setSingleChoiceItems(
                choices.map { getString(rotationLabel(it)) }.toTypedArray(),
                choices.indexOf(current).coerceAtLeast(0)
            ) { dialog, which ->
                sourcesViewModel.setIdentityRotationDays(choices[which])
                dialog.dismiss()
            }
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
    }

    private fun confirmReset() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.sources_identity_reset)
            .setMessage(R.string.sources_identity_note)
            .setPositiveButton(R.string.sources_identity_reset) { _, _ ->
                sourcesViewModel.resetIdentity()
                Toast.makeText(requireContext(), R.string.sources_identity_reset_done, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
    }

    private fun copyReport() {
        val snapshot = sourcesViewModel.snapshot.value ?: return
        copy("Umbra sources report", SourcesReport.full(snapshot))
    }

    private fun copy(label: String, text: String) {
        val clipboard = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(sensitiveClip(label, text))
        // Android 13+ shows its own confirmation.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(requireContext(), R.string.sources_report_copied, Toast.LENGTH_SHORT).show()
        }
    }

    private fun copyCrashLog() {
        val log = CrashLogs.latest(requireContext())?.readText() ?: return
        copy("Umbra crash log", log)
    }
}

/**
 * Plain-text clip marked sensitive, which keeps it out of the copy preview and keyboards'
 * clipboard history (S-23). The constant is Android 13+; older keyboards that honour the flag
 * read the same key.
 */
internal fun sensitiveClip(label: String, text: String): ClipData =
    ClipData.newPlainText(label, text).apply {
        description.extras = PersistableBundle().apply {
            putBoolean(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ClipDescription.EXTRA_IS_SENSITIVE
                } else {
                    "android.content.extra.IS_SENSITIVE"
                },
                true
            )
        }
    }
