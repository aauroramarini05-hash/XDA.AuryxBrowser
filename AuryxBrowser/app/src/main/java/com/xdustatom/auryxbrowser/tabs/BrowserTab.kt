package com.xdustatom.auryxbrowser.tabs

/**
 * One browser tab. Incognito tabs live only in memory: they are never
 * written to disk (see TabsRepository.saveTabs) and never produce
 * history or bookmarks.
 */
data class BrowserTab(
    val id: Long,
    var title: String = "Nuova scheda",
    var url: String = "",
    var lastUpdated: Long = System.currentTimeMillis(),
    var incognito: Boolean = false
)
