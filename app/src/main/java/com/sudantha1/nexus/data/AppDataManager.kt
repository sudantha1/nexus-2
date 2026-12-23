package com.sudantha1.nexus.data

import android.content.Context
import com.sudantha1.nexus.model.BookmarkFolder
import com.sudantha1.nexus.model.BookmarkItem
import com.sudantha1.nexus.model.ClearDataSelection
import com.sudantha1.nexus.model.DownloadManagerMode
import com.sudantha1.nexus.model.DownloadRecord
import com.sudantha1.nexus.model.HistoryEntry
import com.sudantha1.nexus.model.OrientationMode
import com.sudantha1.nexus.model.SavedPageItem
import com.sudantha1.nexus.model.UrlDisplayMode
import com.sudantha1.nexus.model.UserAgentPreset
import org.json.JSONArray
import org.json.JSONObject

class AppDataManager(context: Context) {

    private val prefs = context.getSharedPreferences("nexus_app_data", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_BOOKMARKS = "bookmarks_json"
        private const val KEY_FOLDERS = "bookmark_folders_json"
        private const val KEY_HISTORY = "browsing_history_json"
        private const val KEY_DOWNLOADS = "downloads_json"
        private const val KEY_SAVED_PAGES = "saved_pages_json"

        private const val KEY_UA_PRESET = "ua_preset"
        private const val KEY_CUSTOM_UA = "custom_ua"
        private const val KEY_FORCE_DARK_WEB = "force_dark_web"
        private const val KEY_NIGHT_FILTER_ALPHA = "night_filter_alpha"
        private const val KEY_URL_DISPLAY_MODE = "url_display_mode"
        private const val KEY_HOMEPAGE_CUSTOM = "homepage_custom"
        private const val KEY_ORIENTATION = "orientation_mode"
        private const val KEY_DOWNLOAD_MANAGER = "download_manager_mode"
        private const val KEY_RESTORE_TABS = "restore_tabs_on_startup"
        private const val KEY_UNDO_CLOSE_TOAST = "undo_close_tab_toast"
        private const val KEY_CLEAR_ON_EXIT = "clear_on_exit_json"
        private const val KEY_SUGGEST_FLAGS = "search_suggest_flags"
        private const val KEY_HIDDEN_MENU_IDS = "hidden_menu_ids"

        private const val MAX_HISTORY = 500
        private const val MAX_DOWNLOADS = 200
    }

    // ==================== Bookmarks & Folders ====================

    fun loadFolders(): MutableList<BookmarkFolder> {
        val raw = prefs.getString(KEY_FOLDERS, null) ?: return mutableListOf()
        val list = mutableListOf<BookmarkFolder>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id")
                val name = o.optString("name")
                if (id.isNotBlank() && name.isNotBlank()) {
                    list.add(BookmarkFolder(id = id, name = name))
                }
            }
        }
        return list
    }

    fun saveFolders(folders: List<BookmarkFolder>) {
        val arr = JSONArray()
        folders.forEach { f ->
            arr.put(JSONObject().put("id", f.id).put("name", f.name))
        }
        prefs.edit().putString(KEY_FOLDERS, arr.toString()).apply()
    }

    fun addFolder(name: String): BookmarkFolder {
        val folders = loadFolders()
        val existing = folders.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }
        if (existing != null) return existing
        val created = BookmarkFolder(name = name.trim())
        folders.add(created)
        saveFolders(folders)
        return created
    }

    fun deleteFolder(folderId: String) {
        val folders = loadFolders().filterNot { it.id == folderId }
        saveFolders(folders)
        val updatedBookmarks = loadBookmarks().map {
            if (it.folderId == folderId) it.copy(folderId = BookmarkItem.ROOT_FOLDER_ID) else it
        }
        saveBookmarks(updatedBookmarks)
    }

    fun loadBookmarks(): MutableList<BookmarkItem> {
        val raw = prefs.getString(KEY_BOOKMARKS, null) ?: return mutableListOf()
        val list = mutableListOf<BookmarkItem>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val url = o.optString("url")
                if (url.isBlank()) continue
                list.add(
                    BookmarkItem(
                        id = o.optString("id"),
                        title = o.optString("title", url),
                        url = url,
                        folderId = o.optString("folderId", BookmarkItem.ROOT_FOLDER_ID),
                        addToHomepage = o.optBoolean("home", false),
                        createdAt = o.optLong("ts", System.currentTimeMillis())
                    )
                )
            }
        }
        return list
    }

    fun saveBookmarks(items: List<BookmarkItem>) {
        val arr = JSONArray()
        items.forEach { b ->
            arr.put(
                JSONObject()
                    .put("id", b.id)
                    .put("title", b.title)
                    .put("url", b.url)
                    .put("folderId", b.folderId)
                    .put("home", b.addToHomepage)
                    .put("ts", b.createdAt)
            )
        }
        prefs.edit().putString(KEY_BOOKMARKS, arr.toString()).apply()
    }

    fun addBookmark(item: BookmarkItem) {
        val list = loadBookmarks()
        list.removeAll { it.url.equals(item.url, ignoreCase = true) && it.folderId == item.folderId }
        list.add(0, item)
        saveBookmarks(list)
    }

    fun deleteBookmark(id: String) {
        val list = loadBookmarks().filterNot { it.id == id }
        saveBookmarks(list)
    }

    // ==================== Browsing History ====================

    fun loadHistory(): MutableList<HistoryEntry> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return mutableListOf()
        val list = mutableListOf<HistoryEntry>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val url = o.optString("url")
                if (url.isBlank()) continue
                list.add(
                    HistoryEntry(
                        id = o.optString("id"),
                        title = o.optString("title", url),
                        url = url,
                        timestamp = o.optLong("ts", System.currentTimeMillis())
                    )
                )
            }
        }
        return list
    }

    fun saveHistory(items: List<HistoryEntry>) {
        val arr = JSONArray()
        items.take(MAX_HISTORY).forEach { h ->
            arr.put(
                JSONObject()
                    .put("id", h.id)
                    .put("title", h.title)
                    .put("url", h.url)
                    .put("ts", h.timestamp)
            )
        }
        prefs.edit().putString(KEY_HISTORY, arr.toString()).apply()
    }

    fun recordHistory(title: String, url: String) {
        if (url.isBlank() || url.startsWith("about:")) return
        val list = loadHistory()
        val first = list.firstOrNull()
        if (first != null && first.url == url) {
            list[0] = first.copy(
                title = title.ifBlank { first.title },
                timestamp = System.currentTimeMillis()
            )
        } else {
            list.add(0, HistoryEntry(title = title.ifBlank { url }, url = url))
        }
        saveHistory(list)
    }

    fun deleteHistoryItem(id: String) {
        saveHistory(loadHistory().filterNot { it.id == id })
    }

    fun clearHistorySince(minTimestamp: Long) {
        if (minTimestamp <= 0L) {
            saveHistory(emptyList())
        } else {
            saveHistory(loadHistory().filter { it.timestamp < minTimestamp })
        }
    }

    // ==================== Downloads ====================

    fun loadDownloads(): MutableList<DownloadRecord> {
        val raw = prefs.getString(KEY_DOWNLOADS, null) ?: return mutableListOf()
        val list = mutableListOf<DownloadRecord>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name")
                if (name.isBlank()) continue
                list.add(
                    DownloadRecord(
                        id = o.optString("id"),
                        fileName = name,
                        url = o.optString("url"),
                        mimeType = o.optString("mime", "*/*"),
                        sizeBytes = o.optLong("size", 0L),
                        timestamp = o.optLong("ts", System.currentTimeMillis()),
                        downloadManagerId = o.optLong("dmId", -1L)
                    )
                )
            }
        }
        return list
    }

    fun saveDownloads(items: List<DownloadRecord>) {
        val arr = JSONArray()
        items.take(MAX_DOWNLOADS).forEach { d ->
            arr.put(
                JSONObject()
                    .put("id", d.id)
                    .put("name", d.fileName)
                    .put("url", d.url)
                    .put("mime", d.mimeType)
                    .put("size", d.sizeBytes)
                    .put("ts", d.timestamp)
                    .put("dmId", d.downloadManagerId)
            )
        }
        prefs.edit().putString(KEY_DOWNLOADS, arr.toString()).apply()
    }

    fun addDownload(record: DownloadRecord) {
        val list = loadDownloads()
        list.add(0, record)
        saveDownloads(list)
    }

    fun renameDownload(id: String, newName: String) {
        val updated = loadDownloads().map {
            if (it.id == id) it.copy(fileName = newName.trim()) else it
        }
        saveDownloads(updated)
    }

    fun deleteDownload(id: String) {
        saveDownloads(loadDownloads().filterNot { it.id == id })
    }

    // ==================== Saved Pages ====================

    fun loadSavedPages(): MutableList<SavedPageItem> {
        val raw = prefs.getString(KEY_SAVED_PAGES, null) ?: return mutableListOf()
        val list = mutableListOf<SavedPageItem>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val path = o.optString("path")
                if (path.isBlank()) continue
                list.add(
                    SavedPageItem(
                        id = o.optString("id"),
                        title = o.optString("title", "Saved Page"),
                        url = o.optString("url"),
                        filePath = path,
                        savedAt = o.optLong("ts", System.currentTimeMillis())
                    )
                )
            }
        }
        return list
    }

    fun saveSavedPages(items: List<SavedPageItem>) {
        val arr = JSONArray()
        items.forEach { p ->
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("title", p.title)
                    .put("url", p.url)
                    .put("path", p.filePath)
                    .put("ts", p.savedAt)
            )
        }
        prefs.edit().putString(KEY_SAVED_PAGES, arr.toString()).apply()
    }

    fun deleteSavedPage(id: String) {
        saveSavedPages(loadSavedPages().filterNot { it.id == id })
    }

    // ==================== General Settings ====================

    fun getUserAgentPreset(): UserAgentPreset =
        UserAgentPreset.fromId(prefs.getString(KEY_UA_PRESET, UserAgentPreset.DEFAULT.id))

    fun setUserAgentPreset(preset: UserAgentPreset) {
        prefs.edit().putString(KEY_UA_PRESET, preset.id).apply()
    }

    fun getCustomUserAgent(): String = prefs.getString(KEY_CUSTOM_UA, "").orEmpty()

    fun setCustomUserAgent(ua: String) {
        prefs.edit().putString(KEY_CUSTOM_UA, ua.trim()).apply()
    }

    fun isForceDarkWebEnabled(): Boolean = prefs.getBoolean(KEY_FORCE_DARK_WEB, false)

    fun setForceDarkWebEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FORCE_DARK_WEB, enabled).apply()
    }

    fun getNightFilterAlpha(): Int = prefs.getInt(KEY_NIGHT_FILTER_ALPHA, 0).coerceIn(0, 75)

    fun setNightFilterAlpha(percent: Int) {
        prefs.edit().putInt(KEY_NIGHT_FILTER_ALPHA, percent.coerceIn(0, 75)).apply()
    }

    fun getUrlDisplayMode(): UrlDisplayMode =
        UrlDisplayMode.fromId(prefs.getString(KEY_URL_DISPLAY_MODE, UrlDisplayMode.DOMAIN.id))

    fun setUrlDisplayMode(mode: UrlDisplayMode) {
        prefs.edit().putString(KEY_URL_DISPLAY_MODE, mode.id).apply()
    }

    fun getCustomHomepage(): String = prefs.getString(KEY_HOMEPAGE_CUSTOM, "").orEmpty()

    fun setCustomHomepage(url: String) {
        prefs.edit().putString(KEY_HOMEPAGE_CUSTOM, url.trim()).apply()
    }

    fun getOrientationMode(): OrientationMode =
        OrientationMode.fromId(prefs.getString(KEY_ORIENTATION, OrientationMode.SYSTEM.id))

    fun setOrientationMode(mode: OrientationMode) {
        prefs.edit().putString(KEY_ORIENTATION, mode.id).apply()
    }

    fun getDownloadManagerMode(): DownloadManagerMode =
        DownloadManagerMode.fromId(prefs.getString(KEY_DOWNLOAD_MANAGER, DownloadManagerMode.BUILT_IN.id))

    fun setDownloadManagerMode(mode: DownloadManagerMode) {
        prefs.edit().putString(KEY_DOWNLOAD_MANAGER, mode.id).apply()
    }

    fun isRestoreTabsEnabled(): Boolean = prefs.getBoolean(KEY_RESTORE_TABS, true)

    fun setRestoreTabsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_RESTORE_TABS, enabled).apply()
    }

    fun isUndoCloseToastEnabled(): Boolean = prefs.getBoolean(KEY_UNDO_CLOSE_TOAST, true)

    fun setUndoCloseToastEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_UNDO_CLOSE_TOAST, enabled).apply()
    }

    fun getClearOnExitSelection(): ClearDataSelection {
        val raw = prefs.getString(KEY_CLEAR_ON_EXIT, null)
            ?: return ClearDataSelection(false, false, false, false, false, false)
        return runCatching {
            val o = JSONObject(raw)
            ClearDataSelection(
                cache = o.optBoolean("cache", false),
                formData = o.optBoolean("form", false),
                history = o.optBoolean("hist", false),
                webStorage = o.optBoolean("ws", false),
                cookies = o.optBoolean("cookies", false),
                appCache = o.optBoolean("appCache", false)
            )
        }.getOrDefault(ClearDataSelection(false, false, false, false, false, false))
    }

    fun setClearOnExitSelection(sel: ClearDataSelection) {
        val o = JSONObject()
            .put("cache", sel.cache)
            .put("form", sel.formData)
            .put("hist", sel.history)
            .put("ws", sel.webStorage)
            .put("cookies", sel.cookies)
            .put("appCache", sel.appCache)
        prefs.edit().putString(KEY_CLEAR_ON_EXIT, o.toString()).apply()
    }

    fun getSearchSuggestFlags(): Set<String> {
        val defaultSet = setOf("Favorites", "Bookmarks", "Open tabs", "History", "Search engine")
        return prefs.getStringSet(KEY_SUGGEST_FLAGS, defaultSet) ?: defaultSet
    }

    fun setSearchSuggestFlags(flags: Set<String>) {
        prefs.edit().putStringSet(KEY_SUGGEST_FLAGS, flags).apply()
    }

    fun getHiddenMenuIds(): Set<String> {
        return prefs.getStringSet(KEY_HIDDEN_MENU_IDS, emptySet()) ?: emptySet()
    }

    fun setHiddenMenuIds(ids: Set<String>) {
        prefs.edit().putStringSet(KEY_HIDDEN_MENU_IDS, ids).apply()
    }
}
