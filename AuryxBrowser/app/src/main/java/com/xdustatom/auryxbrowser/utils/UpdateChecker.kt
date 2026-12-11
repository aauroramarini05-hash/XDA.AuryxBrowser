package com.xdustatom.auryxbrowser.utils

import com.xdustatom.auryxbrowser.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Checks GitHub for the latest AuryxBrowser release.
 *
 * Primary source: GitHub Releases API for XDA.AuryxBrowser
 * (https://api.github.com/repos/aauroramarini05-hash/XDA.AuryxBrowser/releases/latest).
 * Fallback: the GitHub Pages site, parsing "AuryxBrowser-vX.Y.Z.apk" from its
 * HTML, as the old checker did. No silent downloads: callers open the
 * release page so the user chooses what to install.
 */
object UpdateChecker {

    const val RELEASES_URL =
        "https://github.com/aauroramarini05-hash/XDA.AuryxBrowser/releases"
    private const val RELEASES_API_URL =
        "https://api.github.com/repos/aauroramarini05-hash/XDA.AuryxBrowser/releases/latest"
    private const val UPDATE_URL = "https://aauroramarini05-hash.github.io/XDA.AuryxBrowser/"

    /** Aligned with BuildConfig.VERSION_NAME ("1.1211.08"). */
    const val CURRENT_VERSION = "1.1211.08"

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    data class UpdateResult(
        val hasUpdate: Boolean,
        val latestVersion: String?,
        val downloadUrl: String = RELEASES_URL,
        val error: String? = null
    )

    suspend fun checkForUpdates(): UpdateResult = withContext(Dispatchers.IO) {
        // Primary: GitHub Releases API.
        try {
            val request = Request.Builder()
                .url(RELEASES_API_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "AuryxBrowser/$CURRENT_VERSION")
                .build()

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string().orEmpty()
                    val json = JSONObject(body)
                    val tag = json.optString("tag_name", "").trim()
                    val htmlUrl = json.optString("html_url", RELEASES_URL).trim()
                        .ifBlank { RELEASES_URL }
                    val latest = tag.removePrefix("v").trim()
                    if (latest.isNotEmpty()) {
                        val current = getCurrentVersion()
                        return@withContext if (isNewerVersion(latest, current)) {
                            UpdateResult(true, latest, htmlUrl)
                        } else {
                            UpdateResult(false, latest, htmlUrl)
                        }
                    }
                }
                // Non-2xx or empty tag: fall through to the Pages fallback.
            }
        } catch (_: Exception) {
            // Fall through to the Pages fallback below.
        }

        // Fallback: GitHub Pages site (old behaviour).
        try {
            val request = Request.Builder().url(UPDATE_URL).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext UpdateResult(
                        false, null, RELEASES_URL,
                        "Failed to check for updates"
                    )
                }
                val html = response.body?.string() ?: ""
                val latestVersion = parseLatestVersion(html)
                val current = getCurrentVersion()
                return@withContext if (latestVersion != null && isNewerVersion(latestVersion, current)) {
                    UpdateResult(true, latestVersion, RELEASES_URL)
                } else {
                    UpdateResult(false, latestVersion ?: current, RELEASES_URL)
                }
            }
        } catch (e: Exception) {
            return@withContext UpdateResult(false, null, RELEASES_URL, "Error: ${e.message}")
        }
    }

    private fun parseLatestVersion(html: String): String? {
        // Look for APK filename pattern: AuryxBrowser-vX.X.X.apk
        val pattern = "AuryxBrowser-v([0-9]+\\.[0-9]+\\.[0-9]+)\\.apk".toRegex()
        val matches = pattern.findAll(html)

        var latestVersion: String? = null
        for (match in matches) {
            val version = match.groupValues[1]
            if (latestVersion == null || isNewerVersion(version, latestVersion)) {
                latestVersion = version
            }
        }

        return latestVersion
    }

    /**
     * Numeric, segment-by-segment comparison. Tolerates a leading "v" and a
     * trailing "-suffix" (e.g. "v1.1211.08-beta" == "1.1211.08" for the
     * numeric part). Returns true when [newVersion] is newer than
     * [currentVersion].
     */
    fun isNewerVersion(newVersion: String, currentVersion: String): Boolean {
        return compareVersions(newVersion, currentVersion) > 0
    }

    fun compareVersions(a: String, b: String): Int {
        fun parts(version: String): List<Int> =
            version.trim().removePrefix("v").split("-", limit = 2).first()
                .split(".").map { it.toIntOrNull() ?: 0 }

        val newParts = parts(a)
        val currentParts = parts(b)

        for (i in 0 until maxOf(newParts.size, currentParts.size)) {
            val newPart = newParts.getOrElse(i) { 0 }
            val currentPart = currentParts.getOrElse(i) { 0 }

            if (newPart > currentPart) return 1
            if (newPart < currentPart) return -1
        }

        return 0
    }

    fun getDownloadUrl(): String = RELEASES_URL

    fun getCurrentVersion(): String = BuildConfig.VERSION_NAME
}
