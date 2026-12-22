package com.sudantha1.nexus.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

class SiteIconFetcher {

    private val cache = ConcurrentHashMap<String, Bitmap>()
    private val executor = Executors.newFixedThreadPool(2)
    private val mainHandler = Handler(Looper.getMainLooper())

    companion object {
        private const val MAX_ICON_PX = 96
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }

    fun fetchIcon(domain: String, onLoaded: (Bitmap) -> Unit) {
        val clean = domain.trim().lowercase().removePrefix("www.")
        if (clean.isEmpty()) return

        cache[clean]?.let { cached ->
            onLoaded(cached)
            return
        }

        executor.execute {
            val urls = listOf(
                "https://www.google.com/s2/favicons?domain=$clean&sz=128",
                "https://$clean/favicon.ico"
            )
            var result: Bitmap? = null
            for (u in urls) {
                val bmp = downloadBitmap(u) ?: continue
                if (bmp.width >= 16 && bmp.height >= 16) {
                    result = scaleIfNeeded(bmp)
                    break
                } else {
                    bmp.recycle()
                }
            }
            if (result != null) {
                cache[clean] = result
                val finalBmp = result
                mainHandler.post { onLoaded(finalBmp) }
            }
        }
    }

    private fun downloadBitmap(urlStr: String): Bitmap? {
        return runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 2500
                readTimeout = 2500
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", USER_AGENT)
            }
            try {
                if (conn.responseCode !in 200..299) return null
                conn.inputStream.use { BitmapFactory.decodeStream(it) }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun scaleIfNeeded(bitmap: Bitmap): Bitmap {
        val maxDim = maxOf(bitmap.width, bitmap.height)
        if (maxDim <= MAX_ICON_PX) return bitmap
        val scale = MAX_ICON_PX.toFloat() / maxDim.toFloat()
        val scaled = Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).toInt().coerceAtLeast(1),
            (bitmap.height * scale).toInt().coerceAtLeast(1),
            true
        )
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }

    fun shutdown() {
        executor.shutdownNow()
    }
}
