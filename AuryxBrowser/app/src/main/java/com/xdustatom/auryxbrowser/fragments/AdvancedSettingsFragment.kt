package com.xdustatom.auryxbrowser.fragments

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.CompoundButton
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import com.xdustatom.auryxbrowser.BuildConfig
import com.xdustatom.auryxbrowser.R
import com.xdustatom.auryxbrowser.activities.MainActivity
import com.xdustatom.auryxbrowser.utils.PreferencesManager
import com.xdustatom.auryxbrowser.utils.TrackingBlocklist

/**
 * Advanced settings (fragment_advanced_settings): ad-block and
 * anti-tracking as separate real toggles, data saver, secure DNS
 * (preference + system Private DNS settings — WebView has no per-app
 * DoH switch, so we never pretend otherwise), downloads, gestures info,
 * simple debug info and reset with confirmation.
 */
class AdvancedSettingsFragment : Fragment(R.layout.fragment_advanced_settings) {

    companion object {
        fun newInstance(): AdvancedSettingsFragment = AdvancedSettingsFragment()
        const val KEY_SECURE_DNS = "secure_dns"
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val context = requireContext()
        val prefs = context.getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE)
        val main = activity as? MainActivity

        view.findViewById<View>(R.id.btnBackAdvanced)?.setOnClickListener {
            main?.goBackFromFragment() ?: parentFragmentManager.popBackStack()
        }

        bindSwitch(view, R.id.swAdBlock, TrackingBlocklist.isAdBlockEnabled(context)) { checked ->
            TrackingBlocklist.setAdBlockEnabled(context, checked)
            toast(if (checked) "Blocco annunci attivo" else "Blocco annunci disattivato")
        }
        bindSwitch(
            view, R.id.swAntiTracking, TrackingBlocklist.isAntiTrackingEnabled(context)
        ) { checked ->
            TrackingBlocklist.setAntiTrackingEnabled(context, checked)
            toast(if (checked) "Anti-tracciamento attivo" else "Anti-tracciamento disattivato")
        }
        bindSwitch(
            view, R.id.swDataSaverAdvanced,
            prefs.getBoolean(MainActivity.KEY_DATA_SAVER, false)
        ) { checked ->
            prefs.edit().putBoolean(MainActivity.KEY_DATA_SAVER, checked).apply()
            toast(
                if (checked) "Risparmio dati attivo: le immagini di rete sono bloccate"
                else "Risparmio dati disattivato"
            )
        }
        bindSwitch(view, R.id.swSecureDns, prefs.getBoolean(KEY_SECURE_DNS, false)) { checked ->
            prefs.edit().putBoolean(KEY_SECURE_DNS, checked).apply()
            if (checked) showSecureDnsDialog()
        }

        view.findViewById<View>(R.id.rowDownloadSettings)?.setOnClickListener {
            main?.showDownloads()
        }
        view.findViewById<View>(R.id.rowGestures)?.setOnClickListener { showGestures() }
        view.findViewById<View>(R.id.rowDebug)?.setOnClickListener { showDebugInfo() }
        view.findViewById<View>(R.id.btnResetSettings)?.setOnClickListener { confirmReset() }
    }

    private fun bindSwitch(
        root: View,
        id: Int,
        initial: Boolean,
        onChange: (Boolean) -> Unit
    ) {
        val view = root.findViewById<View>(id) ?: return
        (view as? CompoundButton)?.isChecked = initial
        view.isSelected = initial
        view.setOnClickListener {
            val checked = (view as? CompoundButton)?.isChecked ?: !view.isSelected
            (view as? CompoundButton)?.isChecked = checked
            view.isSelected = checked
            onChange(checked)
        }
    }

    private fun toast(text: String) {
        Toast.makeText(requireContext(), text, Toast.LENGTH_SHORT).show()
    }

    /**
     * Honest secure DNS: Android WebView offers no per-app DoH API, so
     * the real switch is the system Private DNS (DNS-over-TLS), which
     * then protects DreamerBrowser too. We open that system screen.
     */
    private fun showSecureDnsDialog() {
        AlertDialog.Builder(requireContext(), R.style.AlertDialogTheme)
            .setTitle("DNS sicuro")
            .setMessage(
                "DreamerBrowser usa il DNS privato di sistema: protegge " +
                    "anche la navigazione nel browser. Apri le impostazioni " +
                    "di sistema e imposta \"DNS privato\" su Automatico o su " +
                    "un provider a tua scelta."
            )
            .setPositiveButton("Apri impostazioni DNS") { _, _ -> openPrivateDnsSettings() }
            .setNegativeButton("Più tardi", null)
            .show()
    }

    private fun openPrivateDnsSettings() {
        val candidates = mutableListOf<Intent>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            candidates.add(Intent("android.settings.PRIVATE_DNS_SETTINGS"))
        }
        candidates.add(Intent(Settings.ACTION_WIRELESS_SETTINGS))
        candidates.add(Intent(Settings.ACTION_SETTINGS))
        for (intent in candidates) {
            try {
                startActivity(intent)
                return
            } catch (_: Exception) {
                // Try the next candidate.
            }
        }
        toast("Impossibile aprire le impostazioni di sistema")
    }

    private fun showGestures() {
        AlertDialog.Builder(requireContext(), R.style.AlertDialogTheme)
            .setTitle("Gesti")
            .setMessage(
                "• Scorri dal bordo o usa Indietro per tornare alla pagina precedente\n" +
                    "• Premi a lungo una scorciatoia nella Home per modificarla o rimuoverla\n" +
                    "• Premi a lungo un segnalibro, una voce di cronologia o un " +
                    "download per le opzioni\n" +
                    "• Premi a lungo il pulsante di ricarica per interrompere il caricamento"
            )
            .setPositiveButton("Ho capito", null)
            .show()
    }

    private fun showDebugInfo() {
        val main = activity as? MainActivity
        val downloads = PreferencesManager(requireContext()).getDownloads().size
        val message = buildString {
            append("DreamerBrowser ${BuildConfig.VERSION_NAME}\n")
            append("Schede aperte: ${main?.tabsSnapshot()?.size ?: 0}\n")
            append("Download in elenco: $downloads\n")
            append(
                "Annunci bloccati: " +
                    "${TrackingBlocklist.blockedAdsCount(requireContext())}\n"
            )
            append(
                "Tracker bloccati: " +
                    "${TrackingBlocklist.blockedTrackersCount(requireContext())}"
            )
        }
        AlertDialog.Builder(requireContext(), R.style.AlertDialogTheme)
            .setTitle("Informazioni")
            .setMessage(message)
            .setPositiveButton("Chiudi", null)
            .show()
    }

    private fun confirmReset() {
        AlertDialog.Builder(requireContext(), R.style.AlertDialogTheme)
            .setTitle("Ripristina impostazioni")
            .setMessage(
                "Tutte le impostazioni torneranno ai valori iniziali. " +
                    "Cronologia, segnalibri, download e schede resteranno."
            )
            .setPositiveButton("Ripristina") { _, _ ->
                val prefs = requireContext()
                    .getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE)
                // Settings keys only: user data (bookmarks/history/downloads
                // live under other keys) is preserved.
                val settingKeys = listOf(
                    MainActivity.KEY_HOME,
                    MainActivity.KEY_DESKTOP_MODE,
                    MainActivity.KEY_SEARCH_ENGINE,
                    MainActivity.KEY_APP_LANGUAGE,
                    MainActivity.KEY_JAVASCRIPT_ENABLED,
                    MainActivity.KEY_LOAD_IMAGES,
                    MainActivity.KEY_THEME_ACCENT,
                    MainActivity.KEY_PERFORMANCE_MODE,
                    MainActivity.KEY_DATA_SAVER,
                    "theme_mode",
                    "christmas_theme",
                    TrackingBlocklist.KEY_ADBLOCK,
                    TrackingBlocklist.KEY_ANTI_TRACKING,
                    KEY_SECURE_DNS,
                    "custom_shortcut_name",
                    "custom_shortcut_url"
                )
                prefs.edit().apply { settingKeys.forEach { remove(it) } }.apply()
                toast("Impostazioni ripristinate")
                requireActivity().recreate()
            }
            .setNegativeButton("Annulla", null)
            .show()
    }
}
