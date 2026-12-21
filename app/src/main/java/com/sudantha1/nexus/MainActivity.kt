package com.sudantha1.nexus

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.LinearLayoutManager
import com.sudantha1.nexus.databinding.ActivityMainBinding
import com.sudantha1.nexus.model.BrowserTab
import com.sudantha1.nexus.ui.TabAdapter
import java.net.URLEncoder

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var webView: WebView
    private lateinit var tabAdapter: TabAdapter
    private lateinit var backCallback: OnBackPressedCallback

    private val tabs = mutableListOf<BrowserTab>()
    private var activeTabId: String = ""
    private var isPageLoading: Boolean = false

    companion object {
        private const val HOME_URL = "https://www.google.com"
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
        setupTabSwitcher()
        createAndAttachWebView()
        setupBottomBarControls()

        val initialTab = BrowserTab(title = "Google", url = HOME_URL, isActive = true)
        tabs.add(initialTab)
        activeTabId = initialTab.id
        refreshTabsUi()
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
            binding.tabSheetCard.updatePadding(bottom = systemBars.bottom)
            WindowInsetsCompat.CONSUMED
        }
    }

    private fun setupPredictiveBack() {
        backCallback = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                when {
                    binding.tabSheetScrim.isVisible -> setTabSheetVisible(false)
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
        backCallback.isEnabled = binding.tabSheetScrim.isVisible ||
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
                    if (scheme == "http" || scheme == "https") {
                        return false
                    }
                    runCatching {
                        startActivity(Intent(Intent.ACTION_VIEW, uri))
                    }
                    return true
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    isPageLoading = true
                    binding.progressBar.isVisible = true
                    binding.btnReload.setImageResource(R.drawable.ic_close)
                    if (!url.isNullOrBlank()) {
                        updateActiveTab(url = url)
                        if (!binding.urlInput.hasFocus()) {
                            binding.urlInput.setText(url)
                        }
                    }
                    updateNavButtons()
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    isPageLoading = false
                    binding.progressBar.isVisible = false
                    binding.btnReload.setImageResource(R.drawable.ic_refresh)
                    if (!url.isNullOrBlank()) {
                        updateActiveTab(title = view?.title, url = url)
                        if (!binding.urlInput.hasFocus()) {
                            binding.urlInput.setText(url)
                        }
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
                    if (!title.isNullOrBlank()) {
                        updateActiveTab(title = title)
                    }
                }
            }
        }
        binding.webContainer.addView(webView)
    }

    private fun setupBottomBarControls() {
        binding.btnBack.setOnClickListener {
            if (webView.canGoBack()) webView.goBack()
        }

        binding.btnForward.setOnClickListener {
            if (webView.canGoForward()) webView.goForward()
        }

        binding.btnReload.setOnClickListener {
            if (isPageLoading) webView.stopLoading() else webView.reload()
        }

        binding.btnTabsContainer.setOnClickListener {
            setTabSheetVisible(!binding.tabSheetScrim.isVisible)
        }

        binding.urlInput.setOnEditorActionListener { _, actionId, event ->
            val isEnter = event?.keyCode == KeyEvent.KEYCODE_ENTER &&
                event.action == KeyEvent.ACTION_DOWN
            if (actionId == EditorInfo.IME_ACTION_GO || isEnter) {
                loadUserInput(binding.urlInput.text.toString())
                hideKeyboard()
                binding.urlInput.clearFocus()
                true
            } else {
                false
            }
        }
    }

    private fun setupTabSwitcher() {
        tabAdapter = TabAdapter(
            onTabClick = { tab ->
                switchToTab(tab.id)
                setTabSheetVisible(false)
            },
            onTabClose = { tab ->
                closeTab(tab.id)
            }
        )

        binding.rvTabs.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = tabAdapter
            setHasFixedSize(true)
            itemAnimator = null
        }

        binding.tabSheetScrim.setOnClickListener { setTabSheetVisible(false) }
        binding.btnNewTab.setOnClickListener {
            val newTab = BrowserTab(title = "Google", url = HOME_URL, isActive = true)
            tabs.add(newTab)
            switchToTab(newTab.id)
            setTabSheetVisible(false)
        }
    }

    private fun setTabSheetVisible(visible: Boolean) {
        binding.tabSheetScrim.isVisible = visible
        if (visible) {
            hideKeyboard()
            binding.urlInput.clearFocus()
            refreshTabsUi()
        }
        updateBackCallbackState()
    }

    private fun switchToTab(tabId: String) {
        activeTabId = tabId
        val target = tabs.firstOrNull { it.id == tabId } ?: return
        refreshTabsUi()
        binding.urlInput.setText(target.url)
        webView.loadUrl(target.url)
    }

    private fun closeTab(tabId: String) {
        if (tabs.size <= 1) {
            tabs[0] = BrowserTab(title = "Google", url = HOME_URL, isActive = true)
            activeTabId = tabs[0].id
            refreshTabsUi()
            webView.loadUrl(HOME_URL)
            setTabSheetVisible(false)
            return
        }
        val wasActive = tabId == activeTabId
        tabs.removeAll { it.id == tabId }
        if (wasActive) {
            val next = tabs.last()
            switchToTab(next.id)
        } else {
            refreshTabsUi()
        }
    }

    private fun updateActiveTab(title: String? = null, url: String? = null) {
        val index = tabs.indexOfFirst { it.id == activeTabId }
        if (index != -1) {
            val current = tabs[index]
            tabs[index] = current.copy(
                title = title?.takeIf { it.isNotBlank() } ?: current.title,
                url = url?.takeIf { it.isNotBlank() } ?: current.url
            )
            refreshTabsUi()
        }
    }

    private fun refreshTabsUi() {
        val updated = tabs.map { it.copy(isActive = it.id == activeTabId) }
        tabs.clear()
        tabs.addAll(updated)
        tabAdapter.submitList(updated.toList())
        binding.tvTabCount.text = tabs.size.toString()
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

    private fun hideKeyboard() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(binding.urlInput.windowToken, 0)
    }

    override fun onDestroy() {
        binding.webContainer.removeAllViews()
        if (::webView.isInitialized) {
            webView.destroy()
        }
        super.onDestroy()
    }
}
