package com.sudantha1.nexus

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.speech.RecognizerIntent
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.sudantha1.nexus.data.AppDataManager
import com.sudantha1.nexus.data.BrowserStorage
import com.sudantha1.nexus.data.EngineIconLoader
import com.sudantha1.nexus.data.SiteIconFetcher
import com.sudantha1.nexus.databinding.ActivityMainBinding
import com.sudantha1.nexus.databinding.DialogNexusConfirmBinding
import com.sudantha1.nexus.databinding.DialogRedirectConfirmBinding
import com.sudantha1.nexus.media.BackgroundWebView
import com.sudantha1.nexus.media.MediaBridgeJs
import com.sudantha1.nexus.media.MediaController
import com.sudantha1.nexus.media.MediaPlaybackService
import com.sudantha1.nexus.media.MediaState
import com.sudantha1.nexus.model.BrowserTab
import com.sudantha1.nexus.model.ClearDataSelection
import com.sudantha1.nexus.model.OrientationMode
import com.sudantha1.nexus.model.SearchEngine
import com.sudantha1.nexus.model.SearchSuggestion
import com.sudantha1.nexus.model.TabGroup
import com.sudantha1.nexus.model.TabSection
import com.sudantha1.nexus.model.UrlDisplayMode
import com.sudantha1.nexus.privacy.AdBlocker
import com.sudantha1.nexus.privacy.AdShieldJs
import com.sudantha1.nexus.privacy.SiteSettingsManager
import com.sudantha1.nexus.ui.BlocklistAdapter
import com.sudantha1.nexus.ui.BlocklistRowItem
import com.sudantha1.nexus.ui.DownloadsOverlayController
import com.sudantha1.nexus.ui.GeneralSettingsController
import com.sudantha1.nexus.ui.LibraryOverlayController
import com.sudantha1.nexus.ui.MenuIcons
import com.sudantha1.nexus.ui.MenuOptionId
import com.sudantha1.nexus.ui.MenuOptionItem
import com.sudantha1.nexus.ui.MenuPagerAdapter
import com.sudantha1.nexus.ui.SearchEngineAdapter
import com.sudantha1.nexus.ui.SearchEngineItem
import com.sudantha1.nexus.ui.SearchSuggestionAdapter
import com.sudantha1.nexus.ui.TabAdapter
import com.sudantha1.nexus.ui.TabGroupAdapter
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var storage: BrowserStorage
    private lateinit var appData: AppDataManager
    private lateinit var siteSettings: SiteSettingsManager
    private lateinit var engineIconLoader: EngineIconLoader
    private lateinit var siteIconFetcher: SiteIconFetcher
    private lateinit var libraryController: LibraryOverlayController
    private lateinit var downloadsController: DownloadsOverlayController
    private lateinit var settingsController: GeneralSettingsController

    private lateinit var tabAdapter: TabAdapter
    private lateinit var groupAdapter: TabGroupAdapter
    private lateinit var suggestionAdapter: SearchSuggestionAdapter
    private lateinit var engineAdapter: SearchEngineAdapter
    private lateinit var subscriptionAdapter: BlocklistAdapter
    private lateinit var customRuleAdapter: BlocklistAdapter
    private lateinit var menuPagerAdapter: MenuPagerAdapter
    private lateinit var backCallback: OnBackPressedCallback
    private lateinit var mobileUserAgent: String

    private val mainHandler = Handler(Looper.getMainLooper())
    private val liveWebViews = LinkedHashMap<String, BackgroundWebView>(16, 0.75f, true)
    private val hibernatedStates = mutableMapOf<String, Bundle>()
    private val tabCurrentHosts = ConcurrentHashMap<String, String>()
    private val tabBlockedCounts = ConcurrentHashMap<String, AtomicInteger>()
    private val httpsBypassHosts = ConcurrentHashMap.newKeySet<String>()
    private val allowedRedirectRoots = ConcurrentHashMap<String, Long>()

    private val tabBackParent = ConcurrentHashMap<String, String>()
    private val tabForwardChild = ConcurrentHashMap<String, String>()

    private val tabs = mutableListOf<BrowserTab>()
    private val recentClosedTabs = ArrayDeque<BrowserTab>()
    private val tabGroups = mutableListOf<TabGroup>()
    private val tabFavicons = mutableMapOf<String, Bitmap>()
    private val selectedTabIds = mutableSetOf<String>()
    private val searchHistory = mutableListOf<String>()
    private val menuDotViews = mutableListOf<View>()

    private var activeTabId: String = ""
    private var defaultSearchEngine: SearchEngine = SearchEngine.GOOGLE
    private var engineIconVersion: Int = 0
    private var currentSection: TabSection = TabSection.NORMAL
    private var activeGroupFilterId: String? = null
    private var tabSearchQuery: String = ""
    private var isTabSearchMode: Boolean = false
    private var isSelectionMode: Boolean = false
    private var isGridMode: Boolean = false
    private var isPageLoading: Boolean = false
    private var isBindingMenuSwitches: Boolean = false
    private var isUpdatingBlocklists: Boolean = false
    private var askedNotificationPermission: Boolean = false

    private var activeRedirectDialog: AlertDialog? = null
    private var fullscreenView: View? = null
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null

    private val suggestExecutor = Executors.newSingleThreadExecutor()
    @Volatile
    private var latestSuggestQuery: String = ""

    private val voiceSearchLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrEmpty()) {
                binding.etSearchOverlay.setText(spoken)
                submitSearchOrUrl(spoken)
            }
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            MediaController.currentState?.let { state ->
                MediaPlaybackService.startOrUpdate(this, state)
            }
        }
    }

    companion object {
        private const val MAX_RECENT_TABS = 25
        private const val MAX_LIVE_WEBVIEWS = 12
        private const val REDIRECT_ALLOW_WINDOW_MS = 15_000L
        private const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        private val TWO_PART_SLDS = hashSetOf(
            "co", "com", "org", "net", "gov", "edu", "ac"
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        storage = BrowserStorage(this)
        appData = AppDataManager(this)
        siteSettings = SiteSettingsManager(this)
        engineIconLoader = EngineIconLoader(this)
        siteIconFetcher = SiteIconFetcher()
        mobileUserAgent = WebSettings.getDefaultUserAgent(this)

        AdBlocker.init(applicationContext) {
            if (!isDestroyed && binding.blocklistScreen.isVisible) {
                refreshBlocklistManagerUi()
            }
        }

        defaultSearchEngine = storage.getDefaultEngine()
        searchHistory.addAll(storage.loadSearchHistory())
        tabGroups.addAll(storage.loadGroups())

        CookieManager.getInstance().setAcceptCookie(true)

        setupFeatureControllers()
        enableHighRefreshRate()
        setupEdgeToEdgeInsets()
        setupPredictiveBack()
        setupMediaController()
        setupBrowserMenuSheet()
        setupBlocklistManager()
        setupFindInPage()
        setupSearchOverlay()
        setupTabManager()
        setupBottomBarControls()

        applyGlobalAppearanceAndSettings()
        preloadSearchEngineIcons()
        restoreOrCreateInitialTabs()
        handleNotificationTabIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationTabIntent(intent)
    }

    private fun handleNotificationTabIntent(intent: Intent?) {
        val targetTabId = intent?.getStringExtra(MediaPlaybackService.EXTRA_TAB_ID) ?: return
        if (tabs.any { it.id == targetTabId }) {
            closeAllFeatureOverlays()
            setBlocklistScreenVisible(false)
            setBrowserMenuVisible(false)
            setSearchOverlayVisible(false)
            setTabManagerVisible(false)
            activateTab(targetTabId)
        }
    }

    override fun onPause() {
        super.onPause()
        CookieManager.getInstance().flush()
        persistState()
    }

    override fun onStop() {
        super.onStop()
        CookieManager.getInstance().flush()
        persistState()
    }

    // ==================== Feature Screen Controllers ====================

    private fun setupFeatureControllers() {
        libraryController = LibraryOverlayController(
            context = this,
            hostContainer = binding.featureOverlayHost,
            dataManager = appData,
            onOpenUrl = { url ->
                val targetHost = extractMainDomain(url)
                markHostAllowed(targetHost)
                activeWebView()?.loadUrl(url)
            },
            onClosed = { updateBackCallbackState() }
        )

        downloadsController = DownloadsOverlayController(
            context = this,
            hostContainer = binding.featureOverlayHost,
            dataManager = appData,
            onClosed = { updateBackCallbackState() }
        )

        settingsController = GeneralSettingsController(
            context = this,
            hostContainer = binding.featureOverlayHost,
            dataManager = appData,
            getCurrentSearchEngine = { defaultSearchEngine },
            onSearchEngineChanged = { engine ->
                defaultSearchEngine = engine
                storage.saveDefaultEngine(engine)
                updateSearchEngineUi()
            },
            onOpenAdBlocking = { setBlocklistScreenVisible(true) },
            onClearDataRequested = { sel -> executeClearData(sel, showToast = true) },
            onSettingsApplied = {
                applyGlobalAppearanceAndSettings()
                refreshBrowserMenuItems()
            },
            onClosed = { updateBackCallbackState() }
        )
    }

    private fun closeAllFeatureOverlays() {
        if (libraryController.isVisible) libraryController.close()
        if (downloadsController.isVisible) downloadsController.close()
        if (settingsController.isVisible) settingsController.close()
    }

    private fun effectiveHomeUrl(): String {
        val custom = appData.getCustomHomepage()
        return if (custom.startsWith("http://") || custom.startsWith("https://")) {
            custom
        } else {
            defaultSearchEngine.homeUrl
        }
    }

    private fun applyGlobalAppearanceAndSettings() {
        // 1. Night Filter dimming overlay
        val alphaPercent = appData.getNightFilterAlpha()
        binding.nightFilterOverlay.isVisible = alphaPercent > 0
        binding.nightFilterOverlay.alpha = alphaPercent / 100f

        // 2. Orientation preference
        if (fullscreenView == null) {
            requestedOrientation = when (appData.getOrientationMode()) {
                OrientationMode.SYSTEM -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                OrientationMode.AUTO -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
                OrientationMode.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                OrientationMode.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
        }

        // 3. Apply User-Agent & Force Dark to all live WebViews
        liveWebViews.forEach { (tabId, wv) ->
            val host = tabCurrentHosts[tabId].orEmpty()
            applySiteSettingsToWebView(wv, host)
        }

        // 4. Refresh URL bar display mode (Domain / Title / Full URL)
        updateUrlBarDisplay()
    }

    private fun updateUrlBarDisplay() {
        val activeTab = tabs.firstOrNull { it.id == activeTabId }
        val url = activeWebView()?.url?.takeIf { it.isNotBlank() }
            ?: activeTab?.url
            ?: effectiveHomeUrl()
        val title = activeWebView()?.title?.takeIf { it.isNotBlank() }
            ?: activeTab?.title
            ?: extractMainDomain(url)

        binding.tvUrlDomain.text = when (appData.getUrlDisplayMode()) {
            UrlDisplayMode.DOMAIN -> extractMainDomain(url)
            UrlDisplayMode.TITLE -> title
            UrlDisplayMode.FULL_URL -> url
        }
    }

    private fun executeClearData(sel: ClearDataSelection, showToast: Boolean) {
        if (sel.cache || sel.appCache) {
            liveWebViews.values.forEach { it.clearCache(true) }
        }
        if (sel.formData) {
            liveWebViews.values.forEach { it.clearFormData() }
        }
        if (sel.history) {
            liveWebViews.values.forEach { it.clearHistory() }
            appData.clearHistorySince(0L)
            searchHistory.clear()
            storage.saveSearchHistory(emptyList())
        }
        if (sel.webStorage) {
            WebStorage.getInstance().deleteAllData()
        }
        if (sel.cookies) {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
        if (showToast) {
            Toast.makeText(this, "Selected data cleared", Toast.LENGTH_SHORT).show()
        }
    }

    // ==================== 4-Page Swipeable Glass Bottom Menu ====================

    private fun setupBrowserMenuSheet() {
        val iconColor = ContextCompat.getColor(this, R.color.text_primary)
        binding.btnMenuPower.setImageDrawable(MenuIcons.createDrawable(MenuOptionId.POWER, iconColor))
        binding.btnMenuCollapse.setImageDrawable(MenuIcons.createDrawable(MenuOptionId.COLLAPSE, iconColor))

        menuPagerAdapter = MenuPagerAdapter { item ->
            handleBrowserMenuOptionClick(item)
        }

        binding.vpBrowserMenu.apply {
            adapter = menuPagerAdapter
            offscreenPageLimit = 4
            registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
                override fun onPageSelected(position: Int) {
                    updateMenuDots(position)
                }
            })
        }

        refreshBrowserMenuItems()

        binding.browserMenuScrim.setOnClickListener { setBrowserMenuVisible(false) }
        binding.btnMenuCollapse.setOnClickListener { setBrowserMenuVisible(false) }
        binding.btnMenuPower.setOnClickListener {
            setBrowserMenuVisible(false)
            val exitSel = appData.getClearOnExitSelection()
            if (exitSel.cache || exitSel.formData || exitSel.history ||
                exitSel.webStorage || exitSel.cookies || exitSel.appCache
            ) {
                executeClearData(exitSel, showToast = false)
            }
            CookieManager.getInstance().flush()
            persistState()
            MediaPlaybackService.stop(this)
            finishAffinity()
        }
    }

    private fun setupMenuDots(count: Int) {
        binding.menuDotsContainer.removeAllViews()
        menuDotViews.clear()
        val density = resources.displayMetrics.density
        val sizePx = (5.5f * density).toInt()
        val marginPx = (4f * density).toInt()

        for (i in 0 until count) {
            val dot = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(sizePx, sizePx).apply {
                    setMargins(marginPx, 0, marginPx, 0)
                }
            }
            binding.menuDotsContainer.addView(dot)
            menuDotViews.add(dot)
        }
        updateMenuDots(0)
    }

    private fun updateMenuDots(activeIndex: Int) {
        val activeColor = ContextCompat.getColor(this, R.color.text_primary)
        val inactiveColor = ContextCompat.getColor(this, R.color.text_secondary)
        menuDotViews.forEachIndexed { idx, view ->
            val bg = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (idx == activeIndex) activeColor else inactiveColor)
            }
            view.background = bg
            view.alpha = if (idx == activeIndex) 0.95f else 0.35f
        }
    }

    private fun refreshBrowserMenuItems() {
        val host = currentActiveHost()
        val activeIsIncognito = tabs.firstOrNull { it.id == activeTabId }?.isIncognito == true
        val desktopActive = siteSettings.isDesktopModeFor(host)
        val adBlockActive = siteSettings.isAdBlockEnabledFor(host)
        val forceDark = appData.isForceDarkWebEnabled()
        val hidden = appData.getHiddenMenuIds()

        val allItems = listOf(
            MenuOptionItem(MenuOptionId.DAY_MODE, if (forceDark) "Day mode" else "Night mode", isActive = forceDark),
            MenuOptionItem(MenuOptionId.BOOKMARKS, "Bookmarks"),
            MenuOptionItem(MenuOptionId.HISTORY, "History"),
            MenuOptionItem(MenuOptionId.DOWNLOADS, "Downloads"),
            MenuOptionItem(MenuOptionId.INCOGNITO_MODE, "Incognito\nmode", isActive = activeIsIncognito),
            MenuOptionItem(MenuOptionId.SHARE, "Share"),
            MenuOptionItem(MenuOptionId.ADD_BOOKMARK, "Add\nbookmark"),
            MenuOptionItem(MenuOptionId.DESKTOP_SITE, "Desktop site", isActive = desktopActive),
            MenuOptionItem(MenuOptionId.TOOLS, "Tools"),
            MenuOptionItem(MenuOptionId.SETTINGS, "Settings"),

            MenuOptionItem(MenuOptionId.FIND_IN_PAGE, "Find in page"),
            MenuOptionItem(MenuOptionId.SAVE, "Save"),
            MenuOptionItem(MenuOptionId.SAVED_PAGES, "Saved pages"),
            MenuOptionItem(MenuOptionId.TRANSLATE, "Translate"),
            MenuOptionItem(MenuOptionId.VIEW_SOURCE, "View source"),
            MenuOptionItem(MenuOptionId.FULL_SCREEN, "Full-screen"),
            MenuOptionItem(MenuOptionId.SHOW_IMAGES, "Show\nimages"),
            MenuOptionItem(MenuOptionId.RESOURCE_SNIFFER, "Resource\nsniffer"),
            MenuOptionItem(MenuOptionId.USER_AGENT, "User-agent"),
            MenuOptionItem(MenuOptionId.NETWORK_LOG, "Network log"),

            MenuOptionItem(MenuOptionId.SCAN_QR, "Scan QR\ncode"),
            MenuOptionItem(MenuOptionId.ADD_TO_HOME, "Add to home\nscreen"),
            MenuOptionItem(MenuOptionId.READ_ALOUD, "Read aloud"),
            MenuOptionItem(MenuOptionId.AI, "AI"),
            MenuOptionItem(MenuOptionId.ORIENTATION, "Orientation"),
            MenuOptionItem(MenuOptionId.AD_BLOCKING, "Ad blocking", isActive = adBlockActive),
            MenuOptionItem(MenuOptionId.MARK_AS_AD, "Mark as ad", isDimmed = true),
            MenuOptionItem(MenuOptionId.TEXT_SIZE, "Text size"),
            MenuOptionItem(MenuOptionId.CLEAR_DATA, "Clear data"),
            MenuOptionItem(MenuOptionId.CUSTOMIZE_MENU, "Customize\nmenu"),

            MenuOptionItem(MenuOptionId.SCRIPTS, "Scripts")
        ).filterNot { it.id.name in hidden }

        val pages = allItems.chunked(10).ifEmpty { listOf(emptyList()) }
        setupMenuDots(pages.size)
        menuPagerAdapter.submitPages(pages)
    }

    private fun handleBrowserMenuOptionClick(item: MenuOptionItem) {
        when (item.id) {
            MenuOptionId.DAY_MODE -> {
                val next = !appData.isForceDarkWebEnabled()
                appData.setForceDarkWebEnabled(next)
                setBrowserMenuVisible(false)
                applyGlobalAppearanceAndSettings()
                activeWebView()?.reload()
                Toast.makeText(
                    this,
                    if (next) "Night mode enabled" else "Day mode enabled",
                    Toast.LENGTH_SHORT
                ).show()
            }
            MenuOptionId.BOOKMARKS -> {
                setBrowserMenuVisible(false)
                libraryController.open(0)
                updateBackCallbackState()
            }
            MenuOptionId.HISTORY -> {
                setBrowserMenuVisible(false)
                libraryController.open(1)
                updateBackCallbackState()
            }
            MenuOptionId.SAVED_PAGES -> {
                setBrowserMenuVisible(false)
                libraryController.open(2)
                updateBackCallbackState()
            }
            MenuOptionId.DOWNLOADS -> {
                setBrowserMenuVisible(false)
                downloadsController.open()
                updateBackCallbackState()
            }
            MenuOptionId.ADD_BOOKMARK -> {
                setBrowserMenuVisible(false)
                val title = activeWebView()?.title.orEmpty()
                val url = currentActiveUrl()
                libraryController.showAddBookmarkDialog(title, url)
            }
            MenuOptionId.TOOLS -> {
                if (menuPagerAdapter.itemCount > 1) {
                    binding.vpBrowserMenu.setCurrentItem(1, true)
                }
            }
            MenuOptionId.INCOGNITO_MODE -> {
                setBrowserMenuVisible(false)
                openNewTab(incognito = true)
            }
            MenuOptionId.SHARE -> {
                setBrowserMenuVisible(false)
                val cleanUrl = AdBlocker.cleanTrackingUrl(currentActiveUrl())
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, cleanUrl)
                }
                runCatching { startActivity(Intent.createChooser(intent, "Share link")) }
            }
            MenuOptionId.DESKTOP_SITE -> {
                val host = currentActiveHost()
                val next = !siteSettings.isDesktopModeFor(host)
                siteSettings.setSiteDesktopMode(host, next)
                setBrowserMenuVisible(false)
                activeWebView()?.let { wv ->
                    applySiteSettingsToWebView(wv, host)
                    wv.reload()
                }
                Toast.makeText(
                    this,
                    if (next) "Desktop site enabled" else "Mobile site enabled",
                    Toast.LENGTH_SHORT
                ).show()
            }
            MenuOptionId.FIND_IN_PAGE -> {
                setBrowserMenuVisible(false)
                setFindInPageVisible(true)
            }
            MenuOptionId.SETTINGS -> {
                setBrowserMenuVisible(false)
                settingsController.open()
                updateBackCallbackState()
            }
            MenuOptionId.USER_AGENT -> {
                setBrowserMenuVisible(false)
                settingsController.openUserAgentDirect()
                updateBackCallbackState()
            }
            MenuOptionId.ORIENTATION -> {
                setBrowserMenuVisible(false)
                settingsController.showOrientationDialog()
            }
            MenuOptionId.CUSTOMIZE_MENU -> {
                setBrowserMenuVisible(false)
                settingsController.openCustomizeMenuDirect()
                updateBackCallbackState()
            }
            MenuOptionId.AD_BLOCKING -> {
                setBrowserMenuVisible(false)
                setBlocklistScreenVisible(true)
            }
            MenuOptionId.CLEAR_DATA -> {
                setBrowserMenuVisible(false)
                settingsController.showClearDataDialog("Clear data", ClearDataSelection()) { sel ->
                    executeClearData(sel, showToast = true)
                }
            }
            else -> {
                setBrowserMenuVisible(false)
                val cleanName = item.label.replace("\n", " ")
                Toast.makeText(this, "$cleanName — next video step", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun setBrowserMenuVisible(visible: Boolean) {
        if (visible) {
            hideKeyboard(binding.root)
            refreshBrowserMenuItems()
            binding.vpBrowserMenu.setCurrentItem(0, false)
            updateMenuDots(0)
            binding.browserMenuScrim.isVisible = true
            binding.browserMenuCard.animate().cancel()
            binding.browserMenuCard.alpha = 0f
            binding.browserMenuCard.translationY = 48f * resources.displayMetrics.density
            binding.browserMenuCard.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(170L)
                .setInterpolator(DecelerateInterpolator())
                .start()
        } else {
            binding.browserMenuCard.animate().cancel()
            binding.browserMenuScrim.isVisible = false
        }
        updateBackCallbackState()
    }

    // ==================== Cross-Tab Back & Forward Navigation ====================

    private fun getBackParentTabId(tabId: String): String? {
        val parentId = tabBackParent[tabId] ?: return null
        return if (parentId != tabId && tabs.any { it.id == parentId }) parentId else null
    }

    private fun getForwardChildTabId(tabId: String): String? {
        val childId = tabForwardChild[tabId] ?: return null
        return if (childId != tabId && tabs.any { it.id == childId }) childId else null
    }

    private fun canNavigateBack(): Boolean {
        if (activeWebView()?.canGoBack() == true) return true
        return getBackParentTabId(activeTabId) != null
    }

    private fun canNavigateForward(): Boolean {
        if (getForwardChildTabId(activeTabId) != null) return true
        return activeWebView()?.canGoForward() == true
    }

    private fun navigateBack(): Boolean {
        val wv = activeWebView()
        if (wv?.canGoBack() == true) {
            tabForwardChild.remove(activeTabId)
            wv.goBack()
            return true
        }
        val parentId = getBackParentTabId(activeTabId)
        if (parentId != null) {
            tabForwardChild[parentId] = activeTabId
            activateTab(parentId)
            return true
        }
        return false
    }

    private fun navigateForward(): Boolean {
        val childId = getForwardChildTabId(activeTabId)
        if (childId != null) {
            tabBackParent[childId] = activeTabId
            activateTab(childId)
            return true
        }
        val wv = activeWebView()
        if (wv?.canGoForward() == true) {
            wv.goForward()
            return true
        }
        return false
    }

    private fun cleanupTabNavigationLinks(tabId: String) {
        tabBackParent.remove(tabId)
        tabForwardChild.remove(tabId)
        tabBackParent.entries.removeAll { it.value == tabId }
        tabForwardChild.entries.removeAll { it.value == tabId }
    }

    // ==================== Redirect & External App Handling ====================

    private fun extractRootDomain(host: String): String {
        val clean = host.trim().lowercase().removePrefix("www.")
        if (clean.isEmpty() || clean.all { it.isDigit() || it == '.' }) return clean
        val parts = clean.split('.')
        if (parts.size <= 2) return clean
        val last = parts.last()
        val secondLast = parts[parts.size - 2]
        return if (last.length == 2 && secondLast in TWO_PART_SLDS && parts.size >= 3) {
            "${parts[parts.size - 3]}.$secondLast.$last"
        } else {
            "$secondLast.$last"
        }
    }

    private fun markHostAllowed(host: String) {
        val root = extractRootDomain(host)
        if (root.isNotEmpty()) {
            allowedRedirectRoots[root] = System.currentTimeMillis()
        }
    }

    private fun isHostRecentlyAllowed(host: String): Boolean {
        val root = extractRootDomain(host)
        val ts = allowedRedirectRoots[root] ?: return false
        return (System.currentTimeMillis() - ts) < REDIRECT_ALLOW_WINDOW_MS
    }

    private fun prepareFinalNavigationUrl(rawUrl: String): String {
        val cleaned = AdBlocker.cleanTrackingUrl(rawUrl)
        if (cleaned.startsWith("http://") && siteSettings.httpsOnlyEnabled) {
            val uri = runCatching { Uri.parse(cleaned) }.getOrNull()
            val host = uri?.host?.lowercase()?.removePrefix("www.").orEmpty()
            if (!AdBlocker.isLocalHost(uri?.host) && !httpsBypassHosts.contains(host)) {
                return "https://" + cleaned.removePrefix("http://")
            }
        }
        return cleaned
    }

    private fun isTelegramWebHost(host: String): Boolean {
        val h = host.lowercase().removePrefix("www.")
        return h == "t.me" || h == "telegram.me" || h == "telegram.dog"
    }

    private fun buildTelegramDeepLink(rawUrl: String): Uri? {
        val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return null
        val host = uri.host?.lowercase()?.removePrefix("www.") ?: return null
        if (!isTelegramWebHost(host)) return null

        val segments = uri.pathSegments.filter { it.isNotBlank() }
        if (segments.isEmpty()) return null

        val first = segments[0]
        return when {
            first.startsWith("+") && first.length > 1 ->
                Uri.parse("tg://join?invite=${Uri.encode(first.substring(1))}")
            first.equals("joinchat", ignoreCase = true) && segments.size >= 2 ->
                Uri.parse("tg://join?invite=${Uri.encode(segments[1])}")
            first.equals("addstickers", ignoreCase = true) && segments.size >= 2 ->
                Uri.parse("tg://addstickers?set=${Uri.encode(segments[1])}")
            first.equals("addemoji", ignoreCase = true) && segments.size >= 2 ->
                Uri.parse("tg://addemoji?set=${Uri.encode(segments[1])}")
            first.equals("s", ignoreCase = true) && segments.size >= 2 -> {
                val domain = segments[1].removePrefix("@")
                val post = segments.getOrNull(2)?.toIntOrNull()
                if (post != null) Uri.parse("tg://resolve?domain=${Uri.encode(domain)}&post=$post")
                else Uri.parse("tg://resolve?domain=${Uri.encode(domain)}")
            }
            first.equals("c", ignoreCase = true) ||
                first.equals("iv", ignoreCase = true) ||
                first.equals("share", ignoreCase = true) -> null
            else -> {
                val domain = first.removePrefix("@")
                val post = segments.getOrNull(1)?.toIntOrNull()
                val startParam = uri.getQueryParameter("start")
                val builder = Uri.parse("tg://resolve").buildUpon()
                    .appendQueryParameter("domain", domain)
                if (post != null) builder.appendQueryParameter("post", post.toString())
                if (!startParam.isNullOrBlank()) builder.appendQueryParameter("start", startParam)
                builder.build()
            }
        }
    }

    private fun tryOpenTelegramApp(rawUrl: String): Boolean {
        val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return false
        val host = uri.host?.lowercase()?.removePrefix("www.") ?: return false
        if (!isTelegramWebHost(host)) return false

        val tgUri = buildTelegramDeepLink(rawUrl)
        if (tgUri != null) {
            val launched = runCatching {
                startActivity(Intent(Intent.ACTION_VIEW, tgUri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
                true
            }.getOrDefault(false)
            if (launched) return true
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val launched = runCatching {
                startActivity(Intent(Intent.ACTION_VIEW, uri).apply {
                    addCategory(Intent.CATEGORY_BROWSABLE)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER)
                })
                true
            }.getOrDefault(false)
            if (launched) return true
        }
        return false
    }

    private fun openExternalUri(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return false

        if (trimmed.startsWith("intent://", ignoreCase = true)) {
            val parsedIntent = runCatching {
                Intent.parseUri(trimmed, Intent.URI_INTENT_SCHEME).apply {
                    addCategory(Intent.CATEGORY_BROWSABLE)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    component = null
                    selector = null
                }
            }.getOrNull() ?: return false

            if (runCatching { startActivity(parsedIntent); true }.getOrDefault(false)) return true

            val fallbackUrl = parsedIntent.getStringExtra("browser_fallback_url")
            if (!fallbackUrl.isNullOrBlank()) {
                activeWebView()?.loadUrl(prepareFinalNavigationUrl(fallbackUrl))
                return true
            }
            return false
        }

        return runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(trimmed)).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            true
        }.getOrDefault(false)
    }

    private fun applyPopupSettingToAllWebViews() {
        val allowAutoOpen = !siteSettings.popupBlockEnabled
        liveWebViews.values.forEach { wv ->
            wv.settings.javaScriptCanOpenWindowsAutomatically = allowAutoOpen
        }
    }

    private fun showRedirectConfirmDialog(
        targetUrl: String,
        targetHost: String,
        tabId: String,
        openInNewTab: Boolean,
        isIncognito: Boolean
    ) {
        if (isDestroyed || isFinishing) return
        if (activeRedirectDialog?.isShowing == true) return

        val dialogBinding = DialogRedirectConfirmBinding.inflate(layoutInflater)
        dialogBinding.tvRedirectDomain.text = targetHost.ifBlank { targetUrl }
        dialogBinding.ivRedirectLogo.setImageResource(R.drawable.ic_globe)

        val dialog = AlertDialog.Builder(this)
            .setView(dialogBinding.root)
            .create()

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        activeRedirectDialog = dialog

        siteIconFetcher.fetchIcon(targetHost) { bitmap ->
            if (!isDestroyed && dialog.isShowing) {
                dialogBinding.ivRedirectLogo.setImageBitmap(bitmap)
            }
        }

        dialogBinding.btnRedirectCancel.setOnClickListener { dialog.dismiss() }

        dialogBinding.btnRedirectAllow.setOnClickListener {
            dialog.dismiss()
            markHostAllowed(targetHost)
            val finalUrl = prepareFinalNavigationUrl(targetUrl)
            if (tryOpenTelegramApp(finalUrl)) return@setOnClickListener
            if (openInNewTab) {
                openNewTab(incognito = isIncognito, url = finalUrl, parentTabId = tabId)
            } else {
                val wv = liveWebViews[tabId] ?: activeWebView()
                if (wv != null) {
                    tabForwardChild.remove(tabId)
                    tabCurrentHosts[tabId] = targetHost
                    applySiteSettingsToWebView(wv, targetHost)
                    wv.loadUrl(finalUrl)
                }
            }
        }

        dialog.setOnDismissListener {
            if (activeRedirectDialog === dialog) activeRedirectDialog = null
        }
        dialog.show()
    }

    private fun handleWindowOpenUrl(url: String, tabId: String, isIncognito: Boolean) {
        val cleanUrl = prepareFinalNavigationUrl(url)
        val targetHost = extractMainDomain(cleanUrl)
        val currentHost = tabCurrentHosts[tabId].orEmpty()

        val isCrossDomain = currentHost.isNotEmpty() &&
            targetHost.isNotEmpty() &&
            extractRootDomain(targetHost) != extractRootDomain(currentHost)

        if (siteSettings.askBeforeRedirectEnabled &&
            isCrossDomain &&
            !isHostRecentlyAllowed(targetHost)
        ) {
            showRedirectConfirmDialog(
                targetUrl = cleanUrl,
                targetHost = targetHost,
                tabId = tabId,
                openInNewTab = true,
                isIncognito = isIncognito
            )
        } else {
            markHostAllowed(targetHost)
            if (tryOpenTelegramApp(cleanUrl)) return
            openNewTab(incognito = isIncognito, url = cleanUrl, parentTabId = tabId)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun capturePopupUrlAndHandle(
        resultMsg: Message?,
        tabId: String,
        isIncognito: Boolean
    ): Boolean {
        val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
        val tempWebView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
        }
        var handled = false

        fun isRealUrl(u: String?): Boolean {
            val s = u?.trim().orEmpty()
            return s.isNotEmpty() && !s.equals("about:blank", ignoreCase = true)
        }

        fun cleanupAndDispatch(capturedUrl: String?) {
            if (handled) return
            handled = true
            mainHandler.post {
                runCatching {
                    tempWebView.stopLoading()
                    tempWebView.destroy()
                }
                val url = capturedUrl?.trim().orEmpty()
                if (url.isEmpty() || url.equals("about:blank", ignoreCase = true)) return@post
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    handleWindowOpenUrl(url, tabId, isIncognito)
                } else {
                    openExternalUri(url)
                }
            }
        }

        tempWebView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val u = request?.url?.toString()
                if (isRealUrl(u)) {
                    cleanupAndDispatch(u)
                    return true
                }
                return false
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                if (isRealUrl(url)) cleanupAndDispatch(url)
            }
        }

        mainHandler.postDelayed({ cleanupAndDispatch(null) }, 6000L)

        transport.webView = tempWebView
        resultMsg.sendToTarget()
        return true
    }

    // ==================== Fullscreen HTML5 Video ====================

    private fun enterFullscreenVideo(view: View?, callback: WebChromeClient.CustomViewCallback?) {
        if (view == null || fullscreenView != null) {
            callback?.onCustomViewHidden()
            return
        }
        fullscreenView = view
        fullscreenCallback = callback

        binding.fullscreenVideoContainer.removeAllViews()
        binding.fullscreenVideoContainer.addView(
            view,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        binding.fullscreenVideoContainer.isVisible = true

        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())

        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        updateBackCallbackState()
    }

    private fun exitFullscreenVideo() {
        if (fullscreenView == null && fullscreenCallback == null) return
        val cb = fullscreenCallback
        fullscreenView = null
        fullscreenCallback = null

        binding.fullscreenVideoContainer.removeAllViews()
        binding.fullscreenVideoContainer.isVisible = false

        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.show(WindowInsetsCompat.Type.systemBars())

        applyGlobalAppearanceAndSettings()
        runCatching { cb?.onCustomViewHidden() }
        updateBackCallbackState()
    }

    // ==================== Custom Blocklist & Redirect Settings ====================

    private fun setupBlocklistManager() {
        subscriptionAdapter = BlocklistAdapter(
            onToggle = { item, enabled ->
                AdBlocker.toggleSubscription(item.id, enabled) {
                    if (!isDestroyed) {
                        refreshBlocklistManagerUi()
                        Toast.makeText(this, "Blocklists updated", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDelete = { item ->
                AdBlocker.removeSubscription(item.id) {
                    if (!isDestroyed) refreshBlocklistManagerUi()
                }
            }
        )

        customRuleAdapter = BlocklistAdapter(
            onDelete = { item ->
                AdBlocker.removeManualRule(item.id)
                refreshBlocklistManagerUi()
            }
        )

        binding.rvBlocklistUrls.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = subscriptionAdapter
            itemAnimator = null
        }

        binding.rvCustomRules.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = customRuleAdapter
            itemAnimator = null
        }

        binding.btnCloseBlocklist.setOnClickListener { setBlocklistScreenVisible(false) }
        binding.btnUpdateBlocklists.setOnClickListener { triggerBlocklistSync() }

        binding.switchSettingsAskRedirect.setOnCheckedChangeListener { _, isChecked ->
            if (isBindingMenuSwitches) return@setOnCheckedChangeListener
            siteSettings.setAskBeforeRedirect(isChecked)
        }

        binding.switchSettingsPopupBlock.setOnCheckedChangeListener { _, isChecked ->
            if (isBindingMenuSwitches) return@setOnCheckedChangeListener
            siteSettings.setPopupBlock(isChecked)
            applyPopupSettingToAllWebViews()
        }

        binding.btnAddBlocklistUrl.setOnClickListener {
            val url = binding.etBlocklistUrl.text.toString().trim()
            if (url.isEmpty()) return@setOnClickListener
            val added = AdBlocker.addSubscription(url)
            if (added == null) {
                Toast.makeText(this, "Invalid or duplicate https:// URL", Toast.LENGTH_SHORT).show()
            } else {
                binding.etBlocklistUrl.setText("")
                hideKeyboard(binding.etBlocklistUrl)
                refreshBlocklistManagerUi()
                triggerBlocklistSync()
            }
        }

        binding.btnAddCustomRule.setOnClickListener {
            val rule = binding.etCustomRule.text.toString().trim()
            if (rule.isEmpty()) return@setOnClickListener
            if (AdBlocker.addManualRule(rule)) {
                binding.etCustomRule.setText("")
                hideKeyboard(binding.etCustomRule)
                refreshBlocklistManagerUi()
                Toast.makeText(this, "Blocked: $rule", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Rule already exists or invalid", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun triggerBlocklistSync() {
        if (isUpdatingBlocklists) return
        isUpdatingBlocklists = true
        binding.btnUpdateBlocklists.text = "Syncing..."
        AdBlocker.updateAllSubscriptions { totalDynamic, failedCount ->
            if (isDestroyed) return@updateAllSubscriptions
            isUpdatingBlocklists = false
            binding.btnUpdateBlocklists.text = "Update"
            refreshBlocklistManagerUi()
            val msg = if (failedCount > 0) {
                "Loaded $totalDynamic rules ($failedCount list failed)"
            } else {
                "Synced $totalDynamic blocklist domains"
            }
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }
    }

    private fun setBlocklistScreenVisible(visible: Boolean) {
        binding.blocklistScreen.isVisible = visible
        if (visible) {
            refreshBlocklistManagerUi()
        } else {
            hideKeyboard(binding.root)
        }
        updateBackCallbackState()
    }

    private fun refreshBlocklistManagerUi() {
        val total = AdBlocker.getTotalActiveRuleCount()
        binding.tvBlocklistStats.text = "$total custom rules active"

        isBindingMenuSwitches = true
        binding.switchSettingsAskRedirect.isChecked = siteSettings.askBeforeRedirectEnabled
        binding.switchSettingsPopupBlock.isChecked = siteSettings.popupBlockEnabled
        isBindingMenuSwitches = false

        val subItems = AdBlocker.getSubscriptions().map { sub ->
            val countLabel = if (sub.ruleCount > 0) "${sub.ruleCount} domains • " else ""
            BlocklistRowItem(
                id = sub.id,
                title = sub.name,
                subtitle = "$countLabel${sub.url}",
                isToggleable = true,
                isEnabled = sub.enabled
            )
        }
        subscriptionAdapter.submitList(subItems)
        binding.tvNoBlocklistUrls.isVisible = subItems.isEmpty()

        val ruleItems = AdBlocker.getManualRules().map { rule ->
            BlocklistRowItem(
                id = rule,
                title = rule,
                subtitle = if (rule.startsWith("*")) "Keyword filter" else "Domain / URL block",
                isToggleable = false
            )
        }
        customRuleAdapter.submitList(ruleItems)
        binding.tvNoCustomRules.isVisible = ruleItems.isEmpty()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun applySiteSettingsToWebView(wv: WebView, host: String) {
        val jsEnabled = siteSettings.isJavaScriptEnabledFor(host)
        val desktop = siteSettings.isDesktopModeFor(host)
        val customUa = appData.getCustomUserAgent()
        val presetUa = appData.getUserAgentPreset().uaString

        val targetUa = when {
            desktop -> DESKTOP_USER_AGENT
            customUa.isNotBlank() -> customUa
            presetUa != null -> presetUa
            else -> mobileUserAgent
        }

        if (wv.settings.javaScriptEnabled != jsEnabled) {
            wv.settings.javaScriptEnabled = jsEnabled
        }
        if (wv.settings.userAgentString != targetUa) {
            wv.settings.userAgentString = targetUa
            wv.settings.useWideViewPort = true
            wv.settings.loadWithOverviewMode = true
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            runCatching {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(
                    wv.settings,
                    appData.isForceDarkWebEnabled()
                )
            }
        }
    }

    // ==================== JS Popup Guard Bridge ====================

    private inner class WebPopupGuardBridge(private val tabId: String) {
        @JavascriptInterface
        fun isPopupBlockEnabled(): Boolean = siteSettings.popupBlockEnabled

        @JavascriptInterface
        fun onPopupBlocked() {
            tabBlockedCounts.getOrPut(tabId) { AtomicInteger(0) }.incrementAndGet()
        }
    }

    // ==================== Find in Page ====================

    private fun setupFindInPage() {
        binding.etFindQuery.doAfterTextChanged { editable ->
            val q = editable?.toString().orEmpty()
            val wv = activeWebView() ?: return@doAfterTextChanged
            if (q.isEmpty()) {
                wv.clearMatches()
                binding.tvFindCount.text = "0/0"
            } else {
                wv.findAllAsync(q)
            }
        }

        binding.btnFindPrev.setOnClickListener { activeWebView()?.findNext(false) }
        binding.btnFindNext.setOnClickListener { activeWebView()?.findNext(true) }
        binding.btnFindClose.setOnClickListener { setFindInPageVisible(false) }
    }

    private fun setFindInPageVisible(visible: Boolean) {
        binding.findInPageBar.isVisible = visible
        if (visible) {
            binding.etFindQuery.setText("")
            binding.tvFindCount.text = "0/0"
            binding.etFindQuery.requestFocus()
            showKeyboard(binding.etFindQuery)
        } else {
            activeWebView()?.clearMatches()
            hideKeyboard(binding.etFindQuery)
            binding.etFindQuery.clearFocus()
        }
        updateBackCallbackState()
    }

    // ==================== Strict SSL Error Dialog ====================

    private fun showSslErrorDialog(handler: SslErrorHandler?, error: SslError?) {
        if (handler == null) return
        val host = runCatching { Uri.parse(error?.url.orEmpty()).host }.getOrNull()
            ?: currentActiveHost()
        val reason = when (error?.primaryError) {
            SslError.SSL_EXPIRED -> "Certificate has expired."
            SslError.SSL_IDMISMATCH -> "Certificate hostname does not match."
            SslError.SSL_NOTYETVALID -> "Certificate is not valid yet."
            SslError.SSL_UNTRUSTED -> "Certificate authority is not trusted."
            else -> "Connection security certificate is invalid."
        }

        val dialogBinding = DialogNexusConfirmBinding.inflate(layoutInflater)
        dialogBinding.tvDialogTitle.text = "Security Warning"
        dialogBinding.tvDialogMessage.text =
            "Cannot verify $host.\n$reason\n\nProceeding may expose your data."
        dialogBinding.btnDialogCancel.text = "Go Back"
        dialogBinding.btnDialogConfirm.text = "Proceed"

        var handled = false
        val dialog = AlertDialog.Builder(this)
            .setView(dialogBinding.root)
            .create()

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialogBinding.btnDialogCancel.setOnClickListener {
            if (!handled) {
                handled = true
                handler.cancel()
            }
            dialog.dismiss()
        }
        dialogBinding.btnDialogConfirm.setOnClickListener {
            if (!handled) {
                handled = true
                handler.proceed()
            }
            dialog.dismiss()
        }
        dialog.setOnCancelListener {
            if (!handled) {
                handled = true
                handler.cancel()
            }
        }
        dialog.show()
    }

    // ==================== Background Media Bridge ====================

    private fun setupMediaController() {
        MediaController.attach(
            onCommand = { tabId, action ->
                runOnUiThread {
                    val wv = liveWebViews[tabId] ?: return@runOnUiThread
                    wv.evaluateJavascript(MediaBridgeJs.buildControlCall(action), null)
                }
            },
            onStopped = { tabId ->
                runOnUiThread {
                    liveWebViews[tabId]?.keepAliveInBackground = false
                }
            }
        )
    }

    private inner class WebMediaBridge(private val tabId: String) {
        @JavascriptInterface
        fun onMediaState(
            title: String?,
            artist: String?,
            artworkUrl: String?,
            host: String?,
            isPlaying: Boolean,
            isSubFrame: Boolean
        ) {
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                val tab = tabs.firstOrNull { it.id == tabId } ?: return@runOnUiThread
                val activeMediaTab = MediaController.activeMediaTabId

                if (!isPlaying && activeMediaTab != tabId) return@runOnUiThread

                if (isPlaying && activeMediaTab != null && activeMediaTab != tabId) {
                    liveWebViews[activeMediaTab]?.apply {
                        keepAliveInBackground = false
                        evaluateJavascript(MediaBridgeJs.buildControlCall("pause"), null)
                    }
                }

                liveWebViews[tabId]?.keepAliveInBackground = true

                val cleanTabTitle = tab.title
                    .removeSuffix(" - YouTube")
                    .removeSuffix(" - YouTube Music")
                    .trim()
                val rawTitle = title?.trim().orEmpty()
                val resolvedTitle = when {
                    rawTitle.isBlank() ||
                        rawTitle.equals("Playing media", ignoreCase = true) ||
                        (isSubFrame && rawTitle.equals(host.orEmpty(), ignoreCase = true)) ->
                        cleanTabTitle.ifBlank { "Playing media" }
                    else -> rawTitle
                }

                val resolvedHost = if (isSubFrame) {
                    tab.displayHost()
                } else {
                    host?.takeIf { it.isNotBlank() } ?: tab.displayHost()
                }

                val resolvedArtist = artist?.takeIf {
                    it.isNotBlank() && (!isSubFrame || !it.equals(host.orEmpty(), ignoreCase = true))
                } ?: resolvedHost

                val state = MediaState(
                    tabId = tabId,
                    title = resolvedTitle,
                    artist = resolvedArtist,
                    artworkUrl = artworkUrl.orEmpty(),
                    host = resolvedHost,
                    isPlaying = isPlaying
                )

                requestNotificationPermissionIfNeeded()
                MediaPlaybackService.startOrUpdate(this@MainActivity, state)
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (askedNotificationPermission) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            askedNotificationPermission = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun injectPageBridges(view: WebView?) {
        if (view?.settings?.javaScriptEnabled == true) {
            view.evaluateJavascript(MediaBridgeJs.SCRIPT, null)
            view.evaluateJavascript(AdShieldJs.SCRIPT, null)
        }
    }

    // ==================== Tabs & Live WebView Pool ====================

    private fun preloadSearchEngineIcons() {
        engineIconLoader.preloadMissing { _, _ ->
            if (!isDestroyed) {
                engineIconVersion++
                updateSearchEngineUi()
            }
        }
    }

    private fun restoreOrCreateInitialTabs() {
        val (savedTabs, savedActiveId) = if (appData.isRestoreTabsEnabled()) {
            storage.loadTabs()
        } else {
            Pair(emptyList(), "")
        }

        if (savedTabs.isNotEmpty()) {
            tabs.addAll(savedTabs)
            activeTabId = savedTabs.firstOrNull { it.id == savedActiveId }?.id ?: savedTabs.last().id
        } else {
            val home = BrowserTab(
                title = defaultSearchEngine.displayName,
                url = effectiveHomeUrl(),
                isActive = true
            )
            tabs.add(home)
            activeTabId = home.id
        }
        activateTab(activeTabId)
    }

    private fun persistState() {
        storage.saveTabsAndGroups(tabs, activeTabId, tabGroups)
    }

    private fun activeWebView(): BackgroundWebView? = liveWebViews[activeTabId]

    private fun currentActiveUrl(): String {
        return activeWebView()?.url?.takeIf { it.isNotBlank() }
            ?: tabs.firstOrNull { it.id == activeTabId }?.url
            ?: effectiveHomeUrl()
    }

    private fun currentActiveHost(): String = extractMainDomain(currentActiveUrl())

    private fun getOrCreateWebView(tab: BrowserTab): BackgroundWebView {
        liveWebViews[tab.id]?.let { return it }

        if (liveWebViews.size >= MAX_LIVE_WEBVIEWS) {
            val victimId = liveWebViews.keys.firstOrNull {
                it != activeTabId && it != tab.id && it != MediaController.activeMediaTabId
            }
            if (victimId != null) {
                val victim = liveWebViews.remove(victimId)
                if (victim != null) {
                    val state = Bundle()
                    victim.saveState(state)
                    hibernatedStates[victimId] = state
                    binding.webContainer.removeView(victim)
                    victim.destroy()
                }
            }
        }

        val wv = buildWebViewForTab(tab)
        liveWebViews[tab.id] = wv
        binding.webContainer.addView(wv)

        val host = extractMainDomain(tab.url)
        tabCurrentHosts[tab.id] = host
        markHostAllowed(host)
        applySiteSettingsToWebView(wv, host)

        val savedBundle = hibernatedStates.remove(tab.id)
        if (savedBundle != null) {
            wv.restoreState(savedBundle)
        } else {
            wv.loadUrl(tab.url)
        }
        return wv
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun buildWebViewForTab(tab: BrowserTab): BackgroundWebView {
        val tabId = tab.id
        val isIncognito = tab.isIncognito

        return BackgroundWebView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.parseColor("#0B0D10"))
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            visibility = View.GONE

            CookieManager.getInstance().setAcceptThirdPartyCookies(this, !isIncognito)
            addJavascriptInterface(WebMediaBridge(tabId), "NexusMediaBridge")
            addJavascriptInterface(WebPopupGuardBridge(tabId), "NexusAdShield")

            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                runCatching {
                    WebViewCompat.addDocumentStartJavaScript(this, MediaBridgeJs.SCRIPT, setOf("*"))
                    WebViewCompat.addDocumentStartJavaScript(this, AdShieldJs.SCRIPT, setOf("*"))
                }
            }

            setDownloadListener { url, userAgent, contentDisposition, mimetype, contentLength ->
                downloadsController.enqueueDownload(
                    url = url,
                    userAgent = userAgent,
                    contentDisposition = contentDisposition,
                    mimeType = mimetype,
                    contentLength = contentLength
                )
            }

            setFindListener { activeMatchOrdinal, numberOfMatches, _ ->
                if (tabId == activeTabId && binding.findInPageBar.isVisible) {
                    val current = if (numberOfMatches > 0) activeMatchOrdinal + 1 else 0
                    binding.tvFindCount.text = "$current/$numberOfMatches"
                }
            }

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                useWideViewPort = true
                loadWithOverviewMode = true
                setSupportZoom(true)
                builtInZoomControls = true
                displayZoomControls = false
                mediaPlaybackRequiresUserGesture = false
                javaScriptCanOpenWindowsAutomatically = !siteSettings.popupBlockEnabled
                setSupportMultipleWindows(true)
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                cacheMode = if (isIncognito) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
            }

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    if (request == null || request.isForMainFrame) {
                        return super.shouldInterceptRequest(view, request)
                    }
                    val pageHost = tabCurrentHosts[tabId].orEmpty()
                    if (siteSettings.isAdBlockEnabledFor(pageHost) &&
                        AdBlocker.shouldBlock(request.url, pageHost)
                    ) {
                        tabBlockedCounts.getOrPut(tabId) { AtomicInteger(0) }.incrementAndGet()
                        return AdBlocker.emptyResponse()
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val uri = request?.url ?: return false
                    val scheme = uri.scheme?.lowercase() ?: return false
                    if (scheme != "http" && scheme != "https") {
                        openExternalUri(uri.toString())
                        return true
                    }

                    val rawUrl = uri.toString()
                    val targetHost = uri.host?.lowercase()?.removePrefix("www.").orEmpty()
                    val currentHost = tabCurrentHosts[tabId].orEmpty()

                    val isCrossDomain = currentHost.isNotEmpty() &&
                        targetHost.isNotEmpty() &&
                        extractRootDomain(targetHost) != extractRootDomain(currentHost)

                    if (siteSettings.askBeforeRedirectEnabled &&
                        isCrossDomain &&
                        !isHostRecentlyAllowed(targetHost)
                    ) {
                        showRedirectConfirmDialog(
                            targetUrl = rawUrl,
                            targetHost = targetHost,
                            tabId = tabId,
                            openInNewTab = false,
                            isIncognito = isIncognito
                        )
                        return true
                    }

                    if (tryOpenTelegramApp(rawUrl)) return true

                    tabForwardChild.remove(tabId)

                    if (targetHost.isNotEmpty() && view != null) {
                        tabCurrentHosts[tabId] = targetHost
                        applySiteSettingsToWebView(view, targetHost)
                    }

                    if (scheme == "http" &&
                        siteSettings.httpsOnlyEnabled &&
                        !AdBlocker.isLocalHost(uri.host) &&
                        !httpsBypassHosts.contains(targetHost)
                    ) {
                        val currentUrl = view?.url.orEmpty()
                        val curUrlHost = runCatching {
                            Uri.parse(currentUrl).host?.lowercase()?.removePrefix("www.")
                        }.getOrNull()
                        if (currentUrl.startsWith("https://") && curUrlHost == targetHost) {
                            httpsBypassHosts.add(targetHost)
                            return false
                        }
                        val upgraded = "https://" + rawUrl.removePrefix("http://")
                        view?.loadUrl(AdBlocker.cleanTrackingUrl(upgraded))
                        return true
                    }

                    val cleaned = AdBlocker.cleanTrackingUrl(rawUrl)
                    if (cleaned != rawUrl) {
                        view?.loadUrl(cleaned)
                        return true
                    }
                    return false
                }

                override fun doUpdateVisitedHistory(
                    view: WebView?,
                    url: String?,
                    isReload: Boolean
                ) {
                    super.doUpdateVisitedHistory(view, url, isReload)
                    if (!url.isNullOrBlank()) {
                        tabCurrentHosts[tabId] = extractMainDomain(url)
                        updateTabMeta(tabId, url = url)
                    }
                    if (tabId == activeTabId) {
                        updateUrlBarDisplay()
                        updateNavButtons()
                    }
                }

                override fun onReceivedSslError(
                    view: WebView?,
                    handler: SslErrorHandler?,
                    error: SslError?
                ) {
                    runOnUiThread {
                        if (!isDestroyed) showSslErrorDialog(handler, error) else handler?.cancel()
                    }
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    tabBlockedCounts.getOrPut(tabId) { AtomicInteger(0) }.set(0)
                    if (!url.isNullOrBlank()) {
                        val host = extractMainDomain(url)
                        tabCurrentHosts[tabId] = host
                        if (view != null) applySiteSettingsToWebView(view, host)
                        updateTabMeta(tabId, url = url)
                    }
                    if (favicon != null) storeFaviconForTab(tabId, favicon)

                    if (tabId == activeTabId) {
                        isPageLoading = true
                        binding.progressBar.isVisible = true
                        binding.btnReload.setImageResource(R.drawable.ic_close)
                        updateUrlBarDisplay()
                        updateNavButtons()
                    }
                }

                override fun onPageCommitVisible(view: WebView?, url: String?) {
                    super.onPageCommitVisible(view, url)
                    injectPageBridges(view)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    injectPageBridges(view)
                    if (!url.isNullOrBlank()) {
                        tabCurrentHosts[tabId] = extractMainDomain(url)
                        updateTabMeta(tabId, title = view?.title, url = url)
                        if (!isIncognito) {
                            appData.recordHistory(view?.title.orEmpty(), url)
                            CookieManager.getInstance().flush()
                            persistState()
                        }
                    }
                    if (tabId == activeTabId) {
                        isPageLoading = false
                        binding.progressBar.isVisible = false
                        binding.btnReload.setImageResource(R.drawable.ic_refresh)
                        updateUrlBarDisplay()
                        updateNavButtons()
                    }
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: RenderProcessGoneDetail?
                ): Boolean {
                    if (tabId == MediaController.activeMediaTabId) {
                        MediaPlaybackService.stop(this@MainActivity)
                    }
                    val currentUrl = tabs.firstOrNull { it.id == tabId }?.url ?: effectiveHomeUrl()
                    liveWebViews.remove(tabId)
                    runCatching {
                        binding.webContainer.removeView(view)
                        view?.destroy()
                    }
                    if (tabId == activeTabId) {
                        val activeTab = tabs.firstOrNull { it.id == tabId } ?: return true
                        val rebuilt = getOrCreateWebView(activeTab.copy(url = currentUrl))
                        rebuilt.visibility = View.VISIBLE
                        rebuilt.onResume()
                    }
                    return true
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onCreateWindow(
                    view: WebView?,
                    isDialog: Boolean,
                    isUserGesture: Boolean,
                    resultMsg: Message?
                ): Boolean {
                    if (siteSettings.popupBlockEnabled && !isUserGesture) {
                        tabBlockedCounts.getOrPut(tabId) { AtomicInteger(0) }.incrementAndGet()
                        return false
                    }

                    if (capturePopupUrlAndHandle(resultMsg, tabId, isIncognito)) return true

                    val hit = view?.hitTestResult
                    val hitUrl = hit?.extra?.trim().orEmpty()
                    if (hit?.type == WebView.HitTestResult.SRC_ANCHOR_TYPE &&
                        (hitUrl.startsWith("http://") || hitUrl.startsWith("https://"))
                    ) {
                        handleWindowOpenUrl(hitUrl, tabId, isIncognito)
                    }
                    return false
                }

                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    if (newProgress >= 25) injectPageBridges(view)
                    if (tabId == activeTabId) {
                        binding.progressBar.progress = newProgress
                        binding.progressBar.isVisible = newProgress in 1..99
                    }
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    if (!title.isNullOrBlank()) {
                        updateTabMeta(tabId, title = title)
                        if (tabId == activeTabId) updateUrlBarDisplay()
                        if (tabId == MediaController.activeMediaTabId) {
                            view?.evaluateJavascript(
                                "window.__nexusMediaSync && window.__nexusMediaSync(true);",
                                null
                            )
                        }
                    }
                }

                override fun onReceivedIcon(view: WebView?, icon: Bitmap?) {
                    if (icon != null) storeFaviconForTab(tabId, icon)
                }

                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    enterFullscreenVideo(view, callback)
                }

                override fun onHideCustomView() {
                    exitFullscreenVideo()
                }
            }
        }
    }

    private fun activateTab(tabId: String) {
        val target = tabs.firstOrNull { it.id == tabId } ?: return
        val mediaTabId = MediaController.activeMediaTabId

        if (binding.findInPageBar.isVisible) setFindInPageVisible(false)

        liveWebViews.forEach { (id, wv) ->
            if (id != tabId) {
                wv.visibility = View.GONE
                if (id == mediaTabId) {
                    wv.keepAliveInBackground = true
                } else {
                    wv.keepAliveInBackground = false
                    wv.onPause()
                }
            }
        }

        activeTabId = tabId
        CookieManager.getInstance().setAcceptCookie(!target.isIncognito)

        val wv = getOrCreateWebView(target)
        wv.keepAliveInBackground = (tabId == mediaTabId)
        wv.visibility = View.VISIBLE
        wv.onResume()

        val displayUrl = wv.url?.takeIf { it.isNotBlank() } ?: target.url
        tabCurrentHosts[tabId] = extractMainDomain(displayUrl)
        updateUrlBarDisplay()

        isPageLoading = wv.progress in 1..99
        binding.progressBar.isVisible = isPageLoading
        binding.progressBar.progress = wv.progress
        binding.btnReload.setImageResource(
            if (isPageLoading) R.drawable.ic_close else R.drawable.ic_refresh
        )

        refreshTabManagerUi()
        updateNavButtons()
        persistState()
    }

    private fun extractMainDomain(rawUrl: String): String {
        val cleaned = rawUrl.trim()
        if (cleaned.isEmpty()) return defaultSearchEngine.domain
        return runCatching {
            val host = Uri.parse(cleaned).host
            if (!host.isNullOrBlank()) host.removePrefix("www.") else cleaned
        }.getOrDefault(cleaned)
    }

    private fun enableHighRefreshRate() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val currentDisplay = display ?: return
                val currentMode = currentDisplay.mode
                val bestMode = currentDisplay.supportedModes
                    .filter {
                        it.physicalWidth == currentMode.physicalWidth &&
                            it.physicalHeight == currentMode.physicalHeight
                    }
                    .maxByOrNull { it.refreshRate }
                if (bestMode != null) {
                    val params = window.attributes
                    params.preferredDisplayModeId = bestMode.modeId
                    window.attributes = params
                }
            }
        }
    }

    private fun setupEdgeToEdgeInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val bottomInset = maxOf(systemBars.bottom, ime.bottom)

            binding.mainContainer.updatePadding(
                left = systemBars.left,
                top = systemBars.top,
                right = systemBars.right,
                bottom = bottomInset
            )
            binding.browserMenuCard.updatePadding(bottom = systemBars.bottom)
            binding.featureOverlayHost.updatePadding(
                left = systemBars.left,
                top = systemBars.top,
                right = systemBars.right,
                bottom = bottomInset
            )
            binding.blocklistRoot.updatePadding(
                left = systemBars.left,
                top = systemBars.top,
                right = systemBars.right,
                bottom = bottomInset
            )
            binding.searchOverlayRoot.updatePadding(
                left = systemBars.left,
                top = systemBars.top,
                right = systemBars.right,
                bottom = bottomInset
            )
            binding.tabManagerRoot.updatePadding(
                left = systemBars.left,
                top = systemBars.top,
                right = systemBars.right,
                bottom = bottomInset
            )
            binding.tabMenuScrim.updatePadding(top = systemBars.top)
            WindowInsetsCompat.CONSUMED
        }
    }

    private fun setupPredictiveBack() {
        backCallback = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                when {
                    fullscreenView != null -> exitFullscreenVideo()
                    libraryController.isVisible -> libraryController.handleBack()
                    downloadsController.isVisible -> downloadsController.handleBack()
                    settingsController.isVisible -> settingsController.handleBack()
                    binding.blocklistScreen.isVisible -> setBlocklistScreenVisible(false)
                    binding.browserMenuScrim.isVisible -> setBrowserMenuVisible(false)
                    binding.findInPageBar.isVisible -> setFindInPageVisible(false)
                    binding.enginePickerScrim.isVisible -> binding.enginePickerScrim.isVisible = false
                    binding.searchOverlayScreen.isVisible -> setSearchOverlayVisible(false)
                    binding.tabMenuScrim.isVisible -> binding.tabMenuScrim.isVisible = false
                    isTabSearchMode -> exitTabSearchMode()
                    isSelectionMode -> exitSelectionMode()
                    activeGroupFilterId != null && binding.tabManagerScreen.isVisible -> {
                        activeGroupFilterId = null
                        refreshTabManagerUi()
                    }
                    binding.tabManagerScreen.isVisible -> setTabManagerVisible(false)
                    canNavigateBack() -> navigateBack()
                    else -> {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }
                }
                updateBackCallbackState()
            }
        }
        onBackPressedDispatcher.addCallback(this, backCallback)
    }

    private fun updateBackCallbackState() {
        backCallback.isEnabled = fullscreenView != null ||
            libraryController.isVisible ||
            downloadsController.isVisible ||
            settingsController.isVisible ||
            binding.blocklistScreen.isVisible ||
            binding.browserMenuScrim.isVisible ||
            binding.findInPageBar.isVisible ||
            binding.searchOverlayScreen.isVisible ||
            binding.tabManagerScreen.isVisible ||
            canNavigateBack()
    }

    private fun setupBottomBarControls() {
        binding.btnBack.setOnClickListener { navigateBack() }
        binding.btnForward.setOnClickListener { navigateForward() }
        binding.btnReload.setOnClickListener {
            val wv = activeWebView() ?: return@setOnClickListener
            if (isPageLoading) wv.stopLoading() else wv.reload()
        }
        binding.tvUrlDomain.setOnClickListener { setSearchOverlayVisible(true) }
        binding.btnTabsContainer.setOnClickListener {
            val active = tabs.firstOrNull { it.id == activeTabId }
            currentSection = if (active?.isIncognito == true) TabSection.INCOGNITO else TabSection.NORMAL
            setTabManagerVisible(true)
        }
        binding.btnMenu.setOnClickListener {
            setBrowserMenuVisible(!binding.browserMenuScrim.isVisible)
        }
    }

    // ==================== Search Overlay & Default Engine Picker ====================

    private fun setupSearchOverlay() {
        suggestionAdapter = SearchSuggestionAdapter(
            onSelect = { item -> submitSearchOrUrl(item.query) },
            onInsert = { item ->
                binding.etSearchOverlay.setText(item.query)
                binding.etSearchOverlay.setSelection(item.query.length)
            }
        )

        binding.rvSearchSuggestions.apply {
            layoutManager = LinearLayoutManager(this@MainActivity).apply {
                stackFromEnd = true
            }
            adapter = suggestionAdapter
            itemAnimator = null
        }

        engineAdapter = SearchEngineAdapter(
            iconProvider = { engineIconLoader.getCached(it) },
            onEngineSelected = { selectedEngine ->
                defaultSearchEngine = selectedEngine
                storage.saveDefaultEngine(selectedEngine)
                updateSearchEngineUi()
                binding.enginePickerScrim.isVisible = false
                Toast.makeText(
                    this,
                    "Default search: ${selectedEngine.displayName}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        )

        binding.rvSearchEngines.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = engineAdapter
            itemAnimator = null
        }

        updateSearchEngineUi()

        binding.btnSearchEnginePicker.setOnClickListener {
            hideKeyboard(binding.etSearchOverlay)
            preloadSearchEngineIcons()
            updateSearchEngineUi()
            binding.enginePickerScrim.isVisible = true
            updateBackCallbackState()
        }
        binding.enginePickerScrim.setOnClickListener {
            binding.enginePickerScrim.isVisible = false
            updateBackCallbackState()
        }

        binding.btnClearSearchInput.setOnClickListener { binding.etSearchOverlay.setText("") }

        binding.btnVoiceSearch.setOnClickListener {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to search")
            }
            runCatching { voiceSearchLauncher.launch(intent) }.onFailure {
                Toast.makeText(this, "Voice search unavailable", Toast.LENGTH_SHORT).show()
            }
        }

        binding.etSearchOverlay.doAfterTextChanged { editable ->
            val q = editable?.toString().orEmpty()
            val hasText = q.isNotBlank()
            binding.btnClearSearchInput.isVisible = hasText
            binding.btnVoiceSearch.isVisible = !hasText
            refreshSearchSuggestions(q.trim())
        }

        binding.etSearchOverlay.setOnEditorActionListener { _, actionId, event ->
            val isEnter = event?.keyCode == KeyEvent.KEYCODE_ENTER &&
                event.action == KeyEvent.ACTION_DOWN
            if (actionId == EditorInfo.IME_ACTION_GO || isEnter) {
                submitSearchOrUrl(binding.etSearchOverlay.text.toString())
                true
            } else {
                false
            }
        }
    }

    private fun updateSearchEngineUi() {
        val activeLogo = engineIconLoader.getCached(defaultSearchEngine)
        if (activeLogo != null) {
            binding.ivActiveEngineLogo.setImageBitmap(activeLogo)
        } else {
            binding.ivActiveEngineLogo.setImageResource(R.drawable.ic_globe)
        }

        val items = SearchEngine.entries.map {
            SearchEngineItem(
                engine = it,
                isSelected = it == defaultSearchEngine,
                iconVersion = engineIconVersion
            )
        }
        engineAdapter.submitList(items)
    }

    private fun setSearchOverlayVisible(visible: Boolean) {
        binding.searchOverlayScreen.isVisible = visible
        binding.enginePickerScrim.isVisible = false
        if (visible) {
            preloadSearchEngineIcons()
            updateSearchEngineUi()
            binding.etSearchOverlay.setText("")
            binding.btnClearSearchInput.isVisible = false
            binding.btnVoiceSearch.isVisible = true
            refreshSearchSuggestions("")

            binding.etSearchOverlay.requestFocus()
            showKeyboard(binding.etSearchOverlay)
        } else {
            hideKeyboard(binding.etSearchOverlay)
            binding.etSearchOverlay.clearFocus()
        }
        updateBackCallbackState()
    }

    private fun refreshSearchSuggestions(query: String) {
        latestSuggestQuery = query
        val flags = appData.getSearchSuggestFlags()

        val matchingHistory = if (query.isBlank()) {
            searchHistory.take(12)
        } else {
            searchHistory.filter { it.contains(query, ignoreCase = true) }.take(8)
        }

        val localList = mutableListOf<SearchSuggestion>()
        if (query.isNotBlank() && "Bookmarks" in flags) {
            appData.loadBookmarks()
                .filter { it.title.contains(query, true) || it.url.contains(query, true) }
                .take(3)
                .forEach { b ->
                    localList.add(SearchSuggestion(id = "bm_${b.id}", query = b.url, subtitle = b.title, isHistory = false))
                }
        }
        matchingHistory.reversed().forEach { q ->
            localList.add(SearchSuggestion(id = "h_$q", query = q, isHistory = true))
        }

        suggestionAdapter.submitList(localList)
        binding.tvNoSearchHistory.isVisible = localList.isEmpty() && query.isBlank()

        if ("Search engine" in flags && query.length >= 2 && !looksLikeUrl(query)) {
            suggestExecutor.execute {
                val remote = fetchLiveSuggestions(query)
                if (query != latestSuggestQuery || remote.isEmpty()) return@execute
                runOnUiThread {
                    if (!binding.searchOverlayScreen.isVisible || query != latestSuggestQuery) return@runOnUiThread
                    val combined = mutableListOf<SearchSuggestion>()
                    val seen = mutableSetOf<String>()
                    remote.take(6).forEach { s ->
                        if (seen.add(s.lowercase())) {
                            combined.add(SearchSuggestion(id = "s_$s", query = s, isHistory = false))
                        }
                    }
                    matchingHistory.take(5).reversed().forEach { h ->
                        if (seen.add(h.lowercase())) {
                            combined.add(SearchSuggestion(id = "h_$h", query = h, isHistory = true))
                        }
                    }
                    suggestionAdapter.submitList(combined)
                    binding.tvNoSearchHistory.isVisible = combined.isEmpty()
                }
            }
        }
    }

    private fun fetchLiveSuggestions(query: String): List<String> {
        return runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val endpoint = "https://suggestqueries.google.com/complete/search?client=firefox&q=$encoded"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 2000
                readTimeout = 2000
                requestMethod = "GET"
            }
            try {
                if (conn.responseCode != 200) return emptyList()
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val root = JSONArray(body)
                val suggestions = root.optJSONArray(1) ?: return emptyList()
                val out = mutableListOf<String>()
                for (i in 0 until suggestions.length()) {
                    val s = suggestions.optString(i).trim()
                    if (s.isNotEmpty()) out.add(s)
                }
                out
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(emptyList())
    }

    private fun looksLikeUrl(input: String): Boolean {
        return input.startsWith("http://") ||
            input.startsWith("https://") ||
            (input.contains(".") && !input.contains(" "))
    }

    private fun submitSearchOrUrl(raw: String) {
        val input = raw.trim()
        if (input.isEmpty()) return

        val activeTab = tabs.firstOrNull { it.id == activeTabId }
        val isIncognito = activeTab?.isIncognito == true

        val rawTarget = when {
            input.startsWith("http://") -> {
                val host = runCatching { Uri.parse(input).host }.getOrNull()
                if (siteSettings.httpsOnlyEnabled && !AdBlocker.isLocalHost(host)) {
                    "https://" + input.removePrefix("http://")
                } else {
                    input
                }
            }
            input.startsWith("https://") -> input
            input.contains(".") && !input.contains(" ") -> {
                val scheme = if (AdBlocker.isLocalHost(input.substringBefore("/").substringBefore(":"))) {
                    "http://"
                } else {
                    "https://"
                }
                scheme + input
            }
            else -> {
                if (!isIncognito) recordSearchHistory(input)
                defaultSearchEngine.searchUrlPrefix + URLEncoder.encode(input, "UTF-8")
            }
        }

        val targetUrl = AdBlocker.cleanTrackingUrl(rawTarget)
        val targetHost = extractMainDomain(targetUrl)
        markHostAllowed(targetHost)

        setSearchOverlayVisible(false)
        if (tryOpenTelegramApp(targetUrl)) return

        tabForwardChild.remove(activeTabId)
        activeWebView()?.let { wv ->
            tabCurrentHosts[activeTabId] = targetHost
            applySiteSettingsToWebView(wv, targetHost)
            wv.loadUrl(targetUrl)
        }
    }

    private fun recordSearchHistory(query: String) {
        searchHistory.removeAll { it.equals(query, ignoreCase = true) }
        searchHistory.add(0, query)
        while (searchHistory.size > 40) searchHistory.removeAt(searchHistory.lastIndex)
        storage.saveSearchHistory(searchHistory)
    }

    // ==================== Full-Screen Tab Manager ====================

    private fun setupTabManager() {
        tabAdapter = TabAdapter(
            faviconProvider = { tabFavicons[it] },
            onTabClick = { tab ->
                if (isSelectionMode) {
                    toggleTabSelection(tab.id)
                } else {
                    activateTab(tab.id)
                    setTabManagerVisible(false)
                }
            },
            onTabLongClick = { tab ->
                if (!isSelectionMode) enterSelectionMode(tab.id) else toggleTabSelection(tab.id)
            },
            onTabClose = { tab -> closeTab(tab.id) }
        )

        groupAdapter = TabGroupAdapter(
            onGroupClick = { group -> handleGroupClick(group) },
            onGroupDelete = { group ->
                tabGroups.removeAll { it.id == group.id }
                for (i in tabs.indices) {
                    if (tabs[i].groupId == group.id) {
                        tabs[i] = tabs[i].copy(groupId = null, groupName = null)
                    }
                }
                persistState()
                refreshTabManagerUi()
            }
        )

        binding.rvTabs.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = tabAdapter
            itemAnimator = null
            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    val lm = recyclerView.layoutManager as? LinearLayoutManager ?: return
                    binding.btnScrollTop.isVisible = lm.findFirstVisibleItemPosition() > 2
                }
            })
        }

        val swipeHelper = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(
            0,
            ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT
        ) {
            override fun getSwipeDirs(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder
            ): Int {
                return if (isGridMode || isSelectionMode) 0 else super.getSwipeDirs(recyclerView, viewHolder)
            }

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean = false

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                val pos = viewHolder.bindingAdapterPosition
                if (pos in 0 until tabAdapter.itemCount) {
                    closeTab(tabAdapter.currentList[pos].id)
                }
            }
        })
        swipeHelper.attachToRecyclerView(binding.rvTabs)

        binding.rvTabGroups.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = groupAdapter
            itemAnimator = null
        }

        binding.segNormal.setOnClickListener { switchSection(TabSection.NORMAL) }
        binding.segIncognito.setOnClickListener { switchSection(TabSection.INCOGNITO) }
        binding.segGroups.setOnClickListener { switchSection(TabSection.GROUPS) }

        binding.btnTabSearch.setOnClickListener { enterTabSearchMode() }
        binding.btnCloseTabSearch.setOnClickListener { exitTabSearchMode() }
        binding.btnClearTabSearch.setOnClickListener { binding.etTabSearch.setText("") }
        binding.etTabSearch.doAfterTextChanged {
            tabSearchQuery = it?.toString().orEmpty().trim()
            refreshTabManagerUi()
        }

        binding.btnCancelSelect.setOnClickListener { exitSelectionMode() }
        binding.btnSelectGroup.setOnClickListener {
            if (selectedTabIds.isNotEmpty()) showCreateGroupDialog(selectedTabIds.toSet())
        }
        binding.btnSelectClose.setOnClickListener {
            val idsToClose = selectedTabIds.toList()
            exitSelectionMode()
            idsToClose.forEach { closeTab(it, silent = true) }
            persistState()
            refreshTabManagerUi()
        }

        binding.btnClearGroupFilter.setOnClickListener {
            activeGroupFilterId = null
            refreshTabManagerUi()
        }

        binding.btnScrollTop.setOnClickListener { binding.rvTabs.smoothScrollToPosition(0) }

        binding.btnToggleLayout.setOnClickListener { toggleLayoutMode() }
        binding.btnCleanData.setOnClickListener {
            settingsController.showClearDataDialog("Clear data", ClearDataSelection()) { sel ->
                executeClearData(sel, showToast = true)
            }
        }
        binding.btnNewTabCenter.setOnClickListener {
            when (currentSection) {
                TabSection.NORMAL -> openNewTab(incognito = false, groupId = activeGroupFilterId)
                TabSection.INCOGNITO -> openNewTab(incognito = true)
                TabSection.GROUPS -> showCreateGroupDialog(emptySet())
            }
        }
        binding.btnReturnToTab.setOnClickListener { setTabManagerVisible(false) }
        binding.btnCloseAllTabs.setOnClickListener { showCloseAllTabsDialog() }

        binding.btnTabMore.setOnClickListener { binding.tabMenuScrim.isVisible = true }
        binding.tabMenuScrim.setOnClickListener { binding.tabMenuScrim.isVisible = false }

        binding.menuRecentTabs.setOnClickListener {
            binding.tabMenuScrim.isVisible = false
            showRecentTabsDialog()
        }
        binding.menuSelectTabs.setOnClickListener {
            binding.tabMenuScrim.isVisible = false
            if (currentSection == TabSection.GROUPS) currentSection = TabSection.NORMAL
            enterSelectionMode(null)
        }
        binding.menuNewTab.setOnClickListener {
            binding.tabMenuScrim.isVisible = false
            openNewTab(incognito = false)
        }
        binding.menuNewIncognitoTab.setOnClickListener {
            binding.tabMenuScrim.isVisible = false
            openNewTab(incognito = true)
        }
        binding.menuNewTabGroup.setOnClickListener {
            binding.tabMenuScrim.isVisible = false
            showCreateGroupDialog(emptySet())
        }
        binding.menuCloseAllTabs.setOnClickListener {
            binding.tabMenuScrim.isVisible = false
            showCloseAllTabsDialog()
        }
        binding.menuDeleteData.setOnClickListener {
            binding.tabMenuScrim.isVisible = false
            settingsController.showClearDataDialog("Clear data", ClearDataSelection()) { sel ->
                executeClearData(sel, showToast = true)
            }
        }
    }

    private fun switchSection(section: TabSection) {
        currentSection = section
        if (section != TabSection.NORMAL) activeGroupFilterId = null
        exitSelectionMode()
        binding.btnScrollTop.isVisible = false
        refreshTabManagerUi()
    }

    private fun toggleLayoutMode() {
        isGridMode = !isGridMode
        tabAdapter.isGridMode = isGridMode
        binding.rvTabs.layoutManager = if (isGridMode) {
            GridLayoutManager(this, 2)
        } else {
            LinearLayoutManager(this)
        }
        binding.rvTabs.adapter = tabAdapter
        binding.btnToggleLayout.setImageResource(
            if (isGridMode) R.drawable.ic_view_list else R.drawable.ic_view_grid
        )
        refreshTabManagerUi()
    }

    private fun enterTabSearchMode() {
        isTabSearchMode = true
        if (currentSection == TabSection.GROUPS) currentSection = TabSection.NORMAL
        binding.tabTopNormalRow.isVisible = false
        binding.tabTopSelectRow.isVisible = false
        binding.tabTopSearchRow.isVisible = true
        binding.etTabSearch.requestFocus()
        showKeyboard(binding.etTabSearch)
        updateBackCallbackState()
    }

    private fun exitTabSearchMode() {
        isTabSearchMode = false
        tabSearchQuery = ""
        binding.etTabSearch.setText("")
        hideKeyboard(binding.etTabSearch)
        binding.tabTopSearchRow.isVisible = false
        binding.tabTopNormalRow.isVisible = !isSelectionMode
        refreshTabManagerUi()
        updateBackCallbackState()
    }

    private fun enterSelectionMode(initialTabId: String?) {
        isSelectionMode = true
        selectedTabIds.clear()
        if (initialTabId != null) selectedTabIds.add(initialTabId)
        tabAdapter.isSelectionMode = true
        binding.tabTopNormalRow.isVisible = false
        binding.tabTopSearchRow.isVisible = false
        binding.tabTopSelectRow.isVisible = true
        binding.tvSelectCount.text = "${selectedTabIds.size} selected"
        refreshTabManagerUi()
        updateBackCallbackState()
    }

    private fun exitSelectionMode() {
        if (!isSelectionMode) return
        isSelectionMode = false
        selectedTabIds.clear()
        tabAdapter.isSelectionMode = false
        binding.tabTopSelectRow.isVisible = false
        binding.tabTopNormalRow.isVisible = !isTabSearchMode
        refreshTabManagerUi()
        updateBackCallbackState()
    }

    private fun toggleTabSelection(tabId: String) {
        if (!selectedTabIds.add(tabId)) selectedTabIds.remove(tabId)
        binding.tvSelectCount.text = "${selectedTabIds.size} selected"
        refreshTabManagerUi()
    }

    private fun setTabManagerVisible(visible: Boolean) {
        binding.tabManagerScreen.isVisible = visible
        binding.tabMenuScrim.isVisible = false
        if (visible) {
            refreshTabManagerUi()
        } else {
            exitTabSearchMode()
            exitSelectionMode()
        }
        updateBackCallbackState()
    }

    private fun openNewTab(
        incognito: Boolean,
        groupId: String? = null,
        url: String = effectiveHomeUrl(),
        parentTabId: String? = null
    ) {
        val group = tabGroups.firstOrNull { it.id == groupId }
        val newTab = BrowserTab(
            title = if (url == effectiveHomeUrl()) defaultSearchEngine.displayName else url,
            url = url,
            isActive = true,
            isIncognito = incognito,
            groupId = group?.id,
            groupName = group?.name
        )
        tabs.add(newTab)
        if (!parentTabId.isNullOrBlank() && parentTabId != newTab.id) {
            tabBackParent[newTab.id] = parentTabId
            tabForwardChild[parentTabId] = newTab.id
        }
        activateTab(newTab.id)
        setTabManagerVisible(false)
    }

    private fun destroyTabWebView(tabId: String) {
        if (tabId == MediaController.activeMediaTabId) {
            MediaPlaybackService.stop(this)
        }
        cleanupTabNavigationLinks(tabId)
        hibernatedStates.remove(tabId)
        tabCurrentHosts.remove(tabId)
        tabBlockedCounts.remove(tabId)
        val wv = liveWebViews.remove(tabId) ?: return
        binding.webContainer.removeView(wv)
        wv.destroy()
    }

    private fun closeTab(tabId: String, silent: Boolean = false) {
        val removed = tabs.firstOrNull { it.id == tabId } ?: return
        val parentBeforeClose = getBackParentTabId(tabId)

        if (!removed.isIncognito) {
            recentClosedTabs.addFirst(removed.copy(isActive = false, isSelected = false))
            while (recentClosedTabs.size > MAX_RECENT_TABS) recentClosedTabs.removeLast()
            if (!silent && appData.isUndoCloseToastEnabled()) {
                Toast.makeText(this, "Closed tab (reopen via Recent Tabs)", Toast.LENGTH_SHORT).show()
            }
        }
        tabFavicons.remove(tabId)
        destroyTabWebView(tabId)

        val wasActive = tabId == activeTabId
        val wasIncognito = removed.isIncognito
        tabs.removeAll { it.id == tabId }

        if (tabs.isEmpty()) {
            val fresh = BrowserTab(
                title = defaultSearchEngine.displayName,
                url = effectiveHomeUrl(),
                isActive = true
            )
            tabs.add(fresh)
            activateTab(fresh.id)
        } else if (wasActive) {
            val fallback = tabs.firstOrNull { it.id == parentBeforeClose }
                ?: tabs.lastOrNull { it.isIncognito == wasIncognito }
                ?: tabs.last()
            activateTab(fallback.id)
        }

        if (!silent) {
            persistState()
            refreshTabManagerUi()
        }
    }

    private fun showCloseAllTabsDialog() {
        val isIncognitoSection = currentSection == TabSection.INCOGNITO
        val title = if (isIncognitoSection) "Close all Incognito tabs?" else "Close all tabs?"
        val msg = if (isIncognitoSection) {
            "All private tabs and session data will be cleared immediately."
        } else {
            "Your closed groups can be reopened from the Tab groups section."
        }

        showGlassConfirmDialog(title, msg) {
            if (isIncognitoSection) {
                tabs.filter { it.isIncognito }.forEach {
                    tabFavicons.remove(it.id)
                    destroyTabWebView(it.id)
                }
                tabs.removeAll { it.isIncognito }
            } else {
                for (i in tabGroups.indices) {
                    val g = tabGroups[i]
                    val groupTabs = tabs.filter { !it.isIncognito && it.groupId == g.id }
                    if (groupTabs.isNotEmpty()) {
                        tabGroups[i] = g.copy(
                            openTabCount = 0,
                            closedTabs = groupTabs.map { it.copy(isActive = false, isSelected = false) }
                        )
                    }
                }
                val normalTabs = tabs.filter { !it.isIncognito }
                normalTabs.forEach { tab ->
                    recentClosedTabs.addFirst(tab.copy(isActive = false, isSelected = false))
                    tabFavicons.remove(tab.id)
                    destroyTabWebView(tab.id)
                }
                while (recentClosedTabs.size > MAX_RECENT_TABS) recentClosedTabs.removeLast()
                tabs.removeAll { !it.isIncognito }
            }

            if (tabs.isEmpty()) {
                val fresh = BrowserTab(
                    title = defaultSearchEngine.displayName,
                    url = effectiveHomeUrl(),
                    isActive = true
                )
                tabs.add(fresh)
                activateTab(fresh.id)
            } else if (tabs.none { it.id == activeTabId }) {
                activateTab(tabs.last().id)
            }

            activeGroupFilterId = null
            persistState()
            refreshTabManagerUi()
        }
    }

    private fun showRecentTabsDialog() {
        if (recentClosedTabs.isEmpty()) {
            Toast.makeText(this, "No recently closed tabs", Toast.LENGTH_SHORT).show()
            return
        }
        val items = recentClosedTabs
            .map { "${it.title.ifBlank { "Untitled" }}\n${it.displayHost()}" }
            .toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("Recent Tabs")
            .setItems(items) { _, which ->
                val tab = recentClosedTabs.elementAtOrNull(which) ?: return@setItems
                recentClosedTabs.remove(tab)
                openNewTab(incognito = false, groupId = tab.groupId, url = tab.url)
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showCreateGroupDialog(tabIdsToAssign: Set<String>) {
        val input = EditText(this).apply {
            hint = "Group name (e.g. Study, Dev)"
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_primary))
            setHintTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_secondary))
            setPadding(48, 32, 48, 32)
        }
        AlertDialog.Builder(this)
            .setTitle("New tab group")
            .setView(input)
            .setPositiveButton("Create") { _, _ ->
                val name = input.text.toString().trim().ifBlank { "Group ${tabGroups.size + 1}" }
                val group = TabGroup(name = name)
                tabGroups.add(group)
                if (tabIdsToAssign.isNotEmpty()) {
                    for (i in tabs.indices) {
                        if (tabs[i].id in tabIdsToAssign && !tabs[i].isIncognito) {
                            tabs[i] = tabs[i].copy(groupId = group.id, groupName = group.name)
                        }
                    }
                    exitSelectionMode()
                }
                persistState()
                refreshTabManagerUi()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun handleGroupClick(group: TabGroup) {
        val openInGroup = tabs.filter { !it.isIncognito && it.groupId == group.id }
        if (openInGroup.isNotEmpty()) {
            activeGroupFilterId = group.id
            currentSection = TabSection.NORMAL
            refreshTabManagerUi()
        } else if (group.closedTabs.isNotEmpty()) {
            val reopened = group.closedTabs.map {
                it.copy(groupId = group.id, groupName = group.name, isActive = false)
            }
            tabs.addAll(reopened)
            val idx = tabGroups.indexOfFirst { it.id == group.id }
            if (idx != -1) tabGroups[idx] = group.copy(closedTabs = emptyList())
            activeGroupFilterId = group.id
            currentSection = TabSection.NORMAL
            persistState()
            refreshTabManagerUi()
            Toast.makeText(this, "Reopened ${group.name}", Toast.LENGTH_SHORT).show()
        } else {
            openNewTab(incognito = false, groupId = group.id)
        }
    }

    private fun showGlassConfirmDialog(title: String, message: String, onConfirm: () -> Unit) {
        val dialogBinding = DialogNexusConfirmBinding.inflate(layoutInflater)
        dialogBinding.tvDialogTitle.text = title
        dialogBinding.tvDialogMessage.text = message

        val dialog = AlertDialog.Builder(this)
            .setView(dialogBinding.root)
            .create()

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialogBinding.btnDialogCancel.setOnClickListener { dialog.dismiss() }
        dialogBinding.btnDialogConfirm.setOnClickListener {
            dialog.dismiss()
            onConfirm()
        }
        dialog.show()
    }

    private fun storeFaviconForTab(tabId: String, icon: Bitmap) {
        tabFavicons[tabId] = icon
        val idx = tabs.indexOfFirst { it.id == tabId }
        if (idx != -1) {
            tabs[idx] = tabs[idx].copy(faviconVersion = tabs[idx].faviconVersion + 1)
            if (binding.tabManagerScreen.isVisible) refreshTabManagerUi()
        }
    }

    private fun updateTabMeta(tabId: String, title: String? = null, url: String? = null) {
        val index = tabs.indexOfFirst { it.id == tabId }
        if (index != -1) {
            val current = tabs[index]
            tabs[index] = current.copy(
                title = title?.takeIf { it.isNotBlank() } ?: current.title,
                url = url?.takeIf { it.isNotBlank() } ?: current.url
            )
            if (binding.tabManagerScreen.isVisible) refreshTabManagerUi()
        }
    }

    private fun refreshTabManagerUi() {
        val normalCount = tabs.count { !it.isIncognito }
        val incognitoCount = tabs.count { it.isIncognito }

        for (i in tabs.indices) {
            val t = tabs[i]
            tabs[i] = t.copy(
                isActive = t.id == activeTabId,
                isSelected = t.id in selectedTabIds
            )
        }

        val activeTabIsIncognito = tabs.firstOrNull { it.id == activeTabId }?.isIncognito == true
        binding.tvTabCount.text = (if (activeTabIsIncognito) incognitoCount else normalCount).toString()
        binding.tvSegNormalCount.text = normalCount.toString()
        binding.tvBottomTabCount.text = when (currentSection) {
            TabSection.INCOGNITO -> incognitoCount.toString()
            else -> normalCount.toString()
        }

        binding.segNormal.setBackgroundResource(
            if (currentSection == TabSection.NORMAL) R.drawable.bg_segmented_active else 0
        )
        binding.segIncognito.setBackgroundResource(
            if (currentSection == TabSection.INCOGNITO) R.drawable.bg_segmented_active else 0
        )
        binding.segGroups.setBackgroundResource(
            if (currentSection == TabSection.GROUPS) R.drawable.bg_segmented_active else 0
        )

        val bgColor = ContextCompat.getColor(
            this,
            if (currentSection == TabSection.INCOGNITO) R.color.bg_incognito else R.color.bg_base
        )
        binding.tabManagerScreen.setBackgroundColor(bgColor)

        val activeGroup = tabGroups.firstOrNull { it.id == activeGroupFilterId }
        binding.groupFilterBanner.isVisible =
            currentSection == TabSection.NORMAL && activeGroup != null
        if (activeGroup != null) {
            binding.tvActiveGroupFilter.text = "Group: ${activeGroup.name}"
        }

        if (currentSection == TabSection.GROUPS) {
            binding.rvTabs.isVisible = false
            binding.rvTabGroups.isVisible = true
            binding.btnScrollTop.isVisible = false

            val updatedGroups = tabGroups.map { g ->
                g.copy(openTabCount = tabs.count { !it.isIncognito && it.groupId == g.id })
            }
            tabGroups.clear()
            tabGroups.addAll(updatedGroups)
            groupAdapter.submitList(updatedGroups.toList())

            binding.emptyTabsState.isVisible = updatedGroups.isEmpty()
            binding.tvEmptyTitle.text = "No tab groups yet"
            binding.tvEmptySubtitle.text = "Tap + below to organize tabs into groups"
        } else {
            binding.rvTabGroups.isVisible = false
            binding.rvTabs.isVisible = true

            val isIncognito = currentSection == TabSection.INCOGNITO
            var filtered = tabs.filter { it.isIncognito == isIncognito }
            if (!isIncognito && activeGroupFilterId != null) {
                filtered = filtered.filter { it.groupId == activeGroupFilterId }
            }
            if (tabSearchQuery.isNotBlank()) {
                filtered = filtered.filter {
                    it.title.contains(tabSearchQuery, ignoreCase = true) ||
                        it.url.contains(tabSearchQuery, ignoreCase = true)
                }
            }

            tabAdapter.submitList(filtered.toList())
            binding.emptyTabsState.isVisible = filtered.isEmpty()
            if (tabSearchQuery.isNotBlank()) {
                binding.tvEmptyTitle.text = "No matching tabs"
                binding.tvEmptySubtitle.text = "Try a different keyword or domain"
            } else {
                binding.tvEmptyTitle.text = "You'll find your tabs here"
                binding.tvEmptySubtitle.text = "Open tabs to visit different pages at the same time"
            }
        }
    }

    private fun updateNavButtons() {
        binding.btnBack.alpha = if (canNavigateBack()) 1.0f else 0.35f
        binding.btnForward.alpha = if (canNavigateForward()) 1.0f else 0.35f
        updateBackCallbackState()
    }

    private fun showKeyboard(view: View) {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun hideKeyboard(view: View) {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(view.windowToken, 0)
    }

    override fun onDestroy() {
        activeRedirectDialog?.dismiss()
        exitFullscreenVideo()
        CookieManager.getInstance().flush()
        persistState()
        MediaPlaybackService.stop(this)
        MediaController.detach()
        suggestExecutor.shutdownNow()
        engineIconLoader.shutdown()
        siteIconFetcher.shutdown()
        binding.webContainer.removeAllViews()
        liveWebViews.values.forEach { it.destroy() }
        liveWebViews.clear()
        super.onDestroy()
    }
}
