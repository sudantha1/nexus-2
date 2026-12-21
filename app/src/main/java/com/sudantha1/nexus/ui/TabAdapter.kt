package com.sudantha1.nexus.ui

import android.graphics.Bitmap
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.sudantha1.nexus.R
import com.sudantha1.nexus.databinding.ItemTabBinding
import com.sudantha1.nexus.databinding.ItemTabGridBinding
import com.sudantha1.nexus.model.BrowserTab

class TabAdapter(
    private val faviconProvider: (String) -> Bitmap?,
    private val onTabClick: (BrowserTab) -> Unit,
    private val onTabLongClick: (BrowserTab) -> Unit,
    private val onTabClose: (BrowserTab) -> Unit
) : ListAdapter<BrowserTab, RecyclerView.ViewHolder>(TabDiffCallback) {

    var isGridMode: Boolean = false
    var isSelectionMode: Boolean = false

    companion object {
        private const val VIEW_TYPE_LIST = 0
        private const val VIEW_TYPE_GRID = 1
    }

    override fun getItemViewType(position: Int): Int {
        return if (isGridMode) VIEW_TYPE_GRID else VIEW_TYPE_LIST
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == VIEW_TYPE_GRID) {
            GridViewHolder(ItemTabGridBinding.inflate(inflater, parent, false))
        } else {
            ListViewHolder(ItemTabBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val item = getItem(position)
        when (holder) {
            is ListViewHolder -> holder.bind(item)
            is GridViewHolder -> holder.bind(item)
        }
    }

    inner class ListViewHolder(
        private val binding: ItemTabBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(tab: BrowserTab) {
            binding.tvTabTitle.text = tab.title.ifBlank { "Untitled" }
            binding.tvTabHost.text = tab.displayHost()

            val hasGroup = !tab.groupName.isNullOrBlank()
            binding.tvGroupBadge.isVisible = hasGroup
            if (hasGroup) binding.tvGroupBadge.text = tab.groupName

            val bitmap = faviconProvider(tab.id)
            if (bitmap != null) {
                binding.ivFavicon.setImageBitmap(bitmap)
            } else {
                binding.ivFavicon.setImageResource(R.drawable.ic_globe)
            }

            binding.ivCheckBox.isVisible = isSelectionMode
            if (isSelectionMode) {
                binding.ivCheckBox.setImageResource(
                    if (tab.isSelected) R.drawable.ic_check_box_on else R.drawable.ic_check_box_off
                )
            }
            binding.btnCloseTab.isVisible = !isSelectionMode

            binding.tabItemRoot.setBackgroundResource(
                if (tab.isActive || tab.isSelected) R.drawable.bg_tab_item_active
                else R.drawable.bg_tab_item
            )

            binding.tabItemRoot.setOnClickListener { onTabClick(tab) }
            binding.tabItemRoot.setOnLongClickListener {
                onTabLongClick(tab)
                true
            }
            binding.btnCloseTab.setOnClickListener { onTabClose(tab) }
        }
    }

    inner class GridViewHolder(
        private val binding: ItemTabGridBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(tab: BrowserTab) {
            binding.tvGridTitle.text = tab.title.ifBlank { "Untitled" }
            binding.tvGridHost.text = tab.displayHost()

            val bitmap = faviconProvider(tab.id)
            if (bitmap != null) {
                binding.ivGridFavicon.setImageBitmap(bitmap)
            } else {
                binding.ivGridFavicon.setImageResource(R.drawable.ic_globe)
            }

            binding.ivGridCheckBox.isVisible = isSelectionMode
            if (isSelectionMode) {
                binding.ivGridCheckBox.setImageResource(
                    if (tab.isSelected) R.drawable.ic_check_box_on else R.drawable.ic_check_box_off
                )
            }
            binding.btnGridCloseTab.isVisible = !isSelectionMode

            binding.tabGridRoot.setBackgroundResource(
                if (tab.isActive || tab.isSelected) R.drawable.bg_tab_item_active
                else R.drawable.bg_tab_item
            )

            binding.tabGridRoot.setOnClickListener { onTabClick(tab) }
            binding.tabGridRoot.setOnLongClickListener {
                onTabLongClick(tab)
                true
            }
            binding.btnGridCloseTab.setOnClickListener { onTabClose(tab) }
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
