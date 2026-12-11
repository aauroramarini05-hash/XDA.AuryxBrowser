package com.xdustatom.auryxbrowser.utils

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.lifecycleScope
import com.xdustatom.auryxbrowser.BuildConfig
import com.xdustatom.auryxbrowser.R
import kotlinx.coroutines.launch

/**
 * "What's New" changelog shown once per version at first launch.
 *
 * [showIfNeeded] is idempotent: it records the current version in the
 * "auryx_prefs" SharedPreferences (the same file MainActivity uses) and
 * shows the dialog only when the stored version differs. Any failure is
 * swallowed by the caller — a changelog must never block the browser
 * from starting.
 */
object AuryxWhatsNew {

    private const val PREFS_NAME = "auryx_prefs"
    private const val KEY_LAST_SEEN_VERSION = "last_seen_version"

    /** Changelog text (Italian + English), also shown from Settings. */
    val CHANGELOG_TEXT: String = """
        • Auryx Turbo: navigazione più veloce con cache e rendering ottimizzati
        • Controllo aggiornamenti da GitHub Releases, direttamente dalle Impostazioni
        • Auryx Shield: blocca i tracker più noti e conta quanti ne ha bloccati
        • Risparmio dati: blocca le immagini di rete quando attivo
        • Changelog al primo avvio: le novità di ogni versione, una sola volta
        • Workflow di release: tag v* → APK firmato e GitHub Release automatica

        • Auryx Turbo: faster browsing with optimised caching and rendering
        • Check for updates from GitHub Releases, right from Settings
        • Auryx Shield: blocks well-known trackers and counts how many
        • Data saver: blocks network images when enabled
        • What's New at first launch: every version's news, shown once
        • Release workflow: v* tags build the signed APK and publish a GitHub Release
    """.trimIndent()

    /**
     * Show the dialog once for this version. Returns true if it was shown.
     */
    fun showIfNeeded(activity: Activity): Boolean {
        return try {
            val prefs = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val current = BuildConfig.VERSION_NAME
            if (prefs.getString(KEY_LAST_SEEN_VERSION, null) == current) return false
            prefs.edit().putString(KEY_LAST_SEEN_VERSION, current).apply()
            show(activity)
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Show the changelog dialog immediately (used by Settings). */
    fun show(activity: Activity) {
        if (activity.isFinishing) return
        AlertDialog.Builder(activity, R.style.AlertDialogTheme)
            .setTitle(activity.getString(R.string.auryx_whats_new_title))
            .setMessage(CHANGELOG_TEXT)
            .setPositiveButton(R.string.auryx_great) { dialog, _ -> dialog.dismiss() }
            .setNeutralButton(R.string.settings_check_updates) { dialog, _ ->
                dialog.dismiss()
                checkUpdatesAndOpen(activity)
            }
            .show()
    }

    /**
     * Run an update check and, only if a newer release exists, offer to open
     * the release page. Up-to-date / error outcomes stay silent here so the
     * startup flow is never interrupted by a toast or dialog.
     */
    fun checkUpdatesAndOpen(activity: Activity) {
        if (activity.isFinishing) return
        val scope = (activity as? androidx.appcompat.app.AppCompatActivity)?.lifecycleScope
            ?: return
        scope.launch {
            val result = runCatching { UpdateChecker.checkForUpdates() }.getOrNull() ?: return@launch
            if (activity.isFinishing) return@launch
            if (result.hasUpdate) {
                AlertDialog.Builder(activity, R.style.AlertDialogTheme)
                    .setTitle(R.string.settings_update_available)
                    .setMessage(
                        activity.getString(
                            R.string.settings_update_available_msg,
                            UpdateChecker.getCurrentVersion(),
                            result.latestVersion ?: ""
                        )
                    )
                    .setPositiveButton(R.string.settings_download_update) { _, _ ->
                        activity.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(result.downloadUrl))
                        )
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
        }
    }
}
