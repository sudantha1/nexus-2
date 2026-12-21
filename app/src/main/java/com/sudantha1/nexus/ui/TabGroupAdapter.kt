package com.sudantha1.nexus.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.sudantha1.nexus.databinding.ItemTabGroupBinding
import com.sudantha1.nexus.model.TabGroup

class TabGroupAdapter(
    private val onGroupClick: (TabGroup) -> Unit,
    private val onGroupDelete: (TabGroup) -> Unit
) : ListAdapter<TabGroup, TabGroupAdapter.GroupViewHolder>(GroupDiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): GroupViewHolder {
        val binding = ItemTabGroupBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return GroupViewHolder(binding)
    }

    override fun onBindViewHolder(holder: GroupViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class GroupViewHolder(
        private val binding: ItemTabGroupBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(group: TabGroup) {
            binding.tvGroupName.text = group.name
            binding.tvGroupMeta.text = when {
                group.openTabCount > 0 -> "${group.openTabCount} open tab(s)"
                group.closedTabs.isNotEmpty() -> "Closed • Tap to reopen ${group.closedTabs.size} tab(s)"
                else -> "Empty group • Tap to add tab"
            }
            binding.groupItemRoot.setOnClickListener { onGroupClick(group) }
            binding.btnDeleteGroup.setOnClickListener { onGroupDelete(group) }
        }
    }

    private object GroupDiffCallback : DiffUtil.ItemCallback<TabGroup>() {
        override fun areItemsTheSame(oldItem: TabGroup, newItem: TabGroup): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: TabGroup, newItem: TabGroup): Boolean {
            return oldItem == newItem
        }
    }
}
