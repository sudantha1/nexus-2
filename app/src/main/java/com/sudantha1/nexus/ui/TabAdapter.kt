package com.sudantha1.nexus.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.sudantha1.nexus.R
import com.sudantha1.nexus.databinding.ItemTabBinding
import com.sudantha1.nexus.model.BrowserTab

class TabAdapter(
    private val onTabClick: (BrowserTab) -> Unit,
    private val onTabClose: (BrowserTab) -> Unit
) : ListAdapter<BrowserTab, TabAdapter.TabViewHolder>(TabDiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TabViewHolder {
        val binding = ItemTabBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return TabViewHolder(binding)
    }

    override fun onBindViewHolder(holder: TabViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class TabViewHolder(
        private val binding: ItemTabBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(tab: BrowserTab) {
            binding.tvTabTitle.text = tab.title.ifBlank { "Untitled" }
            binding.tvTabUrl.text = tab.url
            binding.tabItemRoot.setBackgroundResource(
                if (tab.isActive) R.drawable.bg_tab_item_active else R.drawable.bg_tab_item
            )
            binding.tabItemRoot.setOnClickListener { onTabClick(tab) }
            binding.btnCloseTab.setOnClickListener { onTabClose(tab) }
        }
    }

    private object TabDiffCallback : DiffUtil.ItemCallback<BrowserTab>() {
        override fun areItemsTheSame(oldItem: BrowserTab, newItem: BrowserTab): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: BrowserTab, newItem: BrowserTab): Boolean {
            return oldItem == newItem
        }
    }
}
