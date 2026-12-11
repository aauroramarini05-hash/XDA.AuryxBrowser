package com.xdustatom.auryxbrowser.fragments

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.webkit.MimeTypeMap
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.FileProvider
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.xdustatom.auryxbrowser.R
import com.xdustatom.auryxbrowser.adapters.DownloadAdapter
import com.xdustatom.auryxbrowser.models.DownloadItem
import com.xdustatom.auryxbrowser.models.DownloadStatus
import com.xdustatom.auryxbrowser.services.DownloadEngine
import com.xdustatom.auryxbrowser.utils.PreferencesManager
import java.io.File

/**
 * Dreamer downloads (fragment_downloads): tabs In corso / Completati,
 * search, real progress from DownloadEngine, pause/resume, open
 * completed files, clear-all with confirmation. No fake files: rows
 * come only from PreferencesManager records of real downloads.
 */
class DownloadsFragment : Fragment(R.layout.fragment_downloads) {

    companion object {
        fun newInstance(): DownloadsFragment = DownloadsFragment()
    }

    private lateinit var prefs: PreferencesManager
    private var root: View? = null
    private var adapter: DownloadAdapter? = null
    private var showCompleted = false
    private var query = ""

    private val engineListener: () -> Unit = { if (isAdded) render() }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        root = view
        prefs = PreferencesManager(requireContext())

        val recycler = view.findViewById<RecyclerView>(R.id.recyclerView)
        recycler?.layoutManager = LinearLayoutManager(requireContext())
        adapter = DownloadAdapter(
            items = emptyList(),
            onItemClick = { item ->
                if (item.status == DownloadStatus.COMPLETED) openFile(item)
                else if (item.status == DownloadStatus.FAILED ||
                    item.status == DownloadStatus.PAUSED
                ) resume(item)
            },
            onPauseClick = { item ->
                when (item.status) {
                    DownloadStatus.DOWNLOADING -> {
                        DownloadEngine.pause(requireContext(), item)
                        Toast.makeText(requireContext(), "Download in pausa", Toast.LENGTH_SHORT)
                            .show()
                    }
                    DownloadStatus.PAUSED, DownloadStatus.FAILED -> resume(item)
                    else -> Unit
                }
            },
            onItemLongClick = { item -> showItemMenu(item) }
        )
        recycler?.adapter = adapter

        val searchInput = findSearchInput(view)
        searchInput?.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                query = s?.toString()?.trim().orEmpty()
                render()
            }
        })
        view.findViewById<View>(R.id.btnSearchDownloads)?.setOnClickListener {
            searchInput?.isVisible = true
            searchInput?.requestFocus()
        }
        view.findViewById<View>(R.id.btnDownloadsMore)?.setOnClickListener { showMore() }
        view.findViewById<View>(R.id.btnClearDownloads)?.setOnClickListener { confirmClear() }
        view.findViewById<View>(R.id.tabDownloadsActive)?.setOnClickListener {
            showCompleted = false; render()
        }
        view.findViewById<View>(R.id.tabDownloadsCompleted)?.setOnClickListener {
            showCompleted = true; render()
        }

        render()
    }

    override fun onResume() {
        super.onResume()
        DownloadEngine.addListener(engineListener)
        render()
    }

    override fun onPause() {
        DownloadEngine.removeListener(engineListener)
        super.onPause()
    }

    private fun findSearchInput(view: View): EditText? {
        val v = view.findViewById<View>(R.id.searchDownloadsInput) ?: return null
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

    private fun visibleItems(): List<DownloadItem> {
        val all = prefs.getDownloads()
        var list = if (showCompleted) {
            all.filter {
                it.status == DownloadStatus.COMPLETED ||
                    it.status == DownloadStatus.FAILED ||
                    it.status == DownloadStatus.CANCELLED
            }
        } else {
            all.filter {
                it.status == DownloadStatus.DOWNLOADING ||
                    it.status == DownloadStatus.PENDING ||
                    it.status == DownloadStatus.PAUSED
            }
        }
        if (query.isNotBlank()) {
            val q = query.lowercase()
            list = list.filter {
                it.fileName.lowercase().contains(q) || it.url.lowercase().contains(q)
            }
        }
        return list
    }

    private fun render() {
        val view = root ?: return
        view.findViewById<View>(R.id.tabDownloadsActiveIndicator)?.isVisible = !showCompleted
        view.findViewById<View>(R.id.tabDownloadsCompletedIndicator)?.isVisible = showCompleted
        view.findViewById<View>(R.id.tabDownloadsActive)?.isSelected = !showCompleted
        view.findViewById<View>(R.id.tabDownloadsCompleted)?.isSelected = showCompleted

        val items = visibleItems()
        view.findViewById<View>(R.id.emptyState)?.isVisible = items.isEmpty()
        view.findViewById<View>(R.id.recyclerView)?.isVisible = items.isNotEmpty()
        adapter?.submit(items)
    }

    private fun resume(item: DownloadItem) {
        Toast.makeText(requireContext(), "Riprendo ${item.fileName}", Toast.LENGTH_SHORT).show()
        DownloadEngine.start(requireContext(), item)
        render()
    }

    private fun showItemMenu(item: DownloadItem) {
        val options = mutableListOf<String>()
        if (item.status == DownloadStatus.COMPLETED) options.add("Apri file")
        if (item.status == DownloadStatus.DOWNLOADING) options.add("Metti in pausa")
        if (item.status == DownloadStatus.PAUSED || item.status == DownloadStatus.FAILED) {
            options.add("Riprendi")
        }
        if (item.status == DownloadStatus.DOWNLOADING ||
            item.status == DownloadStatus.PAUSED ||
            item.status == DownloadStatus.PENDING
        ) options.add("Annulla download")
        options.add("Rimuovi dall'elenco")

        AlertDialog.Builder(requireContext(), R.style.AlertDialogTheme)
            .setTitle(item.fileName)
            .setItems(options.toTypedArray()) { _, which ->
                when (options[which]) {
                    "Apri file" -> openFile(item)
                    "Metti in pausa" -> DownloadEngine.pause(requireContext(), item)
                    "Riprendi" -> resume(item)
                    "Annulla download" -> {
                        DownloadEngine.cancel(requireContext(), item)
                        Toast.makeText(
                            requireContext(), "Download annullato", Toast.LENGTH_SHORT
                        ).show()
                    }
                    "Rimuovi dall'elenco" -> {
                        if (DownloadEngine.isActive(item.id)) {
                            DownloadEngine.cancel(requireContext(), item)
                        }
                        prefs.removeDownload(item.id)
                        render()
                    }
                }
            }
            .show()
    }

    private fun showMore() {
        val options = arrayOf("Metti in pausa tutti", "Cancella tutti i download")
        AlertDialog.Builder(requireContext(), R.style.AlertDialogTheme)
            .setTitle("Download")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        DownloadEngine.pauseAll(requireContext())
                        Toast.makeText(
                            requireContext(), "Download in pausa", Toast.LENGTH_SHORT
                        ).show()
                    }
                    1 -> confirmClear()
                }
            }
            .show()
    }

    private fun confirmClear() {
        if (prefs.getDownloads().isEmpty()) {
            Toast.makeText(requireContext(), "Nessun download", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(requireContext(), R.style.AlertDialogTheme)
            .setTitle("Cancella download")
            .setMessage(
                "Vuoi rimuovere tutti i download dall'elenco? " +
                    "I download in corso verranno annullati; " +
                    "i file completati resteranno sul dispositivo."
            )
            .setPositiveButton("Cancella tutto") { _, _ ->
                prefs.getDownloads()
                    .filter { DownloadEngine.isActive(it.id) }
                    .forEach { DownloadEngine.cancel(requireContext(), it) }
                prefs.clearDownloads()
                Toast.makeText(requireContext(), "Elenco download cancellato", Toast.LENGTH_SHORT)
                    .show()
                render()
            }
            .setNegativeButton("Annulla", null)
            .show()
    }

    private fun openFile(item: DownloadItem) {
        try {
            val file = File(item.filePath)
            if (!file.exists()) {
                Toast.makeText(requireContext(), "File non trovato", Toast.LENGTH_SHORT).show()
                return
            }
            val uri = FileProvider.getUriForFile(
                requireContext(),
                "${requireContext().packageName}.provider",
                file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeTypeFor(item))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Apri con"))
        } catch (e: Exception) {
            Toast.makeText(requireContext(), "Impossibile aprire il file", Toast.LENGTH_SHORT)
                .show()
        }
    }

    private fun mimeTypeFor(item: DownloadItem): String {
        item.mimeType?.takeIf { it.contains('/') }?.let { return it }
        val ext = item.fileName.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
    }
}
