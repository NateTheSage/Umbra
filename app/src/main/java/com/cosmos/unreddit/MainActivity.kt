package com.cosmos.unreddit

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.updateLayoutParams
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import com.cosmos.unreddit.MainActivity.BottomNavigationState.LEFT_HANDED
import com.cosmos.unreddit.MainActivity.BottomNavigationState.NOT_INITIALIZED
import com.cosmos.unreddit.MainActivity.BottomNavigationState.RIGHT_HANDED
import com.cosmos.unreddit.data.model.preferences.UiPreferences
import com.cosmos.unreddit.data.remote.api.reddit.source.SourceDiagnostics
import com.cosmos.unreddit.databinding.ActivityMainBinding
import com.cosmos.unreddit.di.NetworkModule
import com.cosmos.unreddit.ui.policydisclaimer.PolicyDisclaimerDialogFragment
import com.cosmos.unreddit.ui.postlist.PostListFragment
import com.cosmos.unreddit.ui.sources.FallbackNotice
import com.cosmos.unreddit.util.Browsers
import com.cosmos.unreddit.util.DynamicTheme
import com.cosmos.unreddit.util.HideBottomViewBehavior
import com.cosmos.unreddit.util.IncomingLinks
import com.cosmos.unreddit.util.extension.clearWindowInsetsListener
import com.cosmos.unreddit.util.extension.currentNavigationFragment
import com.cosmos.unreddit.util.extension.isPast
import com.cosmos.unreddit.util.extension.launchRepeat
import com.cosmos.unreddit.util.extension.safeInsets
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.shape.CornerFamily
import com.google.android.material.shape.MaterialShapeDrawable
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.Calendar
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity(), NavController.OnDestinationChangedListener {

    private lateinit var binding: ActivityMainBinding

    private val viewModel: UiViewModel by viewModels()

    private lateinit var navController: NavController

    @Inject
    @NetworkModule.GenericOkHttp
    lateinit var okHttpClient: OkHttpClient

    @Inject
    lateinit var sourceDiagnostics: SourceDiagnostics

    private val fallbackNotice = FallbackNotice()

    private var bottomNavigationState: BottomNavigationState = NOT_INITIALIZED

    private var policyDisclaimerSnackbar: Snackbar? = null

    /** Applies the app's text size on top of Android's own font size. */
    override fun attachBaseContext(newBase: Context) {
        val percent = (newBase.applicationContext as? UnredditApplication)?.textScalePercent
            ?: UiPreferences.TextScale.DEFAULT
        if (percent == UiPreferences.TextScale.DEFAULT) {
            super.attachBaseContext(newBase)
            return
        }
        val configuration = Configuration(newBase.resources.configuration).apply {
            fontScale = UiPreferences.TextScale.fontScale(fontScale, percent)
        }
        super.attachBaseContext(newBase.createConfigurationContext(configuration))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Falls back to the default theme under a test application.
        setTheme((application as? UnredditApplication)?.appTheme ?: R.style.AppTheme)
        DynamicTheme.apply(
            theme,
            enabled = (application as? UnredditApplication)?.dynamicColor == true,
            amoled = (application as? UnredditApplication)?.appTheme == R.style.AmoledAppTheme
        )
        super.onCreate(savedInstanceState)
        applySecureScreen()

        WindowCompat.setDecorFitsSystemWindows(window, false)

        // Before the layout: the navigation host reads the intent's link while it's created.
        val pendingLink = if (savedInstanceState == null) prepareIncomingLink() else null

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        initNavigation()
        pendingLink?.let(::handleIncomingLink)

        launchRepeat(Lifecycle.State.STARTED) {
            launch {
                viewModel.navigationVisibility
                    // Drop the first item to let initBottomNavigationView manage the visibility
                    .drop(1)
                    .collect(this@MainActivity::showNavigation)
            }

            launch {
                viewModel.leftHandedMode.collect { leftHandedMode ->
                    when (bottomNavigationState) {
                        NOT_INITIALIZED -> initBottomNavigationView(leftHandedMode)
                        RIGHT_HANDED -> if (leftHandedMode) initBottomNavigationView(true)
                        LEFT_HANDED -> if (!leftHandedMode) initBottomNavigationView(false)
                    }
                }
            }

            launch {
                sourceDiagnostics.fallbacks.collect { fallback ->
                    fallbackNotice.next(fallback)?.let(::showFallbackNotice)
                }
            }

            launch {
                viewModel.policyDisclaimerShown.collect { shown ->
                    if (!shown && POLICY_DISCLAIMER_DATE.isPast) {
                        // Don't show the snackbar right away
                        delay(POLICY_DISCLAIMER_DELAY)
                        showPolicyDisclaimerSnackbar()
                    }
                }
            }
        }
    }

    /**
     * Rewrites a Reddit link opened or shared from another app into the form the
     * navigation graph's deep links match, so it opens on the right screen. Returns what
     * still has to be done after the layout exists (resolve a share link, or open a page
     * the app doesn't show in the browser).
     */
    private fun prepareIncomingLink(): IncomingLinks.Result? {
        val incoming = intent ?: return null
        val link = when (incoming.action) {
            Intent.ACTION_VIEW -> incoming.dataString
            Intent.ACTION_SEND -> incoming.getStringExtra(Intent.EXTRA_TEXT)?.let(IncomingLinks::fromSharedText)
            else -> null
        }
        if (link == null) {
            // This activity is exported. The navigation host reads Navigation's own deep-link
            // extras from the starting intent, which would let any app open any screen with
            // arguments of its choosing. The app never sends itself those, so they are dropped.
            // An extras bundle that can't be read at all (a bad Parcelable) means a clean start.
            runCatching {
                incoming.extras?.keySet()
                    ?.filter { it.startsWith(NAVIGATION_EXTRA_PREFIX) }
                    ?.forEach(incoming::removeExtra)
            }.onFailure {
                intent = Intent(this, MainActivity::class.java).setAction(Intent.ACTION_MAIN)
            }
            return null
        }

        val result = IncomingLinks.classify(link)
        intent = if (result is IncomingLinks.Result.Open) {
            Intent(Intent.ACTION_VIEW, Uri.parse(result.url))
        } else {
            // Start on the home screen; the link is handled once the layout exists.
            Intent(this, MainActivity::class.java).setAction(Intent.ACTION_MAIN)
        }
        return result.takeUnless { it is IncomingLinks.Result.Open }
    }

    private fun handleIncomingLink(result: IncomingLinks.Result) {
        when (result) {
            is IncomingLinks.Result.Open -> openInApp(result.url)
            is IncomingLinks.Result.Browser -> openInBrowser(result.url)
            is IncomingLinks.Result.Resolve -> lifecycleScope.launch {
                val target = resolveShareLink(result.url)
                if (target != null) openInApp(target) else openInBrowser(result.url)
            }
        }
    }

    private fun openInApp(url: String) {
        try {
            navController.navigate(Uri.parse(url))
        } catch (e: IllegalArgumentException) {
            openInBrowser(url)
        }
    }

    private fun openInBrowser(url: String) {
        if (!Browsers.open(this, url)) {
            Toast.makeText(this, R.string.toast_link_cannot_open, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Asks Reddit where a short share link leads (it answers with a redirect) through the
     * app's own client, so the user's proxy applies.
     */
    private suspend fun resolveShareLink(url: String): String? = withContext(Dispatchers.IO) {
        try {
            okHttpClient.newBuilder().followRedirects(false).followSslRedirects(false).build()
                .newCall(Request.Builder().url(url).head().build())
                .execute()
                .use { response ->
                    if (response.isRedirect) IncomingLinks.fromRedirect(response.header("Location"), url) else null
                }
        } catch (e: IOException) {
            null
        }
    }

    private fun initNavigation() {
        val navHostFragment = supportFragmentManager.findFragmentById(R.id.fragment_container)
                as NavHostFragment
        navController = navHostFragment.navController.apply {
            addOnDestinationChangedListener(this@MainActivity)
        }

        binding.bottomNavigation.run {
            setupWithNavController(navController)
            setOnItemReselectedListener {
                when (it.itemId) {
                    R.id.home -> (currentNavigationFragment as? PostListFragment)?.scrollToTop()
                    else -> {
                        // Ignore
                    }
                }
            }
        }
    }

    private fun initBottomNavigationView(leftHandedMode: Boolean) {
        ViewCompat.setOnApplyWindowInsetsListener(binding.bottomNavigation) { view, windowInsets ->
            val insets = windowInsets.safeInsets

            view.run {
                updateLayoutParams<ViewGroup.MarginLayoutParams> {
                    bottomMargin = insets.bottom +
                            resources.getDimension(R.dimen.bottom_navigation_margin).toInt()
                }

                clearWindowInsetsListener()
            }

            windowInsets
        }

        binding.bottomNavigation.updateLayoutParams<CoordinatorLayout.LayoutParams> {
            gravity = if (leftHandedMode) {
                Gravity.BOTTOM or Gravity.START
            } else {
                Gravity.BOTTOM or Gravity.END
            }
            behavior = HideBottomViewBehavior<BottomNavigationView>(leftHandedMode)
        }

        val radius = resources.getDimension(R.dimen.bottom_navigation_radius)
        val bottomNavigationBackground = binding.bottomNavigation.background
                as? MaterialShapeDrawable

        bottomNavigationBackground?.run {
            val builder = shapeAppearanceModel.toBuilder()

            if (leftHandedMode) {
                builder.apply {
                    setTopRightCorner(CornerFamily.ROUNDED, radius)
                    setBottomRightCorner(CornerFamily.ROUNDED, radius)

                    setTopLeftCorner(CornerFamily.CUT, 0F)
                    setBottomLeftCorner(CornerFamily.CUT, 0F)
                }
            } else {
                builder.apply {
                    setTopRightCorner(CornerFamily.CUT, 0F)
                    setBottomRightCorner(CornerFamily.CUT, 0F)

                    setTopLeftCorner(CornerFamily.ROUNDED, radius)
                    setBottomLeftCorner(CornerFamily.ROUNDED, radius)
                }
            }

            shapeAppearanceModel = builder.build()
        }

        // Wait for the view to be ready to show/hide it (otherwise width could be 0)
        binding.bottomNavigation.post {
            showNavigation(viewModel.navigationVisibility.value, false)
        }

        bottomNavigationState = if (leftHandedMode) LEFT_HANDED else RIGHT_HANDED
    }

    private fun showNavigation(show: Boolean, animate: Boolean = true) {
        val layoutParams = binding.bottomNavigation.layoutParams as CoordinatorLayout.LayoutParams
        val behavior = layoutParams.behavior as HideBottomViewBehavior?

        if (show) {
            behavior?.run {
                enabled = true
                slideIn(binding.bottomNavigation, animate)
            }
        } else {
            behavior?.run {
                enabled = false
                slideOut(binding.bottomNavigation, animate)
            }
        }
    }

    /**
     * Hides the app in recent apps and blocks screenshots when the user asked for it.
     * Dialogs (media viewer, menus) have their own windows, so they get the flag too.
     */
    private fun applySecureScreen() {
        if ((application as? UnredditApplication)?.secureScreen != true) return
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        supportFragmentManager.registerFragmentLifecycleCallbacks(
            object : FragmentManager.FragmentLifecycleCallbacks() {
                override fun onFragmentStarted(manager: FragmentManager, fragment: Fragment) {
                    (fragment as? DialogFragment)?.dialog?.window
                        ?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            },
            true
        )
    }

    private fun showFallbackNotice(text: FallbackNotice.Text) {
        val message = getString(text.reason, getString(text.source)) + " " + getString(text.servedBy)
        Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG)
            .apply { if (binding.bottomNavigation.isShown) anchorView = binding.bottomNavigation }
            .show()
    }

    private fun showPolicyDisclaimerSnackbar() {
        policyDisclaimerSnackbar = Snackbar
            .make(
                binding.root,
                getString(
                    R.string.snackbar_policy_disclaimer_message,
                    getString(R.string.app_name)
                ),
                Snackbar.LENGTH_INDEFINITE
            )
            .setAction(R.string.snackbar_policy_disclaimer_action) {
                PolicyDisclaimerDialogFragment.show(supportFragmentManager)
                policyDisclaimerSnackbar = null
            }
            .setActionTextColor(ContextCompat.getColor(this, R.color.white))
            .apply { show() }
    }

    override fun onDestinationChanged(
        controller: NavController,
        destination: NavDestination,
        arguments: Bundle?
    ) {
        when (destination.id) {
            R.id.postListFragment,
            R.id.subscriptionsFragment,
            R.id.profileFragment,
            R.id.preferencesFragment -> {
                viewModel.setNavigationVisibility(true)
            }

            else -> viewModel.setNavigationVisibility(false)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        policyDisclaimerSnackbar = null
        bottomNavigationState = NOT_INITIALIZED
    }

    private enum class BottomNavigationState {
        NOT_INITIALIZED, RIGHT_HANDED, LEFT_HANDED
    }

    companion object {
        /** Prefix of the extras Navigation reads as explicit deep links. */
        private const val NAVIGATION_EXTRA_PREFIX = "android-support-nav:"

        private val POLICY_DISCLAIMER_DATE = Calendar
            .getInstance()
            .apply { set(1900 + 123, 5, 10) }
            .timeInMillis

        private const val POLICY_DISCLAIMER_DELAY: Long = 5000
    }
}
