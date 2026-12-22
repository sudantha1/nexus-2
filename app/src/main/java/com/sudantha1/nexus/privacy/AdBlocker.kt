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

    private val SEARCH_ENGINE_HOSTS = hashSetOf(
        "google.com",
        "duckduckgo.com",
        "search.brave.com",
        "bing.com",
        "ecosia.org"
    )

    // Rotating betting / pop-under / spam URL tokens (catches mirrors like 1xlite-3074.pro)
    private val AD_URL_KEYWORDS = listOf(
        "1xlite",
        "1xbet",
        "melbet",
        "mostbet",
        "linebet",
        "megapari",
        "betwinner",
        "paripesa",
        "truepass",
        "refpa",
        "popunder",
        "popads",
        "popcash",
        "adsterra",
        "propellerads",
        "monetag",
        "onclickmax",
        "onclickalgo",
        "clickadu",
        "hilltopads",
        "exoclick",
        "juicyads",
        "trafficjunky"
    )

    // Curated high-impact built-in ad, tracker, pop-under & cryptominer hosts
    private val BUILTIN_HOSTS = hashSetOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "pagead2.googlesyndication.com",
        "tpc.googlesyndication.com",
        "fundingchoicesmessages.google.com",
        "adnxs.com",
        "adsrvr.org",
        "amazon-adsystem.com",
        "criteo.com",
        "criteo.net",
        "taboola.com",
        "outbrain.com",
        "pubmatic.com",
        "rubiconproject.com",
        "openx.net",
        "casalemedia.com",
        "indexww.com",
        "smartadserver.com",
        "media.net",
        "revcontent.com",
        "mgid.com",
        "adblade.com",
        "adroll.com",
        "adform.net",
        "adcolony.com",
        "applovin.com",
        "unityads.unity3d.com",
        "vungle.com",
        "inmobi.com",
        "mopub.com",
        "smaato.net",
        "yieldmo.com",
        "sharethrough.com",
        "triplelift.com",
        "33across.com",
        "teads.tv",
        "spotxchange.com",
        "lijit.com",
        "sovrn.com",
        "bidswitch.net",
        "contextweb.com",
        "advertising.com",
        "adtechus.com",
        "moatads.com",
        "iasds01.com",
        "adsafeprotected.com",
        "doubleverify.com",
        "serving-sys.com",
        "flashtalking.com",
        "mathtag.com",
        "turn.com",
        "rlcdn.com",
        "bluekai.com",
        "demdex.net",
        "krxd.net",
        "exelator.com",
        "agkn.com",
        "tapad.com",
        "liadm.com",
        "crwdcntrl.net",
        "id5-sync.com",
        "3lift.com",

        // Pop-under / Movie-site / Betting / Push Spam Networks
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "propellerclick.com",
        "exoclick.com",
        "juicyads.com",
        "trafficjunky.net",
        "adsterra.com",
        "adsterratools.com",
        "highperformanceformat.com",
        "profitabledisplaynetwork.com",
        "topcreativeformat.com",
        "hilltopads.net",
        "clickadu.com",
        "monetag.com",
        "pushame.com",
        "pushwelcome.com",
        "onclickmax.com",
        "onclickalgo.com",
        "admaven.com",
        "bidvertiser.com",
        "zeroredirect1.com",
        "realsrv.com",
        "tsyndicate.com",
        "adcash.com",
        "acscdn.com",
        "dtscout.com",
        "adskeeper.com",
        "adskeeper.co.uk",
        "bidgear.com",
        "galaksion.com",
        "a-ads.com",
        "trafficstars.com",
        "clickadilla.com",
        "histats.com",
        "truepass.lk",
        "truepass.io",
        "melbet.com",
        "1xbet.com",

        // Trackers & Analytics
        "google-analytics.com",
        "googletagmanager.com",
        "analytics.google.com",
        "stats.g.doubleclick.net",
        "connect.facebook.net",
        "pixel.facebook.com",
        "an.facebook.com",
        "ads-twitter.com",
        "analytics.twitter.com",
        "static.ads-twitter.com",
        "analytics.tiktok.com",
        "ads.tiktok.com",
        "tr.snapchat.com",
        "sc-static.net",
        "bat.bing.com",
        "clarity.ms",
        "hotjar.com",
        "hotjar.io",
        "fullstory.com",
        "mixpanel.com",
        "amplitude.com",
        "segment.io",
        "segment.com",
        "scorecardresearch.com",
        "quantserve.com",
        "newrelic.com",
        "nr-data.net",
        "bugsnag.com",
        "sentry.io",
        "branch.io",
        "app.link",
        "adjust.com",
        "appsflyer.com",
        "onesignal.com",
        "omtrdc.net",
        "2o7.net",
        "chartbeat.com",
        "chartbeat.net",
        "parsely.com",
        "crazyegg.com",
        "mouseflow.com",
        "luckyorange.com",
        "heapanalytics.com",
        "kissmetrics.com",
        "mc.yandex.ru",
        "an.yandex.ru",

        // Cryptominers
        "coinhive.com",
        "coin-hive.com",
        "authedmine.com",
        "cryptoloot.pro",
        "crypto-loot.com",
        "jsecoin.com",
        "minero.cc",
        "webminepool.com",
        "monerominer.rocks"
    )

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

        // Load cached dynamic hosts from local disk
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
        return BUILTIN_HOSTS.size + dynamicHosts.size + customDomains.size + customKeywords.size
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

    // Supports hosts format (0.0.0.0 domain), ABP/AdGuard/OISD (||domain^), and plain domain lists
    private fun parseHostLine(rawLine: String): String? {
        var line = rawLine.trim()
        if (line.isEmpty()) return null
        val first = line[0]
        if (first == '#' || first == '!' || first == '[' || first == '@' || first == '/') return null

        // Strip inline comments
        val hashIdx = line.indexOf('#')
        if (hashIdx != -1) line = line.substring(0, hashIdx).trim()
        if (line.isEmpty()) return null

        // Ignore cosmetic rules
        if (line.contains("##") || line.contains("#@#")) return null

        // ABP / AdGuard / OISD domain rule: ||example.com^ or ||example.com^$third-party
        if (line.startsWith("||")) {
            var candidate = line.substring(2)
            val endIdx = candidate.indexOfAny(charArrayOf('^', '/', '$', '*'))
            if (endIdx != -1) candidate = candidate.substring(0, endIdx)
            return validateDomain(candidate)
        }

        // Hosts file line: 0.0.0.0 example.com or 127.0.0.1 example.com
        if (line.startsWith("0.0.0.0") || line.startsWith("127.0.0.1") || line.startsWith("::1")) {
            val parts = line.split(Regex("\\s+"))
            if (parts.size >= 2) return validateDomain(parts[1])
            return null
        }

        // Wildcard plain domain (*.example.com)
        if (line.startsWith("*.")) {
            return validateDomain(line.substring(2))
        }

        // Plain domain list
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
        val low = url.lowercase()
        return when {
            low.contains("hagezi") -> "HaGeZi Blocklist"
            low.contains("adguard") -> "AdGuard DNS Filter"
            low.contains("oisd") -> "OISD Blocklist"
            low.contains("stevenblack") -> "StevenBlack Hosts"
            low.contains("pgl.yoyo.org") -> "Peter Lowe's Ad List"
            low.contains("easylist") -> "EasyList"
            else -> runCatching {
                Uri.parse(url).host?.removePrefix("www.") ?: "Custom List"
            }.getOrDefault("Custom List")
        }
    }

    private fun matchesHostSets(host: String): Boolean {
        var candidate = host
        while (true) {
            if (BUILTIN_HOSTS.contains(candidate) ||
                dynamicHosts.contains(candidate) ||
                customDomains.contains(candidate)
            ) {
                return true
            }
            val dot = candidate.indexOf('.')
            if (dot == -1 || dot == candidate.lastIndex) break
            candidate = candidate.substring(dot + 1)
        }
        return false
    }

    private fun matchesKeywordRules(fullUrlLower: String, pageHost: String): Boolean {
        val cleanPage = pageHost.lowercase().removePrefix("www.")
        if (cleanPage in SEARCH_ENGINE_HOSTS) return false
        for (kw in AD_URL_KEYWORDS) {
            if (fullUrlLower.contains(kw)) return true
        }
        for (kw in customKeywords) {
            if (fullUrlLower.contains(kw)) return true
        }
        return false
    }

    // Sub-resource blocking (scripts, images, iframes, XHR)
    fun shouldBlock(requestUri: Uri?, pageHost: String): Boolean {
        if (requestUri == null) return false
        val host = requestUri.host?.lowercase()?.removePrefix("www.") ?: return false
        if (host.isEmpty()) return false

        val fullUrlLower = requestUri.toString().lowercase()
        val cleanPageHost = pageHost.lowercase().removePrefix("www.")

        // Always block explicit user custom domains & betting/ad keywords even if self-hosted
        if (customDomains.contains(host)) return true
        if (matchesKeywordRules(fullUrlLower, cleanPageHost)) return true

        // Keep normal first-party assets intact
        if (cleanPageHost.isNotEmpty() && host == cleanPageHost) return false

        return matchesHostSets(host)
    }

    // Main-frame navigation & popup blocking (blocks 1xlite-3074.pro / pop-under redirects)
    fun shouldBlockNavigation(targetUri: Uri?, currentPageHost: String): Boolean {
        if (targetUri == null) return false
        val host = targetUri.host?.lowercase()?.removePrefix("www.") ?: return false
        if (host.isEmpty()) return false

        val cleanPage = currentPageHost.lowercase().removePrefix("www.")
        if (cleanPage in SEARCH_ENGINE_HOSTS && host == cleanPage) return false

        if (matchesHostSets(host)) return true

        val fullUrlLower = targetUri.toString().lowercase()
        if (matchesKeywordRules(fullUrlLower, cleanPage)) return true

        return false
    }

    fun shouldBlockUrlString(rawUrl: String, currentPageHost: String): Boolean {
        val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return false
        return shouldBlockNavigation(uri, currentPageHost)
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
