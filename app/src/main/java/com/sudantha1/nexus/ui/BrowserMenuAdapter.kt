package com.sudantha1.nexus.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.sudantha1.nexus.R
import com.sudantha1.nexus.databinding.ItemMenuOptionBinding
import com.sudantha1.nexus.databinding.ItemMenuPageBinding

data class MenuOptionItem(
    val id: MenuOptionId,
    val label: String,
    val isActive: Boolean = false,
    val isDimmed: Boolean = false
)

class MenuGridAdapter(
    private val onItemClick: (MenuOptionItem) -> Unit
) : ListAdapter<MenuOptionItem, MenuGridAdapter.OptionViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): OptionViewHolder {
        val binding = ItemMenuOptionBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return OptionViewHolder(binding)
    }

    override fun onBindViewHolder(holder: OptionViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class OptionViewHolder(
        private val binding: ItemMenuOptionBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: MenuOptionItem) {
            val ctx = binding.root.context
            val iconColor = ContextCompat.getColor(
                ctx,
                if (item.isDimmed) R.color.text_secondary else R.color.text_primary
            )
            binding.ivMenuIcon.setImageDrawable(MenuIcons.createDrawable(item.id, iconColor))
            binding.tvMenuLabel.text = item.label
            binding.tvMenuLabel.setTextColor(iconColor)
            binding.menuOptionRoot.alpha = if (item.isDimmed) 0.48f else 1.0f
            binding.menuIconContainer.setBackgroundResource(
                if (item.isActive) R.drawable.bg_glass_pill else 0
            )
            binding.menuOptionRoot.setOnClickListener { onItemClick(item) }
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<MenuOptionItem>() {
        override fun areItemsTheSame(oldItem: MenuOptionItem, newItem: MenuOptionItem): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: MenuOptionItem, newItem: MenuOptionItem): Boolean {
            return oldItem == newItem
        }
    }
}

class MenuPagerAdapter(
    private val onItemClick: (MenuOptionItem) -> Unit
) : RecyclerView.Adapter<MenuPagerAdapter.PageViewHolder>() {

    private var pages: List<List<MenuOptionItem>> = emptyList()

    fun submitPages(newPages: List<List<MenuOptionItem>>) {
        pages = newPages
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageViewHolder {
        val binding = ItemMenuPageBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return PageViewHolder(binding)
    }

    override fun onBindViewHolder(holder: PageViewHolder, position: Int) {
        holder.bind(pages[position])
    }

    override fun getItemCount(): Int = pages.size

    inner class PageViewHolder(
        private val binding: ItemMenuPageBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        private val gridAdapter = MenuGridAdapter(onItemClick)

        init {
            binding.rvMenuGrid.apply {
                layoutManager = GridLayoutManager(context, 5)
                adapter = gridAdapter
                itemAnimator = null
                setHasFixedSize(true)
            }
        }

        fun bind(items: List<MenuOptionItem>) {
            gridAdapter.submitList(items)
        }
    }
}
