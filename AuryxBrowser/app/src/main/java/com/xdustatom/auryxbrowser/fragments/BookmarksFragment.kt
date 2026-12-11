package com.xdustatom.auryxbrowser.fragments

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xdustatom.auryxbrowser.R
import com.xdustatom.auryxbrowser.activities.BrowserStore
import com.xdustatom.auryxbrowser.activities.MainActivity
import com.xdustatom.auryxbrowser.adapters.BookmarkAdapter
import com.xdustatom.auryxbrowser.models.Bookmark
import com.xdustatom.auryxbrowser.utils.PreferencesManager
import com.xdustatom.auryxbrowser.utils.SiteIcon

/**
 * Dreamer bookmarks (fragment_bookmarks): tabs Tutti / Cartelle /
 * Recenti, real folders derived from hosts with real counts, search,
 * add (current page or manual URL), row menu (open/copy/share/delete).
 * Opening stays inside DreamerBrowser via MainActivity.
 * bookmarksList may be a RecyclerView or a ListView: both are handled.
 */
class BookmarksFragment : Fragment(R.layout.fragment_bookmarks) {

    companion object {
        fun newInstance(): BookmarksFragment = BookmarksFragment()
    }

    private enum class Tab { ALL, FOLDERS, RECENT }

    private data class Folder(val name: String, val matcher: (String) -> Boolean)

    private val folders = listOf(
        Folder("Siti preferiti") { true },
        Folder("Streaming") { host ->
            listOf(
                "youtube.", "youtu.be", "twitch.", "netflix.", "primevideo.",
                "disneyplus.", "spotify.", "hulu.", "max.com", "raiplay.", "mediaset"
            ).any { host.contains(it) }
        },
        Folder("Gaming") { host ->
            listOf(
                "roblox.", "discord.", "twitch.", "steampowered.", "steamcommunity.",
                "epicgames.", "xbox.", "playstation.", "nintendo.", "ea.com", "ubisoft."
            ).any { host.contains(it) }
        }
    )

    private lateinit var store: BrowserStore
    private lateinit var prefs: PreferencesManager
    private var currentTab = Tab.ALL
    private var activeFolder: Folder? = null
    private var query = ""
    private var root: View? = null
    private var recyclerAdapter: BookmarkAdapter? = null
    private var folderMode = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        root = view
        store = BrowserStore(requireContext())
        prefs = PreferencesManager(requireContext())

        val searchInput = findSearchInput(view)
        searchInput?.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                query = s?.toString()?.trim().orEmpty()
                render()
            }
        })

        view.findViewById<View>(R.id.btnSearchBookmarks)?.setOnClickListener {
            searchInput?.isVisible = true
            searchInput?.requestFocus()
        }
        view.findViewById<View>(R.id.btnBookmarksMore)?.setOnClickListener { showMore() }
        view.findViewById<View>(R.id.btnAddBookmark)?.setOnClickListener { showAddDialog() }
        view.findViewById<View>(R.id.btnClearBookmarks)?.setOnClickListener { confirmClear() }

        view.findViewById<View>(R.id.tabAllBookmarks)?.setOnClickListener {
            currentTab = Tab.ALL; activeFolder = null; render()
        }
        view.findViewById<View>(R.id.tabFoldersBookmarks)?.setOnClickListener {
            currentTab = Tab.FOLDERS; render()
        }
        view.findViewById<View>(R.id.tabRecentBookmarks)?.setOnClickListener {
            currentTab = Tab.RECENT; activeFolder = null; render()
        }

        render()
    }

    override fun onResume() {
        super.onResume()
        if (root != null) render()
    }

    private fun findSearchInput(view: View): EditText? {
        val v = view.findViewById<View>(R.id.searchBookmarksInput) ?: return null
        if (v is EditText) return v
        return findDescendantEditText(v)
    }

    private fun findDescendantEditText(view: View): EditText? {
        if (view is EditText) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                findDescendantEditText(view.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    /** Merged real bookmarks: BrowserStore URLs + titled PreferencesManager rows. */
    private fun allBookmarks(): List<Bookmark> {
        val titled = prefs.getBookmarks().associateBy { it.url }
        val urls = (store.getBookmarks() + titled.keys).distinct()
        return urls.map { url ->
            titled[url] ?: Bookmark(url = url, title = SiteIcon.titleFor(url), timestamp = 0L)
        }
    }

    private fun visibleBookmarks(): List<Bookmark> {
        var list = allBookmarks()
        when (currentTab) {
            Tab.ALL -> activeFolder?.let { folder ->
                list = list.filter { folder.matcher(SiteIcon.hostOf(it.url)) }
            }
            Tab.RECENT -> list = list.sortedByDescending { it.timestamp }.take(20)
            Tab.FOLDERS -> Unit
        }
        if (query.isNotBlank()) {
            val q = query.lowercase()
            list = list.filter {
                it.title.lowercase().contains(q) || it.url.lowercase().contains(q)
            }
        }
        return list
    }

    private fun folderRows(): List<Bookmark> {
        val all = allBookmarks()
        return folders.map { folder ->
            val count = all.count { folder.matcher(SiteIcon.hostOf(it.url)) }
            Bookmark(
                url = when (count) {
                    0 -> "Nessun segnalibro"
                    1 -> "1 segnalibro"
                    else -> "$count segnalibri"
                },
                title = folder.name,
                timestamp = 0L
            )
        }.filter { query.isBlank() || it.title.lowercase().contains(query.lowercase()) }
    }

    private fun render() {
        val view = root ?: return
        // Tab indicators
        view.findViewById<View>(R.id.tabAllIndicator)?.isVisible = currentTab == Tab.ALL
        view.findViewById<View>(R.id.tabFoldersIndicator)?.isVisible = currentTab == Tab.FOLDERS
        view.findViewById<View>(R.id.tabRecentIndicator)?.isVisible = currentTab == Tab.RECENT
        listOf(
            R.id.tabAllBookmarks to Tab.ALL,
            R.id.tabFoldersBookmarks to Tab.FOLDERS,
            R.id.tabRecentBookmarks to Tab.RECENT
        ).forEach { (id, tab) ->
            view.findViewById<View>(id)?.isSelected = currentTab == tab
        }

        folderMode = currentTab == Tab.FOLDERS
        val items = if (folderMode) folderRows() else visibleBookmarks()

        val empty = view.findViewById<View>(R.id.emptyBookmarks)
        empty?.isVisible = items.isEmpty()

        val listView = view.findViewById<View>(R.id.bookmarksList)
        listView?.isVisible = items.isNotEmpty()
        when (listView) {
            is RecyclerView -> {
                if (listView.layoutManager == null) {
                    listView.layoutManager = LinearLayoutManager(requireContext())
                }
                val adapter = recyclerAdapter ?: BookmarkAdapter(
                    bookmarks = items,
                    onItemClick = { onRowClick(it) },
                    onDeleteClick = { onRowMenu(it) },
                    onItemLongClick = { onRowMenu(it) },
                    iconOverride = { if (folderMode) R.drawable.ic_folder else SiteIcon.drawableFor(it.url) }
                ).also { recyclerAdapter = it }
                listView.adapter = adapter
                adapter.submit(items)
            }
            is ListView -> {
                listView.adapter = object : ArrayAdapter<Bookmark>(requireContext(), 0, items) {
                    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                        val v = convertView ?: LayoutInflater.from(context)
                            .inflate(R.layout.item_bookmark, parent, false)
                        val item = getItem(position)!!
                        v.findViewById<TextView>(R.id.tvTitle)?.text = item.title
                        v.findViewById<TextView>(R.id.tvUrl)?.text = item.url
                        when (val icon = v.findViewById<View>(R.id.tvIcon)) {
                            is ImageView -> icon.setImageResource(
                                if (folderMode) R.drawable.ic_folder
                                else SiteIcon.drawableFor(item.url)
                            )
                            is TextView -> icon.text =
                                item.title.firstOrNull()?.uppercase() ?: "★"
                        }
                        v.findViewById<View>(R.id.btnDelete)?.setOnClickListener {
                            onRowMenu(item)
                        }
                        return v
                    }
                }
                listView.setOnItemClickListener { _, _, position, _ ->
                    items.getOrNull(position)?.let { onRowClick(it) }
                }
                listView.setOnItemLongClickListener { _, _, position, _ ->
                    items.getOrNull(position)?.let { onRowMenu(it) }
                    true
                }
            }
        }
    }

    private fun onRowClick(item: Bookmark) {
        if (folderMode) {
            val folder = folders.firstOrNull { it.name == item.title } ?: return
            activeFolder = if (folder.name == "Siti preferiti") null else folder
            currentTab = Tab.ALL
            render()
            if (activeFolder != null) {
                Toast.makeText(requireContext(), folder.name, Toast.LENGTH_SHORT).show()
            }
            return
        }
        openInternal(item.url)
    }

    private fun onRowMenu(item: Bookmark) {
        if (folderMode) {
            onRowClick(item)
            return
        }
        val options = arrayOf("Apri", "Copia link", "Condividi", "Elimina")
        AlertDialog.Builder(requireContext(), R.style.AlertDialogTheme)
            .setTitle(item.title.ifBlank { SiteIcon.titleFor(item.url) })
            .setItems(options) { _, which ->
                when (which) {
                    0 -> openInternal(item.url)
                    1 -> {
                        val clipboard = requireContext()
                            .getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("url", item.url))
                        Toast.makeText(requireContext(), "Link copiato", Toast.LENGTH_SHORT).show()
                    }
                    2 -> {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, item.url)
                        }
                        startActivity(Intent.createChooser(intent, "Condividi"))
                    }
                    3 -> {
                        store.removeBookmark(item.url)
                        prefs.removeBookmarkByUrl(item.url)
                        Toast.makeText(
                            requireContext(), "Segnalibro eliminato", Toast.LENGTH_SHORT
                        ).show()
                        render()
                    }
                }
            }
            .show()
    }

    private fun openInternal(url: String) {
        val main = activity as? MainActivity
        if (main != null) {
            main.openUrlInBrowser(url)
        } else {
            Toast.makeText(requireContext(), "Impossibile aprire il link", Toast.LENGTH_SHORT)
                .show()
        }
    }

    private fun showMore() {
        val options = arrayOf("Aggiungi segnalibro", "Cancella tutti i segnalibri")
        AlertDialog.Builder(requireContext(), R.style.AlertDialogTheme)
            .setTitle("Segnalibri")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showAddDialog()
                    1 -> confirmClear()
                }
            }
            .show()
    }

    private fun showAddDialog() {
        val main = activity as? MainActivity
        val currentUrl = main?.getCurrentPageUrl().orEmpty()
        val canUseCurrent = currentUrl.startsWith("http") && main?.isCurrentTabIncognito() != true

        val container = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (20 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
        }
        val nameInput = EditText(requireContext()).apply {
            hint = "Nome"
            if (canUseCurrent) setText(SiteIcon.titleFor(currentUrl))
        }
        val urlInput = EditText(requireContext()).apply {
            hint = "Indirizzo (es. youtube.com)"
            if (canUseCurrent) setText(currentUrl)
        }
        container.addView(nameInput)
        container.addView(urlInput)

        AlertDialog.Builder(requireContext(), R.style.AlertDialogTheme)
            .setTitle("Aggiungi segnalibro")
            .setView(container)
            .setPositiveButton("Salva") { _, _ ->
                val rawUrl = urlInput.text?.toString()?.trim().orEmpty()
                if (rawUrl.isBlank()) {
                    Toast.makeText(requireContext(), "Inserisci un indirizzo", Toast.LENGTH_SHORT)
                        .show()
                    return@setPositiveButton
                }
                val url = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
                    rawUrl
                } else "https://$rawUrl"
                val name = nameInput.text?.toString()?.trim()
                    ?.ifBlank { SiteIcon.titleFor(url) } ?: SiteIcon.titleFor(url)
                store.addBookmark(url)
                prefs.removeBookmarkByUrl(url)
                prefs.addBookmark(Bookmark(url = url, title = name))
                Toast.makeText(requireContext(), "Segnalibro aggiunto", Toast.LENGTH_SHORT).show()
                currentTab = Tab.ALL
                activeFolder = null
                render()
            }
            .setNegativeButton("Annulla", null)
            .show()
    }

    private fun confirmClear() {
        if (allBookmarks().isEmpty()) {
            Toast.makeText(requireContext(), "Nessun segnalibro", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(requireContext(), R.style.AlertDialogTheme)
            .setTitle("Cancella segnalibri")
            .setMessage("Vuoi eliminare tutti i segnalibri?")
            .setPositiveButton("Elimina tutto") { _, _ ->
                store.clearBookmarks()
                prefs.clearBookmarks()
                Toast.makeText(requireContext(), "Segnalibri eliminati", Toast.LENGTH_SHORT).show()
                render()
            }
            .setNegativeButton("Annulla", null)
            .show()
    }
}
