package com.sudantha1.nexus.model

import java.util.UUID

data class BookmarkFolder(
    val id: String = UUID.randomUUID().toString(),
    val name: String
)

data class BookmarkItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val url: String,
    val folderId: String = ROOT_FOLDER_ID,
    val addToHomepage: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val ROOT_FOLDER_ID = "root"
    }
}

data class HistoryEntry(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val url: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class SavedPageItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val url: String,
    val filePath: String,
    val savedAt: Long = System.currentTimeMillis()
)

enum class DownloadCategory(val label: String) {
    ALL("All"),
    DOCUMENTS("Documents"),
    ARCHIVES("Archives"),
    APK("APK"),
    IMAGES("Images"),
    VIDEO("Video"),
    AUDIO("Audio");

    companion object {
        fun fromFileName(name: String): DownloadCategory {
            val ext = name.substringAfterLast('.', "").lowercase()
            return when (ext) {
                "pdf", "doc", "docx", "txt", "xls", "xlsx", "ppt", "pptx", "csv", "epub" -> DOCUMENTS
                "zip", "rar", "7z", "tar", "gz", "xz" -> ARCHIVES
                "apk", "apks", "xapk" -> APK
                "jpg", "jpeg", "png", "gif", "webp", "svg", "bmp", "heic" -> IMAGES
                "mp4", "mkv", "webm", "avi", "mov", "3gp", "m4v" -> VIDEO
                "mp3", "m4a", "wav", "ogg", "flac", "aac", "opus" -> AUDIO
                else -> ALL
            }
        }
    }
}

data class DownloadRecord(
    val id: String = UUID.randomUUID().toString(),
    val fileName: String,
    val url: String,
    val mimeType: String = "*/*",
    val sizeBytes: Long = 0L,
    val timestamp: Long = System.currentTimeMillis(),
    val downloadManagerId: Long = -1L
)

enum class UserAgentPreset(val id: String, val label: String, val uaString: String?) {
    DEFAULT("default", "Default", null),
    ANDROID_PHONE(
        "android_phone",
        "Android (Phone)",
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    ),
    ANDROID_TABLET(
        "android_tablet",
        "Android (Tablet)",
        "Mozilla/5.0 (Linux; Android 14; Pixel Tablet) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    ),
    WINDOWS_CHROME(
        "win_chrome",
        "Windows (Chrome)",
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    ),
    WINDOWS_IE11(
        "win_ie11",
        "Windows (IE 11)",
        "Mozilla/5.0 (Windows NT 10.0; WOW64; Trident/7.0; rv:11.0) like Gecko"
    ),
    MACOS(
        "macos",
        "macOS",
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_5) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Safari/605.1.15"
    ),
    IPHONE(
        "iphone",
        "iPhone",
        "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1"
    ),
    IPAD(
        "ipad",
        "iPad",
        "Mozilla/5.0 (iPad; CPU OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1"
    ),
    SYMBIAN(
        "symbian",
        "Symbian",
        "Mozilla/5.0 (SymbianOS/9.4; Series60/5.0 Nokia5800d-1/60.0.003; Profile/MIDP-2.1 Configuration/CLDC-1.1) AppleWebKit/533.4"
    );

    companion object {
        fun fromId(id: String?): UserAgentPreset = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

enum class OrientationMode(val id: String, val label: String) {
    SYSTEM("system", "System"),
    AUTO("auto", "Auto"),
    PORTRAIT("portrait", "Portrait"),
    LANDSCAPE("landscape", "Landscape");

    companion object {
        fun fromId(id: String?): OrientationMode = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

enum class UrlDisplayMode(val id: String, val label: String) {
    DOMAIN("domain", "Domain"),
    TITLE("title", "Title"),
    FULL_URL("full", "Full URL");

    companion object {
        fun fromId(id: String?): UrlDisplayMode = entries.firstOrNull { it.id == id } ?: DOMAIN
    }
}

enum class DownloadManagerMode(val id: String, val label: String) {
    BUILT_IN("built_in", "Built-in download manager"),
    SYSTEM("system", "System download manager"),
    ADM("adm", "ADM");

    companion object {
        fun fromId(id: String?): DownloadManagerMode = entries.firstOrNull { it.id == id } ?: BUILT_IN
    }
}

data class ClearDataSelection(
    val cache: Boolean = true,
    val formData: Boolean = true,
    val history: Boolean = true,
    val webStorage: Boolean = false,
    val cookies: Boolean = false,
    val appCache: Boolean = false
)
