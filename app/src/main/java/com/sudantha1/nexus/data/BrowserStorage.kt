package com.sudantha1.nexus.data

import android.content.Context
import com.sudantha1.nexus.model.BrowserTab
import com.sudantha1.nexus.model.SearchEngine
import com.sudantha1.nexus.model.TabGroup
import org.json.JSONArray
import org.json.JSONObject

class BrowserStorage(context: Context) {

    private val prefs = context.getSharedPreferences("nexus_browser_state", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_DEFAULT_ENGINE = "default_search_engine"
        private const val KEY_SEARCH_HISTORY = "search_history"
        private const val KEY_OPEN_TABS = "open_tabs"
        private const val KEY_ACTIVE_TAB_ID = "active_tab_id"
        private const val KEY_TAB_GROUPS = "tab_groups"
        private const val MAX_HISTORY = 40
    }

    fun getDefaultEngine(): SearchEngine {
        return SearchEngine.fromId(prefs.getString(KEY_DEFAULT_ENGINE, SearchEngine.GOOGLE.id))
    }

    fun saveDefaultEngine(engine: SearchEngine) {
        prefs.edit().putString(KEY_DEFAULT_ENGINE, engine.id).apply()
    }

    fun loadSearchHistory(): MutableList<String> {
        val raw = prefs.getString(KEY_SEARCH_HISTORY, null) ?: return mutableListOf()
        val list = mutableListOf<String>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotEmpty()) list.add(item)
            }
        }
        return list
    }

    fun saveSearchHistory(history: List<String>) {
        val arr = JSONArray()
        history.take(MAX_HISTORY).forEach { arr.put(it) }
        prefs.edit().putString(KEY_SEARCH_HISTORY, arr.toString()).apply()
    }

    fun saveTabsAndGroups(tabs: List<BrowserTab>, activeTabId: String, groups: List<TabGroup>) {
        val normalTabs = tabs.filter { !it.isIncognito }
        val tabsArray = JSONArray()
        normalTabs.forEach { tab ->
            tabsArray.put(
                JSONObject().apply {
                    put("id", tab.id)
                    put("title", tab.title)
                    put("url", tab.url)
                    put("groupId", tab.groupId ?: JSONObject.NULL)
                    put("groupName", tab.groupName ?: JSONObject.NULL)
                }
            )
        }

        val groupsArray = JSONArray()
        groups.forEach { group ->
            groupsArray.put(
                JSONObject().apply {
                    put("id", group.id)
                    put("name", group.name)
                }
            )
        }

        val persistedActiveId = normalTabs.firstOrNull { it.id == activeTabId }?.id
            ?: normalTabs.lastOrNull()?.id
            ?: ""

        prefs.edit()
            .putString(KEY_OPEN_TABS, tabsArray.toString())
            .putString(KEY_ACTIVE_TAB_ID, persistedActiveId)
            .putString(KEY_TAB_GROUPS, groupsArray.toString())
            .apply()
    }

    fun loadTabs(): Pair<List<BrowserTab>, String> {
        val raw = prefs.getString(KEY_OPEN_TABS, null) ?: return Pair(emptyList(), "")
        val savedActiveId = prefs.getString(KEY_ACTIVE_TAB_ID, "") ?: ""
        val result = mutableListOf<BrowserTab>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val url = obj.optString("url")
                if (id.isBlank() || url.isBlank()) continue
                val groupId = if (obj.isNull("groupId")) null else obj.optString("groupId")
                val groupName = if (obj.isNull("groupName")) null else obj.optString("groupName")
                result.add(
                    BrowserTab(
                        id = id,
                        title = obj.optString("title", "Tab"),
                        url = url,
                        isActive = id == savedActiveId,
                        isIncognito = false,
                        groupId = groupId,
                        groupName = groupName
                    )
                )
            }
        }
        return Pair(result, savedActiveId)
    }

    fun loadGroups(): MutableList<TabGroup> {
        val raw = prefs.getString(KEY_TAB_GROUPS, null) ?: return mutableListOf()
        val result = mutableListOf<TabGroup>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val name = obj.optString("name")
                if (id.isNotBlank() && name.isNotBlank()) {
                    result.add(TabGroup(id = id, name = name))
                }
            }
        }
        return result
    }
}
