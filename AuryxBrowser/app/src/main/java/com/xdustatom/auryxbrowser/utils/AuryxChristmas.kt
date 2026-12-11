package com.xdustatom.auryxbrowser.utils

import android.content.Context

/**
 * TEMPORARY — Christmas theme, remove after the holidays.
 *
 * How to remove it completely:
 * 1. Delete this file.
 * 2. Delete the `ThemeOverlay.Christmas` style from res/values/themes.xml.
 * 3. Delete the `swChristmasTheme` switch from fragment_settings.xml
 *    and its binding in SettingsFragment.kt.
 * 4. Delete the `tvChristmasGreeting` view from activity_main.xml
 *    and its visibility line in MainActivity.kt.
 * 5. In AuryxAccent.kt, delete the Christmas branches in [AuryxAccent.applyTheme]
 *    and [AuryxAccent.applyAccent] (and the import below).
 * Nothing else depends on Christmas: turning the switch off already
 * restores the normal minimal look with the user's chosen accent,
 * because the flag is separate from the saved accent colour.
 *
 * When the switch is on, the app uses a warm red accent with gold
 * details on the usual deep-green dark background; the home shows a
 * single discreet "Merry Christmas" line. Nothing else changes.
 */
object AuryxChristmas {

    /** SharedPreferences key in "auryx_prefs" (off by default). */
    const val KEY = "christmas_theme"

    private const val PREFS_NAME = "auryx_prefs"

    fun isEnabled(context: Context): Boolean {
        return runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY, false)
        }.getOrDefault(false)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY, enabled).apply()
        }
    }
}
