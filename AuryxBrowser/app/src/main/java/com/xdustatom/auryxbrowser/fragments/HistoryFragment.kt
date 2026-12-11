package com.xdustatom.auryxbrowser.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.ImageView
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xdustatom.auryxbrowser.R
import com.xdustatom.auryxbrowser.activities.BrowserStore
import com.xdustatom.auryxbrowser.activities.MainActivity
import com.xdustatom.auryxbrowser.adapters.HistoryAdapter
import com.xdustatom.auryxbrowser.models.HistoryItem
import com.xdustatom.auryxbrowser.utils.PreferencesManager
import com.xdustatom.auryxbrowser.utils.SiteIcon

/**
 * Browsing history (fragment_history): real merged history, opens
 * inside DreamerBrowser, long-press deletes one entry, clear asks first.
 * historyList may be a ListView or RecyclerView: both are handled.
 */
class HistoryFragment : Fragment(R.layout.fragment_history) {

    companion object {
        fun newInstance(): HistoryFragment = HistoryFragment()
    }

    private lateinit var store: BrowserStore
    private lateinit var prefs: PreferencesManager
    private var root: View? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        root = view
        store = BrowserStore(requireContext())
        prefs = PreferencesManager(requireContext())
        view.findViewById<View>(R.id.btnClearHistory)?.setOnClickListener { confirmClear() }
        render()
    }

    override fun onResume() {
        super.onResume()
        if (root != null) render()
    }

    private fun items(): List<HistoryItem> {
        val titled = prefs.getHistory().associateBy { it.url }
        val urls = (store.getHistory() + titled.keys).distinct()
        return urls.map { url ->
            titled[url] ?: HistoryItem(url = url, title = SiteIcon.titleFor(url), timestamp = 0L)
        }
    }

    private fun render() {
        val view = root ?: return
        val data = items()
        when (val list = view.findViewById<View>(R.id.historyList)) {
            is RecyclerView -> {
                list.layoutManager = LinearLayoutManager(requireContext())
                list.adapter = HistoryAdapter(
                    items = data,
                    onItemClick = { openInternal(it.url) },
                    onItemLongClick = { confirmDelete(it) }
                )
            }
            is ListView -> {
                list.adapter = object : ArrayAdapter<HistoryItem>(requireContext(), 0, data) {
                    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                        val v = convertView ?: LayoutInflater.from(context)
                            .inflate(R.layout.list_item_link, parent, false)
                        val item = getItem(position)!!
                        v.findViewById<TextView>(R.id.tvTitle)?.text =
                            item.title.ifBlank { SiteIcon.titleFor(item.url) }
                        v.findViewById<TextView>(R.id.tvSubtitle)?.text = item.url
                        when (val icon = v.findViewById<View>(R.id.tvIcon)) {
                            is ImageView -> icon.setImageResource(SiteIcon.drawableFor(item.url))
                            is TextView -> icon.text =
                                item.title.firstOrNull()?.uppercase() ?: "•"
                        }
                        return v
                    }
                }
                list.setOnItemClickListener { _, _, position, _ ->
                    data.getOrNull(position)?.let { openInternal(it.url) }
                }
                list.setOnItemLongClickListener { _, _, position, _ ->
                    data.getOrNull(position)?.let { confirmDelete(it) }
                    true
                }
            }
        }
        if (data.isEmpty()) {
            Toast.makeText(requireContext(), "Nessuna cronologia", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openInternal(url: String) {
        (activity as? MainActivity)?.openUrlInBrowser(url)
            ?: Toast.makeText(requireContext(), "Impossibile aprire il link", Toast.LENGTH_SHORT)
                .show()
    }

    private fun confirmDelete(item: HistoryItem) {
        AlertDialog.Builder(requireContext(), R.style.AlertDialogTheme)
            .setTitle("Elimina dalla cronologia")
            .setMessage(item.url)
            .setPositiveButton("Elimina") { _, _ ->
                store.removeHistory(item.url)
                prefs.removeHistoryByUrl(item.url)
                render()
            }
            .setNegativeButton("Annulla", null)
            .show()
    }

    private fun confirmClear() {
        if (items().isEmpty()) {
            Toast.makeText(requireContext(), "Nessuna cronologia", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(requireContext(), R.style.AlertDialogTheme)
            .setTitle("Cancella cronologia")
            .setMessage("Vuoi eliminare tutta la cronologia di navigazione?")
            .setPositiveButton("Elimina tutto") { _, _ ->
                store.clearHistory()
                prefs.clearHistory()
                Toast.makeText(requireContext(), "Cronologia eliminata", Toast.LENGTH_SHORT).show()
                render()
            }
            .setNegativeButton("Annulla", null)
            .show()
    }
}
