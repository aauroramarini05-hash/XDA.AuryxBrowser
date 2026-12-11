package com.xdustatom.auryxbrowser.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.xdustatom.auryxbrowser.R
import com.xdustatom.auryxbrowser.models.Tab
import com.xdustatom.auryxbrowser.utils.SiteIcon

/**
 * Legacy adapter for models.Tab, aligned to the Dreamer tab item
 * (tabIcon, tabTitle, tabSubtitle, tabClose, tabPreview,
 * tabSelectedIndicator). The live browser uses tabs.TabsAdapter.
 */
class TabsAdapter(
    private val tabs: List<Tab>,
    private val onTabClick: (Int) -> Unit,
    private val onCloseClick: (Int) -> Unit
) : RecyclerView.Adapter<TabsAdapter.ViewHolder>() {

    inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val icon: View? = view.findViewById(R.id.tabIcon)
        private val title: TextView? = view.findViewById(R.id.tabTitle)
        private val subtitle: TextView? = view.findViewById(R.id.tabSubtitle)
        private val close: View? = view.findViewById(R.id.tabClose)
        private val preview: View? = view.findViewById(R.id.tabPreview)
        private val indicator: View? = view.findViewById(R.id.tabSelectedIndicator)

        fun bind(tab: Tab, position: Int) {
            title?.text = tab.title.ifBlank { "Nuova scheda" }
            subtitle?.text = SiteIcon.hostOf(tab.url).ifBlank { "Home" }
            indicator?.isVisible = tab.isActive
            (icon as? ImageView)?.let { image ->
                if (tab.favicon != null) image.setImageBitmap(tab.favicon)
                else image.setImageResource(SiteIcon.drawableFor(tab.url))
            }
            (preview as? ImageView)?.setImageResource(R.drawable.ic_dreamer_logo)
            itemView.setOnClickListener { onTabClick(position) }
            close?.setOnClickListener { onCloseClick(position) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.list_item_tab, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(tabs[position], position)
    }

    override fun getItemCount(): Int = tabs.size
}
