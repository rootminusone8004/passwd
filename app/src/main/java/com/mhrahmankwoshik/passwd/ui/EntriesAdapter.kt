package com.mhrahmankwoshik.passwd.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.mhrahmankwoshik.passwd.databinding.ItemEntryBinding
import com.mhrahmankwoshik.passwd.pass.StoreListing

/** Entry names with their folder, as in the password list and the autofill picker. */
internal class EntriesAdapter(private val onClick: (String) -> Unit) :
    ListAdapter<String, EntriesAdapter.Holder>(object : DiffUtil.ItemCallback<String>() {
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
        holder.binding.tvName.text = name
        holder.binding.tvInitial.text = name.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "•"
        holder.binding.tvFolder.text = folder
        holder.binding.tvFolder.visibility = if (folder.isEmpty()) View.GONE else View.VISIBLE
        holder.binding.root.setOnClickListener { onClick(entry) }
    }
}
