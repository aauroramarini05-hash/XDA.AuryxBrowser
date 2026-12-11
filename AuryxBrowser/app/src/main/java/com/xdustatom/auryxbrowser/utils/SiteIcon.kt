package com.xdustatom.auryxbrowser.utils

import android.net.Uri
import com.xdustatom.auryxbrowser.R

/** Real logo drawable for well-known hosts, generic star otherwise. */
object SiteIcon {

    fun hostOf(url: String): String {
        val host = runCatching { Uri.parse(url).host }.getOrNull().orEmpty().lowercase()
        return host.removePrefix("www.").removePrefix("m.")
    }

    fun drawableFor(url: String): Int {
        val host = hostOf(url)
        return when {
            host.contains("google.") -> R.drawable.ic_shortcut_google
            host.contains("youtube.") || host == "youtu.be" -> R.drawable.ic_shortcut_youtube
            host.contains("discord.") -> R.drawable.ic_discord
            host.contains("roblox.") -> R.drawable.ic_roblox
            host.contains("twitch.") -> R.drawable.ic_twitch
            host.contains("wikipedia.") -> R.drawable.ic_shortcut_wikipedia
            host.contains("github.") -> R.drawable.ic_shortcut_github
            host == "x.com" || host.contains("twitter.") -> R.drawable.ic_shortcut_x
            else -> R.drawable.ic_star_filled
        }
    }

    /** Pretty title fallback from a URL when no page title is stored. */
    fun titleFor(url: String): String {
        val host = hostOf(url)
        if (host.isBlank()) return url
        val name = host.substringBefore('.')
        return name.replaceFirstChar { it.uppercase() }
    }
}
