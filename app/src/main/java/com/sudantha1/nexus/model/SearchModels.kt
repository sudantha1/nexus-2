package com.sudantha1.nexus.model

import androidx.annotation.DrawableRes
import com.sudantha1.nexus.R

enum class SearchEngine(
    val id: String,
    val displayName: String,
    val domain: String,
    val homeUrl: String,
    val searchUrlPrefix: String,
    @DrawableRes val iconRes: Int
) {
    GOOGLE(
        id = "google",
        displayName = "Google",
        domain = "google.com",
        homeUrl = "https://www.google.com",
        searchUrlPrefix = "https://www.google.com/search?q=",
        iconRes = R.drawable.ic_engine_google
    ),
    DUCKDUCKGO(
        id = "ddg",
        displayName = "DuckDuckGo",
        domain = "duckduckgo.com",
        homeUrl = "https://duckduckgo.com",
        searchUrlPrefix = "https://duckduckgo.com/?q=",
        iconRes = R.drawable.ic_engine_ddg
    ),
    BRAVE(
        id = "brave",
        displayName = "Brave",
        domain = "search.brave.com",
        homeUrl = "https://search.brave.com",
        searchUrlPrefix = "https://search.brave.com/search?q=",
        iconRes = R.drawable.ic_engine_brave
    ),
    BING(
        id = "bing",
        displayName = "Microsoft Bing",
        domain = "bing.com",
        homeUrl = "https://www.bing.com",
        searchUrlPrefix = "https://www.bing.com/search?q=",
        iconRes = R.drawable.ic_engine_bing
    ),
    ECOSIA(
        id = "ecosia",
        displayName = "Ecosia",
        domain = "ecosia.org",
        homeUrl = "https://www.ecosia.org",
        searchUrlPrefix = "https://www.ecosia.org/search?q=",
        iconRes = R.drawable.ic_engine_ecosia
    );

    companion object {
        fun fromId(id: String?): SearchEngine {
            return entries.firstOrNull { it.id == id } ?: GOOGLE
        }
    }
}

data class SearchSuggestion(
    val id: String,
    val query: String,
    val subtitle: String? = null,
    val isHistory: Boolean = true
)
