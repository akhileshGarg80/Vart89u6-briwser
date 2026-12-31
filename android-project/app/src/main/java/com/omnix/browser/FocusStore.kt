package com.omnix.browser

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

/**
 * Offline store for Study Focus Mode state, stats, and the 30 App-Store
 * web-app host mappings (used for full-screen mode, 0.25s bottom hold to
 * return to App Store, instant persistent login resume, and Focus blocking).
 */
object FocusStore {
    private const val PREFS = "omnix_focus_v1"
    private const val KEY_STATE = "focus_state_json"
    private const val KEY_STATS = "focus_stats_json"

    // Map of appId -> matching host suffixes (lowercase)
    val WEB_APP_HOSTS: Map<String, List<String>> = linkedMapOf(
        "wa_instagram" to listOf("instagram.com"),
        "wa_facebook" to listOf("facebook.com", "fb.com"),
        "wa_x" to listOf("x.com", "twitter.com"),
        "wa_whatsapp" to listOf("web.whatsapp.com", "whatsapp.com"),
        "wa_telegram" to listOf("web.telegram.org", "telegram.org"),
        "wa_snapchat" to listOf("web.snapchat.com", "snapchat.com"),
        "wa_threads" to listOf("threads.net", "threads.com"),
        "wa_reddit" to listOf("reddit.com"),
        "wa_linkedin" to listOf("linkedin.com"),
        "wa_pinterest" to listOf("pinterest.com"),
        "wa_gmail" to listOf("mail.google.com"),
        "wa_gdrive" to listOf("drive.google.com"),
        "wa_gdocs" to listOf("docs.google.com"),
        "wa_gkeep" to listOf("keep.google.com"),
        "wa_gmaps" to listOf("maps.google.com"),
        "wa_gcalendar" to listOf("calendar.google.com"),
        "wa_gtranslate" to listOf("translate.google.com"),
        "wa_spotify" to listOf("open.spotify.com"),
        "wa_jiocinema" to listOf("jiocinema.com"),
        "wa_netflix" to listOf("netflix.com"),
        "wa_amazon" to listOf("amazon.in", "amazon.com"),
        "wa_flipkart" to listOf("flipkart.com"),
        "wa_meesho" to listOf("meesho.com"),
        "wa_zomato" to listOf("zomato.com"),
        "wa_swiggy" to listOf("swiggy.com"),
        "wa_irctc" to listOf("irctc.co.in"),
        "wa_makemytrip" to listOf("makemytrip.com"),
        "wa_wikipedia" to listOf("wikipedia.org"),
        "wa_chatgpt" to listOf("chatgpt.com", "chat.openai.com"),
        "wa_canva" to listOf("canva.com")
    )

    val WEB_APP_LABELS: Map<String, String> = mapOf(
        "wa_instagram" to "Instagram",
        "wa_facebook" to "Facebook",
        "wa_x" to "X (Twitter)",
        "wa_whatsapp" to "WhatsApp",
        "wa_telegram" to "Telegram",
        "wa_snapchat" to "Snapchat",
        "wa_threads" to "Threads",
        "wa_reddit" to "Reddit",
        "wa_linkedin" to "LinkedIn",
        "wa_pinterest" to "Pinterest",
        "wa_gmail" to "Gmail",
        "wa_gdrive" to "Google Drive",
        "wa_gdocs" to "Google Docs",
        "wa_gkeep" to "Google Keep",
        "wa_gmaps" to "Google Maps",
        "wa_gcalendar" to "Calendar",
        "wa_gtranslate" to "Translate",
        "wa_spotify" to "Spotify",
        "wa_jiocinema" to "JioCinema",
        "wa_netflix" to "Netflix",
        "wa_amazon" to "Amazon",
        "wa_flipkart" to "Flipkart",
        "wa_meesho" to "Meesho",
        "wa_zomato" to "Zomato",
        "wa_swiggy" to "Swiggy",
        "wa_irctc" to "IRCTC Rail",
        "wa_makemytrip" to "MakeMyTrip",
        "wa_wikipedia" to "Wikipedia",
        "wa_chatgpt" to "ChatGPT",
        "wa_canva" to "Canva"
    )

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun extractHost(url: String?): String {
        val raw = url?.trim().orEmpty()
        if (raw.isEmpty()) return ""
        return try {
            (Uri.parse(raw).host ?: "").lowercase().removePrefix("www.")
        } catch (_: Exception) {
            ""
        }
    }

    fun findHubAppId(url: String?): String? {
        val host = extractHost(url)
        if (host.isEmpty()) return null
        for ((appId, domains) in WEB_APP_HOSTS) {
            if (domains.any { d ->
                    val clean = d.lowercase().removePrefix("www.")
                    host == clean || host.endsWith(".$clean")
                }) {
                return appId
            }
        }
        return null
    }

    fun isHubWebAppUrl(url: String?): Boolean = findHubAppId(url) != null

    fun isSameHubApp(urlA: String?, urlB: String?): Boolean {
        val a = findHubAppId(urlA) ?: return false
        val b = findHubAppId(urlB) ?: return false
        return a == b
    }

    fun getStateJson(context: Context): String =
        prefs(context).getString(KEY_STATE, "{}").orEmpty().ifBlank { "{}" }

    fun setStateJson(context: Context, json: String): Boolean {
        return try {
            JSONObject(json) // validate
            prefs(context).edit().putString(KEY_STATE, json).commit()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun getStatsJson(context: Context): String =
        prefs(context).getString(KEY_STATS, "{}").orEmpty().ifBlank { "{}" }

    fun setStatsJson(context: Context, json: String): Boolean {
        return try {
            JSONObject(json) // validate
            prefs(context).edit().putString(KEY_STATS, json).commit()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun getActiveState(context: Context): JSONObject? {
        return try {
            val obj = JSONObject(getStateJson(context))
            if (!obj.optBoolean("active", false)) return null
            val endAt = obj.optLong("endAtMs", 0L)
            if (endAt <= System.currentTimeMillis()) {
                // Auto-clear expired session cleanly
                obj.put("active", false)
                prefs(context).edit().putString(KEY_STATE, obj.toString()).apply()
                return null
            }
            obj
        } catch (_: Exception) {
            null
        }
    }

    fun getBlockedAppInfo(context: Context, url: String?): Pair<String, String>? {
        val active = getActiveState(context) ?: return null
        val appId = findHubAppId(url) ?: return null
        val arr = active.optJSONArray("lockedAppIds") ?: JSONArray()
        for (i in 0 until arr.length()) {
            if (arr.optString(i) == appId) {
                val label = WEB_APP_LABELS[appId] ?: appId.removePrefix("wa_")
                return appId to label
            }
        }
        return null
    }

    fun getLockedPackages(context: Context): Set<String> {
        val active = getActiveState(context) ?: return emptySet()
        val arr = active.optJSONArray("lockedPackages") ?: return emptySet()
        val out = mutableSetOf<String>()
        for (i in 0 until arr.length()) {
            val pkg = arr.optString(i).trim()
            if (pkg.isNotEmpty()) out.add(pkg)
        }
        return out
    }

    fun hasActivePhoneLocks(context: Context): Boolean = getLockedPackages(context).isNotEmpty()

    fun isPackageLockedNow(context: Context, packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        return getLockedPackages(context).contains(packageName)
    }

    fun isYtShortsHiddenNow(context: Context): Boolean {
        val active = getActiveState(context) ?: return false
        return active.optBoolean("hideYtShorts", true)
    }

    fun clearActiveSession(context: Context) {
        try {
            val obj = JSONObject(getStateJson(context))
            obj.put("active", false)
            obj.put("endAtMs", 0L)
            prefs(context).edit().putString(KEY_STATE, obj.toString()).commit()
        } catch (_: Exception) {}
    }

    /** Clean CSS injected into YouTube while Study Focus Mode is active to block Shorts & Home feed distractions. */
    const val YT_FOCUS_CSS_JS = """
        (function(){
          try {
            var id = 'omnix-focus-yt-style';
            if (document.getElementById(id)) return;
            var s = document.createElement('style');
            s.id = id;
            s.textContent =
              'ytm-pivot-bar-item-renderer:has(.pivot-shorts), a[href*="/shorts"], ytm-reel-shelf-renderer, ytd-reel-shelf-renderer, ytm-rich-section-renderer:has(ytm-reel-shelf-renderer), ytm-browse[page-subtype="home"] ytm-rich-grid-renderer, ytd-browse[page-subtype="home"] ytd-rich-grid-renderer, ytm-item-section-renderer:has(ytm-reel-shelf-renderer), .ytm-shorts-lockup-view-model-v2, ytm-shorts-lockup-view-model { display: none !important; }' +
              'ytm-browse[page-subtype="home"]::before { content: "Study Focus Mode ON · Use Search for study videos"; display: block; margin: 92px 20px 24px; padding: 22px 18px; border-radius: 18px; text-align: center; font: 700 15px/1.45 system-ui, sans-serif; color: #a7f3d0; background: linear-gradient(135deg, rgba(16,185,129,0.18), rgba(6,182,212,0.16)); border: 1px solid rgba(52,211,153,0.45); }';
            (document.head || document.documentElement).appendChild(s);
          } catch(e) {}
        })();
    """

    const val YT_FOCUS_REMOVE_JS = """
        (function(){
          try {
            var el = document.getElementById('omnix-focus-yt-style');
            if (el) el.remove();
          } catch(e) {}
        })();
    """
}
