package com.mhrahmankwoshik.passwd.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.mhrahmankwoshik.passwd.databinding.ItemEntryBinding
import com.mhrahmankwoshik.passwd.icons.EntryIcons
import com.mhrahmankwoshik.passwd.pass.StoreListing

/** Entry names with their icon and folder, as in the password list and the autofill picker. */
internal class EntriesAdapter(
    private val icons: EntryIcons,
    private val onLongClick: ((String) -> Unit)? = null,
    private val onClick: (String) -> Unit
) : ListAdapter<String, EntriesAdapter.Holder>(object : DiffUtil.ItemCallback<String>() {
        override fun areItemsTheSame(a: String, b: String) = a == b
        override fun areContentsTheSame(a: String, b: String) = a == b
    }) {

    class Holder(val binding: ItemEntryBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemEntryBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val entry = getItem(position)
        val name = StoreListing.name(entry)
        val folder = StoreListing.folder(entry)
        val b = holder.binding
        b.tvName.text = name
        b.tvFolder.text = folder
        b.tvFolder.visibility = if (folder.isEmpty()) View.GONE else View.VISIBLE
        b.icon.bind(entry, icons)
        b.root.setOnClickListener { onClick(entry) }
        if (onLongClick != null) b.root.setOnLongClickListener { onLongClick.invoke(entry); true }
    }

    /** Redraws the icons, after [EntryIcons.load] or a change. */
    fun refreshIcons() = notifyItemRangeChanged(0, itemCount)
}
