package com.xdustatom.auryxbrowser.fragments

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.card.MaterialCardView
import com.xdustatom.auryxbrowser.BuildConfig
import com.xdustatom.auryxbrowser.R
import com.xdustatom.auryxbrowser.activities.BrowserStore
import com.xdustatom.auryxbrowser.activities.MainActivity
import com.xdustatom.auryxbrowser.utils.AuryxAccent
import com.xdustatom.auryxbrowser.utils.AuryxChristmas
import com.xdustatom.auryxbrowser.utils.AuryxWhatsNew
import com.xdustatom.auryxbrowser.utils.LocaleHelper
import com.xdustatom.auryxbrowser.utils.PreferencesManager
import com.xdustatom.auryxbrowser.utils.SiteIcon
import com.xdustatom.auryxbrowser.utils.TrackingBlocklist
import com.xdustatom.auryxbrowser.utils.UpdateChecker
import kotlinx.coroutines.launch

/**
 * Dreamer settings (fragment_settings): all pre-existing controls keep
 * working (desktop, JavaScript, images, data saver, home page, search
 * engine, language, performance cards, accent swatches, Christmas,
 * clear history/bookmarks, updates, What's New) and the new rows are
 * wired: account (Google login in the browser), theme, home page,
 * search engine, tabs, privacy (advanced), notifications (system),
 * language, advanced settings, back and settings search.
 * Every view lookup is null-safe so a moved control cannot crash.
 */
class SettingsFragment : Fragment(R.layout.fragment_settings) {

    companion object {
        fun newInstance(): SettingsFragment = SettingsFragment()
    }

    private data class LanguageOption(val label: String, val languageTag: String)

    private val languageOptions = listOf(
        LanguageOption("Predefinita di sistema", ""),
        LanguageOption("English", "en"),
        LanguageOption("Italiano", "it"),
        LanguageOption("Español", "es"),
        LanguageOption("Français", "fr"),
        LanguageOption("Deutsch", "de")
    )
    private val searchEngines = listOf("DuckDuckGo", "Google", "Bing")

    private lateinit var store: BrowserStore
    private var selectedPerformanceMode: String = "Balanced"
    private var selectedAccent: String = AuryxAccent.DEFAULT.name
    private val accentSwatches = mutableMapOf<String, View>()
    private var root: View? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        root = view
        store = BrowserStore(requireContext())
        val prefs = requireContext().getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE)
        val main = activity as? MainActivity

        selectedAccent = AuryxAccent.current(requireContext()).name
        selectedPerformanceMode =
            prefs.getString(MainActivity.KEY_PERFORMANCE_MODE, "Balanced") ?: "Balanced"

        // --- Existing switches ---
        setChecked(view, R.id.swDesktopMode, prefs.getBoolean(MainActivity.KEY_DESKTOP_MODE, false))
        setChecked(view, R.id.swJavascript, prefs.getBoolean(MainActivity.KEY_JAVASCRIPT_ENABLED, true))
        setChecked(view, R.id.swLoadImages, prefs.getBoolean(MainActivity.KEY_LOAD_IMAGES, true))
        setChecked(view, R.id.swDataSaver, prefs.getBoolean(MainActivity.KEY_DATA_SAVER, false))
        setChecked(view, R.id.swChristmasTheme, AuryxChristmas.isEnabled(requireContext()))

        // --- Existing fields ---
        val etHome = view.findViewById<View>(R.id.etHomeUrl) as? EditText
        etHome?.setText(
            prefs.getString(MainActivity.KEY_HOME, MainActivity.DEFAULT_HOME)
                ?: MainActivity.DEFAULT_HOME
        )

        val dropSearchEngine = view.findViewById<View>(R.id.dropSearchEngine) as? AutoCompleteTextView
        dropSearchEngine?.apply {
            setAdapter(ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, searchEngines))
            keyListener = null
            setText(prefs.getString(MainActivity.KEY_SEARCH_ENGINE, "DuckDuckGo") ?: "DuckDuckGo", false)
            setOnClickListener { showDropDown() }
        }

        val dropLanguage = view.findViewById<View>(R.id.dropLanguage) as? AutoCompleteTextView
        val savedLanguage = prefs.getString(MainActivity.KEY_APP_LANGUAGE, "") ?: ""
        val currentLanguage = languageOptions.firstOrNull {
            it.languageTag == savedLanguage || it.label == savedLanguage
        } ?: languageOptions.first()
        dropLanguage?.apply {
            setAdapter(
                ArrayAdapter(
                    requireContext(), android.R.layout.simple_list_item_1,
                    languageOptions.map { it.label }
                )
            )
            keyListener = null
            setText(currentLanguage.label, false)
            setOnClickListener { showDropDown() }
        }

        // --- Accent swatches (also present on the theme screen) ---
        val swatchIds = listOf(
            R.id.swatchNeonGreen, R.id.swatchOceanBlue, R.id.swatchSunsetOrange,
            R.id.swatchPurple, R.id.swatchPink, R.id.swatchCyan
        )
        swatchIds.forEachIndexed { index, id ->
            val swatch = view.findViewById<View>(id) ?: return@forEachIndexed
            val accent = AuryxAccent.ALL[index]
            accentSwatches[accent.name] = swatch
            swatch.setOnClickListener {
                selectedAccent = accent.name
                updateSwatches()
                applyPerformanceSelection(view)
            }
        }
        updateSwatches()

        // --- Performance cards ---
        mapOf(
            R.id.cardPerfBalanced to "Balanced",
            R.id.cardPerfBoost to "Boost",
            R.id.cardPerfEco to "Eco RAM"
        ).forEach { (id, mode) ->
            view.findViewById<View>(id)?.setOnClickListener {
                selectedPerformanceMode = mode
                applyPerformanceSelection(view)
            }
        }
        applyPerformanceSelection(view)

        // --- Version / shield counters ---
        view.findViewById<TextView>(R.id.tvVersion)?.text =
            "DreamerBrowser · Versione ${BuildConfig.VERSION_NAME}"
        view.findViewById<TextView>(R.id.tvBlockedTrackers)?.text =
            "Annunci bloccati: ${TrackingBlocklist.blockedAdsCount(requireContext())} · " +
                "Tracker bloccati: ${TrackingBlocklist.blockedTrackersCount(requireContext())}"
        view.findViewById<TextView>(R.id.tvChangelog)?.text = AuryxWhatsNew.CHANGELOG_TEXT

        // --- New header ---
        view.findViewById<View>(R.id.btnBackSettings)?.setOnClickListener {
            main?.goBackFromFragment() ?: parentFragmentManager.popBackStack()
        }
        view.findViewById<View>(R.id.btnSearchSettings)?.setOnClickListener {
            showSettingsSearch(view)
        }

        // --- New rows ---
        refreshRowValues(view)
        view.findViewById<View>(R.id.rowAccount)?.setOnClickListener {
            // Real Google sign-in inside the browser (no fake account UI).
            main?.createNewTab("https://accounts.google.com/")
                ?: toast("Impossibile aprire l'accesso Google")
        }
        view.findViewById<View>(R.id.rowTheme)?.setOnClickListener {
            main?.showThemeSettings()
        }
        view.findViewById<View>(R.id.rowHomePage)?.setOnClickListener {
            showHomePageDialog(view)
        }
        view.findViewById<View>(R.id.rowSearchEngine)?.setOnClickListener {
            showSearchEngineDialog(view)
        }
        view.findViewById<View>(R.id.rowTabsSettings)?.setOnClickListener {
            main?.showTabsScreen()
        }
        view.findViewById<View>(R.id.rowPrivacySettings)?.setOnClickListener {
            main?.showAdvancedSettings()
        }
        view.findViewById<View>(R.id.rowNotifications)?.setOnClickListener {
            openNotificationSettings()
        }
        view.findViewById<View>(R.id.rowLanguage)?.setOnClickListener {
            showLanguageDialog(view)
        }
        view.findViewById<View>(R.id.rowAdvancedSettings)?.setOnClickListener {
            main?.showAdvancedSettings()
        }

        // --- Existing buttons ---
        view.findViewById<View>(R.id.btnCheckUpdates)?.setOnClickListener { checkUpdates() }
        view.findViewById<View>(R.id.btnWhatsNew)?.setOnClickListener {
            AuryxWhatsNew.show(requireActivity())
        }
        view.findViewById<View>(R.id.btnClearHistorySettings)?.setOnClickListener {
            confirmClearHistory()
        }
        view.findViewById<View>(R.id.btnClearBookmarksSettings)?.setOnClickListener {
            confirmClearBookmarks()
        }
        view.findViewById<View>(R.id.btnSaveSettings)?.setOnClickListener { save(view) }
    }

    override fun onResume() {
        super.onResume()
        root?.let { refreshRowValues(it) }
    }

    private fun toast(text: String) {
        Toast.makeText(requireContext(), text, Toast.LENGTH_SHORT).show()
    }

    private fun setChecked(root: View, id: Int, checked: Boolean) {
        (root.findViewById<View>(id) as? CompoundButton)?.isChecked = checked
    }

    private fun isChecked(root: View, id: Int, fallback: Boolean): Boolean =
        (root.findViewById<View>(id) as? CompoundButton)?.isChecked ?: fallback

    private fun refreshRowValues(view: View) {
        val prefs = requireContext().getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE)
        view.findViewById<TextView>(R.id.tvThemeValue)?.text =
            AuryxAccent.themeModeLabel(requireContext())
        val home = prefs.getString(MainActivity.KEY_HOME, MainActivity.DEFAULT_HOME)
            ?: MainActivity.DEFAULT_HOME
        view.findViewById<TextView>(R.id.tvHomeValue)?.text =
            SiteIcon.hostOf(home).ifBlank { home }
        view.findViewById<TextView>(R.id.tvSearchValue)?.text =
            prefs.getString(MainActivity.KEY_SEARCH_ENGINE, "DuckDuckGo") ?: "DuckDuckGo"
        val savedLanguage = prefs.getString(MainActivity.KEY_APP_LANGUAGE, "") ?: ""
        view.findViewById<TextView>(R.id.tvLanguageValue)?.text =
            languageOptions.firstOrNull { it.languageTag == savedLanguage }?.label
                ?: languageOptions.first().label
    }

    private fun updateSwatches() {
        for ((name, swatch) in accentSwatches) {
            val accent = AuryxAccent.accentFor(name)
            swatch.background = AuryxAccent.swatchBackground(accent, name == selectedAccent)
            swatch.contentDescription = accent.name
        }
    }

    private fun applyPerformanceSelection(root: View) {
        val selectedColor = AuryxAccent.accentFor(selectedAccent).color
        val normalColor = ContextCompat.getColor(requireContext(), R.color.border)
        mapOf(
            R.id.cardPerfBalanced to "Balanced",
            R.id.cardPerfBoost to "Boost",
            R.id.cardPerfEco to "Eco RAM"
        ).forEach { (id, mode) ->
            val card = root.findViewById<View>(id) as? MaterialCardView ?: return@forEach
            card.strokeColor = if (mode == selectedPerformanceMode) selectedColor else normalColor
            card.strokeWidth = if (mode == selectedPerformanceMode) 2 else 1
        }
    }

    private fun showSettingsSearch(root: View) {
        val input = EditText(requireContext()).apply {
            hint = "Cerca nelle impostazioni"
        }
        AlertDialog.Builder(requireContext(), R.style.AlertDialogTheme)
            .setTitle("Cerca impostazioni")
            .setView(input)
            .setPositiveButton("Cerca") { _, _ ->
                val q = input.text?.toString()?.trim()?.lowercase().orEmpty()
                val main = activity as? MainActivity
                when {
                    q.isBlank() -> Unit
                    listOf("tema", "colore", "colori", "natale", "chiaro", "neon")
                        .any { q.contains(it) } -> main?.showThemeSettings()
                    listOf(
                        "privacy", "annunci", "tracker", "tracciamento", "dns",
                        "risparmio", "avanzate", "debug", "gesti", "ripristina"
                    ).any { q.contains(it) } -> main?.showAdvancedSettings()
                    listOf("schede", "tab").any { q.contains(it) } -> main?.showTabsScreen()
                    listOf("notifiche").any { q.contains(it) } -> openNotificationSettings()
                    listOf("account", "google", "accesso").any { q.contains(it) } ->
                        main?.createNewTab("https://accounts.google.com/")
                    listOf("lingua", "language").any { q.contains(it) } ->
                        scrollToSection(root, R.id.sectionPersonalization)
                    listOf("home", "motore", "ricerca", "javascript", "desktop", "immagini")
                        .any { q.contains(it) } -> scrollToSection(root, R.id.sectionBrowsing)
                    listOf("cronologia", "segnalibri", "dati").any { q.contains(it) } ->
                        scrollToSection(root, R.id.sectionData)
                    listOf("versione", "aggiornamenti", "novità").any { q.contains(it) } ->
                        scrollToSection(root, R.id.sectionAbout)
                    else -> toast("Nessuna impostazione trovata per \"$q\"")
                }
            }
            .setNegativeButton("Annulla", null)
            .show()
    }

    private fun scrollToSection(root: View, sectionId: Int) {
        val section = root.findViewById<View>(sectionId) ?: return
        val scroll = root.findViewById<View>(R.id.settingsScroll) as? ScrollView
        if (scroll == null) {
            section.requestFocus()
            return
        }
        var top = 0
        var current: View? = section
        while (current != null && current != scroll) {
            top += current.top
            current = current.parent as? View
        }
        scroll.smoothScrollTo(0, top)
    }

    private fun showHomePageDialog(root: View) {
        val prefs = requireContext().getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE)
        val input = EditText(requireContext()).apply {
            hint = "Pagina iniziale"
            setText(
                prefs.getString(MainActivity.KEY_HOME, MainActivity.DEFAULT_HOME)
                    ?: MainActivity.DEFAULT_HOME
            )
            setSelection(text?.length ?: 0)
        }
        AlertDialog.Builder(requireContext(), R.style.AlertDialogTheme)
            .setTitle("Pagina iniziale")
            .setView(input)
            .setPositiveButton("Salva") { _, _ ->
                val home = normalizeHomeUrl(input.text?.toString()?.trim().orEmpty())
                prefs.edit().putString(MainActivity.KEY_HOME, home).apply()
                (root.findViewById<View>(R.id.etHomeUrl) as? EditText)?.setText(home)
                refreshRowValues(root)
                toast("Pagina iniziale salvata")
            }
            .setNegativeButton("Annulla", null)
            .show()
    }

    private fun showSearchEngineDialog(root: View) {
        val prefs = requireContext().getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE)
        val current = prefs.getString(MainActivity.KEY_SEARCH_ENGINE, "DuckDuckGo")
            ?: "DuckDuckGo"
        AlertDialog.Builder(requireContext(), R.style.AlertDialogTheme)
            .setTitle("Motore di ricerca")
            .setSingleChoiceItems(
                searchEngines.toTypedArray(), searchEngines.indexOf(current)
            ) { dialog, which ->
                prefs.edit().putString(MainActivity.KEY_SEARCH_ENGINE, searchEngines[which]).apply()
                (root.findViewById<View>(R.id.dropSearchEngine) as? AutoCompleteTextView)
                    ?.setText(searchEngines[which], false)
                refreshRowValues(root)
                dialog.dismiss()
            }
            .show()
    }

    private fun showLanguageDialog(root: View) {
        val prefs = requireContext().getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE)
        val saved = prefs.getString(MainActivity.KEY_APP_LANGUAGE, "") ?: ""
        val labels = languageOptions.map { it.label }.toTypedArray()
        val selected = languageOptions.indexOfFirst { it.languageTag == saved }
        AlertDialog.Builder(requireContext(), R.style.AlertDialogTheme)
            .setTitle("Lingua")
            .setSingleChoiceItems(labels, selected) { dialog, which ->
                val option = languageOptions[which]
                prefs.edit().putString(MainActivity.KEY_APP_LANGUAGE, option.languageTag).apply()
                LocaleHelper.setLanguage(requireContext(), option.languageTag)
                applyLanguage(option.languageTag)
                refreshRowValues(root)
                dialog.dismiss()
                toast("Lingua aggiornata")
                requireActivity().recreate()
            }
            .show()
    }

    private fun openNotificationSettings() {
        try {
            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, requireContext().packageName)
            startActivity(intent)
        } catch (_: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            } catch (_: Exception) {
                toast("Impossibile aprire le impostazioni di sistema")
            }
        }
    }

    private fun confirmClearHistory() {
        AlertDialog.Builder(requireContext(), R.style.AlertDialogTheme)
            .setTitle("Cancella cronologia")
            .setMessage("Vuoi eliminare tutta la cronologia di navigazione?")
            .setPositiveButton("Elimina tutto") { _, _ ->
                store.clearHistory()
                PreferencesManager(requireContext()).clearHistory()
                toast("Cronologia eliminata")
            }
            .setNegativeButton("Annulla", null)
            .show()
    }

    private fun confirmClearBookmarks() {
        AlertDialog.Builder(requireContext(), R.style.AlertDialogTheme)
            .setTitle("Cancella segnalibri")
            .setMessage("Vuoi eliminare tutti i segnalibri?")
            .setPositiveButton("Elimina tutto") { _, _ ->
                store.clearBookmarks()
                PreferencesManager(requireContext()).clearBookmarks()
                toast("Segnalibri eliminati")
            }
            .setNegativeButton("Annulla", null)
            .show()
    }

    private fun checkUpdates() {
        toast("Controllo aggiornamenti…")
        viewLifecycleOwner.lifecycleScope.launch {
            val result = runCatching { UpdateChecker.checkForUpdates() }.getOrNull()
            if (!isAdded) return@launch
            if (result == null || (result.error != null && result.latestVersion == null)) {
                toast("Controllo aggiornamenti non riuscito")
                return@launch
            }
            if (result.hasUpdate) {
                AlertDialog.Builder(requireContext(), R.style.AlertDialogTheme)
                    .setTitle("Aggiornamento disponibile")
                    .setMessage(
                        "Versione attuale: ${UpdateChecker.getCurrentVersion()}\n" +
                            "Nuova versione: ${result.latestVersion ?: ""}"
                    )
                    .setPositiveButton("Scarica aggiornamento") { _, _ ->
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(result.downloadUrl)))
                    }
                    .setNegativeButton("Annulla", null)
                    .show()
            } else {
                toast("Hai già la versione più recente")
            }
        }
    }

    private fun save(root: View) {
        val prefs = requireContext().getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE)
        val home = (root.findViewById<View>(R.id.etHomeUrl) as? EditText)
            ?.text?.toString()?.trim().orEmpty()
        val engineText = (root.findViewById<View>(R.id.dropSearchEngine) as? AutoCompleteTextView)
            ?.text?.toString()?.trim().orEmpty()
        val languageLabel = (root.findViewById<View>(R.id.dropLanguage) as? AutoCompleteTextView)
            ?.text?.toString()?.trim().orEmpty()

        val safeEngine = if (engineText in searchEngines) engineText
            else prefs.getString(MainActivity.KEY_SEARCH_ENGINE, "DuckDuckGo") ?: "DuckDuckGo"
        val safeLanguage = languageOptions.firstOrNull { it.label == languageLabel }
            ?: languageOptions.firstOrNull {
                it.languageTag == (prefs.getString(MainActivity.KEY_APP_LANGUAGE, "") ?: "")
            } ?: languageOptions.first()
        val safeAccent = if (AuryxAccent.ALL.any { it.name == selectedAccent }) {
            selectedAccent
        } else AuryxAccent.DEFAULT.name

        prefs.edit()
            .putBoolean(
                MainActivity.KEY_DESKTOP_MODE,
                isChecked(root, R.id.swDesktopMode, prefs.getBoolean(MainActivity.KEY_DESKTOP_MODE, false))
            )
            .putBoolean(
                MainActivity.KEY_JAVASCRIPT_ENABLED,
                isChecked(root, R.id.swJavascript, prefs.getBoolean(MainActivity.KEY_JAVASCRIPT_ENABLED, true))
            )
            .putBoolean(
                MainActivity.KEY_LOAD_IMAGES,
                isChecked(root, R.id.swLoadImages, prefs.getBoolean(MainActivity.KEY_LOAD_IMAGES, true))
            )
            .putBoolean(
                MainActivity.KEY_DATA_SAVER,
                isChecked(root, R.id.swDataSaver, prefs.getBoolean(MainActivity.KEY_DATA_SAVER, false))
            )
            .putBoolean(
                AuryxChristmas.KEY,
                isChecked(root, R.id.swChristmasTheme, AuryxChristmas.isEnabled(requireContext()))
            )
            .putString(
                MainActivity.KEY_HOME,
                if (home.isBlank()) {
                    prefs.getString(MainActivity.KEY_HOME, MainActivity.DEFAULT_HOME)
                        ?: MainActivity.DEFAULT_HOME
                } else normalizeHomeUrl(home)
            )
            .putString(MainActivity.KEY_SEARCH_ENGINE, safeEngine)
            .putString(MainActivity.KEY_APP_LANGUAGE, safeLanguage.languageTag)
            .putString(MainActivity.KEY_THEME_ACCENT, safeAccent)
            .putString(MainActivity.KEY_PERFORMANCE_MODE, selectedPerformanceMode)
            .apply()

        // Keep theme_mode coherent when the accent is picked here.
        val mode = AuryxAccent.themeMode(requireContext())
        if (mode != AuryxAccent.MODE_LIGHT) {
            val implied = when (safeAccent) {
                AuryxAccent.NEON_GREEN.name -> AuryxAccent.MODE_NEON
                AuryxAccent.OCEAN_BLUE.name -> AuryxAccent.MODE_BLUE
                AuryxAccent.PURPLE.name -> AuryxAccent.MODE_VIOLET
                else -> AuryxAccent.MODE_CUSTOM
            }
            prefs.edit().putString(AuryxAccent.KEY_THEME_MODE, implied).apply()
        }

        LocaleHelper.setLanguage(requireContext(), safeLanguage.languageTag)
        applyLanguage(safeLanguage.languageTag)
        toast("Impostazioni salvate")
        requireActivity().recreate()
    }

    private fun normalizeHomeUrl(input: String): String {
        if (input.isBlank()) return MainActivity.DEFAULT_HOME
        val hasScheme = input.startsWith("http://") || input.startsWith("https://")
        return if (hasScheme) input else "https://$input"
    }

    private fun applyLanguage(languageTag: String) {
        val locales = if (languageTag.isBlank()) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(languageTag)
        }
        AppCompatDelegate.setApplicationLocales(locales)
    }
}
