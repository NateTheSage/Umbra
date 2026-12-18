package com.cosmos.unreddit.ui.sources

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import com.cosmos.unreddit.R
import com.cosmos.unreddit.databinding.FragmentSourcesBinding
import com.cosmos.unreddit.ui.base.BaseFragment
import com.cosmos.unreddit.util.CrashLogs
import com.cosmos.unreddit.util.extension.applyWindowInsets
import com.cosmos.unreddit.util.extension.launchRepeat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.filterNotNull

/** Settings → Sources & diagnostics. */
@AndroidEntryPoint
class SourcesFragment : BaseFragment() {

    private var _binding: FragmentSourcesBinding? = null
    private val binding get() = _binding!!

    private val sourcesViewModel: SourcesViewModel by viewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSourcesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.appBar.run {
            label.setText(R.string.fragment_sources_label)
            backCard.setOnClickListener { onBackPressed() }
        }
        binding.scroll.applyWindowInsets(left = false, top = false, right = false)

        binding.switchLegacy.setOnCheckedChangeListener { button, checked ->
            if (button.isPressed) sourcesViewModel.setLegacyInAuto(checked)
        }
        binding.switchScraper.setOnCheckedChangeListener { button, checked ->
            if (button.isPressed) sourcesViewModel.setScraperInAuto(checked)
        }
        binding.switchMediaRedlib.setOnCheckedChangeListener { button, checked ->
            if (button.isPressed) sourcesViewModel.setMediaViaRedlib(checked)
        }
        binding.buttonResetIdentity.setOnClickListener { confirmReset() }
        binding.textRotation.setOnClickListener { chooseRotation() }
        binding.buttonClear.setOnClickListener { sourcesViewModel.clearLog() }
        binding.buttonCopy.setOnClickListener { copyReport() }
        binding.buttonCopyCrash.isVisible = CrashLogs.latest(requireContext()) != null
        binding.buttonCopyCrash.setOnClickListener { copyCrashLog() }

        launchRepeat(Lifecycle.State.STARTED) {
            sourcesViewModel.snapshot.filterNotNull().collect { snapshot ->
                binding.textStatus.text = SourcesReport.status(snapshot)
                binding.textLog.text = SourcesReport.log(snapshot)
                binding.switchLegacy.isChecked = snapshot.legacyInAuto
                binding.switchScraper.isChecked = snapshot.scraperInAuto
                binding.switchMediaRedlib.isChecked = snapshot.mediaViaRedlib
                binding.textRotation.text = getString(
                    R.string.sources_identity_rotation,
                    getString(rotationLabel(snapshot.identityRotationDays))
                )
            }
        }
    }

    private fun rotationLabel(days: Int) = when (days) {
        7 -> R.string.sources_identity_rotation_weekly
        30 -> R.string.sources_identity_rotation_monthly
        else -> R.string.sources_identity_rotation_never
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
        copy("Stealth sources report", SourcesReport.full(snapshot))
    }

    private fun copy(label: String, text: String) {
        val clipboard = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        // Android 13+ shows its own confirmation.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(requireContext(), R.string.sources_report_copied, Toast.LENGTH_SHORT).show()
        }
    }

    private fun copyCrashLog() {
        val log = CrashLogs.latest(requireContext())?.readText() ?: return
        copy("Stealth crash log", log)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
