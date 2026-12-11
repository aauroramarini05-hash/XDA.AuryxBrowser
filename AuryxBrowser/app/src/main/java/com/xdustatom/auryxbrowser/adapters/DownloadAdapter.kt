package com.xdustatom.auryxbrowser.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.xdustatom.auryxbrowser.R
import com.xdustatom.auryxbrowser.models.DownloadItem
import com.xdustatom.auryxbrowser.models.DownloadStatus
import java.util.Locale

/**
 * Download rows (item_download): imgDownloadIcon, tvFileName, tvStatus,
 * progressBar, btnPauseDownload, btnDownloadCheck.
 */
class DownloadAdapter(
    private var items: List<DownloadItem>,
    private val onItemClick: (DownloadItem) -> Unit,
    private val onPauseClick: ((DownloadItem) -> Unit)? = null,
    private val onItemLongClick: ((DownloadItem) -> Unit)? = null
) : RecyclerView.Adapter<DownloadAdapter.ViewHolder>() {

    fun submit(newItems: List<DownloadItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val icon: View? = view.findViewById(R.id.imgDownloadIcon)
        private val fileName: TextView? = view.findViewById(R.id.tvFileName)
        private val status: TextView? = view.findViewById(R.id.tvStatus)
        private val progress: ProgressBar? = view.findViewById(R.id.progressBar)
        private val pause: View? = view.findViewById(R.id.btnPauseDownload)
        private val check: View? = view.findViewById(R.id.btnDownloadCheck)

        fun bind(item: DownloadItem) {
            fileName?.text = item.fileName
            status?.text = statusText(item)
            val active = item.status == DownloadStatus.DOWNLOADING ||
                item.status == DownloadStatus.PENDING ||
                item.status == DownloadStatus.PAUSED
            progress?.isVisible = active
            progress?.progress = item.progress
            progress?.isIndeterminate =
                item.status == DownloadStatus.DOWNLOADING && item.totalSize <= 0

            (icon as? ImageView)?.setImageResource(iconFor(item))

            val showPause = item.status == DownloadStatus.DOWNLOADING ||
                item.status == DownloadStatus.PAUSED ||
                item.status == DownloadStatus.FAILED
            pause?.isVisible = showPause
            (pause as? ImageView)?.setImageResource(
                if (item.status == DownloadStatus.DOWNLOADING) R.drawable.ic_pause
                else android.R.drawable.ic_media_play
            )
            pause?.contentDescription = when (item.status) {
                DownloadStatus.DOWNLOADING -> "Metti in pausa"
                DownloadStatus.PAUSED -> "Riprendi"
                else -> "Riprova"
            }
            check?.isVisible = item.status == DownloadStatus.COMPLETED
            (check as? ImageView)?.setImageResource(R.drawable.ic_check_circle)

            itemView.setOnClickListener { onItemClick(item) }
            itemView.setOnLongClickListener {
                onItemLongClick?.invoke(item)
                onItemLongClick != null
            }
            pause?.setOnClickListener { onPauseClick?.invoke(item) }
        }
    }

    private fun statusText(item: DownloadItem): String {
        val sizes = when {
            item.totalSize > 0 ->
                "${formatSize(item.downloadedSize)} / ${formatSize(item.totalSize)}"
            item.downloadedSize > 0 -> formatSize(item.downloadedSize)
            else -> ""
        }
        return when (item.status) {
            DownloadStatus.PENDING -> "In attesa"
            DownloadStatus.DOWNLOADING ->
                if (item.totalSize > 0) "Download ${item.progress}% · $sizes"
                else "Download in corso · $sizes"
            DownloadStatus.PAUSED -> "In pausa · ${item.progress}% · $sizes"
            DownloadStatus.COMPLETED ->
                if (sizes.isNotBlank()) "Completato · ${formatSize(item.totalSize)}"
                else "Completato"
            DownloadStatus.FAILED ->
                "Non riuscito" + (item.errorMessage?.let { " · $it" } ?: "")
            DownloadStatus.CANCELLED -> "Annullato"
        }
    }

    private fun iconFor(item: DownloadItem): Int {
        val name = item.fileName.lowercase()
        return when {
            name.endsWith(".pdf") -> R.drawable.ic_folder
            name.endsWith(".mp4") || name.endsWith(".mkv") || name.endsWith(".webm") ->
                R.drawable.ic_shortcut_youtube
            name.endsWith(".mp3") || name.endsWith(".wav") || name.endsWith(".ogg") ->
                android.R.drawable.ic_media_play
            name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".png") ||
                name.endsWith(".gif") || name.endsWith(".webp") ->
                android.R.drawable.ic_menu_gallery
            else -> R.drawable.ic_folder
        }
    }

    private fun formatSize(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format(Locale.ITALIAN, "%.0f KB", bytes / 1024.0)
        bytes < 1024L * 1024 * 1024 ->
            String.format(Locale.ITALIAN, "%.1f MB", bytes / (1024.0 * 1024))
        else -> String.format(Locale.ITALIAN, "%.2f GB", bytes / (1024.0 * 1024 * 1024))
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_download, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size
}
