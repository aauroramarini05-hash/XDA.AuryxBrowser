package com.xdustatom.auryxbrowser.tabs

import android.graphics.Bitmap
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.xdustatom.auryxbrowser.R
import com.xdustatom.auryxbrowser.utils.SiteIcon

/**
 * Tab cards (list_item_tab): tabIcon, tabTitle, tabSubtitle, tabClose,
 * tabPreview, tabSelectedIndicator. Preview/favicon bitmaps come from
 * memory only (MainActivity captures the live WebView).
 */
class TabsAdapter(
    private val items: List<BrowserTab>,
    private val selectedTabId: Long,
    private val previews: Map<Long, Bitmap> = emptyMap(),
    private val favicons: Map<Long, Bitmap> = emptyMap(),
    private val onTabClick: (BrowserTab) -> Unit,
    private val onTabClose: (BrowserTab) -> Unit
) : RecyclerView.Adapter<TabsAdapter.TabViewHolder>() {

    class TabViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val icon: View? = view.findViewById(R.id.tabIcon)
        val title: TextView? = view.findViewById(R.id.tabTitle)
        val subtitle: TextView? = view.findViewById(R.id.tabSubtitle)
        val close: View? = view.findViewById(R.id.tabClose)
        val preview: View? = view.findViewById(R.id.tabPreview)
        val selectedIndicator: View? = view.findViewById(R.id.tabSelectedIndicator)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TabViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.list_item_tab, parent, false)
        return TabViewHolder(view)
    }

    override fun onBindViewHolder(holder: TabViewHolder, position: Int) {
        val item = items[position]
        holder.title?.text = item.title.ifBlank {
            if (item.incognito) "Scheda in incognito" else "Nuova scheda"
        }
        holder.subtitle?.text = when {
            item.incognito && item.url.isBlank() -> "Incognito"
            item.incognito -> "Incognito · ${SiteIcon.hostOf(item.url)}"
            item.url.isBlank() -> "Home"
            else -> SiteIcon.hostOf(item.url).ifBlank { item.url }
        }
        holder.selectedIndicator?.isVisible = item.id == selectedTabId
        holder.itemView.isSelected = item.id == selectedTabId

        (holder.icon as? ImageView)?.let { image ->
            val favicon = favicons[item.id]
            if (favicon != null && !item.incognito) {
                image.setImageBitmap(favicon)
            } else if (item.incognito) {
                image.setImageResource(R.drawable.ic_incognito)
            } else {
                image.setImageResource(SiteIcon.drawableFor(item.url))
            }
        }
        (holder.preview as? ImageView)?.let { image ->
            val bitmap = previews[item.id]
            if (bitmap != null) {
                image.setImageBitmap(bitmap)
                image.isVisible = true
            } else {
                image.setImageResource(
                    if (item.incognito) R.drawable.ic_incognito
                    else R.drawable.ic_dreamer_logo
                )
                image.isVisible = true
            }
        }

        holder.itemView.setOnClickListener { onTabClick(item) }
        holder.close?.setOnClickListener { onTabClose(item) }
    }

    override fun getItemCount(): Int = items.size
}
