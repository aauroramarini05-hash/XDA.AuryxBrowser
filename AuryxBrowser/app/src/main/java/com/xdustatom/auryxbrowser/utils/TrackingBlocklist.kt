package com.xdustatom.auryxbrowser.utils

import android.content.Context

/**
 * Dreamer Shield — conservative blocklists with two independent toggles:
 * ad blocking ([KEY_ADBLOCK]) and anti-tracking ([KEY_ANTI_TRACKING]).
 * Only exact hosts or subdomains match, and only sub-resource requests
 * are ever blocked (the main frame is never intercepted), so a page the
 * user opens directly is never blanked by these lists.
 */
object TrackingBlocklist {

    const val PREFS_NAME = "auryx_prefs"
    const val KEY_BLOCKED_TRACKERS = "blocked_trackers"
    const val KEY_BLOCKED_ADS = "blocked_ads"
    const val KEY_ADBLOCK = "adblock_enabled"
    const val KEY_ANTI_TRACKING = "anti_tracking_enabled"

    enum class Category { AD, TRACKER }

    private val AD_DOMAINS = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "ads.yahoo.com",
        "amazon-adsystem.com",
        "criteo.com",
        "outbrain.com",
        "taboola.com",
        "adnxs.com",
        "rubiconproject.com",
        "pubmatic.com",
        "openx.net",
        "smartadserver.com",
        "teads.tv"
    )

    private val TRACKER_DOMAINS = setOf(
        "google-analytics.com",
        "googletagmanager.com",
        "facebook.net",
        "connect.facebook.net",
        "analytics.twitter.com",
        "scorecardresearch.com",
        "hotjar.com",
        "mixpanel.com",
        "segment.io",
        "segment.com",
        "amplitude.com",
        "fullstory.com",
        "mouseflow.com",
        "clarity.ms",
        "quantserve.com",
        "chartbeat.com"
    )

    private fun matches(host: String?, domains: Set<String>): Boolean {
        val h = host?.lowercase().orEmpty()
        if (h.isBlank()) return false
        return domains.any { h == it || h.endsWith(".$it") }
    }

    fun isAd(host: String?): Boolean = matches(host, AD_DOMAINS)

    fun isTracker(host: String?): Boolean = matches(host, TRACKER_DOMAINS)

    fun isAdBlockEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ADBLOCK, true)

    fun isAntiTrackingEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ANTI_TRACKING, true)

    fun setAdBlockEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ADBLOCK, enabled).apply()
    }

    fun setAntiTrackingEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ANTI_TRACKING, enabled).apply()
    }

    /**
     * Category to block for [host] given the two toggles, or null to let
     * the request through. A host on both lists counts as an ad first.
     */
    fun shouldBlock(context: Context, host: String?): Category? {
        if (isAd(host) && isAdBlockEnabled(context)) return Category.AD
        if (isTracker(host) && isAntiTrackingEnabled(context)) return Category.TRACKER
        return null
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Thread-safe-ish counter increment (SharedPreferences apply()). */
    fun incrementBlocked(context: Context, category: Category = Category.TRACKER) {
        try {
            val p = prefs(context)
            val key = if (category == Category.AD) KEY_BLOCKED_ADS else KEY_BLOCKED_TRACKERS
            p.edit().putLong(key, p.getLong(key, 0L) + 1).apply()
        } catch (_: Exception) {
            // Shield must never break page loading.
        }
    }

    fun blockedCount(context: Context): Long = blockedAdsCount(context) + blockedTrackersCount(context)

    fun blockedAdsCount(context: Context): Long = runCatching {
        prefs(context).getLong(KEY_BLOCKED_ADS, 0L)
    }.getOrDefault(0L)

    fun blockedTrackersCount(context: Context): Long = runCatching {
        prefs(context).getLong(KEY_BLOCKED_TRACKERS, 0L)
    }.getOrDefault(0L)
}
