package com.xdustatom.auryxbrowser.fragments

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.xdustatom.auryxbrowser.BuildConfig
import com.xdustatom.auryxbrowser.R
import com.xdustatom.auryxbrowser.activities.MainActivity

/** Dreamer menu screen (fragment_menu). Every row is wired. */
class MenuFragment : Fragment(R.layout.fragment_menu) {

    companion object {
        fun newInstance(): MenuFragment = MenuFragment()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val main = activity as? MainActivity ?: return

        view.findViewById<TextView>(R.id.tvMenuVersion)?.text =
            "Versione ${BuildConfig.VERSION_NAME}"

        fun row(id: Int, action: () -> Unit) {
            view.findViewById<View>(id)?.setOnClickListener { action() }
        }

        row(R.id.menuNewTab) { main.createNewTab() }
        row(R.id.menuIncognito) { main.showIncognitoIntro() }
        row(R.id.menuManageTabs) { main.showTabsScreen() }
        row(R.id.menuBookmarks) { main.showBookmarks() }
        row(R.id.menuDownloads) { main.showDownloads() }
        row(R.id.menuHistory) { main.showHistory() }
        row(R.id.menuShareApp) { main.shareApp() }
        row(R.id.menuFind) { main.findInPage() }
        row(R.id.menuTranslate) { main.translateCurrentPage() }
        row(R.id.menuTools) { main.showTools() }
        row(R.id.menuSettings) { main.showSettings() }
        row(R.id.menuHelp) { main.showHelp() }
        row(R.id.btnCloseMenu) { main.returnToBrowser() }
    }
}
