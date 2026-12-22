package com.sudantha1.nexus.privacy

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.WebResourceResponse
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileWriter
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.Executors

data class BlocklistSource(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val url: String,
    val enabled: Boolean = true,
    val ruleCount: Int = 0
)

object AdBlocker {

    private val EMPTY_BYTES = ByteArray(0)
    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    private const val PREFS_NAME = "nexus_adblock_lists"
    private const val KEY_SUBSCRIPTIONS = "subscriptions_json"
    private const val KEY_CUSTOM_RULES = "custom_rules_json"
    private const val CACHE_FILENAME = "adblock_dynamic_hosts.txt"
    private const val MAX_DYNAMIC_HOSTS = 200_000

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var dynamicHosts: Set<String> = emptySet()

    @Volatile
    private var customDomains: Set<String> = emptySet()

    @Volatile
    private var customKeywords: List<String> = emptyList()

    private val subscriptionsLock = Any()
    private val subscriptions = mutableListOf<BlocklistSource>()
    private val manualRules = mutableListOf<String>()

    private val TRACKING_PARAMS = hashSetOf(
        "utm_source",
        "utm_medium",
        "utm_campaign",
        "utm_term",
        "utm_content",
        "utm_id",
        "utm_source_platform",
        "fbclid",
        "gclid",
        "dclid",
        "gbraid",
        "wbraid",
        "msclkid",
        "mc_cid",
        "mc_eid",
        "igshid",
        "yclid",
        "twclid",
        "ttclid",
        "_hsenc",
        "_hsmi",
        "vero_id",
        "oly_anon_id",
        "oly_enc_id"
    )

    fun init(context: Context, onReady: (() -> Unit)? = null) {
        val ctx = context.applicationContext
        appContext = ctx
        ioExecutor.execute {
            loadPrefsAndCacheSync(ctx)
            if (onReady != null) {
                mainHandler.post { onReady() }
            }
        }
    }

    private fun loadPrefsAndCacheSync(ctx: Context) {
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val loadedSubs = mutableListOf<BlocklistSource>()
        val subsJson = prefs.getString(KEY_SUBSCRIPTIONS, null)
        if (!subsJson.isNullOrBlank()) {
            runCatching {
                val arr = JSONArray(subsJson)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val url = obj.optString("url").trim()
                    if (url.isEmpty()) continue
                    loadedSubs.add(
                        BlocklistSource(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            name = obj.optString("name", guessListName(url)),
                            url = url,
                            enabled = obj.optBoolean("enabled", true),
                            ruleCount = obj.optInt("ruleCount", 0)
                        )
                    )
                }
            }
        }

        val loadedRules = mutableListOf<String>()
        val rulesJson = prefs.getString(KEY_CUSTOM_RULES, null)
        if (!rulesJson.isNullOrBlank()) {
            runCatching {
                val arr = JSONArray(rulesJson)
                for (i in 0 until arr.length()) {
                    val rule = arr.optString(i).trim()
                    if (rule.isNotEmpty()) loadedRules.add(rule)
                }
            }
        }

        synchronized(subscriptionsLock) {
            subscriptions.clear()
            subscriptions.addAll(loadedSubs)
            manualRules.clear()
            manualRules.addAll(loadedRules)
            rebuildCustomMatchersLocked()
        }

        val cacheFile = File(ctx.filesDir, CACHE_FILENAME)
        if (cacheFile.exists() && cacheFile.length() > 0L) {
            val hosts = HashSet<String>(16384)
            runCatching {
                cacheFile.bufferedReader().useLines { lines ->
                    for (line in lines) {
                        val h = line.trim()
                        if (h.isNotEmpty()) {
                            hosts.add(h)
                            if (hosts.size >= MAX_DYNAMIC_HOSTS) break
                        }
                    }
                }
            }
            dynamicHosts = hosts
        }
    }

    private fun savePrefsSync() {
        val ctx = appContext ?: return
        val subsArr = JSONArray()
        val rulesArr = JSONArray()
        synchronized(subscriptionsLock) {
            subscriptions.forEach { s ->
                subsArr.put(
                    JSONObject().apply {
                        put("id", s.id)
                        put("name", s.name)
                        put("url", s.url)
                        put("enabled", s.enabled)
                        put("ruleCount", s.ruleCount)
                    }
                )
            }
            manualRules.forEach { rulesArr.put(it) }
        }
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SUBSCRIPTIONS, subsArr.toString())
            .putString(KEY_CUSTOM_RULES, rulesArr.toString())
            .apply()
    }

    private fun rebuildCustomMatchersLocked() {
        val domains = HashSet<String>()
        val keywords = mutableListOf<String>()
        for (raw in manualRules) {
            val cleaned = cleanRuleEntry(raw)
            if (cleaned.isEmpty()) continue
            if (cleaned.startsWith("*")) {
                val kw = cleaned.removePrefix("*").trim()
                if (kw.length >= 2) keywords.add(kw)
            } else if (cleaned.contains(".") && !cleaned.contains("/") && !cleaned.contains(" ")) {
                domains.add(cleaned)
            } else if (cleaned.length >= 3) {
                keywords.add(cleaned)
            }
        }
        customDomains = domains
        customKeywords = keywords
    }

    private fun cleanRuleEntry(raw: String): String {
        var s = raw.trim().lowercase()
        if (s.startsWith("http://") || s.startsWith("https://")) {
            s = runCatching { Uri.parse(s).host?.lowercase().orEmpty() }.getOrDefault(s)
        }
        s = s.removePrefix("||").substringBefore("^").removePrefix("www.")
        return s.trim()
    }

    fun getSubscriptions(): List<BlocklistSource> = synchronized(subscriptionsLock) {
        subscriptions.toList()
    }

    fun getManualRules(): List<String> = synchronized(subscriptionsLock) {
        manualRules.toList()
    }

    fun getTotalActiveRuleCount(): Int {
        return dynamicHosts.size + customDomains.size + customKeywords.size
    }

    fun addManualRule(rawRule: String): Boolean {
        val cleaned = cleanRuleEntry(rawRule)
        if (cleaned.isEmpty()) return false
        val added = synchronized(subscriptionsLock) {
            if (manualRules.any { it.equals(cleaned, ignoreCase = true) }) {
                false
            } else {
                manualRules.add(0, cleaned)
                rebuildCustomMatchersLocked()
                true
            }
        }
        if (added) ioExecutor.execute { savePrefsSync() }
        return added
    }

    fun removeManualRule(rule: String) {
        synchronized(subscriptionsLock) {
            manualRules.removeAll { it.equals(rule, ignoreCase = true) }
            rebuildCustomMatchersLocked()
        }
        ioExecutor.execute { savePrefsSync() }
    }

    fun addSubscription(url: String, customName: String? = null): BlocklistSource? {
        val trimmed = url.trim()
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) return null
        val created = synchronized(subscriptionsLock) {
            if (subscriptions.any { it.url.equals(trimmed, ignoreCase = true) }) return null
            val source = BlocklistSource(
                name = customName?.takeIf { it.isNotBlank() } ?: guessListName(trimmed),
                url = trimmed,
                enabled = true
            )
            subscriptions.add(source)
            source
        }
        ioExecutor.execute { savePrefsSync() }
        return created
    }

    fun toggleSubscription(id: String, enabled: Boolean, onDone: () -> Unit) {
        synchronized(subscriptionsLock) {
            val idx = subscriptions.indexOfFirst { it.id == id }
            if (idx != -1) subscriptions[idx] = subscriptions[idx].copy(enabled = enabled)
        }
        updateAllSubscriptions { _, _ -> onDone() }
    }

    fun removeSubscription(id: String, onDone: () -> Unit) {
        synchronized(subscriptionsLock) {
            subscriptions.removeAll { it.id == id }
        }
        updateAllSubscriptions { _, _ -> onDone() }
    }

    fun updateAllSubscriptions(onComplete: (totalDynamic: Int, failedCount: Int) -> Unit) {
        val ctx = appContext
        if (ctx == null) {
            mainHandler.post { onComplete(dynamicHosts.size, 0) }
            return
        }
        ioExecutor.execute {
            val activeSubs = synchronized(subscriptionsLock) {
                subscriptions.filter { it.enabled }.toList()
            }
            val merged = HashSet<String>(16384)
            var failed = 0
            val countsById = mutableMapOf<String, Int>()

            for (sub in activeSubs) {
                val parsed = downloadAndParseList(sub.url, MAX_DYNAMIC_HOSTS - merged.size)
                if (parsed == null) {
                    failed++
                } else {
                    countsById[sub.id] = parsed.size
                    for (h in parsed) {
                        merged.add(h)
                        if (merged.size >= MAX_DYNAMIC_HOSTS) break
                    }
                }
            }

            synchronized(subscriptionsLock) {
                for (i in subscriptions.indices) {
                    val s = subscriptions[i]
                    if (!s.enabled) {
                        subscriptions[i] = s.copy(ruleCount = 0)
                    } else {
                        countsById[s.id]?.let { count ->
                            subscriptions[i] = s.copy(ruleCount = count)
                        }
                    }
                }
            }

            dynamicHosts = merged
            writeDynamicCacheAtomic(ctx, merged)
            savePrefsSync()

            mainHandler.post { onComplete(merged.size, failed) }
        }
    }

    private fun downloadAndParseList(urlStr: String, maxEntries: Int): HashSet<String>? {
        if (maxEntries <= 0) return HashSet()
        return runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 15000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "NexusBrowser/1.0")
            }
            try {
                if (conn.responseCode !in 200..299) return null
                val out = HashSet<String>(4096)
                BufferedReader(InputStreamReader(conn.inputStream)).use { reader ->
                    var line = reader.readLine()
                    while (line != null && out.size < maxEntries) {
                        val domain = parseHostLine(line)
                        if (domain != null) out.add(domain)
                        line = reader.readLine()
                    }
                }
                out
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun parseHostLine(rawLine: String): String? {
        var line = rawLine.trim()
        if (line.isEmpty()) return null
        val first = line[0]
        if (first == '#' || first == '!' || first == '[' || first == '@' || first == '/') return null

        val hashIdx = line.indexOf('#')
        if (hashIdx != -1) line = line.substring(0, hashIdx).trim()
        if (line.isEmpty()) return null
        if (line.contains("##") || line.contains("#@#")) return null

        if (line.startsWith("||")) {
            var candidate = line.substring(2)
            val endIdx = candidate.indexOfAny(charArrayOf('^', '/', '$', '*'))
            if (endIdx != -1) candidate = candidate.substring(0, endIdx)
            return validateDomain(candidate)
        }

        if (line.startsWith("0.0.0.0") || line.startsWith("127.0.0.1") || line.startsWith("::1")) {
            val parts = line.split(Regex("\\s+"))
            if (parts.size >= 2) return validateDomain(parts[1])
            return null
        }

        if (line.startsWith("*.")) {
            return validateDomain(line.substring(2))
        }

        if (!line.contains(" ") && !line.contains("/") && !line.contains("$")) {
            return validateDomain(line)
        }
        return null
    }

    private fun validateDomain(raw: String): String? {
        val d = raw.trim().lowercase().removePrefix("www.").removeSuffix(".")
        if (d.length < 4 || !d.contains(".")) return null
        if (d == "localhost" || d == "0.0.0.0" || d == "127.0.0.1" || d.endsWith(".local")) return null
        for (c in d) {
            val ok = (c in 'a'..'z') || (c in '0'..'9') || c == '.' || c == '-'
            if (!ok) return null
        }
        return d
    }

    private fun writeDynamicCacheAtomic(ctx: Context, hosts: Set<String>) {
        runCatching {
            val tmp = File(ctx.filesDir, "$CACHE_FILENAME.tmp")
            val dest = File(ctx.filesDir, CACHE_FILENAME)
            FileWriter(tmp).use { writer ->
                for (h in hosts) {
                    writer.write(h)
                    writer.write('\n'.code)
                }
            }
            if (dest.exists()) dest.delete()
            tmp.renameTo(dest)
        }
    }

    private fun guessListName(url: String): String {
        return runCatching {
            val uri = Uri.parse(url)
            val lastSeg = uri.lastPathSegment?.takeIf { it.isNotBlank() }
            val host = uri.host?.removePrefix("www.")
            when {
                !host.isNullOrBlank() && !lastSeg.isNullOrBlank() -> "$host/$lastSeg"
                !host.isNullOrBlank() -> host
                else -> "Custom Blocklist"
            }
        }.getOrDefault("Custom Blocklist")
    }

    // Blocks ONLY using user-added blocklist URLs & user-added custom domains/keywords
    fun shouldBlock(requestUri: Uri?, pageHost: String): Boolean {
        if (requestUri == null) return false
        val dyn = dynamicHosts
        val customDom = customDomains
        val customKw = customKeywords
        if (dyn.isEmpty() && customDom.isEmpty() && customKw.isEmpty()) return false

        val host = requestUri.host?.lowercase()?.removePrefix("www.") ?: return false
        if (host.isEmpty()) return false

        if (customDom.contains(host)) return true

        if (customKw.isNotEmpty()) {
            val fullUrlLower = requestUri.toString().lowercase()
            for (kw in customKw) {
                if (fullUrlLower.contains(kw)) return true
            }
        }

        val cleanPageHost = pageHost.lowercase().removePrefix("www.")
        if (cleanPageHost.isNotEmpty() && host == cleanPageHost) return false

        var candidate = host
        while (true) {
            if (dyn.contains(candidate) || customDom.contains(candidate)) return true
            val dot = candidate.indexOf('.')
            if (dot == -1 || dot == candidate.lastIndex) break
            candidate = candidate.substring(dot + 1)
        }
        return false
    }

    fun emptyResponse(): WebResourceResponse {
        return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(EMPTY_BYTES))
    }

    fun cleanTrackingUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (!trimmed.contains("?")) return trimmed
        return runCatching {
            val uri = Uri.parse(trimmed)
            val paramNames = uri.queryParameterNames
            if (paramNames.isEmpty()) return trimmed

            val hasTracker = paramNames.any { it.lowercase() in TRACKING_PARAMS }
            if (!hasTracker) return trimmed

            val builder = uri.buildUpon().clearQuery()
            for (name in paramNames) {
                if (name.lowercase() !in TRACKING_PARAMS) {
                    uri.getQueryParameters(name).forEach { value ->
                        builder.appendQueryParameter(name, value)
                    }
                }
            }
            builder.build().toString()
        }.getOrDefault(trimmed)
    }

    fun isLocalHost(host: String?): Boolean {
        val h = host?.lowercase()?.trim() ?: return true
        return h.isEmpty() ||
            h == "localhost" ||
            h == "127.0.0.1" ||
            h == "::1" ||
            h.startsWith("192.168.") ||
            h.startsWith("10.") ||
            h.endsWith(".local") ||
            isPrivate172(h)
    }

    private fun isPrivate172(host: String): Boolean {
        if (!host.startsWith("172.")) return false
        val parts = host.split('.')
        if (parts.size != 4) return false
        val second = parts[1].toIntOrNull() ?: return false
        return second in 16..31
    }
}
