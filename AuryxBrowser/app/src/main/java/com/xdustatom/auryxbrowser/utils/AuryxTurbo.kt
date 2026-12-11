package com.xdustatom.auryxbrowser.utils

import android.webkit.WebSettings

/**
 * Dreamer Turbo — exclusive WebView performance tuning.
 *
 * Applies only well-known [WebSettings] flags, after
 * MainActivity.applyPerformanceProfile(), so the user's performance profile
 * still decides the base behaviour and the data-saver choice wins over it.
 * No reflection, no hidden APIs, no new dependencies.
 *
 * Note: force-dark on web content is intentionally NOT implemented here:
 * it needs androidx.webkit (WebSettingsCompat), which this project does
 * not depend on, and the task forbids adding dependencies.
 */
object AuryxTurbo {

    /**
     * @param dataSaver when true, network images are blocked.
     * @param performanceMode the profile selected in Settings ("Balanced",
     * "Boost" or "Eco RAM"); "Eco RAM" keeps offscreen pre-raster off.
     */
    fun applyTurboSettings(
        settings: WebSettings,
        dataSaver: Boolean,
        performanceMode: String = "Balanced"
    ) {
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        // Let pages start media without a tap: faster video, fewer stalls.
        settings.mediaPlaybackRequiresUserGesture = false
        // offscreenPreRaster exists since API 23, the project's minSdk.
        if (performanceMode != "Eco RAM") {
            settings.offscreenPreRaster = true
        }

        if (dataSaver) {
            settings.blockNetworkImage = true
            settings.loadsImagesAutomatically = false
        }
    }
}
