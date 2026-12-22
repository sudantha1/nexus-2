package com.sudantha1.nexus.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.sudantha1.nexus.R
import com.sudantha1.nexus.databinding.ItemSearchSuggestionBinding
import com.sudantha1.nexus.model.SearchSuggestion

class SearchSuggestionAdapter(
    private val onSelect: (SearchSuggestion) -> Unit,
    private val onInsert: (SearchSuggestion) -> Unit
) : ListAdapter<SearchSuggestion, SearchSuggestionAdapter.SuggestionViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SuggestionViewHolder {
        val binding = ItemSearchSuggestionBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return SuggestionViewHolder(binding)
    }

    override fun onBindViewHolder(holder: SuggestionViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class SuggestionViewHolder(
        private val binding: ItemSearchSuggestionBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: SearchSuggestion) {
            binding.ivSuggestionIcon.setImageResource(
                if (item.isHistory) R.drawable.ic_history else R.drawable.ic_search
            )
            binding.tvSuggestionTitle.text = item.query
            val hasSubtitle = !item.subtitle.isNullOrBlank()
            binding.tvSuggestionSubtitle.isVisible = hasSubtitle
            if (hasSubtitle) binding.tvSuggestionSubtitle.text = item.subtitle

            binding.suggestionRowRoot.setOnClickListener { onSelect(item) }
            binding.btnInsertQuery.setOnClickListener { onInsert(item) }
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<SearchSuggestion>() {
        override fun areItemsTheSame(oldItem: SearchSuggestion, newItem: SearchSuggestion): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: SearchSuggestion, newItem: SearchSuggestion): Boolean {
            return oldItem == newItem
        }
    }
}
