package com.cosmos.unreddit.ui.preferences

import android.content.ActivityNotFoundException
import android.content.DialogInterface
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.addCallback
import androidx.annotation.StringRes
import androidx.core.view.children
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.SwitchPreferenceCompat
import androidx.recyclerview.widget.RecyclerView
import coil3.SingletonImageLoader
import com.cosmos.unreddit.R
import com.cosmos.unreddit.data.model.preferences.ContentPreferences.PreferencesKeys
import com.cosmos.unreddit.data.model.preferences.DataPreferences
import com.cosmos.unreddit.data.model.preferences.DataPreferences.RedditSource
import com.cosmos.unreddit.data.model.preferences.UiPreferences
import com.cosmos.unreddit.data.remote.ProxyConfig
import com.cosmos.unreddit.data.remote.api.redlib.RedlibInstances
import com.cosmos.unreddit.databinding.DialogRedlibInstancesBinding
import com.cosmos.unreddit.databinding.LayoutPreferenceListBinding
import com.cosmos.unreddit.ui.policydisclaimer.PolicyDisclaimerDialogFragment
import com.cosmos.unreddit.util.DynamicTheme
import com.cosmos.unreddit.util.ExoPlayerHelper
import com.cosmos.unreddit.util.extension.applyWindowInsets
import com.cosmos.unreddit.util.extension.getNavOptions
import com.cosmos.unreddit.util.extension.latest
import com.cosmos.unreddit.util.extension.launchRepeat
import com.cosmos.unreddit.util.extension.unredditApplication
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class PreferencesFragment : PreferenceFragmentCompat() {

    private var _binding: LayoutPreferenceListBinding? = null
    private val binding get() = _binding!!

    private val viewModel: PreferencesViewModel by activityViewModels()

    private var nightModePreference: Preference? = null
    private var leftHandedModePreference: SwitchPreferenceCompat? = null
    private var showNsfwPreference: SwitchPreferenceCompat? = null
    private var showNsfwPreviewPreference: SwitchPreferenceCompat? = null
    private var showSpoilerPreviewPreference: SwitchPreferenceCompat? = null
    private var backupPreference: Preference? = null
    private var sourcePreference: Preference? = null
    private var redlibPreference: Preference? = null
    private var proxyPreference: Preference? = null
    private var textScalePreference: Preference? = null
    private var secureScreenPreference: SwitchPreferenceCompat? = null
    private var dynamicColorPreference: SwitchPreferenceCompat? = null
    private var rememberReadPreference: SwitchPreferenceCompat? = null
    private var redlibInAutoPreference: SwitchPreferenceCompat? = null
    private var imagesViaRedlibPreference: SwitchPreferenceCompat? = null
    private var videosViaRedlibPreference: SwitchPreferenceCompat? = null
    private var privacyEnhancerPreference: Preference? = null
    private var aboutPreference: Preference? = null
    private var policyDisclaimerPreference: Preference? = null

    private val navOptions: NavOptions by lazy { getNavOptions() }

    private lateinit var onBackPressedCallback: OnBackPressedCallback

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onBackPressedCallback = requireActivity().onBackPressedDispatcher.addCallback(this) {
            findNavController().navigateUp()
        }
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.preferences, rootKey)
        initPreferences()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        view.applyWindowInsets(bottom = false)

        _binding = LayoutPreferenceListBinding.bind(view)

        // Retrieve the preference list to configure the RecyclerView
        val list = binding.listContainer.children.find { it is RecyclerView } as RecyclerView?
        list?.apply {
            applyWindowInsets(left = false, top = false, right = false)
            isVerticalScrollBarEnabled = false
            clipToPadding = false
        }

        bindViewModel()
    }

    private fun initPreferences() {
        nightModePreference = findPreference<Preference>(
            UiPreferences.PreferencesKeys.NIGHT_MODE.name
        )?.apply {
            setOnPreferenceClickListener {
                viewModel.nightMode.latest?.let { mode ->
                    UiPreferences.NightMode.asIndex(mode)?.let { index ->
                        showNightModeDialog(index)
                    }
                }
                true
            }
        }

        leftHandedModePreference = findPreference<SwitchPreferenceCompat>(
            UiPreferences.PreferencesKeys.LEFT_HANDED_MODE.name
        )?.apply {
            setOnPreferenceChangeListener { _, newValue ->
                viewModel.setLeftHandedMode(newValue as Boolean)
                true
            }
        }

        showNsfwPreference = findPreference<SwitchPreferenceCompat>(
            PreferencesKeys.SHOW_NSFW.name
        )?.apply {
            setOnPreferenceChangeListener { _, newValue ->
                viewModel.setShowNsfw(newValue as Boolean)
                true
            }
        }

        showNsfwPreviewPreference = findPreference<SwitchPreferenceCompat>(
            PreferencesKeys.SHOW_NSFW_PREVIEW.name
        )?.apply {
            setOnPreferenceChangeListener { _, newValue ->
                viewModel.setShowNsfwPreview(newValue as Boolean)
                true
            }
        }

        showSpoilerPreviewPreference = findPreference<SwitchPreferenceCompat>(
            PreferencesKeys.SHOW_SPOILER_PREVIEW.name
        )?.apply {
            setOnPreferenceChangeListener { _, newValue ->
                viewModel.setShowSpoilerPreview(newValue as Boolean)
                true
            }
        }

        backupPreference = findPreference<Preference>("backup")?.apply {
            setOnPreferenceClickListener {
                openBackup()
                true
            }
        }

        sourcePreference = findPreference<Preference?>(
            DataPreferences.PreferencesKeys.REDDIT_SOURCE.name
        )?.apply {
            setOnPreferenceClickListener {
                viewModel.redditSource.latest?.let { source ->
                    showRedditSourceDialog(RedditSource.fromValue(source))
                }
                true
            }
        }

        redlibPreference = findPreference<Preference?>(
            DataPreferences.PreferencesKeys.REDLIB_INSTANCES.name
        )?.apply {
            setOnPreferenceClickListener {
                showRedlibInstancesDialog()
                true
            }
        }

        redlibInAutoPreference = findPreference<SwitchPreferenceCompat>(
            DataPreferences.PreferencesKeys.REDLIB_IN_AUTO.name
        )?.apply {
            setOnPreferenceChangeListener { _, newValue ->
                viewModel.setRedlibInAuto(newValue as Boolean)
                true
            }
        }

        imagesViaRedlibPreference = findPreference<SwitchPreferenceCompat>(
            DataPreferences.PreferencesKeys.IMAGES_VIA_REDLIB.name
        )?.apply {
            setOnPreferenceChangeListener { _, newValue ->
                viewModel.setImagesViaRedlib(newValue as Boolean)
                true
            }
        }

        videosViaRedlibPreference = findPreference<SwitchPreferenceCompat>(
            DataPreferences.PreferencesKeys.VIDEOS_VIA_REDLIB.name
        )?.apply {
            setOnPreferenceChangeListener { _, newValue ->
                viewModel.setVideosViaRedlib(newValue as Boolean)
                true
            }
        }

        textScalePreference = findPreference<Preference>(UiPreferences.PreferencesKeys.TEXT_SCALE.name)?.apply {
            setOnPreferenceClickListener {
                showTextScaleDialog()
                true
            }
        }

        dynamicColorPreference = findPreference<SwitchPreferenceCompat>(
            UiPreferences.PreferencesKeys.DYNAMIC_COLOR.name
        )?.apply {
            // Wallpaper colors need Android 12; older devices don't see the option.
            isVisible = DynamicTheme.isAvailable
            setOnPreferenceChangeListener { _, newValue ->
                val enabled = newValue as Boolean
                viewModel.setDynamicColor(enabled) {
                    unredditApplication?.dynamicColor = enabled
                    activity?.recreate()
                }
                true
            }
        }

        secureScreenPreference = findPreference<SwitchPreferenceCompat>(
            UiPreferences.PreferencesKeys.SECURE_SCREEN.name
        )?.apply {
            setOnPreferenceChangeListener { _, newValue ->
                val enabled = newValue as Boolean
                viewModel.setSecureScreen(enabled) {
                    unredditApplication?.secureScreen = enabled
                    activity?.recreate()
                }
                true
            }
        }

        rememberReadPreference = findPreference<SwitchPreferenceCompat>(
            UiPreferences.PreferencesKeys.REMEMBER_READ.name
        )?.apply {
            setOnPreferenceChangeListener { _, newValue ->
                viewModel.setRememberRead(newValue as Boolean)
                true
            }
        }

        findPreference<Preference>("clear_data")?.setOnPreferenceClickListener {
            confirmClearData()
            true
        }

        findPreference<Preference>("open_links")?.setOnPreferenceClickListener {
            openLinkSettings()
            true
        }

        proxyPreference = findPreference<Preference>("proxy")?.apply {
            setOnPreferenceClickListener {
                showProxyDialog()
                true
            }
        }

        findPreference<Preference>("sources_status")?.setOnPreferenceClickListener {
            findNavController().navigate(PreferencesFragmentDirections.openSources(), navOptions)
            true
        }

        privacyEnhancerPreference = findPreference<Preference?>(
            DataPreferences.PreferencesKeys.PRIVACY_ENHANCER.name
        )?.apply {
            setOnPreferenceClickListener {
                openPrivacyEnhancer()
                true
            }
        }

        aboutPreference = findPreference<Preference>("about")?.apply {
            setOnPreferenceClickListener {
                openAbout()
                true
            }
        }

        policyDisclaimerPreference = findPreference<Preference>("policy_disclaimer")?.apply {
            setOnPreferenceClickListener {
                showPolicyDisclaimer()
                true
            }
        }
    }

    private fun bindViewModel() {
        launchRepeat(Lifecycle.State.STARTED) {
            launch {
                viewModel.nightMode.collect {
                    UiPreferences.NightMode.asIndex(it)?.let { index ->
                        val nightModeArray =
                            resources.getStringArray(R.array.pref_night_mode_labels)
                        nightModePreference?.summary = nightModeArray.getOrNull(index)
                    }
                }
            }

            launch {
                viewModel.leftHandedMode.collect { leftHandedMode ->
                    leftHandedModePreference?.isChecked = leftHandedMode
                }
            }

            launch {
                viewModel.showNsfw.collect { showNsfw ->
                    showNsfwPreference?.isChecked = showNsfw
                    showNsfwPreviewPreference?.isEnabled = showNsfw
                }
            }

            launch {
                viewModel.showNsfwPreview.collect { showNsfwPreview ->
                    showNsfwPreviewPreference?.isChecked = showNsfwPreview
                }
            }

            launch {
                viewModel.showSpoilerPreview.collect { showSpoilerPreview ->
                    showSpoilerPreviewPreference?.isChecked = showSpoilerPreview
                }
            }

            launch {
                viewModel.redditSource.collect { value ->
                    sourcePreference?.summary = getString(RedditSource.fromValue(value).label)
                }
            }

            launch {
                viewModel.textScale.collect { percent ->
                    textScalePreference?.summary = getString(textScaleLabel(percent))
                }
            }

            launch {
                viewModel.secureScreen.collect { secureScreenPreference?.isChecked = it }
            }

            launch {
                viewModel.dynamicColor.collect { dynamicColorPreference?.isChecked = it }
            }

            launch {
                viewModel.rememberRead.collect { rememberReadPreference?.isChecked = it }
            }

            launch {
                viewModel.proxy.collect { stored ->
                    val config = ProxyConfig.parse(stored)
                    proxyPreference?.summary = when {
                        config.type == ProxyConfig.Type.NONE -> getString(R.string.preference_proxy_none)
                        config == ProxyConfig.ORBOT -> getString(R.string.preference_proxy_orbot)
                        else -> "${proxyLabel(config.type)}: ${config.host}:${config.port}"
                    }
                }
            }

            launch {
                viewModel.redlibInstances.collect { stored ->
                    val instances = RedlibInstances.parseList(stored)
                    redlibPreference?.summary = if (instances.isEmpty()) {
                        getString(R.string.preference_redlib_instances_none)
                    } else {
                        instances.joinToString(", ") { it.host }
                    }
                    // The switches only mean something once there is an instance to use.
                    listOf(redlibInAutoPreference, imagesViaRedlibPreference, videosViaRedlibPreference)
                        .forEach { preference ->
                            preference?.isEnabled = instances.isNotEmpty()
                            preference?.summaryOff = if (instances.isEmpty()) {
                                getString(R.string.preference_redlib_needs_instance)
                            } else {
                                null
                            }
                        }
                }
            }

            launch {
                viewModel.redlibInAuto.collect { redlibInAutoPreference?.isChecked = it }
            }

            launch {
                viewModel.imagesViaRedlib.collect { imagesViaRedlibPreference?.isChecked = it }
            }

            launch {
                viewModel.videosViaRedlib.collect { videosViaRedlibPreference?.isChecked = it }
            }

            launch {
                viewModel.privacyEnhancerEnabled.collect { enabled ->
                    privacyEnhancerPreference?.summary = if (enabled) {
                        getString(R.string.preference_privacy_enhancer_enabled)
                    } else {
                        getString(R.string.preference_privacy_enhancer_disabled)
                    }
                }
            }
        }
    }

    private fun showNightModeDialog(checkedItem: Int) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.dialog_night_mode_title)
            .setSingleChoiceItems(R.array.pref_night_mode_labels, checkedItem) { dialog, which ->
                UiPreferences.NightMode.asMode(which)?.let { mode ->
                    updateNightMode(mode)
                    dialog.dismiss()
                }
            }
            .show()
    }

    private fun updateNightMode(mode: Int) {
        unredditApplication?.appTheme = mode
        activity?.recreate() // Recreate activity to force the change between dark and amoled
        viewModel.setNightMode(mode)
    }

    private fun showRedditSourceDialog(current: RedditSource) {
        val sources = RedditSource.SELECTABLE
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.dialog_reddit_source_title)
            .setSingleChoiceItems(
                sources.map { getString(it.label) }.toTypedArray(),
                sources.indexOf(current)
            ) { dialog, which ->
                val source = sources[which]
                dialog.dismiss()
                when (source) {
                    RedditSource.REDDIT_SCRAP -> showRedditSourceDisclaimer(
                        R.string.dialog_reddit_source_scrap_disclaimer_body,
                        source
                    )
                    RedditSource.REDDIT -> showRedditSourceDisclaimer(
                        R.string.dialog_reddit_source_legacy_disclaimer_body,
                        source
                    )
                    RedditSource.REDLIB -> {
                        val stored = viewModel.redlibInstances.latest.orEmpty()
                        if (RedlibInstances.parseList(stored).isEmpty()) {
                            // Nothing to use yet: ask for an instance, then switch.
                            showRedlibInstancesDialog { updateRedditSource(source.value) }
                        } else {
                            updateRedditSource(source.value)
                        }
                    }
                    else -> updateRedditSource(source.value)
                }
            }
            .setNeutralButton(R.string.dialog_cancel) { dialog, _ -> dialog.dismiss() }
            .show()
    }

    @get:StringRes
    private val RedditSource.label: Int
        get() = when (this) {
            RedditSource.AUTO -> R.string.preference_reddit_source_auto
            RedditSource.REDDIT_APP -> R.string.preference_reddit_source_app
            RedditSource.REDLIB -> R.string.preference_reddit_source_redlib
            RedditSource.REDDIT -> R.string.preference_reddit_source_reddit
            RedditSource.REDDIT_SCRAP -> R.string.preference_reddit_source_reddit_scrap
        }

    private fun textScaleLabel(percent: Int) = when (percent) {
        90 -> R.string.preference_text_scale_90
        115 -> R.string.preference_text_scale_115
        130 -> R.string.preference_text_scale_130
        else -> R.string.preference_text_scale_100
    }

    private fun showTextScaleDialog() {
        val choices = UiPreferences.TextScale.CHOICES
        val current = viewModel.textScale.latest ?: UiPreferences.TextScale.DEFAULT
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.preference_text_scale)
            .setSingleChoiceItems(
                choices.map { getString(textScaleLabel(it)) }.toTypedArray(),
                choices.indexOf(current).coerceAtLeast(0)
            ) { dialog, which ->
                dialog.dismiss()
                val percent = choices[which]
                if (percent != current) {
                    viewModel.setTextScale(percent) {
                        unredditApplication?.textScalePercent = percent
                        activity?.recreate()
                    }
                }
            }
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
    }

    /** Forgets read posts and empties the image and video caches, after confirmation. */
    private fun confirmClearData() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.preference_clear_data)
            .setMessage(R.string.dialog_clear_data_message)
            .setPositiveButton(R.string.dialog_clear_data_confirm) { _, _ ->
                val context = requireContext().applicationContext
                SingletonImageLoader.get(context).run {
                    memoryCache?.clear()
                    diskCache?.clear()
                }
                ExoPlayerHelper.clearSharedCache(context)
                viewModel.clearHistory {
                    Toast.makeText(context, R.string.toast_clear_data_done, Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
    }

    /**
     * Android 12+ only lets an app open web links by default when the user allows it
     * (the app doesn't claim them with autoVerify). Older versions have the app details page.
     */
    private fun openLinkSettings() {
        val packageUri = Uri.parse("package:${requireContext().packageName}")
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, packageUri)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
        }
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri))
        }
    }

    private fun proxyLabel(type: ProxyConfig.Type) = getString(
        when (type) {
            ProxyConfig.Type.HTTP -> R.string.preference_proxy_http
            else -> R.string.preference_proxy_socks
        }
    )

    private fun showProxyDialog() {
        val current = ProxyConfig.parse(viewModel.proxy.latest.orEmpty())
        val options = listOf(
            R.string.preference_proxy_none,
            R.string.preference_proxy_orbot,
            R.string.preference_proxy_socks,
            R.string.preference_proxy_http
        )
        val checked = when {
            current.type == ProxyConfig.Type.NONE -> 0
            current == ProxyConfig.ORBOT -> 1
            current.type == ProxyConfig.Type.SOCKS -> 2
            else -> 3
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.dialog_proxy_title)
            .setSingleChoiceItems(options.map { getString(it) }.toTypedArray(), checked) { dialog, which ->
                dialog.dismiss()
                when (which) {
                    0 -> viewModel.setProxy(ProxyConfig.NONE.format())
                    1 -> if (isOrbotInstalled()) {
                        viewModel.setProxy(ProxyConfig.ORBOT.format())
                        showProxyNote()
                    } else {
                        MaterialAlertDialogBuilder(requireContext())
                            .setTitle(R.string.preference_proxy_orbot)
                            .setMessage(R.string.dialog_proxy_orbot_missing)
                            .setPositiveButton(R.string.ok, null)
                            .show()
                    }
                    2 -> showProxyAddressDialog(ProxyConfig.Type.SOCKS, current)
                    3 -> showProxyAddressDialog(ProxyConfig.Type.HTTP, current)
                }
            }
            .setNeutralButton(R.string.dialog_cancel, null)
            .show()
    }

    private fun showProxyNote() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.dialog_proxy_title)
            .setMessage(R.string.dialog_proxy_note)
            .setPositiveButton(R.string.ok, null)
            .show()
    }

    private fun showProxyAddressDialog(type: ProxyConfig.Type, current: ProxyConfig) {
        val input = TextInputLayout(requireContext()).apply {
            hint = getString(R.string.dialog_proxy_address_hint)
            setPadding(48, 16, 48, 0)
            addView(TextInputEditText(context).apply {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
                if (current.type == type) setText("${current.host}:${current.port}")
            })
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(proxyLabel(type))
            .setView(input)
            .setPositiveButton(R.string.save, null)
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
            .apply {
                getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                    val text = input.editText?.text?.toString().orEmpty().trim()
                    val host = text.substringBeforeLast(':')
                    val port = text.substringAfterLast(':', "").toIntOrNull() ?: -1
                    val config = ProxyConfig.of(type, host, port)
                    if (config == null) {
                        input.error = getString(R.string.dialog_proxy_address_invalid)
                    } else {
                        viewModel.setProxy(config.format())
                        dismiss()
                        showProxyNote()
                    }
                }
            }
    }

    private fun isOrbotInstalled(): Boolean = try {
        requireContext().packageManager.getPackageInfo(ORBOT_PACKAGE, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    /** Edits the Redlib instance list; [onSaved] runs if at least one instance was saved. */
    private fun showRedlibInstancesDialog(onSaved: (() -> Unit)? = null) {
        val binding = DialogRedlibInstancesBinding.inflate(layoutInflater)
        val current = RedlibInstances.parseList(viewModel.redlibInstances.latest.orEmpty())
        binding.editInstances.setText(RedlibInstances.formatList(current))

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.dialog_redlib_instances_title)
            .setView(binding.root)
            .setPositiveButton(R.string.save, null)
            .setNeutralButton(R.string.dialog_redlib_instances_public, null)
            .setNegativeButton(R.string.dialog_cancel) { dialog, _ -> dialog.dismiss() }
            .show()
            .apply {
                getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener {
                    showPublicRedlibInstances { url ->
                        val text = binding.editInstances.text?.toString().orEmpty().trimEnd()
                        binding.editInstances.setText(if (text.isEmpty()) url else "$text\n$url")
                    }
                }
                getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                    val lines = binding.editInstances.text?.toString().orEmpty()
                        .lines().map { it.trim() }.filter { it.isNotEmpty() }
                    val invalid = lines.firstOrNull { RedlibInstances.normalize(it) == null }
                    if (invalid != null) {
                        binding.inputInstances.error =
                            getString(R.string.dialog_redlib_instances_invalid, invalid)
                        return@setOnClickListener
                    }
                    val instances = lines.mapNotNull { RedlibInstances.normalize(it) }.distinct()
                    viewModel.setRedlibInstances(RedlibInstances.formatList(instances))
                    if (instances.isNotEmpty()) onSaved?.invoke()
                    dismiss()
                }
            }
    }

    private fun showPublicRedlibInstances(onPicked: (String) -> Unit) {
        val instances = try {
            requireContext().assets.open(RedlibInstances.ASSET).use(RedlibInstances::parseBundled)
        } catch (e: java.io.IOException) {
            emptyList()
        }
        val labels = instances.map { instance ->
            listOfNotNull(
                instance.url.removePrefix("https://"),
                instance.country,
                instance.version
            ).joinToString(" · ")
        }.toTypedArray()

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.dialog_redlib_public_title)
            .setItems(labels) { dialog, which ->
                onPicked(instances[which].url)
                dialog.dismiss()
            }
            .setNegativeButton(R.string.dialog_cancel) { dialog, _ -> dialog.dismiss() }
            .show()
    }

    private fun showRedditSourceDisclaimer(
        @StringRes message: Int,
        source: RedditSource
    ) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.dialog_reddit_source_disclaimer_title)
            .setMessage(message)
            .setPositiveButton(R.string.ok) { _, _ ->
                // Ignore
            }
            .setNeutralButton(R.string.dialog_cancel) { dialog, _ ->
                dialog.dismiss()
            }
            .setCancelable(false)
            .show()
            .apply {
                getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                    updateRedditSource(source.value)
                    dismiss()
                }
            }
    }

    private fun updateRedditSource(source: Int) {
        viewModel.setRedditSource(source)
    }

    private fun openBackup() {
        findNavController().navigate(PreferencesFragmentDirections.openBackup(), navOptions)
    }

    private fun openAbout() {
        findNavController().navigate(PreferencesFragmentDirections.openAbout(), navOptions)
    }

    private fun showPolicyDisclaimer() {
        PolicyDisclaimerDialogFragment.show(parentFragmentManager)
    }

    private fun openPrivacyEnhancer() {
        findNavController().navigate(
            PreferencesFragmentDirections.openPrivacyEnhancer(),
            navOptions
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ORBOT_PACKAGE = "org.torproject.android"

        const val TAG = "PreferencesFragment"
    }
}
