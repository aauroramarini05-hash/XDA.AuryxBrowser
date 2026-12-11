package com.xdustatom.auryxbrowser.activities

import android.annotation.SuppressLint
import android.app.UiModeManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Message
import android.speech.RecognizerIntent
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.xdustatom.auryxbrowser.BuildConfig
import com.xdustatom.auryxbrowser.R
import com.xdustatom.auryxbrowser.fragments.AdvancedSettingsFragment
import com.xdustatom.auryxbrowser.fragments.AuryxToolsFragment
import com.xdustatom.auryxbrowser.fragments.BookmarksFragment
import com.xdustatom.auryxbrowser.fragments.DownloadsFragment
import com.xdustatom.auryxbrowser.fragments.HistoryFragment
import com.xdustatom.auryxbrowser.fragments.IncognitoFragment
import com.xdustatom.auryxbrowser.fragments.MenuFragment
import com.xdustatom.auryxbrowser.fragments.SettingsFragment
import com.xdustatom.auryxbrowser.fragments.TabsFragment
import com.xdustatom.auryxbrowser.fragments.ThemeSettingsFragment
import com.xdustatom.auryxbrowser.models.Bookmark
import com.xdustatom.auryxbrowser.models.DownloadItem
import com.xdustatom.auryxbrowser.models.HistoryItem
import com.xdustatom.auryxbrowser.playservices.GoogleServices
import com.xdustatom.auryxbrowser.remote.RemoteConfigRepository
import com.xdustatom.auryxbrowser.services.DownloadEngine
import com.xdustatom.auryxbrowser.tabs.BrowserTab
import com.xdustatom.auryxbrowser.tabs.TabsRepository
import com.xdustatom.auryxbrowser.ui.animateEntrance
import com.xdustatom.auryxbrowser.ui.applyPressAnimation
import com.xdustatom.auryxbrowser.utils.AuryxAccent
import com.xdustatom.auryxbrowser.utils.AuryxChristmas
import com.xdustatom.auryxbrowser.utils.AuryxTurbo
import com.xdustatom.auryxbrowser.utils.AuryxWhatsNew
import com.xdustatom.auryxbrowser.utils.LocaleHelper
import com.xdustatom.auryxbrowser.utils.NetworkUtils
import com.xdustatom.auryxbrowser.utils.PreferencesManager
import com.xdustatom.auryxbrowser.utils.SiteIcon
import com.xdustatom.auryxbrowser.utils.TrackingBlocklist
import com.xdustatom.auryxbrowser.utils.UpdateChecker
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream
import java.net.URLEncoder

/**
 * DreamerBrowser main activity.
 *
 * Screens: Home (no app bar), Web (app bar with URL bar), and fragment
 * screens (tabs, menu, bookmarks, downloads, history, settings, theme,
 * advanced, incognito intro, tools) inside fragmentContainer. Bottom
 * navigation: Home / Schede / Download / Menu.
 *
 * Incognito tabs are real: flagged on BrowserTab, never persisted,
 * never written to history/bookmarks, cookies/storage/cache disabled
 * while active and cleaned when the last incognito tab closes.
 * Android's CookieManager is global to the app (no per-tab partition),
 * so persistent cookies from normal browsing can still be sent by an
 * incognito page; new cookies are refused and session cookies, cache
 * and form data are wiped on exit. See the delivery report.
 */
class MainActivity : AppCompatActivity() {

    companion object {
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
        private const val KEY_CUSTOM_SHORTCUT_NAME = "custom_shortcut_name"
        private const val KEY_CUSTOM_SHORTCUT_URL = "custom_shortcut_url"
    }

    private enum class Screen { HOME, WEB, FRAGMENT }

    private data class HomeLink(val title: String, val url: String, val iconRes: Int)

    // Views
    private var appBarLayout: View? = null
    private lateinit var urlBar: EditText
    private var homeSearchBar: EditText? = null
    private var btnRefresh: View? = null
    private var btnTabs: View? = null
    private var tabsCount: TextView? = null
    private var btnMenu: View? = null
    private var progressBar: ProgressBar? = null
    private var incognitoIndicator: View? = null
    private lateinit var homeContainer: View
    private lateinit var webViewContainer: View
    private lateinit var fragmentContainer: View
    private lateinit var webView: WebView
    private lateinit var bottomNav: BottomNavigationView

    private var screen: Screen = Screen.HOME
    private var lastBrowserScreen: Screen = Screen.HOME
    private var syncingBottomNav = false

    private var desktopModeEnabled = false
    private var isTvDevice = false
    private var findQuery: String = ""
    private var findActive: Boolean = false

    private lateinit var store: BrowserStore
    private lateinit var prefsManager: PreferencesManager
    private lateinit var remoteConfigRepository: RemoteConfigRepository
    private var restoredWebState: Bundle? = null

    private lateinit var tabsRepository: TabsRepository
    private var tabs: MutableList<BrowserTab> = mutableListOf()
    private var selectedTabId: Long = -1L

    /** In-memory only tab previews / favicons (never written to disk). */
    private val tabPreviewBitmaps = mutableMapOf<Long, Bitmap>()
    private val tabFaviconBitmaps = mutableMapOf<Long, Bitmap>()

    private val voiceSearchLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val spoken = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()?.trim().orEmpty()
        if (spoken.isNotEmpty()) {
            openUrlInBrowser(normalizeInputToUrl(spoken))
        }
    }

    private var pageLoadStartedAt: Long = 0L
    private var lastPageLoadTimeMs: Long = 0L

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.applyLocale(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        AuryxAccent.applyTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        title = "DreamerBrowser"

        store = BrowserStore(this)
        prefsManager = PreferencesManager(this)
        remoteConfigRepository = RemoteConfigRepository(this)
        tabsRepository = TabsRepository(this)
        tabs = tabsRepository.getTabs()
        selectedTabId = tabsRepository.getSelectedTabId()
            .takeIf { id -> tabs.any { it.id == id } } ?: tabs.first().id
        restoredWebState = savedInstanceState?.getBundle(KEY_WEBVIEW_STATE)

        desktopModeEnabled =
            getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_DESKTOP_MODE, false)
        isTvDevice = isRunningOnTv()
        if (isTvDevice) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }

        bindViews()
        AuryxAccent.applyAccent(this, progressBar, tabsCount, bottomNav)
        setupTopButtons()
        setupBottomNav()
        setupWebView()
        setupUrlInputs()
        setupHomeSearch()
        setupHomeSurface()
        optimizeForTv()
        attachMicroAnimations()
        refreshTabsCount()
        updateIncognitoIndicator()

        if (savedInstanceState == null) {
            try {
                AuryxWhatsNew.showIfNeeded(this)
            } catch (_: Exception) {
                // The changelog must never break startup.
            }
        }
        lifecycleScope.launch {
            runCatching { remoteConfigRepository.refresh() }
        }

        val viewIntentUrl = intent?.takeIf { it.action == Intent.ACTION_VIEW }?.dataString
        when {
            !viewIntentUrl.isNullOrBlank() -> openUrlInBrowser(viewIntentUrl, newTab = true)
            savedInstanceState != null && restoredWebState != null -> {
                showBrowser()
                webView.restoreState(restoredWebState!!)
            }
            else -> showHome()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val url = intent.takeIf { it.action == Intent.ACTION_VIEW }?.dataString
        if (!url.isNullOrBlank()) openUrlInBrowser(url, newTab = true)
    }

    private fun bindViews() {
        appBarLayout = findViewById(R.id.appBarLayout)
        urlBar = findViewById(R.id.urlBar)
        btnRefresh = findViewById(R.id.btnRefresh)
        btnTabs = findViewById(R.id.btnTabs)
        tabsCount = findViewById(R.id.tabsCount)
        btnMenu = findViewById(R.id.btnMenu)
        progressBar = findViewById(R.id.progressBar)
        incognitoIndicator = findViewById(R.id.incognitoIndicator)
        homeContainer = findViewById(R.id.homeContainer)
        webViewContainer = findViewById(R.id.webViewContainer)
        fragmentContainer = findViewById(R.id.fragmentContainer)
        webView = findViewById(R.id.webView)
        bottomNav = findViewById(R.id.bottomNav)
        homeSearchBar = findViewById(R.id.homeSearchBar)

        (findViewById<View>(R.id.imgLogo) as? ImageView)
            ?.setImageResource(R.drawable.ic_dreamer_logo)
        findViewById<TextView>(R.id.tvAppTitle)?.let { titleView ->
            val text = SpannableString("Dreamer Browser")
            text.setSpan(
                ForegroundColorSpan(AuryxAccent.currentColor(this)),
                "Dreamer ".length, text.length,
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            titleView.text = text
        }
        findViewById<TextView>(R.id.tvChristmasGreeting)?.isVisible =
            AuryxChristmas.isEnabled(this)
    }

    private fun isRunningOnTv(): Boolean {
        val uiModeManager = getSystemService(Context.UI_MODE_SERVICE) as UiModeManager
        val isTelevisionMode = uiModeManager.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
        val hasLeanback = packageManager.hasSystemFeature("android.software.leanback")
        return isTelevisionMode || hasLeanback
    }

    // ------------------------------------------------------------------
    // Navigation / screens
    // ------------------------------------------------------------------

    fun showHome() {
        captureTabPreview()
        screen = Screen.HOME
        lastBrowserScreen = Screen.HOME
        appBarLayout?.isVisible = false
        homeContainer.isVisible = true
        webViewContainer.isVisible = false
        fragmentContainer.isVisible = false
        progressBar?.isVisible = false
        setupHomeSurface()
        updateIncognitoIndicator()
        syncBottomNav(R.id.nav_home)
        if (isTvDevice) homeSearchBar?.requestFocus()
    }

    fun showBrowser() {
        screen = Screen.WEB
        lastBrowserScreen = Screen.WEB
        appBarLayout?.isVisible = true
        homeContainer.isVisible = false
        webViewContainer.isVisible = true
        fragmentContainer.isVisible = false
        updateIncognitoIndicator()
        if (isTvDevice) webView.requestFocus()
    }

    fun showFragment(fragment: Fragment, addToBackStack: Boolean = false) {
        captureTabPreview()
        screen = Screen.FRAGMENT
        appBarLayout?.isVisible = false
        homeContainer.isVisible = false
        webViewContainer.isVisible = false
        fragmentContainer.isVisible = true
        progressBar?.isVisible = false
        supportFragmentManager.beginTransaction()
            .setReorderingAllowed(true)
            .setCustomAnimations(
                R.anim.slide_in_right,
                R.anim.slide_out_left,
                R.anim.slide_in_left,
                R.anim.slide_out_right
            )
            .replace(R.id.fragmentContainer, fragment)
            .apply { if (addToBackStack) addToBackStack(null) }
            .commit()
    }

    /** Back from a fragment screen: pop sub-screens, else return to browser. */
    fun goBackFromFragment() {
        if (supportFragmentManager.backStackEntryCount > 0) {
            supportFragmentManager.popBackStack()
        } else {
            returnToBrowser()
        }
    }

    fun returnToBrowser() {
        if (supportFragmentManager.backStackEntryCount > 0) {
            supportFragmentManager.popBackStack(
                null,
                androidx.fragment.app.FragmentManager.POP_BACK_STACK_INCLUSIVE
            )
        }
        if (lastBrowserScreen == Screen.WEB && currentTab()?.url?.isNotBlank() == true) {
            showBrowser()
        } else {
            showHome()
        }
    }

    fun showTabsScreen() {
        showFragment(TabsFragment.newInstance())
        syncBottomNav(R.id.nav_tabs)
    }

    fun showMenu() {
        showFragment(MenuFragment.newInstance())
        syncBottomNav(R.id.nav_menu)
    }

    fun showDownloads() {
        showFragment(DownloadsFragment.newInstance())
        syncBottomNav(R.id.nav_downloads)
    }

    fun showBookmarks() = showFragment(BookmarksFragment.newInstance())
    fun showHistory() = showFragment(HistoryFragment.newInstance())
    fun showSettings() = showFragment(SettingsFragment.newInstance())
    fun showThemeSettings() = showFragment(ThemeSettingsFragment.newInstance(), addToBackStack = true)
    fun showAdvancedSettings() =
        showFragment(AdvancedSettingsFragment.newInstance(), addToBackStack = true)
    fun showTools() = showFragment(AuryxToolsFragment.newInstance())
    fun showIncognitoIntro() = showFragment(IncognitoFragment.newInstance())

    private fun syncBottomNav(itemId: Int) {
        if (bottomNav.selectedItemId == itemId) return
        syncingBottomNav = true
        bottomNav.selectedItemId = itemId
        syncingBottomNav = false
    }

    private fun setupBottomNav() {
        bottomNav.setOnItemSelectedListener { item ->
            if (syncingBottomNav) return@setOnItemSelectedListener true
            when (item.itemId) {
                R.id.nav_home -> { showHome(); true }
                R.id.nav_tabs -> { showTabsScreen(); true }
                R.id.nav_downloads -> { showDownloads(); true }
                R.id.nav_menu -> { showMenu(); true }
                else -> false
            }
        }
        bottomNav.setOnItemReselectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> showHome()
                R.id.nav_tabs -> showTabsScreen()
                R.id.nav_downloads -> showDownloads()
                R.id.nav_menu -> showMenu()
            }
        }
    }

    private fun setupTopButtons() {
        btnRefresh?.setOnClickListener {
            if (screen == Screen.WEB) webView.reload() else showBrowser()
        }
        btnRefresh?.setOnLongClickListener {
            webView.stopLoading()
            progressBar?.isVisible = false
            true
        }
        btnTabs?.setOnClickListener { showTabsScreen() }
        btnMenu?.setOnClickListener { showMenu() }
        findViewById<View>(R.id.btnHomeMic)?.setOnClickListener { startVoiceSearch() }
    }

    private fun startVoiceSearch() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Parla ora")
        }
        runCatching { voiceSearchLauncher.launch(intent) }
            .onFailure {
                Toast.makeText(
                    this, "Ricerca vocale non disponibile su questo dispositivo",
                    Toast.LENGTH_SHORT
                ).show()
            }
    }

    // ------------------------------------------------------------------
    // Home surface: real shortcuts, suggested, favourites, recents
    // ------------------------------------------------------------------

    private fun setupHomeSurface() {
        val shortcuts = listOf(
            R.id.shortcutGoogle to HomeLink("Google", "https://www.google.com", R.drawable.ic_shortcut_google),
            R.id.shortcutYoutube to HomeLink("YouTube", "https://www.youtube.com", R.drawable.ic_shortcut_youtube),
            R.id.shortcutDiscord to HomeLink("Discord", "https://discord.com/app", R.drawable.ic_discord),
            R.id.shortcutRoblox to HomeLink("Roblox", "https://www.roblox.com", R.drawable.ic_roblox),
            R.id.shortcutTwitch to HomeLink("Twitch", "https://www.twitch.tv", R.drawable.ic_twitch)
        )
        shortcuts.forEach { (id, link) -> bindShortcut(id, link) }
        bindAddShortcut()
        bindSuggested()
        bindHomeRows()
        findViewById<TextView>(R.id.tvChristmasGreeting)?.isVisible =
            AuryxChristmas.isEnabled(this)
        homeSearchBar?.hint = if (isCurrentTabIncognito()) {
            "Cerca in incognito"
        } else {
            "Cerca o digita un URL"
        }
    }

    private fun firstDescendant(view: View, predicate: (View) -> Boolean): View? {
        if (predicate(view)) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                firstDescendant(view.getChildAt(i), predicate)?.let { return it }
            }
        }
        return null
    }

    private fun setContainerContent(container: View, title: String, iconRes: Int) {
        (firstDescendant(container) { it is TextView } as? TextView)?.text = title
        (firstDescendant(container) { it is ImageView } as? ImageView)
            ?.setImageResource(iconRes)
    }

    private fun bindShortcut(containerId: Int, link: HomeLink) {
        val container = findViewById<View>(containerId) ?: return
        setContainerContent(container, link.title, link.iconRes)
        container.contentDescription = link.title
        container.setOnClickListener { openUrlInBrowser(link.url) }
    }

    private fun bindAddShortcut() {
        val container = findViewById<View>(R.id.shortcutAdd) ?: return
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val name = prefs.getString(KEY_CUSTOM_SHORTCUT_NAME, null)
        val url = prefs.getString(KEY_CUSTOM_SHORTCUT_URL, null)
        if (!name.isNullOrBlank() && !url.isNullOrBlank()) {
            setContainerContent(container, name, SiteIcon.drawableFor(url))
            container.contentDescription = name
            container.setOnClickListener { openUrlInBrowser(url) }
            container.setOnLongClickListener {
                showCustomShortcutDialog(name, url)
                true
            }
        } else {
            setContainerContent(container, "Aggiungi", R.drawable.ic_plus)
            container.contentDescription = "Aggiungi scorciatoia"
            container.setOnClickListener { showCustomShortcutDialog(null, null) }
            container.setOnLongClickListener { showCustomShortcutDialog(null, null); true }
        }
    }

    private fun showCustomShortcutDialog(existingName: String?, existingUrl: String?) {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (20 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
        }
        val nameInput = EditText(this).apply {
            hint = "Nome"
            setText(existingName.orEmpty())
        }
        val urlInput = EditText(this).apply {
            hint = "Indirizzo (es. youtube.com)"
            setText(existingUrl.orEmpty())
        }
        container.addView(nameInput)
        container.addView(urlInput)

        val builder = AlertDialog.Builder(this, R.style.AlertDialogTheme)
            .setTitle(if (existingUrl == null) "Aggiungi scorciatoia" else "Scorciatoia")
            .setView(container)
            .setPositiveButton("Salva") { _, _ ->
                val rawUrl = urlInput.text?.toString()?.trim().orEmpty()
                if (rawUrl.isBlank()) {
                    Toast.makeText(this, "Inserisci un indirizzo", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val url = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
                    rawUrl
                } else "https://$rawUrl"
                val name = nameInput.text?.toString()?.trim()
                    ?.ifBlank { SiteIcon.titleFor(url) } ?: SiteIcon.titleFor(url)
                getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putString(KEY_CUSTOM_SHORTCUT_NAME, name)
                    .putString(KEY_CUSTOM_SHORTCUT_URL, url)
                    .apply()
                bindAddShortcut()
                Toast.makeText(this, "Scorciatoia salvata", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Annulla", null)
        if (existingUrl != null) {
            builder.setNeutralButton("Rimuovi") { _, _ ->
                getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .remove(KEY_CUSTOM_SHORTCUT_NAME)
                    .remove(KEY_CUSTOM_SHORTCUT_URL)
                    .apply()
                bindAddShortcut()
                Toast.makeText(this, "Scorciatoia rimossa", Toast.LENGTH_SHORT).show()
            }
        }
        builder.show()
    }

    /** Suggested = most recent real history entry, else first bookmark. */
    private fun bindSuggested() {
        val header = findViewById<View>(R.id.suggestedHeader)
        val row = findViewById<View>(R.id.suggestedRow)
        val seeAll = findViewById<View>(R.id.btnSeeAllSuggested)

        val history = mergedHistory()
        val bookmarks = mergedBookmarks()
        val suggested: Pair<String, String>? = when {
            history.isNotEmpty() -> history.first().title to history.first().url
            bookmarks.isNotEmpty() -> bookmarks.first().title to bookmarks.first().url
            else -> null
        }

        if (suggested == null) {
            header?.isVisible = false
            row?.isVisible = false
            seeAll?.isVisible = false
            return
        }
        header?.isVisible = true
        row?.isVisible = true
        seeAll?.isVisible = true
        findViewById<TextView>(R.id.suggestedTitle)?.text =
            suggested.first.ifBlank { SiteIcon.titleFor(suggested.second) }
        findViewById<TextView>(R.id.suggestedUrl)?.text =
            SiteIcon.hostOf(suggested.second).ifBlank { suggested.second }
        (findViewById<View>(R.id.suggestedIcon) as? ImageView)
            ?.setImageResource(SiteIcon.drawableFor(suggested.second))
        row?.setOnClickListener { openUrlInBrowser(suggested.second) }
        seeAll?.setOnClickListener {
            if (history.isNotEmpty()) showHistory() else showBookmarks()
        }
    }

    /** Favourites = real bookmarks, recents = real history; empty rows hide. */
    private fun bindHomeRows() {
        val bookmarks = mergedBookmarks()
        val history = mergedHistory()
        val favIds = listOf(R.id.homeFavOne, R.id.homeFavTwo, R.id.homeFavThree)
        val recIds = listOf(R.id.homeRecOne, R.id.homeRecTwo, R.id.homeRecThree)
        findViewById<View>(R.id.tvHomeFavTitle)?.isVisible = bookmarks.isNotEmpty()
        findViewById<View>(R.id.tvHomeRecTitle)?.isVisible = history.isNotEmpty()
        favIds.forEachIndexed { index, id ->
            val item = bookmarks.getOrNull(index)
            bindHomeRow(id, item?.title, item?.url)
        }
        recIds.forEachIndexed { index, id ->
            val item = history.getOrNull(index)
            bindHomeRow(id, item?.title, item?.url)
        }
    }

    private fun bindHomeRow(containerId: Int, title: String?, url: String?) {
        val row = findViewById<View>(containerId) ?: return
        if (url.isNullOrBlank()) {
            row.isVisible = false
            row.setOnClickListener(null)
            return
        }
        row.isVisible = true
        val displayTitle = title?.ifBlank { SiteIcon.titleFor(url) } ?: SiteIcon.titleFor(url)
        // First TextView = title, second = host/url, first ImageView = icon.
        val textViews = mutableListOf<TextView>()
        collectTextViews(row, textViews)
        textViews.getOrNull(0)?.text = displayTitle
        textViews.getOrNull(1)?.text = SiteIcon.hostOf(url).ifBlank { url }
        (firstDescendant(row) { it is ImageView } as? ImageView)
            ?.setImageResource(SiteIcon.drawableFor(url))
        row.contentDescription = displayTitle
        row.setOnClickListener { openUrlInBrowser(url) }
    }

    private fun collectTextViews(view: View, out: MutableList<TextView>) {
        if (view is TextView) out.add(view)
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) collectTextViews(view.getChildAt(i), out)
        }
    }

    private fun mergedBookmarks(): List<Bookmark> {
        val titled = prefsManager.getBookmarks().associateBy { it.url }
        return (store.getBookmarks() + titled.keys).distinct().map { url ->
            titled[url] ?: Bookmark(url = url, title = SiteIcon.titleFor(url), timestamp = 0L)
        }
    }

    private fun mergedHistory(): List<HistoryItem> {
        val titled = prefsManager.getHistory().associateBy { it.url }
        return (store.getHistory() + titled.keys).distinct().map { url ->
            titled[url] ?: HistoryItem(url = url, title = SiteIcon.titleFor(url), timestamp = 0L)
        }
    }

    private fun setupHomeSearch() {
        homeSearchBar?.setOnEditorActionListener { _, actionId, event ->
            val isSearch = actionId == EditorInfo.IME_ACTION_SEARCH ||
                actionId == EditorInfo.IME_ACTION_GO ||
                (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            if (isSearch) {
                val text = homeSearchBar?.text?.toString()?.trim().orEmpty()
                if (text.isNotEmpty()) {
                    homeSearchBar?.setText("")
                    openUrlInBrowser(normalizeInputToUrl(text))
                }
                true
            } else false
        }
    }

    private fun setupUrlInputs() {
        urlBar.setOnEditorActionListener { _, actionId, event ->
            val isEnter = actionId == EditorInfo.IME_ACTION_GO ||
                actionId == EditorInfo.IME_ACTION_SEARCH ||
                (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            if (isEnter) {
                val text = urlBar.text?.toString()?.trim().orEmpty()
                if (text.isNotEmpty()) openUrlInBrowser(normalizeInputToUrl(text))
                true
            } else false
        }
    }

    // ------------------------------------------------------------------
    // Tabs
    // ------------------------------------------------------------------

    fun tabsSnapshot(): List<BrowserTab> = tabs.toList()
    fun selectedTabIdValue(): Long = selectedTabId
    fun currentTab(): BrowserTab? = tabs.firstOrNull { it.id == selectedTabId }
    fun isCurrentTabIncognito(): Boolean = currentTab()?.incognito == true
    fun tabPreviews(): Map<Long, Bitmap> = tabPreviewBitmaps.toMap()
    fun tabFavicons(): Map<Long, Bitmap> = tabFaviconBitmaps.toMap()

    fun createNewTab(url: String = "") {
        captureTabPreview()
        val tab = BrowserTab(
            id = System.nanoTime(),
            title = "Nuova scheda",
            url = url,
            incognito = false
        )
        tabs.add(0, tab)
        selectedTabId = tab.id
        applyPrivacyForTab(tab)
        persistTabs()
        refreshTabsCount()
        if (url.isBlank()) showHome() else {
            showBrowser()
            loadUrl(url)
        }
    }

    fun createIncognitoTab() {
        captureTabPreview()
        val tab = BrowserTab(
            id = System.nanoTime(),
            title = "Scheda in incognito",
            url = "",
            incognito = true
        )
        tabs.add(0, tab)
        selectedTabId = tab.id
        enterIncognitoPrivacy()
        persistTabs()
        refreshTabsCount()
        showHome()
        Toast.makeText(this, "Modalità in incognito attiva", Toast.LENGTH_SHORT).show()
    }

    fun switchToTab(tabId: Long) {
        val tab = tabs.firstOrNull { it.id == tabId } ?: return
        captureTabPreview()
        val wasIncognito = isCurrentTabIncognito()
        selectedTabId = tab.id
        applyPrivacyForTab(tab)
        if (wasIncognito && !tab.incognito && tabs.none { it.incognito }) {
            cleanupIncognito()
        }
        persistTabs()
        refreshTabsCount()
        updateIncognitoIndicator()
        when {
            tab.url.isBlank() -> showHome()
            webView.url == tab.url -> showBrowser()
            else -> {
                showBrowser()
                loadUrl(tab.url)
            }
        }
    }

    fun closeTab(tabId: Long, navigate: Boolean = true) {
        val closing = tabs.firstOrNull { it.id == tabId } ?: return
        val closingCurrent = selectedTabId == tabId
        tabs.removeAll { it.id == tabId }
        tabPreviewBitmaps.remove(tabId)
        tabFaviconBitmaps.remove(tabId)

        if (closing.incognito && tabs.none { it.incognito }) {
            cleanupIncognito()
        }
        if (tabs.isEmpty()) {
            val fallback = BrowserTab(id = System.nanoTime(), title = "Home", url = "")
            tabs.add(fallback)
            selectedTabId = fallback.id
            applyPrivacyForTab(fallback)
            persistTabs()
            refreshTabsCount()
            updateIncognitoIndicator()
            if (navigate) showHome()
            return
        }
        if (closingCurrent) {
            val next = tabs.first()
            selectedTabId = next.id
            applyPrivacyForTab(next)
            if (navigate) {
                if (next.url.isBlank()) showHome() else {
                    showBrowser()
                    loadUrl(next.url)
                }
            }
        }
        persistTabs()
        refreshTabsCount()
        updateIncognitoIndicator()
    }

    fun closeAllTabs(navigate: Boolean = true) {
        val hadIncognito = tabs.any { it.incognito }
        tabs.clear()
        tabPreviewBitmaps.clear()
        tabFaviconBitmaps.clear()
        if (hadIncognito) cleanupIncognito()
        val fallback = BrowserTab(id = System.nanoTime(), title = "Home", url = "")
        tabs.add(fallback)
        selectedTabId = fallback.id
        applyPrivacyForTab(fallback)
        persistTabs()
        refreshTabsCount()
        updateIncognitoIndicator()
        if (navigate) showHome()
    }

    private fun persistTabs() {
        tabsRepository.saveTabs(tabs)
        val selected = currentTab()
        if (selected != null && !selected.incognito) {
            tabsRepository.saveSelectedTabId(selected.id)
        }
    }

    private fun refreshTabsCount() {
        tabsCount?.text = tabs.size.toString()
    }

    private fun updateCurrentTab(url: String?, title: String?) {
        val tab = currentTab() ?: return
        if (!url.isNullOrBlank()) tab.url = url
        if (!title.isNullOrBlank()) tab.title = title
        tab.lastUpdated = System.currentTimeMillis()
        persistTabs()
        refreshTabsCount()
    }

    /** Capture the live WebView as this tab's preview (memory only). */
    private fun captureTabPreview() {
        val tab = currentTab() ?: return
        if (screen != Screen.WEB || !webViewContainer.isVisible) return
        if (webView.width <= 0 || webView.height <= 0) return
        runCatching {
            val scale = 360f / webView.width
            val width = 360
            val height = (webView.height * scale).toInt().coerceIn(1, 720)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.scale(scale, scale)
            webView.draw(canvas)
            tabPreviewBitmaps[tab.id] = bitmap
        }
    }

    // ------------------------------------------------------------------
    // Incognito privacy
    // ------------------------------------------------------------------

    private fun enterIncognitoPrivacy() {
        val cookies = CookieManager.getInstance()
        cookies.setAcceptCookie(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            cookies.setAcceptThirdPartyCookies(webView, false)
        }
        webView.settings.domStorageEnabled = false
        webView.settings.databaseEnabled = false
        @Suppress("DEPRECATION")
        webView.settings.saveFormData = false
        webView.settings.cacheMode = WebSettings.LOAD_NO_CACHE
        webView.clearHistory()
        webView.clearFormData()
        updateIncognitoIndicator()
    }

    private fun exitIncognitoPrivacy() {
        val cookies = CookieManager.getInstance()
        cookies.setAcceptCookie(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            cookies.setAcceptThirdPartyCookies(webView, true)
        }
        webView.settings.domStorageEnabled = true
        webView.settings.databaseEnabled = true
        @Suppress("DEPRECATION")
        webView.settings.saveFormData = true
        applyPerformanceProfile(webView.settings)
        updateIncognitoIndicator()
    }

    /** Full wipe when the last incognito tab closes. */
    private fun cleanupIncognito() {
        runCatching {
            CookieManager.getInstance().removeSessionCookies(null)
            CookieManager.getInstance().flush()
        }
        runCatching { webView.clearCache(true) }
        runCatching { webView.clearFormData() }
        runCatching { webView.clearHistory() }
        if (!isCurrentTabIncognito()) exitIncognitoPrivacy()
        updateIncognitoIndicator()
    }

    private fun applyPrivacyForTab(tab: BrowserTab) {
        if (tab.incognito) enterIncognitoPrivacy() else exitIncognitoPrivacy()
    }

    private fun updateIncognitoIndicator() {
        incognitoIndicator?.isVisible = isCurrentTabIncognito()
    }

    // ------------------------------------------------------------------
    // WebView
    // ------------------------------------------------------------------

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val jsEnabled = prefs.getBoolean(KEY_JAVASCRIPT_ENABLED, true)
        val loadImages = prefs.getBoolean(KEY_LOAD_IMAGES, true)
        val popupsEnabled = prefs.getBoolean("popups_enabled", false)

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
        s.javaScriptCanOpenWindowsAutomatically = popupsEnabled
        s.cacheMode = WebSettings.LOAD_DEFAULT
        s.userAgentString = defaultUserAgent()
        s.setSupportMultipleWindows(false)
        applyPerformanceProfile(s)

        try {
            AuryxTurbo.applyTurboSettings(
                s,
                prefs.getBoolean(KEY_DATA_SAVER, false),
                prefs.getString(KEY_PERFORMANCE_MODE, "Balanced") ?: "Balanced"
            )
        } catch (_: Exception) {
            // Turbo must never break WebView setup.
        }
        if (prefs.getBoolean(KEY_DATA_SAVER, false)) {
            s.blockNetworkImage = true
            s.loadsImagesAutomatically = false
        } else if (!loadImages) {
            s.loadsImagesAutomatically = false
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WebView.setWebContentsDebuggingEnabled(false)
        }

        // Real downloads through DownloadEngine.
        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, contentLength ->
            startDownload(url, userAgent, contentDisposition, mimeType, contentLength)
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (screen == Screen.WEB) {
                    progressBar?.isVisible = newProgress in 1..99
                }
                progressBar?.progress = newProgress
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) updateCurrentTab(url = null, title = title)
            }

            override fun onReceivedIcon(view: WebView?, icon: Bitmap?) {
                val tab = currentTab() ?: return
                if (icon != null && !tab.incognito) {
                    tabFaviconBitmaps[tab.id] = icon
                }
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean = false
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest
            ): Boolean {
                val url = request.url.toString()
                val scheme = request.url.scheme?.lowercase().orEmpty()
                return when (scheme) {
                    "http", "https", "about", "data", "blob" -> false
                    else -> {
                        openExternal(url)
                        true
                    }
                }
            }

            // Dreamer Shield: ad-block and anti-tracking are separate
            // toggles; the main frame is never blocked.
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest
            ): WebResourceResponse? {
                return try {
                    val category = if (request.isForMainFrame) null
                    else TrackingBlocklist.shouldBlock(this@MainActivity, request.url.host)
                    if (category != null) {
                        TrackingBlocklist.incrementBlocked(this@MainActivity, category)
                        WebResourceResponse(
                            "text/plain", "UTF-8",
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
                if (screen == Screen.WEB) progressBar?.isVisible = true
                progressBar?.progress = 8
                urlBar.setText(url)
                findActive = false
                updateCurrentTab(url = url, title = null)
                super.onPageStarted(view, url, favicon)
            }

            override fun onPageFinished(view: WebView, url: String) {
                lastPageLoadTimeMs =
                    if (pageLoadStartedAt > 0L) System.currentTimeMillis() - pageLoadStartedAt
                    else 0L
                progressBar?.progress = 100
                progressBar?.isVisible = false
                urlBar.setText(url)
                val title = view.title ?: SiteIcon.titleFor(url)
                updateCurrentTab(url = url, title = title)
                // Incognito pages never touch history.
                if (!isCurrentTabIncognito() &&
                    (url.startsWith("http://") || url.startsWith("https://"))
                ) {
                    store.addHistory(url)
                    prefsManager.addHistoryItem(HistoryItem(url = url, title = title))
                }
                view.postDelayed({ captureTabPreview() }, 400)
                super.onPageFinished(view, url)
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError
            ) {
                if (request.isForMainFrame) {
                    progressBar?.isVisible = false
                    Toast.makeText(
                        this@MainActivity, "Caricamento non riuscito", Toast.LENGTH_SHORT
                    ).show()
                }
                super.onReceivedError(view, request, error)
            }

            override fun onReceivedSslError(
                view: WebView?,
                handler: SslErrorHandler?,
                error: android.net.http.SslError?
            ) {
                handler?.cancel()
                Toast.makeText(
                    this@MainActivity,
                    "Connessione non sicura: pagina bloccata",
                    Toast.LENGTH_LONG
                ).show()
            }

            override fun onRenderProcessGone(
                view: WebView,
                detail: RenderProcessGoneDetail
            ): Boolean {
                runCatching { view.destroy() }
                Toast.makeText(
                    this@MainActivity, "Motore di navigazione riavviato", Toast.LENGTH_SHORT
                ).show()
                recreate()
                return true
            }
        }

        applyPrivacyForTab(currentTab() ?: BrowserTab(id = -1L))
    }

    private fun applyPerformanceProfile(settings: WebSettings) {
        if (isCurrentTabIncognito()) {
            settings.cacheMode = WebSettings.LOAD_NO_CACHE
            return
        }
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
        // Data saver and image preference win over the profile.
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        if (prefs.getBoolean(KEY_DATA_SAVER, false)) {
            settings.blockNetworkImage = true
            settings.loadsImagesAutomatically = false
        } else if (!prefs.getBoolean(KEY_LOAD_IMAGES, true)) {
            settings.loadsImagesAutomatically = false
        }
    }

    private fun startDownload(
        url: String?,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?,
        contentLength: Long
    ) {
        if (url.isNullOrBlank() || !(url.startsWith("http://") || url.startsWith("https://"))) {
            Toast.makeText(this, "Download non supportato per questo link", Toast.LENGTH_SHORT)
                .show()
            return
        }
        val incognito = isCurrentTabIncognito()
        val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
        val destination = DownloadEngine.destinationFile(this, fileName)
        val item = DownloadItem(
            url = url,
            fileName = destination.name,
            filePath = destination.absolutePath,
            totalSize = if (contentLength > 0) contentLength else 0,
            mimeType = mimeType
        )
        val cookie = if (incognito) null else CookieManager.getInstance().getCookie(url)
        // Incognito downloads save the file but persist no record.
        DownloadEngine.start(
            context = this,
            item = item,
            cookie = cookie,
            userAgent = userAgent ?: webView.settings.userAgentString,
            record = !incognito
        )
        Toast.makeText(this, "Download avviato: ${destination.name}", Toast.LENGTH_SHORT).show()
    }

    // ------------------------------------------------------------------
    // URL handling
    // ------------------------------------------------------------------

    fun openUrlInBrowser(url: String, newTab: Boolean = false) {
        val clean = url.trim()
        if (clean.isBlank()) return
        val normalized = if (clean.startsWith("http://") || clean.startsWith("https://")) {
            clean
        } else normalizeInputToUrl(clean)
        if (newTab) {
            createNewTab(normalized)
            return
        }
        updateCurrentTab(url = normalized, title = null)
        showBrowser()
        loadUrl(normalized)
    }

    private fun normalizeInputToUrl(input: String): String {
        val trimmed = input.trim()
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
        val looksLikeDomain = trimmed.contains(".") && !trimmed.contains(" ")
        if (looksLikeDomain) return "https://$trimmed"
        val engine = getSharedPreferences(PREFS, MODE_PRIVATE)
            .getString(KEY_SEARCH_ENGINE, "DuckDuckGo") ?: "DuckDuckGo"
        val q = URLEncoder.encode(trimmed, "UTF-8")
        return when (engine) {
            "Google" -> "https://www.google.com/search?q=$q"
            "Bing" -> "https://www.bing.com/search?q=$q"
            "Yahoo" -> "https://search.yahoo.com/search?p=$q"
            else -> "https://duckduckgo.com/?q=$q"
        }
    }

    private fun loadUrl(url: String) {
        runCatching { webView.loadUrl(url) }
            .onFailure {
                Toast.makeText(this, "Impossibile caricare la pagina", Toast.LENGTH_SHORT).show()
            }
    }

    private fun openExternal(url: String) {
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            Toast.makeText(this, "Impossibile aprire il link esterno", Toast.LENGTH_SHORT).show()
        }
    }

    fun getHomeUrl(): String {
        val value = getSharedPreferences(PREFS, MODE_PRIVATE)
            .getString(KEY_HOME, DEFAULT_HOME) ?: DEFAULT_HOME
        return if (value.isBlank()) DEFAULT_HOME else value
    }

    fun getCurrentPageUrl(): String =
        webView.url ?: currentTab()?.url ?: urlBar.text?.toString().orEmpty()

    private fun defaultUserAgent(): String {
        val base = WebSettings.getDefaultUserAgent(this)
        return if (desktopModeEnabled || isTvDevice) {
            base.replace("Mobile", "X11").replace("Android", "Linux")
        } else base
    }

    // ------------------------------------------------------------------
    // Menu actions
    // ------------------------------------------------------------------

    fun shareApp() {
        val text = "Prova DreamerBrowser ${BuildConfig.VERSION_NAME}: " +
            "naviga senza limiti, con incognito, temi e blocco annunci."
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "DreamerBrowser")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(intent, "Condividi DreamerBrowser"))
    }

    fun shareCurrentPage() {
        val url = getCurrentPageUrl()
        if (url.isBlank()) {
            Toast.makeText(this, "Nessuna pagina da condividere", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, url)
        }
        startActivity(Intent.createChooser(intent, "Condividi"))
    }

    fun copyCurrentUrl() {
        val url = getCurrentPageUrl()
        if (url.isBlank()) return
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("url", url))
        Toast.makeText(this, "Link copiato", Toast.LENGTH_SHORT).show()
    }

    fun addBookmarkCurrent() {
        if (isCurrentTabIncognito()) {
            Toast.makeText(
                this, "In incognito i segnalibri non vengono salvati", Toast.LENGTH_SHORT
            ).show()
            return
        }
        val url = getCurrentPageUrl()
        if (url.isBlank() || !(url.startsWith("http://") || url.startsWith("https://"))) {
            Toast.makeText(this, "Nessuna pagina da salvare", Toast.LENGTH_SHORT).show()
            return
        }
        val title = webView.title?.ifBlank { SiteIcon.titleFor(url) } ?: SiteIcon.titleFor(url)
        store.addBookmark(url)
        prefsManager.removeBookmarkByUrl(url)
        prefsManager.addBookmark(Bookmark(url = url, title = title))
        Toast.makeText(this, "Aggiunto ai segnalibri", Toast.LENGTH_SHORT).show()
    }

    fun findInPage() {
        if (currentTab()?.url.isNullOrBlank()) {
            Toast.makeText(this, "Apri prima una pagina", Toast.LENGTH_SHORT).show()
            return
        }
        showBrowser()
        val input = EditText(this).apply {
            hint = "Trova nella pagina"
            setText(findQuery)
            setSelection(text?.length ?: 0)
        }
        AlertDialog.Builder(this, R.style.AlertDialogTheme)
            .setTitle("Trova nella pagina")
            .setView(input)
            .setPositiveButton("Trova") { _, _ ->
                val q = input.text?.toString()?.trim().orEmpty()
                if (q.isEmpty()) {
                    Toast.makeText(this, "Scrivi cosa cercare", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                findQuery = q
                findActive = true
                webView.findAllAsync(q)
            }
            .setNeutralButton("Successivo") { _, _ ->
                if (findActive) webView.findNext(true)
                else Toast.makeText(this, "Cerca prima qualcosa", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Precedente") { _, _ ->
                if (findActive) webView.findNext(false)
                else Toast.makeText(this, "Cerca prima qualcosa", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    fun translateCurrentPage() {
        val currentUrl = getCurrentPageUrl().trim()
        if (currentUrl.isBlank() || !currentUrl.startsWith("http")) {
            Toast.makeText(this, "Nessuna pagina da tradurre", Toast.LENGTH_SHORT).show()
            return
        }
        val labels = arrayOf("Italiano", "English", "Español", "Français")
        val codes = arrayOf("it", "en", "es", "fr")
        AlertDialog.Builder(this, R.style.AlertDialogTheme)
            .setTitle("Traduci pagina")
            .setItems(labels) { _, which ->
                val encodedUrl = URLEncoder.encode(currentUrl, "UTF-8")
                val translateUrl =
                    "https://translate.google.com/translate?sl=auto&tl=${codes[which]}&u=$encodedUrl"
                showBrowser()
                webView.loadUrl(translateUrl)
            }
            .show()
    }

    fun toggleDesktopMode() {
        desktopModeEnabled = !desktopModeEnabled
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putBoolean(KEY_DESKTOP_MODE, desktopModeEnabled)
            .apply()
        webView.settings.userAgentString = defaultUserAgent()
        if (screen == Screen.WEB) webView.reload()
        Toast.makeText(
            this,
            if (desktopModeEnabled) "Modalità desktop attiva" else "Modalità desktop disattivata",
            Toast.LENGTH_SHORT
        ).show()
    }

    fun showHelp() {
        AlertDialog.Builder(this, R.style.AlertDialogTheme)
            .setTitle("Aiuto e feedback")
            .setMessage(
                "DreamerBrowser ${BuildConfig.VERSION_NAME}\n\n" +
                    "• Home: scorciatoie, suggeriti, preferiti e recenti reali\n" +
                    "• Schede: anteprime reali e chiusura rapida\n" +
                    "• Incognito: niente cronologia né segnalibri\n" +
                    "• Download: pausa e ripresa reali\n" +
                    "• Impostazioni: temi Neon/Blu/Viola/Chiaro, blocco " +
                    "annunci e anti-tracciamento separati\n\n" +
                    "Hai un suggerimento o un problema da segnalare?"
            )
            .setPositiveButton("Invia feedback") { _, _ ->
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Feedback DreamerBrowser ${BuildConfig.VERSION_NAME}")
                    putExtra(Intent.EXTRA_TEXT, "")
                }
                startActivity(Intent.createChooser(intent, "Invia feedback"))
            }
            .setNegativeButton("Chiudi", null)
            .show()
    }

    private fun isNetworkAvailable(): Boolean =
        runCatching { NetworkUtils.isNetworkAvailable(this) }.getOrDefault(false)

    fun checkForUpdates() {
        val googleServices = GoogleServices.get()
        if (googleServices?.startImmediateUpdateIfAvailable(this) == true) {
            Toast.makeText(this, "Controllo aggiornamenti…", Toast.LENGTH_SHORT).show()
            return
        }
        if (!isNetworkAvailable()) {
            Toast.makeText(this, "Nessuna connessione", Toast.LENGTH_SHORT).show()
            return
        }
        Toast.makeText(this, "Controllo aggiornamenti…", Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            val result = runCatching { UpdateChecker.checkForUpdates() }.getOrNull()
            if (result == null || (result.error != null && result.latestVersion == null)) {
                Toast.makeText(
                    this@MainActivity, "Controllo aggiornamenti non riuscito", Toast.LENGTH_LONG
                ).show()
                return@launch
            }
            if (result.hasUpdate) {
                AlertDialog.Builder(this@MainActivity, R.style.AlertDialogTheme)
                    .setTitle("Aggiornamento disponibile")
                    .setMessage(
                        "Nuova versione: ${result.latestVersion}\n" +
                            "Versione attuale: ${BuildConfig.VERSION_NAME}"
                    )
                    .setPositiveButton("Apri download") { _, _ -> openExternal(result.downloadUrl) }
                    .setNegativeButton("Più tardi", null)
                    .show()
            } else {
                Toast.makeText(
                    this@MainActivity, "Hai già la versione più recente", Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    fun buildPageInfoFragment(): com.xdustatom.auryxbrowser.fragments.PageInfoFragment {
        return com.xdustatom.auryxbrowser.fragments.PageInfoFragment.newInstance(
            pageUrl = getCurrentPageUrl(),
            pageTitle = webView.title ?: currentTab()?.title.orEmpty(),
            userAgent = webView.settings?.userAgentString.orEmpty(),
            loadTime = lastPageLoadTimeMs
        )
    }

    fun performAssistantAction(action: String, data: String?) {
        when (action) {
            "open_url", "search" -> {
                val text = data?.trim().orEmpty()
                if (text.isNotEmpty()) openUrlInBrowser(normalizeInputToUrl(text))
            }
            "open_settings" -> showSettings()
            "open_bookmarks" -> showBookmarks()
            "open_history" -> showHistory()
            "open_downloads" -> showDownloads()
            "open_tabs" -> showTabsScreen()
            "open_menu" -> showMenu()
            "open_incognito" -> showIncognitoIntro()
            "new_tab" -> createNewTab()
            else -> Toast.makeText(this, "Azione non riconosciuta", Toast.LENGTH_SHORT).show()
        }
    }

    // ------------------------------------------------------------------
    // Options menu (TV / hardware menu key)
    // ------------------------------------------------------------------

    override fun onCreateOptionsMenu(menu: Menu): Boolean = super.onCreateOptionsMenu(menu)

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.menu_refresh -> { showBrowser(); webView.reload(); true }
            R.id.menu_stop -> { webView.stopLoading(); true }
            R.id.menu_share -> { shareCurrentPage(); true }
            R.id.menu_copy_link -> { copyCurrentUrl(); true }
            R.id.menu_desktop_mode -> { toggleDesktopMode(); true }
            R.id.menu_find_in_page -> { findInPage(); true }
            R.id.menu_find_next -> { if (findActive) webView.findNext(true); true }
            R.id.menu_find_prev -> { if (findActive) webView.findNext(false); true }
            R.id.menu_check_updates -> { checkForUpdates(); true }
            R.id.menu_add_bookmark -> { addBookmarkCurrent(); true }
            else -> super.onOptionsItemSelected(item)
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (isTvDevice && event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_MENU -> {
                    showMenu()
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                    if (screen == Screen.WEB) {
                        webView.reload()
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    // ------------------------------------------------------------------
    // TV + animations
    // ------------------------------------------------------------------

    private fun optimizeForTv() {
        if (!isTvDevice) return
        urlBar.isFocusable = true
        urlBar.isFocusableInTouchMode = true
        listOf(btnRefresh, btnMenu, btnTabs).forEach { it?.isFocusable = true }
        bottomNav.isFocusable = true
        webView.isFocusable = true
        webView.isFocusableInTouchMode = true
        homeSearchBar?.apply {
            isFocusable = true
            isFocusableInTouchMode = true
        }
        bottomNav.labelVisibilityMode = BottomNavigationView.LABEL_VISIBILITY_LABELED
        applyTvFocusEffect(urlBar, 1.02f)
        btnRefresh?.let { applyTvFocusEffect(it, 1.10f) }
        btnMenu?.let { applyTvFocusEffect(it, 1.10f) }
        btnTabs?.let { applyTvFocusEffect(it, 1.10f) }
        homeSearchBar?.let { applyTvFocusEffect(it, 1.03f) }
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

    private fun attachMicroAnimations() {
        listOf(btnRefresh, btnMenu, btnTabs).forEach { it?.applyPressAnimation() }
        urlBar.applyPressAnimation()
        homeSearchBar?.animateEntrance(40L)
    }

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // Never persist an incognito WebView state.
        if (!isCurrentTabIncognito() && ::webView.isInitialized) {
            val webBundle = Bundle()
            webView.saveState(webBundle)
            outState.putBundle(KEY_WEBVIEW_STATE, webBundle)
        }
    }

    override fun onPause() {
        captureTabPreview()
        if (::webView.isInitialized) webView.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (::webView.isInitialized) webView.onResume()
        GoogleServices.get()?.resumeImmediateUpdateIfNeeded(this)
        if (screen == Screen.HOME) setupHomeSurface()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            findActive -> {
                findActive = false
                webView.clearMatches()
            }
            screen == Screen.FRAGMENT -> goBackFromFragment()
            screen == Screen.WEB && webView.canGoBack() -> webView.goBack()
            screen == Screen.WEB -> showHome()
            else -> super.onBackPressed()
        }
    }

    override fun onDestroy() {
        if (tabs.any { it.incognito }) {
            runCatching { cleanupIncognito() }
        }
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
