package com.xdustatom.auryxbrowser.fragments

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.android.material.textfield.TextInputEditText
import com.xdustatom.auryxbrowser.BuildConfig
import com.xdustatom.auryxbrowser.R
import com.xdustatom.auryxbrowser.activities.BrowserStore
import com.xdustatom.auryxbrowser.activities.MainActivity
import com.xdustatom.auryxbrowser.utils.AuryxWhatsNew
import com.xdustatom.auryxbrowser.utils.LocaleHelper
import com.xdustatom.auryxbrowser.utils.TrackingBlocklist
import com.xdustatom.auryxbrowser.utils.UpdateChecker
import kotlinx.coroutines.launch

class SettingsFragment : Fragment(R.layout.fragment_settings) {

    companion object {
        fun newInstance(): SettingsFragment = SettingsFragment()
    }

    private data class LanguageOption(
        val label: String,
        val languageTag: String
    )

    private lateinit var store: BrowserStore
    private var selectedPerformanceMode: String = "Balanced"

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        store = BrowserStore(requireContext())

        val prefs = requireContext().getSharedPreferences(
            MainActivity.PREFS,
            Context.MODE_PRIVATE
        )

        val swDesktop = view.findViewById<SwitchMaterial>(R.id.swDesktopMode)
        val swJavascript = view.findViewById<SwitchMaterial>(R.id.swJavascript)
        val swLoadImages = view.findViewById<SwitchMaterial>(R.id.swLoadImages)
        val swDataSaver = view.findViewById<SwitchMaterial>(R.id.swDataSaver)
        val etHome = view.findViewById<TextInputEditText>(R.id.etHomeUrl)
        val dropSearchEngine = view.findViewById<AutoCompleteTextView>(R.id.dropSearchEngine)
        val dropLanguage = view.findViewById<AutoCompleteTextView>(R.id.dropLanguage)
        val dropAccentTheme = view.findViewById<AutoCompleteTextView>(R.id.dropAccentTheme)
        val cardPerfBalanced = view.findViewById<MaterialCardView>(R.id.cardPerfBalanced)
        val cardPerfBoost = view.findViewById<MaterialCardView>(R.id.cardPerfBoost)
        val cardPerfEco = view.findViewById<MaterialCardView>(R.id.cardPerfEco)
        val btnSave = view.findViewById<MaterialButton>(R.id.btnSaveSettings)
        val btnClearHistory = view.findViewById<MaterialButton>(R.id.btnClearHistorySettings)
        val btnClearBookmarks = view.findViewById<MaterialButton>(R.id.btnClearBookmarksSettings)
        val btnCheckUpdates = view.findViewById<MaterialButton>(R.id.btnCheckUpdates)
        val btnWhatsNew = view.findViewById<MaterialButton>(R.id.btnWhatsNew)
        val tvVersion = view.findViewById<TextView>(R.id.tvVersion)
        val tvBlockedTrackers = view.findViewById<TextView>(R.id.tvBlockedTrackers)

        val searchEngines = listOf("DuckDuckGo", "Google", "Bing")
        val languageOptions = listOf(
            LanguageOption("System Default", ""),
            LanguageOption("English", "en"),
            LanguageOption("Italiano", "it"),
            LanguageOption("Español", "es"),
            LanguageOption("Français", "fr"),
            LanguageOption("Deutsch", "de")
        )
        val languageLabels = languageOptions.map { it.label }
        val accentOptions = listOf("Neon Green", "Ocean Blue", "Sunset Orange", "Purple", "Gradient Aurora", "Gradient Magma")

        dropSearchEngine.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, searchEngines)
        )
        dropLanguage.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, languageLabels)
        )
        dropAccentTheme.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, accentOptions)
        )

        dropSearchEngine.keyListener = null
        dropLanguage.keyListener = null
        dropAccentTheme.keyListener = null

        dropSearchEngine.setOnClickListener { dropSearchEngine.showDropDown() }
        dropLanguage.setOnClickListener { dropLanguage.showDropDown() }
        dropAccentTheme.setOnClickListener { dropAccentTheme.showDropDown() }

        swDesktop.isChecked = prefs.getBoolean(MainActivity.KEY_DESKTOP_MODE, false)
        swJavascript.isChecked = prefs.getBoolean(MainActivity.KEY_JAVASCRIPT_ENABLED, true)
        swLoadImages.isChecked = prefs.getBoolean(MainActivity.KEY_LOAD_IMAGES, true)
        swDataSaver.isChecked = prefs.getBoolean(MainActivity.KEY_DATA_SAVER, false)

        etHome.setText(
            prefs.getString(MainActivity.KEY_HOME, MainActivity.DEFAULT_HOME)
                ?: MainActivity.DEFAULT_HOME
        )

        dropSearchEngine.setText(
            prefs.getString(MainActivity.KEY_SEARCH_ENGINE, "DuckDuckGo") ?: "DuckDuckGo",
            false
        )

        val savedLanguage = prefs.getString(MainActivity.KEY_APP_LANGUAGE, "") ?: ""
        val savedAccent = prefs.getString(MainActivity.KEY_THEME_ACCENT, "Neon Green") ?: "Neon Green"
        selectedPerformanceMode = prefs.getString(MainActivity.KEY_PERFORMANCE_MODE, "Balanced") ?: "Balanced"

        val currentLanguageOption = languageOptions.firstOrNull {
            it.languageTag == savedLanguage || it.label == savedLanguage
        } ?: languageOptions.first()

        dropLanguage.setText(currentLanguageOption.label, false)
        dropAccentTheme.setText(savedAccent, false)
        applyPerformanceSelection(
            selectedPerformanceMode,
            cardPerfBalanced,
            cardPerfBoost,
            cardPerfEco
        )

        cardPerfBalanced.setOnClickListener {
            selectedPerformanceMode = "Balanced"
            applyPerformanceSelection(selectedPerformanceMode, cardPerfBalanced, cardPerfBoost, cardPerfEco)
        }
        cardPerfBoost.setOnClickListener {
            selectedPerformanceMode = "Boost"
            applyPerformanceSelection(selectedPerformanceMode, cardPerfBalanced, cardPerfBoost, cardPerfEco)
        }
        cardPerfEco.setOnClickListener {
            selectedPerformanceMode = "Eco RAM"
            applyPerformanceSelection(selectedPerformanceMode, cardPerfBalanced, cardPerfBoost, cardPerfEco)
        }

        tvVersion.text = "Version ${BuildConfig.VERSION_NAME}"
        tvBlockedTrackers.text = getString(
            R.string.auryx_blocked_trackers,
            TrackingBlocklist.blockedCount(requireContext())
        )

        btnCheckUpdates.setOnClickListener {
            Toast.makeText(
                requireContext(),
                getString(R.string.settings_checking_updates),
                Toast.LENGTH_SHORT
            ).show()
            viewLifecycleOwner.lifecycleScope.launch {
                val result = runCatching { UpdateChecker.checkForUpdates() }.getOrNull()
                if (!isAdded) return@launch
                if (result == null || (result.error != null && result.latestVersion == null)) {
                    Toast.makeText(
                        requireContext(),
                        getString(
                            R.string.auryx_update_check_failed,
                            result?.error ?: "unknown error"
                        ),
                        Toast.LENGTH_LONG
                    ).show()
                    return@launch
                }
                if (result.hasUpdate) {
                    AlertDialog.Builder(requireContext(), R.style.AlertDialogTheme)
                        .setTitle(R.string.settings_update_available)
                        .setMessage(
                            getString(
                                R.string.settings_update_available_msg,
                                UpdateChecker.getCurrentVersion(),
                                result.latestVersion ?: ""
                            )
                        )
                        .setPositiveButton(R.string.settings_download_update) { _, _ ->
                            startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(result.downloadUrl))
                            )
                        }
                        .setNegativeButton(android.R.string.cancel, null)
                        .show()
                } else {
                    Toast.makeText(
                        requireContext(),
                        getString(
                            R.string.settings_up_to_date_msg,
                            UpdateChecker.getCurrentVersion()
                        ),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

        btnWhatsNew.setOnClickListener {
            AuryxWhatsNew.show(requireActivity())
        }

        btnSave.setOnClickListener {
            val home = etHome.text?.toString()?.trim().orEmpty()
            val selectedSearchEngine = dropSearchEngine.text?.toString()?.trim().orEmpty()
            val selectedLanguageLabel = dropLanguage.text?.toString()?.trim().orEmpty()
            val selectedAccent = dropAccentTheme.text?.toString()?.trim().orEmpty()

            val safeSearchEngine =
                if (selectedSearchEngine in searchEngines) selectedSearchEngine else "DuckDuckGo"

            val safeLanguage = languageOptions.firstOrNull { it.label == selectedLanguageLabel }
                ?: languageOptions.first()
            val safeAccent = if (selectedAccent in accentOptions) selectedAccent else "Neon Green"
            val normalizedHome = normalizeHomeUrl(home)

            prefs.edit()
                .putBoolean(MainActivity.KEY_DESKTOP_MODE, swDesktop.isChecked)
                .putBoolean(MainActivity.KEY_JAVASCRIPT_ENABLED, swJavascript.isChecked)
                .putBoolean(MainActivity.KEY_LOAD_IMAGES, swLoadImages.isChecked)
                .putBoolean(MainActivity.KEY_DATA_SAVER, swDataSaver.isChecked)
                .putString(MainActivity.KEY_HOME, normalizedHome)
                .putString(MainActivity.KEY_SEARCH_ENGINE, safeSearchEngine)
                .putString(MainActivity.KEY_APP_LANGUAGE, safeLanguage.languageTag)
                .putString(MainActivity.KEY_THEME_ACCENT, safeAccent)
                .putString(MainActivity.KEY_PERFORMANCE_MODE, selectedPerformanceMode)
                .apply()

            applyLanguage(safeLanguage.languageTag)
            LocaleHelper.setLanguage(requireContext(), safeLanguage.languageTag)

            Toast.makeText(requireContext(), getString(R.string.language_changed), Toast.LENGTH_SHORT).show()
            requireActivity().finish()
            startActivity(requireActivity().intent)
        }

        btnClearHistory.setOnClickListener {
            store.clearHistory()
            Toast.makeText(requireContext(), "History cleared", Toast.LENGTH_SHORT).show()
        }

        btnClearBookmarks.setOnClickListener {
            store.clearBookmarks()
            Toast.makeText(requireContext(), "Bookmarks cleared", Toast.LENGTH_SHORT).show()
        }
    }

    private fun applyPerformanceSelection(
        mode: String,
        balanced: MaterialCardView,
        boost: MaterialCardView,
        eco: MaterialCardView
    ) {
        val selectedColor = ContextCompat.getColor(requireContext(), R.color.neon_green)
        val normalColor = ContextCompat.getColor(requireContext(), R.color.neon_green_dim)

        balanced.strokeColor = if (mode == "Balanced") selectedColor else normalColor
        boost.strokeColor = if (mode == "Boost") selectedColor else normalColor
        eco.strokeColor = if (mode == "Eco RAM") selectedColor else normalColor

        balanced.strokeWidth = if (mode == "Balanced") 2 else 1
        boost.strokeWidth = if (mode == "Boost") 2 else 1
        eco.strokeWidth = if (mode == "Eco RAM") 2 else 1
    }

    private fun normalizeHomeUrl(input: String): String {
        if (input.isBlank()) {
            return MainActivity.DEFAULT_HOME
        }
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
