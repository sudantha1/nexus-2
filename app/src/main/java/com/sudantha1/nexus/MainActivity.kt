package com.sudantha1.nexus

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.sudantha1.nexus.databinding.ActivityMainBinding
import com.sudantha1.nexus.databinding.DialogNexusConfirmBinding
import com.sudantha1.nexus.model.BrowserTab
import com.sudantha1.nexus.model.TabGroup
import com.sudantha1.nexus.model.TabSection
import com.sudantha1.nexus.ui.TabAdapter
import com.sudantha1.nexus.ui.TabGroupAdapter
import java.net.URLEncoder

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var webView: WebView
    private lateinit var tabAdapter: TabAdapter
    private lateinit var groupAdapter: TabGroupAdapter
    private lateinit var backCallback: OnBackPressedCallback

    private val tabs = mutableListOf<BrowserTab>()
    private val recentClosedTabs = ArrayDeque<BrowserTab>()
    private val tabGroups = mutableListOf<TabGroup>()
    private val tabFavicons = mutableMapOf<String, Bitmap>()
    private val selectedTabIds = mutableSetOf<String>()

    private var activeTabId: String = ""
    private var currentSection: TabSection = TabSection.NORMAL
    private var activeGroupFilterId: String? = null
    private var tabSearchQuery: String = ""
    private var isTabSearchMode: Boolean = false
    private var isSelectionMode: Boolean = false
    private var isGridMode: Boolean = false
    private var isPageLoading: Boolean = false

    companion object {
        private const val HOME_URL = "https://www.google.com"
        private const val MAX_RECENT_TABS = 25
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        enableHighRefreshRate()
        setupEdgeToEdgeInsets()
        setupPredictiveBack()
        setupTabManager()
        createAndAttachWebView()
        setupBottomBarControls()

        val initialTab = BrowserTab(title = "Google", url = HOME_URL, isActive = true)
        tabs.add(initialTab)
        activeTabId = initialTab.id
        applyPrivacyModeForActiveTab()
        refreshTabManagerUi()
        webView.loadUrl(HOME_URL)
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
                    binding.tabMenuScrim.isVisible -> binding.tabMenuScrim.isVisible = false
                    isTabSearchMode -> exitTabSearchMode()
                    isSelectionMode -> exitSelectionMode()
                    activeGroupFilterId != null && binding.tabManagerScreen.isVisible -> {
                        activeGroupFilterId = null
                        refreshTabManagerUi()
                    }
                    binding.tabManagerScreen.isVisible -> setTabManagerVisible(false)
                    webView.canGoBack() -> webView.goBack()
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
        backCallback.isEnabled = binding.tabManagerScreen.isVisible ||
            (::webView.isInitialized && webView.canGoBack())
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createAndAttachWebView() {
        binding.webContainer.removeAllViews()
        webView = WebView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.parseColor("#0B0D10"))
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                useWideViewPort = true
                loadWithOverviewMode = true
                setSupportZoom(true)
                builtInZoomControls = true
                displayZoomControls = false
                mediaPlaybackRequiresUserGesture = false
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            }

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val uri = request?.url ?: return false
                    val scheme = uri.scheme?.lowercase() ?: return false
                    if (scheme == "http" || scheme == "https") return false
                    runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                    return true
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    isPageLoading = true
                    binding.progressBar.isVisible = true
                    binding.btnReload.setImageResource(R.drawable.ic_close)
                    if (!url.isNullOrBlank()) {
                        updateActiveTab(url = url)
                        if (!binding.urlInput.hasFocus()) binding.urlInput.setText(url)
                    }
                    if (favicon != null) storeFaviconForActiveTab(favicon)
                    updateNavButtons()
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    isPageLoading = false
                    binding.progressBar.isVisible = false
                    binding.btnReload.setImageResource(R.drawable.ic_refresh)
                    if (!url.isNullOrBlank()) {
                        updateActiveTab(title = view?.title, url = url)
                        if (!binding.urlInput.hasFocus()) binding.urlInput.setText(url)
                    }
                    updateNavButtons()
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: RenderProcessGoneDetail?
                ): Boolean {
                    val currentUrl = tabs.firstOrNull { it.id == activeTabId }?.url ?: HOME_URL
                    runCatching {
                        binding.webContainer.removeAllViews()
                        view?.destroy()
                    }
                    createAndAttachWebView()
                    applyPrivacyModeForActiveTab()
                    webView.loadUrl(currentUrl)
                    return true
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    binding.progressBar.progress = newProgress
                    binding.progressBar.isVisible = newProgress in 1..99
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    if (!title.isNullOrBlank()) updateActiveTab(title = title)
                }

                override fun onReceivedIcon(view: WebView?, icon: Bitmap?) {
                    if (icon != null) storeFaviconForActiveTab(icon)
                }
            }
        }
        binding.webContainer.addView(webView)
    }

    private fun storeFaviconForActiveTab(icon: Bitmap) {
        val id = activeTabId
        if (id.isBlank()) return
        tabFavicons[id] = icon
        val idx = tabs.indexOfFirst { it.id == id }
        if (idx != -1) {
            tabs[idx] = tabs[idx].copy(faviconVersion = tabs[idx].faviconVersion + 1)
            if (binding.tabManagerScreen.isVisible) refreshTabManagerUi()
        }
    }

    private fun setupBottomBarControls() {
        binding.btnBack.setOnClickListener { if (webView.canGoBack()) webView.goBack() }
        binding.btnForward.setOnClickListener { if (webView.canGoForward()) webView.goForward() }
        binding.btnReload.setOnClickListener {
            if (isPageLoading) webView.stopLoading() else webView.reload()
        }
        binding.btnTabsContainer.setOnClickListener {
            val active = tabs.firstOrNull { it.id == activeTabId }
            currentSection = if (active?.isIncognito == true) TabSection.INCOGNITO else TabSection.NORMAL
            setTabManagerVisible(true)
        }

        binding.urlInput.setOnEditorActionListener { _, actionId, event ->
            val isEnter = event?.keyCode == KeyEvent.KEYCODE_ENTER &&
                event.action == KeyEvent.ACTION_DOWN
            if (actionId == EditorInfo.IME_ACTION_GO || isEnter) {
                loadUserInput(binding.urlInput.text.toString())
                hideKeyboard(binding.urlInput)
                binding.urlInput.clearFocus()
                true
            } else {
                false
            }
        }
    }

    private fun setupTabManager() {
        tabAdapter = TabAdapter(
            faviconProvider = { tabFavicons[it] },
            onTabClick = { tab ->
                if (isSelectionMode) {
                    toggleTabSelection(tab.id)
                } else {
                    switchToTab(tab.id)
                    setTabManagerVisible(false)
                }
            },
            onTabLongClick = { tab ->
                if (!isSelectionMode) {
                    enterSelectionMode(tab.id)
                } else {
                    toggleTabSelection(tab.id)
                }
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

        // Smooth Swipe-to-Close in List Mode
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

        // Top Segmented Switcher
        binding.segNormal.setOnClickListener { switchSection(TabSection.NORMAL) }
        binding.segIncognito.setOnClickListener { switchSection(TabSection.INCOGNITO) }
        binding.segGroups.setOnClickListener { switchSection(TabSection.GROUPS) }

        // Search Bar
        binding.btnTabSearch.setOnClickListener { enterTabSearchMode() }
        binding.btnCloseTabSearch.setOnClickListener { exitTabSearchMode() }
        binding.btnClearTabSearch.setOnClickListener { binding.etTabSearch.setText("") }
        binding.etTabSearch.doAfterTextChanged {
            tabSearchQuery = it?.toString().orEmpty().trim()
            refreshTabManagerUi()
        }

        // Multi-Select Controls
        binding.btnCancelSelect.setOnClickListener { exitSelectionMode() }
        binding.btnSelectGroup.setOnClickListener {
            if (selectedTabIds.isNotEmpty()) {
                showCreateGroupDialog(selectedTabIds.toSet())
            }
        }
        binding.btnSelectClose.setOnClickListener {
            val idsToClose = selectedTabIds.toList()
            exitSelectionMode()
            idsToClose.forEach { closeTab(it, silent = true) }
            refreshTabManagerUi()
        }

        // Active Group Filter
        binding.btnClearGroupFilter.setOnClickListener {
            activeGroupFilterId = null
            refreshTabManagerUi()
        }

        // Jump to top
        binding.btnScrollTop.setOnClickListener {
            binding.rvTabs.smoothScrollToPosition(0)
        }

        // Bottom 5 Controls
        binding.btnToggleLayout.setOnClickListener { toggleLayoutMode() }
        binding.btnCleanData.setOnClickListener { showDeleteBrowsingDataDialog() }
        binding.btnNewTabCenter.setOnClickListener {
            when (currentSection) {
                TabSection.NORMAL -> openNewTab(incognito = false, groupId = activeGroupFilterId)
                TabSection.INCOGNITO -> openNewTab(incognito = true)
                TabSection.GROUPS -> showCreateGroupDialog(emptySet())
            }
        }
        binding.btnReturnToTab.setOnClickListener { setTabManagerVisible(false) }
        binding.btnCloseAllTabs.setOnClickListener { showCloseAllTabsDialog() }

        // Overflow 3-dot Menu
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
            showDeleteBrowsingDataDialog()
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
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(binding.etTabSearch, InputMethodManager.SHOW_IMPLICIT)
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
            hideKeyboard(binding.urlInput)
            binding.urlInput.clearFocus()
            refreshTabManagerUi()
        } else {
            exitTabSearchMode()
            exitSelectionMode()
        }
        updateBackCallbackState()
    }

    private fun openNewTab(incognito: Boolean, groupId: String? = null, url: String = HOME_URL) {
        val group = tabGroups.firstOrNull { it.id == groupId }
        val newTab = BrowserTab(
            title = if (url == HOME_URL) "Google" else url,
            url = url,
            isActive = true,
            isIncognito = incognito,
            groupId = group?.id,
            groupName = group?.name
        )
        tabs.add(newTab)
        switchToTab(newTab.id)
        setTabManagerVisible(false)
    }

    private fun switchToTab(tabId: String) {
        val target = tabs.firstOrNull { it.id == tabId } ?: return
        activeTabId = tabId
        applyPrivacyModeForActiveTab()
        refreshTabManagerUi()
        binding.urlInput.setText(target.url)
        webView.loadUrl(target.url)
    }

    private fun applyPrivacyModeForActiveTab() {
        val active = tabs.firstOrNull { it.id == activeTabId }
        val isIncognito = active?.isIncognito == true
        CookieManager.getInstance().setAcceptCookie(!isIncognito)
        if (::webView.isInitialized) {
            webView.settings.cacheMode = if (isIncognito) {
                WebSettings.LOAD_NO_CACHE
            } else {
                WebSettings.LOAD_DEFAULT
            }
        }
    }

    private fun closeTab(tabId: String, silent: Boolean = false) {
        val removed = tabs.firstOrNull { it.id == tabId } ?: return
        if (!removed.isIncognito) {
            recentClosedTabs.addFirst(removed.copy(isActive = false, isSelected = false))
            while (recentClosedTabs.size > MAX_RECENT_TABS) recentClosedTabs.removeLast()
        }
        tabFavicons.remove(tabId)
        val wasActive = tabId == activeTabId
        val wasIncognito = removed.isIncognito
        tabs.removeAll { it.id == tabId }

        if (wasIncognito && tabs.none { it.isIncognito }) {
            webView.clearCache(true)
            webView.clearFormData()
        }

        if (tabs.isEmpty()) {
            val fresh = BrowserTab(title = "Google", url = HOME_URL, isActive = true)
            tabs.add(fresh)
            activeTabId = fresh.id
            applyPrivacyModeForActiveTab()
            webView.loadUrl(HOME_URL)
        } else if (wasActive) {
            val fallback = tabs.lastOrNull { it.isIncognito == wasIncognito } ?: tabs.last()
            switchToTab(fallback.id)
        }

        if (!silent) refreshTabManagerUi()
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
                tabs.filter { it.isIncognito }.forEach { tabFavicons.remove(it.id) }
                tabs.removeAll { it.isIncognito }
                webView.clearCache(true)
                webView.clearFormData()
            } else {
                // Archive grouped tabs so groups can be reopened later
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
                }
                while (recentClosedTabs.size > MAX_RECENT_TABS) recentClosedTabs.removeLast()
                tabs.removeAll { !it.isIncognito }
            }

            if (tabs.isEmpty()) {
                val fresh = BrowserTab(title = "Google", url = HOME_URL, isActive = true)
                tabs.add(fresh)
                activeTabId = fresh.id
                applyPrivacyModeForActiveTab()
                webView.loadUrl(HOME_URL)
            } else if (tabs.none { it.id == activeTabId }) {
                switchToTab(tabs.last().id)
            }

            activeGroupFilterId = null
            refreshTabManagerUi()
        }
    }

    private fun showDeleteBrowsingDataDialog() {
        showGlassConfirmDialog(
            title = "Delete browsing data?",
            message = "This will clear WebView cache, cookies, site storage, and recently closed tabs."
        ) {
            webView.clearCache(true)
            webView.clearHistory()
            webView.clearFormData()
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            WebStorage.getInstance().deleteAllData()
            recentClosedTabs.clear()
            Toast.makeText(this, "Browsing data cleared", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showRecentTabsDialog() {
        if (recentClosedTabs.isEmpty()) {
            Toast.makeText(this, "No recently closed tabs", Toast.LENGTH_SHORT).show()
            return
        }
        val items = recentClosedTabs.map { "${it.title.ifBlank { "Untitled" }}\n${it.displayHost()}" }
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
            // Reopen closed group tabs
            val reopened = group.closedTabs.map {
                it.copy(groupId = group.id, groupName = group.name, isActive = false)
            }
            tabs.addAll(reopened)
            val idx = tabGroups.indexOfFirst { it.id == group.id }
            if (idx != -1) tabGroups[idx] = group.copy(closedTabs = emptyList())
            activeGroupFilterId = group.id
            currentSection = TabSection.NORMAL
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

    private fun updateActiveTab(title: String? = null, url: String? = null) {
        val index = tabs.indexOfFirst { it.id == activeTabId }
        if (index != -1) {
            val current = tabs[index]
            tabs[index] = current.copy(
                title = title?.takeIf { it.isNotBlank() } ?: current.title,
                url = url?.takeIf { it.isNotBlank() } ?: current.url
            )
            refreshTabManagerUi()
        }
    }

    private fun refreshTabManagerUi() {
        val normalCount = tabs.count { !it.isIncognito }
        val incognitoCount = tabs.count { it.isIncognito }

        // Sync active & selection flags
        for (i in tabs.indices) {
            val t = tabs[i]
            tabs[i] = t.copy(
                isActive = t.id == activeTabId,
                isSelected = t.id in selectedTabIds
            )
        }

        // Update counts
        val activeTabIsIncognito = tabs.firstOrNull { it.id == activeTabId }?.isIncognito == true
        binding.tvTabCount.text = (if (activeTabIsIncognito) incognitoCount else normalCount).toString()
        binding.tvSegNormalCount.text = normalCount.toString()
        binding.tvBottomTabCount.text = when (currentSection) {
            TabSection.INCOGNITO -> incognitoCount.toString()
            else -> normalCount.toString()
        }

        // Update section pill highlight & subtle background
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

        // Group filter banner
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

    private fun loadUserInput(raw: String) {
        val input = raw.trim()
        if (input.isEmpty()) return
        val url = when {
            input.startsWith("http://") || input.startsWith("https://") -> input
            input.contains(".") && !input.contains(" ") -> "https://$input"
            else -> "https://www.google.com/search?q=${URLEncoder.encode(input, "UTF-8")}"
        }
        webView.loadUrl(url)
    }

    private fun updateNavButtons() {
        binding.btnBack.alpha = if (webView.canGoBack()) 1.0f else 0.35f
        binding.btnForward.alpha = if (webView.canGoForward()) 1.0f else 0.35f
        updateBackCallbackState()
    }

    private fun hideKeyboard(view: View) {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(view.windowToken, 0)
    }

    override fun onDestroy() {
        binding.webContainer.removeAllViews()
        if (::webView.isInitialized) webView.destroy()
        super.onDestroy()
    }
}
