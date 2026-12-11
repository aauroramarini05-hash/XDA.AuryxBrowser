package com.xdustatom.auryxbrowser.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.xdustatom.auryxbrowser.R
import com.xdustatom.auryxbrowser.models.Bookmark
import com.xdustatom.auryxbrowser.utils.SiteIcon

/**
 * Bookmark rows (item_bookmark): tvIcon, tvTitle, tvUrl, btnDelete.
 * tvIcon may be an ImageView (real site logo) or a TextView (letter).
 */
class BookmarkAdapter(
    private var bookmarks: List<Bookmark>,
    private val onItemClick: (Bookmark) -> Unit,
    private val onDeleteClick: (Bookmark) -> Unit,
    private val onItemLongClick: ((Bookmark) -> Unit)? = null,
    private val iconOverride: ((Bookmark) -> Int)? = null
) : RecyclerView.Adapter<BookmarkAdapter.ViewHolder>() {

    fun submit(items: List<Bookmark>) {
        bookmarks = items
        notifyDataSetChanged()
    }

    inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val icon: View? = view.findViewById(R.id.tvIcon)
        private val title: TextView? = view.findViewById(R.id.tvTitle)
        private val url: TextView? = view.findViewById(R.id.tvUrl)
        private val delete: View? = view.findViewById(R.id.btnDelete)

        fun bind(bookmark: Bookmark) {
            title?.text = bookmark.title.ifBlank { SiteIcon.titleFor(bookmark.url) }
            url?.text = bookmark.url
            when (val v = icon) {
                is ImageView -> v.setImageResource(
                    iconOverride?.invoke(bookmark) ?: SiteIcon.drawableFor(bookmark.url)
                )
                is TextView -> v.text =
                    bookmark.title.firstOrNull()?.uppercase()
                        ?: SiteIcon.titleFor(bookmark.url).firstOrNull()?.uppercase()
                        ?: "★"
            }
            itemView.setOnClickListener { onItemClick(bookmark) }
            itemView.setOnLongClickListener {
                onItemLongClick?.invoke(bookmark)
                onItemLongClick != null
            }
            delete?.setOnClickListener { onDeleteClick(bookmark) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_bookmark, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(bookmarks[position])
    }

    override fun getItemCount(): Int = bookmarks.size
}
