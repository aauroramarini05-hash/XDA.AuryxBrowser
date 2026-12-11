package com.xdustatom.auryxbrowser.activities

import android.annotation.SuppressLint
import android.app.UiModeManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Message
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomnavigation.BottomNavigationView
import android.content.res.ColorStateList
import com.google.android.material.button.MaterialButton
import com.xdustatom.auryxbrowser.BuildConfig
import com.xdustatom.auryxbrowser.R
import com.xdustatom.auryxbrowser.fragments.AuryxToolsFragment
import com.xdustatom.auryxbrowser.fragments.BookmarksFragment
import com.xdustatom.auryxbrowser.fragments.HistoryFragment
import com.xdustatom.auryxbrowser.fragments.SettingsFragment
import com.xdustatom.auryxbrowser.remote.RemoteConfigRepository
import com.xdustatom.auryxbrowser.playservices.GoogleServices
import com.xdustatom.auryxbrowser.tabs.BrowserTab
import com.xdustatom.auryxbrowser.tabs.TabsAdapter
import com.xdustatom.auryxbrowser.tabs.TabsRepository
import com.xdustatom.auryxbrowser.ui.animateEntrance
import com.xdustatom.auryxbrowser.ui.applyPressAnimation
import com.xdustatom.auryxbrowser.ui.crossfadeVisible
import com.xdustatom.auryxbrowser.utils.AuryxTurbo
import com.xdustatom.auryxbrowser.utils.AuryxWhatsNew
import com.xdustatom.auryxbrowser.utils.LocaleHelper
import com.xdustatom.auryxbrowser.utils.NetworkUtils
import com.xdustatom.auryxbrowser.utils.TrackingBlocklist
import com.xdustatom.auryxbrowser.utils.UpdateChecker
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream
import java.net.URLEncoder

class MainActivity : AppCompatActivity() {
    private data class HomeLink(
        val title: String,
        val url: String,
        val iconRes: Int
    )

    private data class ShortcutEntry(
        val viewId: Int,
        val link: HomeLink
    )

    companion object {
        // Legacy mirror; update checks now use GitHub Releases
        // (see utils/UpdateChecker) and no longer scrape Uptodown.
        const val UPDATE_SITE = "https://auryxbrowser.it.uptodown.com/android"
        const val DEFAULT_HOME = "https://duckduckgo.com/"

        const val PREFS = "auryx_prefs"
        const val KEY_HOME = "home_url"
        const val KEY_DESKTOP_MODE = "desktop_mode"
        const val KEY_SEARCH_ENGINE = "search_engine"
        const val KEY_APP_LANGUAGE = "app_language"
        const val KEY_JAVASCRIPT_ENABLED = "javascript_enabled"
        const val KEY_LOAD_IMAGES = "load_images"
        const val KEY_THEME_ACCENT = "theme_accent"
        const val KEY_PERFORMANCE_MODE = "performance_mode"
        const val KEY_DATA_SAVER = "data_saver"

        private const val KEY_WEBVIEW_STATE = "webview_state"
    }

    private lateinit var urlBar: EditText
    private var homeSearchBar: EditText? = null
    private lateinit var btnRefresh: ImageButton
    private lateinit var btnMenu: ImageButton
    private var btnQuickTools: View? = null
    private var btnTabs: View? = null
    private var tabsCount: TextView? = null

    private lateinit var webView: WebView
    private lateinit var bottomNav: BottomNavigationView
    private var progressBar: ProgressBar? = null

    private lateinit var homeContainer: View
    private lateinit var webViewContainer: View
    private lateinit var fragmentContainer: View

    private var desktopModeEnabled = false
    private var isTvDevice = false

    private var findQuery: String = ""
    private var findActive: Boolean = false

    private lateinit var store: BrowserStore
    private lateinit var remoteConfigRepository: RemoteConfigRepository
    private var restoredWebState: Bundle? = null

    private lateinit var tabsRepository: TabsRepository
    private var tabs: MutableList<BrowserTab> = mutableListOf()
    private var selectedTabId: Long = -1L

    private var pageLoadStartedAt: Long = 0L
    private var lastPageLoadTimeMs: Long = 0L


    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.applyLocale(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        store = BrowserStore(this)
        remoteConfigRepository = RemoteConfigRepository(this)
        tabsRepository = TabsRepository(this)
        tabs = tabsRepository.getTabs()
        selectedTabId = tabsRepository.getSelectedTabId().takeIf { it != -1L } ?: tabs.first().id
        restoredWebState = savedInstanceState?.getBundle(KEY_WEBVIEW_STATE)

        bindViews()
        applyAccentTheme()

        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        desktopModeEnabled = prefs.getBoolean(KEY_DESKTOP_MODE, false)

        isTvDevice = isRunningOnTv()
        if (isTvDevice) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }

        setupTopButtons()
        setupBottomNav()
        setupWebView()
        setupUrlInputs()
        setupHomeSearch()
        setupHomeSurface()
        optimizeForTv()
        attachMicroAnimations()

        // "What's New" changelog, once per version. Guarded so it can
        // never break startup; only on a fresh launch, not on rotation.
        if (savedInstanceState == null) {
            try {
                AuryxWhatsNew.showIfNeeded(this)
            } catch (_: Exception) {
                // Ignore: the changelog must never break startup.
            }
        }

        lifecycleScope.launch {
            runCatching { remoteConfigRepository.refresh() }
        }

        if (savedInstanceState == null) {
            showBrowser()
            val selected = tabs.firstOrNull { it.id == selectedTabId } ?: tabs.first()
            selectedTabId = selected.id
            loadUrl(selected.url.ifBlank { getHomeUrl() })
            persistTabs()
            refreshTabsCount()
        } else if (restoredWebState != null) {
            showBrowser()
            webView.restoreState(restoredWebState!!)
            refreshTabsCount()
        }
    }

    private fun bindViews() {
        urlBar = findViewById(R.id.urlBar)
        btnRefresh = findViewById(R.id.btnRefresh)
        btnMenu = findViewById(R.id.btnMenu)
        webView = findViewById(R.id.webView)
        bottomNav = findViewById(R.id.bottomNav)

        progressBar = runCatching { findViewById<ProgressBar>(R.id.progressBar) }.getOrNull()
        homeSearchBar = runCatching { findViewById<EditText>(R.id.homeSearchBar) }.getOrNull()
        btnTabs = runCatching { findViewById<View>(R.id.btnTabs) }.getOrNull()
        btnQuickTools = runCatching { findViewById<View>(R.id.btnQuickTools) }.getOrNull()
        tabsCount = runCatching { findViewById<TextView>(R.id.tabsCount) }.getOrNull()

        homeContainer = findViewById(R.id.homeContainer)
        webViewContainer = findViewById(R.id.webViewContainer)
        fragmentContainer = findViewById(R.id.fragmentContainer)

        refreshTabsCount()
    }

    private fun isRunningOnTv(): Boolean {
        val uiModeManager = getSystemService(Context.UI_MODE_SERVICE) as UiModeManager
        val isTelevisionMode = uiModeManager.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
        val hasLeanback = packageManager.hasSystemFeature("android.software.leanback")
        return isTelevisionMode || hasLeanback
    }


    private fun applyAccentTheme() {
        val accent = getSharedPreferences(PREFS, MODE_PRIVATE)
            .getString(KEY_THEME_ACCENT, "Neon Green") ?: "Neon Green"

        val selectedColor = when (accent) {
            "Ocean Blue" -> Color.parseColor("#33B5FF")
            "Sunset Orange" -> Color.parseColor("#FF8A33")
            "Purple" -> Color.parseColor("#B86CFF")
            "Gradient Aurora" -> Color.parseColor("#58FFCA")
            "Gradient Magma" -> Color.parseColor("#FF5A5A")
            else -> ContextCompat.getColor(this, R.color.neon_green)
        }

        progressBar?.progressTintList = ColorStateList.valueOf(selectedColor)
        tabsCount?.backgroundTintList = ColorStateList.valueOf(selectedColor)

        val itemColors = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(selectedColor, ContextCompat.getColor(this, R.color.text_hint))
        )
        bottomNav.itemIconTintList = itemColors
        bottomNav.itemTextColor = itemColors

        val bg = when (accent) {
            "Gradient Aurora" -> GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.parseColor("#0F3D2E"), Color.parseColor("#123F58"))
            )
            "Gradient Magma" -> GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.parseColor("#3A1717"), Color.parseColor("#3A2A12"))
            )
            else -> GradientDrawable().apply {
                setColor(ContextCompat.getColor(this@MainActivity, R.color.surface_dark))
            }
        }
        bottomNav.background = bg
    }

    private fun setupTopButtons() {
        btnRefresh.setOnClickListener {
            if (webViewContainer.isVisible) {
                webView.reload()
            } else {
                showBrowser()
            }
        }

        btnMenu.setOnClickListener {
            showBrowserMenuDialog()
        }

        btnTabs?.setOnClickListener {
            showTabsDialog()
        }

        btnQuickTools?.setOnClickListener {
            showFragment(AuryxToolsFragment.newInstance())
        }
    }

    private fun showBrowserMenuDialog() {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_browser_menu, null)

        val dialog = AlertDialog.Builder(this, R.style.AlertDialogTheme)
            .setView(view)
            .create()

        view.findViewById<MaterialButton>(R.id.menuRefresh).setOnClickListener {
            dialog.dismiss()
            showBrowser()
            webView.reload()
        }

        view.findViewById<MaterialButton>(R.id.menuStop).setOnClickListener {
            dialog.dismiss()
            webView.stopLoading()
        }

        view.findViewById<MaterialButton>(R.id.menuBookmark).setOnClickListener {
            dialog.dismiss()
            addBookmarkCurrent()
        }

        view.findViewById<MaterialButton>(R.id.menuHistory).setOnClickListener {
            dialog.dismiss()
            showFragment(HistoryFragment.newInstance())
        }

        view.findViewById<MaterialButton>(R.id.menuShare).setOnClickListener {
            dialog.dismiss()
            shareCurrentPage()
        }

        view.findViewById<MaterialButton>(R.id.menuCopy).setOnClickListener {
            dialog.dismiss()
            copyCurrentUrl()
        }

        view.findViewById<MaterialButton>(R.id.menuDesktop).setOnClickListener {
            dialog.dismiss()
            toggleDesktopMode()
        }

        view.findViewById<MaterialButton>(R.id.menuFind).setOnClickListener {
            dialog.dismiss()
            showBrowser()
            showFindInPageDialog()
        }

        view.findViewById<MaterialButton>(R.id.menuTranslate).setOnClickListener {
            dialog.dismiss()
            translateCurrentPageWithChoice()
        }

        view.findViewById<MaterialButton>(R.id.menuUpdates).setOnClickListener {
            dialog.dismiss()
            checkForUpdates()
        }

        dialog.show()
    }

    private fun showTabsDialog() {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_tabs, null)
        val recycler = view.findViewById<RecyclerView>(R.id.tabsRecycler)
        val btnNewTab = view.findViewById<MaterialButton>(R.id.btnNewTab)

        val dialog = AlertDialog.Builder(this, R.style.AlertDialogTheme)
            .setView(view)
            .create()

        fun renderTabs() {
            recycler.layoutManager = LinearLayoutManager(this)
            recycler.adapter = TabsAdapter(
                items = tabs,
                selectedTabId = selectedTabId,
                onTabClick = { tab ->
                    dialog.dismiss()
                    switchToTab(tab.id)
                },
                onTabClose = { tab ->
                    closeTab(tab.id)
                    refreshTabsCount()
                    renderTabs()
                }
            )
        }

        btnNewTab.setOnClickListener {
            createNewTab()
            refreshTabsCount()
            renderTabs()
            dialog.dismiss()
        }

        renderTabs()
        dialog.show()
    }

    private fun createNewTab(url: String = getHomeUrl()) {
        val newTab = BrowserTab(
            id = System.currentTimeMillis(),
            title = "New Tab",
            url = url
        )
        tabs.add(0, newTab)
        selectedTabId = newTab.id
        persistTabs()
        refreshTabsCount()
        showBrowser()
        loadUrl(url)
    }

    private fun switchToTab(tabId: Long) {
        val tab = tabs.firstOrNull { it.id == tabId } ?: return
        selectedTabId = tab.id
        persistTabs()
        refreshTabsCount()
        showBrowser()
        loadUrl(tab.url.ifBlank { getHomeUrl() })
    }

    private fun closeTab(tabId: Long) {
        if (tabs.size <= 1) {
            tabs.clear()
            val fallback = BrowserTab(
                id = System.currentTimeMillis(),
                title = "Home",
                url = getHomeUrl()
            )
            tabs.add(fallback)
            selectedTabId = fallback.id
            persistTabs()
            refreshTabsCount()
            showBrowser()
            loadUrl(fallback.url)
            return
        }

        val closingCurrent = selectedTabId == tabId
        tabs.removeAll { it.id == tabId }

        if (closingCurrent) {
            val fallback = tabs.first()
            selectedTabId = fallback.id
            showBrowser()
            loadUrl(fallback.url.ifBlank { getHomeUrl() })
        }

        persistTabs()
    }

    private fun persistTabs() {
        tabsRepository.saveTabs(tabs)
        tabsRepository.saveSelectedTabId(selectedTabId)
    }

    private fun refreshTabsCount() {
        tabsCount?.text = tabs.size.toString()
    }

    private fun updateCurrentTab(url: String?, title: String?) {
        val tab = tabs.firstOrNull { it.id == selectedTabId } ?: return
        if (!url.isNullOrBlank()) tab.url = url
        if (!title.isNullOrBlank()) tab.title = title
        tab.lastUpdated = System.currentTimeMillis()
        persistTabs()
        refreshTabsCount()
    }

    private fun setupBottomNav() {
        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> {
                    showBrowser()
                    loadUrl(getHomeUrl())
                    true
                }

                R.id.nav_tabs -> {
                    showTabsDialog()
                    false
                }

                R.id.nav_bookmarks -> {
                    showFragment(BookmarksFragment.newInstance())
                    true
                }

                R.id.nav_menu -> {
                    showBrowserMenuDialog()
                    false
                }

                else -> false
            }
        }
    }

    private fun setupHomeSearch() {
        homeSearchBar?.setOnEditorActionListener { _, actionId, event ->
            val isSearch =
                actionId == EditorInfo.IME_ACTION_SEARCH ||
                    actionId == EditorInfo.IME_ACTION_GO ||
                    (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)

            if (isSearch) {
                val text = homeSearchBar?.text?.toString()?.trim().orEmpty()
                if (text.isNotEmpty()) {
                    showBrowser()
                    loadFromInput(text)
                }
                true
            } else {
                false
            }
        }
    }

    private fun setupHomeSurface() {
        val shortcuts = listOf(
            ShortcutEntry(R.id.shortcutGoogle, HomeLink("Google", "https://www.google.com", R.drawable.ic_shortcut_google)),
            ShortcutEntry(R.id.shortcutYoutube, HomeLink("YouTube", "https://www.youtube.com", R.drawable.ic_shortcut_youtube)),
            ShortcutEntry(R.id.shortcutWikipedia, HomeLink("Wikipedia", "https://www.wikipedia.org", R.drawable.ic_shortcut_wikipedia)),
            ShortcutEntry(R.id.shortcutX, HomeLink("X", "https://x.com", R.drawable.ic_shortcut_x)),
            ShortcutEntry(R.id.shortcutGithub, HomeLink("GitHub", "https://github.com", R.drawable.ic_shortcut_github))
        )

        shortcuts.forEach { entry ->
            bindShortcut(entry.viewId, entry.link)
        }

        val favorites = listOf(
            HomeLink("Google Ricerca", "https://www.google.com", R.drawable.ic_shortcut_google),
            HomeLink("YouTube Trending", "https://www.youtube.com/feed/trending", R.drawable.ic_shortcut_youtube),
            HomeLink("Wikipedia IT", "https://it.wikipedia.org", R.drawable.ic_shortcut_wikipedia)
        )
        val recents = listOf(
            HomeLink("X Explore", "https://x.com/explore", R.drawable.ic_shortcut_x),
            HomeLink("GitHub Explore", "https://github.com/explore", R.drawable.ic_shortcut_github),
            HomeLink("Android Developers", "https://developer.android.com", R.drawable.ic_shortcut_docs)
        )

        bindHomeLink(R.id.homeFavOne, favorites[0])
        bindHomeLink(R.id.homeFavTwo, favorites[1])
        bindHomeLink(R.id.homeFavThree, favorites[2])
        bindHomeLink(R.id.homeRecOne, recents[0])
        bindHomeLink(R.id.homeRecTwo, recents[1])
        bindHomeLink(R.id.homeRecThree, recents[2])
    }

    private fun bindShortcut(containerId: Int, item: HomeLink) {
        val shortcut = findViewById<View>(containerId) ?: return
        shortcut.findViewById<TextView>(R.id.shortcutLabel)?.text = item.title
        shortcut.findViewById<ImageView>(R.id.shortcutIcon)?.setImageResource(item.iconRes)
        shortcut.setOnClickListener {
            showBrowser()
            loadUrl(item.url)
        }
    }

    private fun bindHomeLink(containerId: Int, item: HomeLink) {
        val row = findViewById<View>(containerId) ?: return
        row.findViewById<TextView>(R.id.homeItemTitle)?.text = item.title
        row.findViewById<TextView>(R.id.homeItemUrl)?.text = item.url
        row.findViewById<ImageView>(R.id.homeItemIcon)?.setImageResource(item.iconRes)

        row.setOnClickListener {
            showBrowser()
            loadUrl(item.url)
        }
    }

    private fun attachMicroAnimations() {
        listOf(btnRefresh, btnMenu, urlBar).forEach { it.applyPressAnimation() }
        btnTabs?.applyPressAnimation()
        btnQuickTools?.applyPressAnimation(1f, 0.94f)
        bottomNav.applyPressAnimation(1f, 0.995f)
        homeSearchBar?.animateEntrance(40L)
    }

    private fun showFragment(fragment: androidx.fragment.app.Fragment) {
        homeContainer.crossfadeVisible(false)
        webViewContainer.crossfadeVisible(false)
        fragmentContainer.crossfadeVisible(true)

        supportFragmentManager.beginTransaction()
            .setReorderingAllowed(true)
            .setCustomAnimations(
                R.anim.slide_in_right,
                R.anim.slide_out_left,
                R.anim.slide_in_left,
                R.anim.slide_out_right
            )
            .replace(R.id.fragmentContainer, fragment)
            .commit()
    }

    private fun showBrowser() {
        fragmentContainer.crossfadeVisible(false)
        homeContainer.crossfadeVisible(false)
        webViewContainer.crossfadeVisible(true)

        if (isTvDevice) {
            webView.requestFocus()
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        CookieManager.getInstance().setAcceptCookie(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)
        }

        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val jsEnabled = prefs.getBoolean(KEY_JAVASCRIPT_ENABLED, true)
        val loadImages = prefs.getBoolean(KEY_LOAD_IMAGES, true)

        val s: WebSettings = webView.settings
        s.javaScriptEnabled = jsEnabled
        s.domStorageEnabled = true
        s.databaseEnabled = true
        s.loadsImagesAutomatically = loadImages
        s.useWideViewPort = true
        s.loadWithOverviewMode = true
        s.builtInZoomControls = true
        s.displayZoomControls = false
        s.setSupportZoom(true)
        s.mediaPlaybackRequiresUserGesture = false
        s.javaScriptCanOpenWindowsAutomatically = false
        s.cacheMode = WebSettings.LOAD_DEFAULT
        s.userAgentString = defaultUserAgent()
        s.setSupportMultipleWindows(false)
        applyPerformanceProfile(s)

        // Auryx Turbo: exclusive WebView performance tuning, applied after
        // the performance profile so the data-saver choice wins over it.
        try {
            AuryxTurbo.applyTurboSettings(
                s,
                prefs.getBoolean(KEY_DATA_SAVER, false),
                prefs.getString(KEY_PERFORMANCE_MODE, "Balanced") ?: "Balanced"
            )
        } catch (_: Exception) {
            // Turbo must never break WebView setup.
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WebView.setWebContentsDebuggingEnabled(false)
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progressBar?.isVisible = newProgress in 1..99
                progressBar?.progress = newProgress
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                return false
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                if (
                    url.startsWith("tel:") ||
                    url.startsWith("mailto:") ||
                    url.startsWith("sms:")
                ) {
                    openExternal(url)
                    return true
                }
                return false
            }

            // Auryx Shield: block well-known tracker sub-resources and
            // count them. The main frame is never blocked, so a page the
            // user opens directly is never blanked by this list.
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest
            ): WebResourceResponse? {
                return try {
                    if (!request.isForMainFrame &&
                        TrackingBlocklist.isTracker(request.url.host)
                    ) {
                        TrackingBlocklist.incrementBlocked(this@MainActivity)
                        WebResourceResponse(
                            "text/plain",
                            "UTF-8",
                            ByteArrayInputStream(ByteArray(0))
                        )
                    } else {
                        super.shouldInterceptRequest(view, request)
                    }
                } catch (_: Exception) {
                    super.shouldInterceptRequest(view, request)
                }
            }

            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                pageLoadStartedAt = System.currentTimeMillis()
                progressBar?.isVisible = true
                progressBar?.progress = 8
                urlBar.setText(url)
                findActive = false
                updateCurrentTab(url = url, title = null)
                super.onPageStarted(view, url, favicon)
            }

            override fun onPageFinished(view: WebView, url: String) {
                lastPageLoadTimeMs = if (pageLoadStartedAt > 0L) System.currentTimeMillis() - pageLoadStartedAt else 0L
                progressBar?.progress = 100
                progressBar?.isVisible = false
                urlBar.setText(url)
                store.addHistory(url)
                updateCurrentTab(
                    url = url,
                    title = view.title ?: Uri.parse(url).host ?: "New Tab"
                )
                super.onPageFinished(view, url)
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError
            ) {
                if (request.isForMainFrame) {
                    progressBar?.isVisible = false
                    Toast.makeText(this@MainActivity, "Page load failed", Toast.LENGTH_SHORT).show()
                }
                super.onReceivedError(view, request, error)
            }

            override fun onRenderProcessGone(
                view: WebView,
                detail: RenderProcessGoneDetail
            ): Boolean {
                runCatching { view.destroy() }
                Toast.makeText(this@MainActivity, "Browser engine restarted", Toast.LENGTH_SHORT).show()
                recreate()
                return true
            }
        }
    }


    private fun applyPerformanceProfile(settings: WebSettings) {
        val mode = getSharedPreferences(PREFS, MODE_PRIVATE)
            .getString(KEY_PERFORMANCE_MODE, "Balanced") ?: "Balanced"

        when (mode) {
            "Boost" -> {
                settings.cacheMode = WebSettings.LOAD_DEFAULT
                settings.loadsImagesAutomatically = true
                settings.blockNetworkImage = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true)
                }
            }

            "Eco RAM" -> {
                settings.cacheMode = WebSettings.LOAD_CACHE_ELSE_NETWORK
                settings.loadsImagesAutomatically = false
                settings.blockNetworkImage = true
                settings.offscreenPreRaster = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_BOUND, true)
                }
            }

            else -> {
                settings.cacheMode = WebSettings.LOAD_DEFAULT
                settings.loadsImagesAutomatically = true
                settings.blockNetworkImage = false
            }
        }
    }

    private fun setupUrlInputs() {
        urlBar.setOnEditorActionListener { _, actionId, event ->
            val isEnter =
                actionId == EditorInfo.IME_ACTION_GO ||
                    actionId == EditorInfo.IME_ACTION_SEARCH ||
                    (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)

            if (isEnter) {
                val text = urlBar.text?.toString()?.trim().orEmpty()
                if (text.isNotEmpty()) {
                    showBrowser()
                    loadFromInput(text)
                }
                true
            } else {
                false
            }
        }
    }

    private fun optimizeForTv() {
        if (!isTvDevice) return

        urlBar.isFocusable = true
        urlBar.isFocusableInTouchMode = true

        btnRefresh.isFocusable = true
        btnMenu.isFocusable = true
        bottomNav.isFocusable = true
        webView.isFocusable = true
        webView.isFocusableInTouchMode = true

        btnTabs?.isFocusable = true
        homeSearchBar?.apply {
            isFocusable = true
            isFocusableInTouchMode = true
        }

        bottomNav.labelVisibilityMode = BottomNavigationView.LABEL_VISIBILITY_LABELED

        applyTvFocusEffect(urlBar, 1.02f)
        applyTvFocusEffect(btnRefresh, 1.10f)
        applyTvFocusEffect(btnMenu, 1.10f)
        applyTvFocusEffect(webView, 1.0f)

        btnTabs?.let { applyTvFocusEffect(it, 1.10f) }
        homeSearchBar?.let { applyTvFocusEffect(it, 1.03f) }

        webView.post {
            if (webViewContainer.isVisible) {
                webView.requestFocus()
            } else {
                urlBar.requestFocus()
            }
        }
    }

    private fun applyTvFocusEffect(view: View, focusedScale: Float) {
        view.setOnFocusChangeListener { v, hasFocus ->
            v.animate()
                .scaleX(if (hasFocus) focusedScale else 1f)
                .scaleY(if (hasFocus) focusedScale else 1f)
                .alpha(if (hasFocus) 1f else 0.95f)
                .setDuration(120)
                .start()
        }
    }

    private fun defaultUserAgent(): String {
        val base = WebSettings.getDefaultUserAgent(this)
        return if (desktopModeEnabled || isTvDevice) {
            base.replace("Mobile", "X11").replace("Android", "Linux")
        } else {
            base
        }
    }

    private fun loadFromInput(input: String) {
        val url = normalizeInputToUrl(input)
        loadUrl(url)
    }

    private fun normalizeInputToUrl(input: String): String {
        val trimmed = input.trim()

        val hasScheme = trimmed.startsWith("http://") || trimmed.startsWith("https://")
        if (hasScheme) return trimmed

        val looksLikeDomain = trimmed.contains(".") && !trimmed.contains(" ")
        if (looksLikeDomain) return "https://$trimmed"

        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val engine = prefs.getString(KEY_SEARCH_ENGINE, "DuckDuckGo") ?: "DuckDuckGo"
        val q = URLEncoder.encode(trimmed, "UTF-8")

        return when (engine) {
            "Google" -> "https://www.google.com/search?q=$q"
            "Bing" -> "https://www.bing.com/search?q=$q"
            else -> "https://duckduckgo.com/?q=$q"
        }
    }

    private fun loadUrl(url: String) {
        runCatching { webView.loadUrl(url) }
            .onFailure {
                Toast.makeText(this, "Unable to load page", Toast.LENGTH_SHORT).show()
            }
    }

    private fun openExternal(url: String) {
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            Toast.makeText(this, "Can't open external link", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean = super.onCreateOptionsMenu(menu)

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.menu_refresh -> {
                showBrowser()
                webView.reload()
                true
            }

            R.id.menu_stop -> {
                webView.stopLoading()
                true
            }

            R.id.menu_share -> {
                shareCurrentPage()
                true
            }

            R.id.menu_copy_link -> {
                copyCurrentUrl()
                true
            }

            R.id.menu_desktop_mode -> {
                toggleDesktopMode()
                true
            }

            R.id.menu_find_in_page -> {
                showBrowser()
                showFindInPageDialog()
                true
            }

            R.id.menu_find_next -> {
                if (findActive) webView.findNext(true)
                true
            }

            R.id.menu_find_prev -> {
                if (findActive) webView.findNext(false)
                true
            }

            R.id.menu_check_updates -> {
                checkForUpdates()
                true
            }

            R.id.menu_add_bookmark -> {
                addBookmarkCurrent()
                true
            }

            else -> super.onOptionsItemSelected(item)
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (isTvDevice && event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_MENU -> {
                    btnMenu.performClick()
                    return true
                }

                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                    if (webViewContainer.isVisible) {
                        webView.reload()
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun shareCurrentPage() {
        val url = webView.url ?: return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, url)
        }
        startActivity(Intent.createChooser(intent, "Share"))
    }

    private fun copyCurrentUrl() {
        val url = webView.url ?: return
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("url", url))
        Toast.makeText(this, "Copied link", Toast.LENGTH_SHORT).show()
    }

    private fun toggleDesktopMode() {
        desktopModeEnabled = !desktopModeEnabled
        getSharedPreferences(PREFS, MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_DESKTOP_MODE, desktopModeEnabled)
            .apply()

        webView.settings.userAgentString = defaultUserAgent()
        webView.reload()

        Toast.makeText(
            this,
            if (desktopModeEnabled) "Desktop mode ON" else "Desktop mode OFF",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun addBookmarkCurrent() {
        val url = webView.url ?: urlBar.text?.toString()?.trim().orEmpty()
        if (url.isBlank()) {
            Toast.makeText(this, "No URL to bookmark", Toast.LENGTH_SHORT).show()
            return
        }
        store.addBookmark(url)
        Toast.makeText(this, "Added to bookmarks", Toast.LENGTH_SHORT).show()
    }

    private fun showFindInPageDialog() {
        val input = EditText(this).apply {
            hint = "Find in page"
            setText(findQuery)
            setSelection(text?.length ?: 0)
        }

        AlertDialog.Builder(this, R.style.AlertDialogTheme)
            .setTitle("Find in page")
            .setView(input)
            .setPositiveButton("Find") { _, _ ->
                val q = input.text?.toString()?.trim().orEmpty()
                if (q.isEmpty()) {
                    Toast.makeText(this, "Empty query", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                findQuery = q
                findActive = true
                webView.findAllAsync(q)
                Toast.makeText(this, "Searching for \"$q\"", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("Next") { _, _ ->
                if (findActive) {
                    webView.findNext(true)
                } else {
                    Toast.makeText(this, "Search something first", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Previous") { _, _ ->
                if (findActive) {
                    webView.findNext(false)
                } else {
                    Toast.makeText(this, "Search something first", Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }

    private fun translateCurrentPageWithChoice() {
        val currentUrl = webView.url?.trim().orEmpty()
        if (currentUrl.isBlank()) {
            Toast.makeText(this, "No page to translate", Toast.LENGTH_SHORT).show()
            return
        }

        val labels = arrayOf("Italiano", "English", "Español", "Français")
        val codes = arrayOf("it", "en", "es", "fr")

        AlertDialog.Builder(this, R.style.AlertDialogTheme)
            .setTitle("Translate page")
            .setItems(labels) { _, which ->
                val encodedUrl = URLEncoder.encode(currentUrl, "UTF-8")
                val translateUrl =
                    "https://translate.google.com/translate?sl=auto&tl=${codes[which]}&u=$encodedUrl"
                showBrowser()
                webView.loadUrl(translateUrl)
            }
            .show()
    }

    private fun getHomeUrl(): String {
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val value = prefs.getString(KEY_HOME, DEFAULT_HOME) ?: DEFAULT_HOME
        return if (value.isBlank()) DEFAULT_HOME else value
    }

    // Restored: checkForUpdates() calls this, but the helper was lost when
    // the old Uptodown update code was removed. Delegates to NetworkUtils.
    private fun isNetworkAvailable(): Boolean {
        return runCatching { NetworkUtils.isNetworkAvailable(this) }.getOrDefault(false)
    }

    private fun checkForUpdates() {
        val currentVersion = BuildConfig.VERSION_NAME

        // Play in-app update stays the first attempt, as before.
        val googleServices = GoogleServices.get()
        val usedInAppUpdate = googleServices?.startImmediateUpdateIfAvailable(this) == true
        if (usedInAppUpdate) {
            Toast.makeText(this, "Checking updates via Google Play…", Toast.LENGTH_SHORT).show()
            return
        }

        if (!isNetworkAvailable()) {
            Toast.makeText(this, "No internet connection", Toast.LENGTH_SHORT).show()
            return
        }

        Toast.makeText(this, "Checking for updates…", Toast.LENGTH_SHORT).show()

        lifecycleScope.launch {
            val result = runCatching { UpdateChecker.checkForUpdates() }.getOrNull()
            if (result == null) {
                Toast.makeText(this@MainActivity, "Update check failed", Toast.LENGTH_LONG).show()
                return@launch
            }
            if (result.error != null && result.latestVersion == null) {
                Toast.makeText(
                    this@MainActivity,
                    "Update check failed: ${result.error}",
                    Toast.LENGTH_LONG
                ).show()
                return@launch
            }
            if (result.hasUpdate) {
                AlertDialog.Builder(this@MainActivity, R.style.AlertDialogTheme)
                    .setTitle("Update available")
                    .setMessage(
                        "New version: ${result.latestVersion}\nCurrent: $currentVersion"
                    )
                    .setPositiveButton("Open release") { _, _ ->
                        openExternal(result.downloadUrl)
                    }
                    .setNegativeButton("Later", null)
                    .show()
            } else {
                Toast.makeText(
                    this@MainActivity,
                    "You already have the latest version",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    fun getCurrentPageUrl(): String {
        return webView.url ?: urlBar.text?.toString().orEmpty()
    }

    fun buildPageInfoFragment(): com.xdustatom.auryxbrowser.fragments.PageInfoFragment {
        return com.xdustatom.auryxbrowser.fragments.PageInfoFragment.newInstance(
            pageUrl = webView.url ?: urlBar.text?.toString().orEmpty(),
            pageTitle = webView.title ?: tabs.firstOrNull { it.id == selectedTabId }?.title.orEmpty(),
            userAgent = webView.settings?.userAgentString.orEmpty(),
            loadTime = lastPageLoadTimeMs
        )
    }

    fun performAssistantAction(action: String, data: String?) {
        when (action) {
            "open_url" -> {
                val url = data?.trim().orEmpty()
                if (url.isNotEmpty()) {
                    showBrowser()
                    loadFromInput(url)
                }
            }

            "search" -> {
                val q = data?.trim().orEmpty()
                if (q.isNotEmpty()) {
                    showBrowser()
                    loadFromInput(q)
                }
            }

            "open_settings" -> showFragment(SettingsFragment.newInstance())
            "open_bookmarks" -> bottomNav.selectedItemId = R.id.nav_bookmarks
            "open_history" -> showFragment(HistoryFragment.newInstance())

            "new_tab" -> {
                createNewTab()
            }

            else -> Toast.makeText(this, "Unknown action: $action", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val webBundle = Bundle()
        webView.saveState(webBundle)
        outState.putBundle(KEY_WEBVIEW_STATE, webBundle)
    }

    override fun onPause() {
        webView.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
        GoogleServices.get()?.resumeImmediateUpdateIfNeeded(this)
    }

    override fun onBackPressed() {
        if (findActive) {
            findActive = false
            webView.clearMatches()
            Toast.makeText(this, "Find cleared", Toast.LENGTH_SHORT).show()
            return
        }

        if (fragmentContainer.isVisible) {
            showBrowser()
            return
        }

        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        runCatching {
            webView.stopLoading()
            webView.loadUrl("about:blank")
            webView.onPause()
            webView.removeAllViews()
            webView.destroy()
        }
        super.onDestroy()
    }
}
