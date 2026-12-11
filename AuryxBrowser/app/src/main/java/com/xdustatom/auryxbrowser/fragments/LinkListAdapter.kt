package com.xdustatom.auryxbrowser.fragments

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.ImageView
import android.widget.TextView
import com.xdustatom.auryxbrowser.R
import com.xdustatom.auryxbrowser.utils.SiteIcon

class LinkListAdapter(
    ctx: Context,
    private val items: List<String>,
    private val iconText: String
) : ArrayAdapter<String>(ctx, 0, items) {

    override fun getCount(): Int = items.size

    override fun getItem(position: Int): String = items[position]

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val v = convertView ?: LayoutInflater.from(context)
            .inflate(R.layout.list_item_link, parent, false)

        val url = getItem(position)
        val host = SiteIcon.hostOf(url)

        when (val icon = v.findViewById<View>(R.id.tvIcon)) {
            is ImageView -> icon.setImageResource(SiteIcon.drawableFor(url))
            is TextView -> icon.text = iconText
        }
        v.findViewById<TextView>(R.id.tvTitle)?.text =
            if (host.isNotBlank()) SiteIcon.titleFor(url) else "Link"
        v.findViewById<TextView>(R.id.tvSubtitle)?.text = url

        return v
    }
}
