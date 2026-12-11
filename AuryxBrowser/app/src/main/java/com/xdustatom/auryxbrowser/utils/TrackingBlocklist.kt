package com.xdustatom.auryxbrowser.utils

import android.content.Context

/**
 * Auryx Shield — small, conservative blocklist of well-known tracking
 * domains. Only exact hosts or subdomains match, and only sub-resource
 * requests are ever blocked (the main frame is never intercepted), so a
 * page the user opens directly is never blanked by this list.
 */
object TrackingBlocklist {

    const val PREFS_NAME = "auryx_prefs"
    const val KEY_BLOCKED_TRACKERS = "blocked_trackers"

    private val TRACKER_DOMAINS = setOf(
        "google-analytics.com",
        "googletagmanager.com",
        "doubleclick.net",
        "googlesyndication.com",
        "facebook.net",
        "connect.facebook.net",
        "analytics.twitter.com",
        "ads.yahoo.com",
        "scorecardresearch.com",
        "hotjar.com",
        "mixpanel.com",
        "segment.io",
        "criteo.com",
        "outbrain.com",
        "taboola.com"
    )

    /** True when [host] is a tracker domain or a subdomain of one. */
    fun isTracker(host: String?): Boolean {
        val h = host?.lowercase().orEmpty()
        if (h.isBlank()) return false
        return TRACKER_DOMAINS.any { h == it || h.endsWith(".$it") }
    }

    /** Thread-safe-ish counter increment (SharedPreferences apply()). */
    fun incrementBlocked(context: Context) {
        try {
            val prefs = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val current = prefs.getLong(KEY_BLOCKED_TRACKERS, 0L)
            prefs.edit().putLong(KEY_BLOCKED_TRACKERS, current + 1).apply()
        } catch (_: Exception) {
            // Shield must never break page loading.
        }
    }

    fun blockedCount(context: Context): Long {
        return try {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getLong(KEY_BLOCKED_TRACKERS, 0L)
        } catch (_: Exception) {
            0L
        }
    }
}
