package com.sudantha1.nexus.model

import android.net.Uri
import java.util.UUID

enum class TabSection {
    NORMAL,
    INCOGNITO,
    GROUPS
}

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Start Page",
    val url: String = "https://www.google.com",
    val isActive: Boolean = false,
    val isIncognito: Boolean = false,
    val groupId: String? = null,
    val groupName: String? = null,
    val isSelected: Boolean = false,
    val faviconVersion: Int = 0
) {
    fun displayHost(): String {
        return runCatching {
            Uri.parse(url).host?.removePrefix("www.")?.takeIf { it.isNotBlank() }
        }.getOrNull() ?: url
    }
}

data class TabGroup(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val openTabCount: Int = 0,
    val closedTabs: List<BrowserTab> = emptyList()
)
