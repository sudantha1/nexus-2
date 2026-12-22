package com.sudantha1.nexus.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.sudantha1.nexus.databinding.ItemBlocklistRowBinding

data class BlocklistRowItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val isToggleable: Boolean,
    val isEnabled: Boolean = true
)

class BlocklistAdapter(
    private val onToggle: ((BlocklistRowItem, Boolean) -> Unit)? = null,
    private val onDelete: (BlocklistRowItem) -> Unit
) : ListAdapter<BlocklistRowItem, BlocklistAdapter.RowViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RowViewHolder {
        val binding = ItemBlocklistRowBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return RowViewHolder(binding)
    }

    override fun onBindViewHolder(holder: RowViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class RowViewHolder(
        private val binding: ItemBlocklistRowBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: BlocklistRowItem) {
            binding.tvRowTitle.text = item.title
            binding.tvRowSubtitle.text = item.subtitle
            binding.tvRowSubtitle.isVisible = item.subtitle.isNotBlank()

            binding.switchRowEnabled.setOnCheckedChangeListener(null)
            binding.switchRowEnabled.isVisible = item.isToggleable
            if (item.isToggleable) {
                binding.switchRowEnabled.isChecked = item.isEnabled
                binding.switchRowEnabled.setOnCheckedChangeListener { _, checked ->
                    onToggle?.invoke(item, checked)
                }
            }
            binding.btnRowDelete.setOnClickListener { onDelete(item) }
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<BlocklistRowItem>() {
        override fun areItemsTheSame(oldItem: BlocklistRowItem, newItem: BlocklistRowItem): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: BlocklistRowItem, newItem: BlocklistRowItem): Boolean {
            return oldItem == newItem
        }
    }
}
