package com.sudantha1.nexus.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import com.sudantha1.nexus.model.SearchEngine
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

class EngineIconLoader(context: Context) {

    private val appContext = context.applicationContext
    private val memoryCache = ConcurrentHashMap<String, Bitmap>()
    private val inFlight = ConcurrentHashMap.newKeySet<String>()
    private val executor = Executors.newFixedThreadPool(2)
    private val mainHandler = Handler(Looper.getMainLooper())

    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        private const val MAX_ICON_PX = 128
        private val LINK_TAG_REGEX = Regex("<link\\b[^>]*>", RegexOption.IGNORE_CASE)
        private val REL_REGEX = Regex("rel\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
        private val HREF_REGEX = Regex("href\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
    }

    fun getCached(engine: SearchEngine): Bitmap? = memoryCache[engine.id]

    fun preloadMissing(onLoaded: (SearchEngine, Bitmap) -> Unit) {
        SearchEngine.entries.forEach { engine ->
            if (memoryCache.containsKey(engine.id) || !inFlight.add(engine.id)) return@forEach
            executor.execute {
                try {
                    val bitmap = loadFromDisk(engine) ?: fetchAndCacheFromSite(engine)
                    if (bitmap != null) {
                        memoryCache[engine.id] = bitmap
                        mainHandler.post { onLoaded(engine, bitmap) }
                    }
                } finally {
                    inFlight.remove(engine.id)
                }
            }
        }
    }

    private fun iconFile(engine: SearchEngine): File {
        val dir = File(appContext.cacheDir, "engine_icons")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "${engine.id}.png")
    }

    private fun loadFromDisk(engine: SearchEngine): Bitmap? {
        return runCatching {
            val file = iconFile(engine)
            if (!file.exists() || file.length() == 0L) return null
            BitmapFactory.decodeFile(file.absolutePath)
        }.getOrNull()
    }

    private fun fetchAndCacheFromSite(engine: SearchEngine): Bitmap? {
        val candidates = LinkedHashSet<String>()
        // 1. Live capture from the search engine's own HTML <link rel="...icon">
        discoverSiteIconUrls(engine.homeUrl).forEach { candidates.add(it) }
        // 2. Direct site icon paths
        engine.siteIconUrls.forEach { candidates.add(it) }
        // 3. Guaranteed high-res PNG site favicon fallback
        candidates.add("https://www.google.com/s2/favicons?domain=${engine.domain}&sz=128")

        for (url in candidates) {
            val raw = downloadBitmap(url) ?: continue
            if (raw.width < 16 || raw.height < 16) {
                raw.recycle()
                continue
            }
            val finalBitmap = scaleDownIfNeeded(raw)
            saveToDisk(engine, finalBitmap)
            return finalBitmap
        }
        return null
    }

    private fun discoverSiteIconUrls(homeUrl: String): List<String> {
        return runCatching {
            val conn = (URL(homeUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 3000
                readTimeout = 3000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", USER_AGENT)
            }
            try {
                if (conn.responseCode !in 200..299) return emptyList()
                val html = conn.inputStream.bufferedReader().use { reader ->
                    val buffer = CharArray(32768)
                    val read = reader.read(buffer)
                    if (read > 0) String(buffer, 0, read) else ""
                }
                val baseUrl = conn.url
                val appleIcons = mutableListOf<String>()
                val standardIcons = mutableListOf<String>()

                LINK_TAG_REGEX.findAll(html).forEach { match ->
                    val tag = match.value
                    val rel = REL_REGEX.find(tag)?.groupValues?.getOrNull(1)?.lowercase() ?: return@forEach
                    if (!rel.contains("icon")) return@forEach
                    val href = HREF_REGEX.find(tag)?.groupValues?.getOrNull(1)?.trim() ?: return@forEach
                    if (href.isEmpty() || href.startsWith("data:") || href.lowercase().contains(".svg")) {
                        return@forEach
                    }
                    val resolved = runCatching { URL(baseUrl, href).toString() }.getOrNull() ?: return@forEach
                    if (rel.contains("apple-touch-icon")) {
                        appleIcons.add(resolved)
                    } else {
                        standardIcons.add(resolved)
                    }
                }
                appleIcons + standardIcons
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(emptyList())
    }

    private fun downloadBitmap(urlStr: String): Bitmap? {
        return runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 3500
                readTimeout = 3500
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", USER_AGENT)
            }
            try {
                if (conn.responseCode !in 200..299) return null
                conn.inputStream.use { stream -> BitmapFactory.decodeStream(stream) }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap): Bitmap {
        val maxDim = maxOf(bitmap.width, bitmap.height)
        if (maxDim <= MAX_ICON_PX) return bitmap
        val scale = MAX_ICON_PX.toFloat() / maxDim.toFloat()
        val w = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val h = (bitmap.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, w, h, true)
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }

    private fun saveToDisk(engine: SearchEngine, bitmap: Bitmap) {
        runCatching {
            FileOutputStream(iconFile(engine)).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        }
    }

    fun shutdown() {
        executor.shutdownNow()
    }
}
