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
 * "Novità" shown once per version at first launch. Records the current
 * version in "auryx_prefs" and shows the dialog only when it changes.
 * A changelog must never block the browser from starting.
 */
object AuryxWhatsNew {

    private const val PREFS_NAME = "auryx_prefs"
    private const val KEY_LAST_SEEN_VERSION = "last_seen_version"

    val CHANGELOG_TEXT: String = """
        Benvenuto in DreamerBrowser ${BuildConfig.VERSION_NAME}!

        • Nuovo design nero con bagliore verde neon
        • Home con scorciatoie, suggeriti e ricerche rapide
        • Modalità in incognito vera: niente cronologia né segnalibri
        • Schede, segnalibri e download ridisegnati
        • Temi Neon, Blu, Viola e Chiaro, più sei colori accento
        • Blocco annunci e anti-tracciamento separati
        • Tema Natale: rosso caldo e oro, solo per le feste

        Naviga senza limiti.
    """.trimIndent()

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

    fun show(activity: Activity) {
        if (activity.isFinishing) return
        AlertDialog.Builder(activity, R.style.AlertDialogTheme)
            .setTitle("Novità di DreamerBrowser")
            .setMessage(CHANGELOG_TEXT)
            .setPositiveButton("Fantastico") { dialog, _ -> dialog.dismiss() }
            .setNeutralButton("Controlla aggiornamenti") { dialog, _ ->
                dialog.dismiss()
                checkUpdatesAndOpen(activity)
            }
            .show()
    }

    /**
     * Run an update check and, only if a newer release exists, offer to
     * open the release page. Up-to-date / error outcomes stay silent.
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
                    .setTitle("Aggiornamento disponibile")
                    .setMessage(
                        "Versione attuale: ${UpdateChecker.getCurrentVersion()}\n" +
                            "Nuova versione: ${result.latestVersion ?: ""}"
                    )
                    .setPositiveButton("Scarica aggiornamento") { _, _ ->
                        activity.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(result.downloadUrl))
                        )
                    }
                    .setNegativeButton("Annulla", null)
                    .show()
            }
        }
    }
}
