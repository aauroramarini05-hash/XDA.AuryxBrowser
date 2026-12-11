package com.xdustatom.auryxbrowser.fragments

import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xdustatom.auryxbrowser.R
import com.xdustatom.auryxbrowser.activities.MainActivity
import com.xdustatom.auryxbrowser.tabs.TabsAdapter

/**
 * Dreamer tabs screen (fragment_tabs): real tabs from MainActivity,
 * in-memory previews, close-all and new tab. No constructor arguments,
 * so fragment recreation is safe.
 */
class TabsFragment : Fragment(R.layout.fragment_tabs) {

    companion object {
        fun newInstance(): TabsFragment = TabsFragment()
    }

    private var recycler: RecyclerView? = null
    private var tvTabCount: TextView? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        recycler = view.findViewById(R.id.recyclerView)
        tvTabCount = view.findViewById(R.id.tvTabCount)
        recycler?.layoutManager = LinearLayoutManager(requireContext())

        view.findViewById<View>(R.id.btnAddTabTop)?.setOnClickListener { newTab() }
        view.findViewById<View>(R.id.btnNewTab)?.setOnClickListener { newTab() }
        view.findViewById<View>(R.id.btnTabsMore)?.setOnClickListener { showMore() }
        view.findViewById<View>(R.id.btnCloseAllTabs)?.setOnClickListener { confirmCloseAll() }

        render()
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun host(): MainActivity? = activity as? MainActivity

    private fun render() {
        val main = host() ?: return
        val tabs = main.tabsSnapshot()
        tvTabCount?.text = when (tabs.size) {
            1 -> "1 scheda"
            else -> "${tabs.size} schede"
        }
        recycler?.adapter = TabsAdapter(
            items = tabs,
            selectedTabId = main.selectedTabIdValue(),
            previews = main.tabPreviews(),
            favicons = main.tabFavicons(),
            onTabClick = { tab -> main.switchToTab(tab.id) },
            onTabClose = { tab ->
                main.closeTab(tab.id, navigate = false)
                render()
            }
        )
    }

    private fun newTab() {
        host()?.createNewTab()
    }

    private fun showMore() {
        val main = host() ?: return
        val options = arrayOf(
            "Nuova scheda",
            "Nuova scheda in incognito",
            "Chiudi tutte le schede"
        )
        AlertDialog.Builder(requireContext(), R.style.AlertDialogTheme)
            .setTitle("Schede")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> newTab()
                    1 -> main.showIncognitoIntro()
                    2 -> confirmCloseAll()
                }
            }
            .show()
    }

    private fun confirmCloseAll() {
        val main = host() ?: return
        val count = main.tabsSnapshot().size
        AlertDialog.Builder(requireContext(), R.style.AlertDialogTheme)
            .setTitle("Chiudi tutte le schede")
            .setMessage("Vuoi chiudere tutte le $count schede aperte?")
            .setPositiveButton("Chiudi tutto") { _, _ ->
                main.closeAllTabs(navigate = false)
                render()
                Toast.makeText(requireContext(), "Schede chiuse", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Annulla", null)
            .show()
    }
}
