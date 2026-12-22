package com.sudantha1.nexus.ui

import android.graphics.Bitmap
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.sudantha1.nexus.R
import com.sudantha1.nexus.databinding.ItemSearchEngineBinding
import com.sudantha1.nexus.model.SearchEngine

data class SearchEngineItem(
    val engine: SearchEngine,
    val isSelected: Boolean,
    val iconVersion: Int = 0
)

class SearchEngineAdapter(
    private val iconProvider: (SearchEngine) -> Bitmap?,
    private val onEngineSelected: (SearchEngine) -> Unit
) : ListAdapter<SearchEngineItem, SearchEngineAdapter.EngineViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): EngineViewHolder {
        val binding = ItemSearchEngineBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return EngineViewHolder(binding)
    }

    override fun onBindViewHolder(holder: EngineViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class EngineViewHolder(
        private val binding: ItemSearchEngineBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: SearchEngineItem) {
            val logo = iconProvider(item.engine)
            if (logo != null) {
                binding.ivEngineLogo.setImageBitmap(logo)
            } else {
                binding.ivEngineLogo.setImageResource(R.drawable.ic_globe)
            }
            binding.tvEngineName.text = item.engine.displayName
            binding.tvEngineDomain.text = item.engine.domain
            binding.ivEngineSelected.visibility = if (item.isSelected) View.VISIBLE else View.INVISIBLE
            binding.engineRowRoot.setOnClickListener { onEngineSelected(item.engine) }
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<SearchEngineItem>() {
        override fun areItemsTheSame(oldItem: SearchEngineItem, newItem: SearchEngineItem): Boolean {
            return oldItem.engine == newItem.engine
        }

        override fun areContentsTheSame(oldItem: SearchEngineItem, newItem: SearchEngineItem): Boolean {
            return oldItem == newItem
        }
    }
}
