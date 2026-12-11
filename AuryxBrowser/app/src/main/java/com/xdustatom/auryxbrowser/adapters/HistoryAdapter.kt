package com.xdustatom.auryxbrowser.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.xdustatom.auryxbrowser.R
import com.xdustatom.auryxbrowser.models.HistoryItem
import com.xdustatom.auryxbrowser.utils.SiteIcon
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HistoryAdapter(
    private var items: List<HistoryItem>,
    private val onItemClick: (HistoryItem) -> Unit,
    private val onItemLongClick: ((HistoryItem) -> Unit)? = null
) : RecyclerView.Adapter<HistoryAdapter.ViewHolder>() {

    private val dateFormat = SimpleDateFormat("dd MMM, HH:mm", Locale.ITALIAN)

    fun submit(newItems: List<HistoryItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val icon: View? = view.findViewById(R.id.tvIcon)
        private val title: TextView? = view.findViewById(R.id.tvTitle)
        private val url: TextView? = view.findViewById(R.id.tvUrl)
        private val time: TextView? = view.findViewById(R.id.tvTime)

        fun bind(item: HistoryItem) {
            title?.text = item.title.ifBlank { SiteIcon.titleFor(item.url) }
            url?.text = item.url
            time?.text = if (item.timestamp > 0) dateFormat.format(Date(item.timestamp)) else ""
            when (val v = icon) {
                is ImageView -> v.setImageResource(SiteIcon.drawableFor(item.url))
                is TextView -> v.text =
                    item.title.firstOrNull()?.uppercase()
                        ?: SiteIcon.titleFor(item.url).firstOrNull()?.uppercase()
                        ?: "•"
            }
            itemView.setOnClickListener { onItemClick(item) }
            itemView.setOnLongClickListener {
                onItemLongClick?.invoke(item)
                onItemLongClick != null
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_history, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size
}
