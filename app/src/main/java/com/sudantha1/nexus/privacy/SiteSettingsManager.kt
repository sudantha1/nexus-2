package com.sudantha1.nexus.privacy

import android.content.Context
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

data class SiteRule(
    val adBlockEnabled: Boolean? = null,
    val javascriptEnabled: Boolean = true,
    val desktopMode: Boolean = false
)

class SiteSettingsManager(context: Context) {

    private val prefs = context.getSharedPreferences("nexus_site_settings", Context.MODE_PRIVATE)
    private val rules = ConcurrentHashMap<String, SiteRule>()

    @Volatile
    var globalAdBlockEnabled: Boolean = true
        private set

    @Volatile
    var httpsOnlyEnabled: Boolean = true
        private set

    @Volatile
    var popupBlockEnabled: Boolean = true
        private set

    @Volatile
    var askBeforeRedirectEnabled: Boolean = true
        private set

    companion object {
        private const val KEY_GLOBAL_ADBLOCK = "global_adblock"
        private const val KEY_HTTPS_ONLY = "https_only"
        private const val KEY_POPUP_BLOCK = "popup_block"
        private const val KEY_ASK_REDIRECT = "ask_before_redirect"
        private const val KEY_SITE_RULES = "site_rules_json"
    }

    init {
        globalAdBlockEnabled = prefs.getBoolean(KEY_GLOBAL_ADBLOCK, true)
        httpsOnlyEnabled = prefs.getBoolean(KEY_HTTPS_ONLY, true)
        popupBlockEnabled = prefs.getBoolean(KEY_POPUP_BLOCK, true)
        askBeforeRedirectEnabled = prefs.getBoolean(KEY_ASK_REDIRECT, true)
        loadRulesFromPrefs()
    }

    private fun normalizeHost(host: String): String {
        return host.trim().lowercase().removePrefix("www.")
    }

    private fun loadRulesFromPrefs() {
        val raw = prefs.getString(KEY_SITE_RULES, null) ?: return
        runCatching {
            val root = JSONObject(raw)
            val keys = root.keys()
            while (keys.hasNext()) {
                val host = keys.next()
                val obj = root.optJSONObject(host) ?: continue
                val adBlock = if (obj.has("ad") && !obj.isNull("ad")) obj.optBoolean("ad") else null
                val js = obj.optBoolean("js", true)
                val desktop = obj.optBoolean("dt", false)
                rules[host] = SiteRule(
                    adBlockEnabled = adBlock,
                    javascriptEnabled = js,
                    desktopMode = desktop
                )
            }
        }
    }

    private fun persistRulesAsync() {
        val root = JSONObject()
        rules.forEach { (host, rule) ->
            if (rule.adBlockEnabled == null && rule.javascriptEnabled && !rule.desktopMode) {
                return@forEach
            }
            root.put(
                host,
                JSONObject().apply {
                    if (rule.adBlockEnabled != null) put("ad", rule.adBlockEnabled)
                    put("js", rule.javascriptEnabled)
                    put("dt", rule.desktopMode)
                }
            )
        }
        prefs.edit().putString(KEY_SITE_RULES, root.toString()).apply()
    }

    fun setGlobalAdBlock(enabled: Boolean) {
        globalAdBlockEnabled = enabled
        prefs.edit().putBoolean(KEY_GLOBAL_ADBLOCK, enabled).apply()
    }

    fun setHttpsOnly(enabled: Boolean) {
        httpsOnlyEnabled = enabled
        prefs.edit().putBoolean(KEY_HTTPS_ONLY, enabled).apply()
    }

    fun setPopupBlock(enabled: Boolean) {
        popupBlockEnabled = enabled
        prefs.edit().putBoolean(KEY_POPUP_BLOCK, enabled).apply()
    }

    fun setAskBeforeRedirect(enabled: Boolean) {
        askBeforeRedirectEnabled = enabled
        prefs.edit().putBoolean(KEY_ASK_REDIRECT, enabled).apply()
    }

    fun isAdBlockEnabledFor(host: String): Boolean {
        if (!globalAdBlockEnabled) return false
        val key = normalizeHost(host)
        if (key.isEmpty()) return true
        return rules[key]?.adBlockEnabled ?: true
    }

    fun setSiteAdBlock(host: String, enabled: Boolean) {
        val key = normalizeHost(host)
        if (key.isEmpty()) return
        val current = rules[key] ?: SiteRule()
        rules[key] = current.copy(adBlockEnabled = enabled)
        persistRulesAsync()
    }

    fun isJavaScriptEnabledFor(host: String): Boolean {
        val key = normalizeHost(host)
        if (key.isEmpty()) return true
        return rules[key]?.javascriptEnabled ?: true
    }

    fun setSiteJavaScript(host: String, enabled: Boolean) {
        val key = normalizeHost(host)
        if (key.isEmpty()) return
        val current = rules[key] ?: SiteRule()
        rules[key] = current.copy(javascriptEnabled = enabled)
        persistRulesAsync()
    }

    fun isDesktopModeFor(host: String): Boolean {
        val key = normalizeHost(host)
        if (key.isEmpty()) return false
        return rules[key]?.desktopMode ?: false
    }

    fun setSiteDesktopMode(host: String, enabled: Boolean) {
        val key = normalizeHost(host)
        if (key.isEmpty()) return
        val current = rules[key] ?: SiteRule()
        rules[key] = current.copy(desktopMode = enabled)
        persistRulesAsync()
    }
}
