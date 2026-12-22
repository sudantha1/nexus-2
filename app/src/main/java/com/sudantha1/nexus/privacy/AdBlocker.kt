package com.sudantha1.nexus.privacy

import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream

object AdBlocker {

    private val EMPTY_BYTES = ByteArray(0)

    // Curated high-impact ad, tracker, analytics & cryptominer domains (O(1) lookup)
    private val BLOCKED_HOSTS = hashSetOf(
        // Major Ad Networks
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

        // Pop-under / Malware / Push Spam Networks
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

        // Browser Cryptominers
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

    fun shouldBlock(requestUri: Uri?, pageHost: String): Boolean {
        val host = requestUri?.host?.lowercase()?.removePrefix("www.") ?: return false
        if (host.isEmpty()) return false

        val cleanPageHost = pageHost.lowercase().removePrefix("www.")
        // Never break first-party same-host assets
        if (cleanPageHost.isNotEmpty() && host == cleanPageHost) return false

        var candidate = host
        while (true) {
            if (BLOCKED_HOSTS.contains(candidate)) return true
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
