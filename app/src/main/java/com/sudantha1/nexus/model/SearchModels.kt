package com.sudantha1.nexus.model

enum class SearchEngine(
    val id: String,
    val displayName: String,
    val domain: String,
    val homeUrl: String,
    val searchUrlPrefix: String,
    val siteIconUrls: List<String>
) {
    GOOGLE(
        id = "google",
        displayName = "Google",
        domain = "google.com",
        homeUrl = "https://www.google.com",
        searchUrlPrefix = "https://www.google.com/search?q=",
        siteIconUrls = listOf(
            "https://www.google.com/images/branding/googleg/1x/googleg_standard_color_128dp.png",
            "https://www.google.com/favicon.ico"
        )
    ),
    DUCKDUCKGO(
        id = "ddg",
        displayName = "DuckDuckGo",
        domain = "duckduckgo.com",
        homeUrl = "https://duckduckgo.com",
        searchUrlPrefix = "https://duckduckgo.com/?q=",
        siteIconUrls = listOf(
            "https://duckduckgo.com/assets/icons/meta/DDG-icon_256x256.png",
            "https://duckduckgo.com/favicon.ico"
        )
    ),
    BRAVE(
        id = "brave",
        displayName = "Brave",
        domain = "search.brave.com",
        homeUrl = "https://search.brave.com",
        searchUrlPrefix = "https://search.brave.com/search?q=",
        siteIconUrls = listOf(
            "https://brave.com/static-assets/images/brave-logo-sans-text.png",
            "https://search.brave.com/favicon.ico"
        )
    ),
    BING(
        id = "bing",
        displayName = "Microsoft Bing",
        domain = "bing.com",
        homeUrl = "https://www.bing.com",
        searchUrlPrefix = "https://www.bing.com/search?q=",
        siteIconUrls = listOf(
            "https://www.bing.com/sa/simg/favicon-trans-bg-blue-mg-png.png",
            "https://www.bing.com/favicon.ico"
        )
    ),
    ECOSIA(
        id = "ecosia",
        displayName = "Ecosia",
        domain = "ecosia.org",
        homeUrl = "https://www.ecosia.org",
        searchUrlPrefix = "https://www.ecosia.org/search?q=",
        siteIconUrls = listOf(
            "https://www.ecosia.org/static/icons/favicon-192x192.png",
            "https://www.ecosia.org/favicon.ico"
        )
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
