package com.omnix.browser

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

data class TurboBuiltInApp(
    val id: String,
    val name: String,
    val shortName: String,
    val subtitle: String,
    val appUri: String,
    val iconRes: Int,
    val badgeText: String,
    val accentHex: String
)

data class MusicPage(
    val tracks: List<MusicTrack>,
    val continuationToken: String?,
    val nextQueryIndex: Int = 0,
    val hasMore: Boolean = true,
    val error: String? = null
)

object TurboAppCatalog {
    val allApps: List<TurboBuiltInApp> = listOf(
        TurboBuiltInApp(
            id = "app-youtube-music",
            name = "YouTube Music",
            shortName = "YT Music",
            subtitle = "Spotify-style ad-free music · Real YouTube search & feed",
            appUri = BrowserStore.APP_URI_YT_MUSIC,
            iconRes = R.drawable.ic_youtube_music,
            badgeText = "MUSIC",
            accentHex = "#FF0033"
        ),
        TurboBuiltInApp(
            id = "app-turbo-saver",
            name = "Turbo Saver",
            shortName = "Saver",
            subtitle = "YouTube, Instagram, X, TikTok, FB, Reddit, Music MP3 & 1000+ sites",
            appUri = BrowserStore.APP_URI_TURBO_SAVER,
            iconRes = R.drawable.ic_turbo_saver,
            badgeText = "SAVER",
            accentHex = "#0EA5E9"
        ),
        TurboBuiltInApp(
            id = "app-exam-studio",
            name = "Exam Studio",
            shortName = "Exam Studio",
            subtitle = "Govt exam Photo, Signature, KB/MB compressor & JPG/PNG/WEBP",
            appUri = BrowserStore.APP_URI_EXAM_STUDIO,
            iconRes = R.drawable.ic_exam_studio,
            badgeText = "GOVT EXAM",
            accentHex = "#10B981"
        ),
        TurboBuiltInApp(
            id = "app-insta-story",
            name = "InstaStory",
            shortName = "InstaStory",
            subtitle = "Drag & drop 9:16 story layouts · Exports 1080×1920 HD",
            appUri = BrowserStore.APP_URI_INSTA_STORY,
            iconRes = R.drawable.ic_instastory,
            badgeText = "STORY HD",
            accentHex = "#FF4D2A"
        ),
        TurboBuiltInApp(
            id = "app-p2p-chat",
            name = "P2P Chat",
            shortName = "P2P Chat",
            subtitle = "Private real-time peer-to-peer chat, voice & file sharing",
            appUri = BrowserStore.APP_URI_P2P_CHAT,
            iconRes = R.drawable.ic_p2p_chat,
            badgeText = "CHAT",
            accentHex = "#6366F1"
        ),
        TurboBuiltInApp(
            id = "app-lock-vault",
            name = "App Lock",
            shortName = "App Lock",
            subtitle = "Lock Instagram, WhatsApp, Gallery & any phone app with pattern",
            appUri = BrowserStore.APP_URI_APP_LOCK,
            iconRes = R.drawable.ic_app_lock,
            badgeText = "VAULT",
            accentHex = "#10B981"
        )
    )
}

object YouTubeMusicEngine {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newCachedThreadPool()
    // Bigger artwork cache so scrolling 100–1000+ songs stays silky smooth
    private val thumbCache = object : LruCache<String, Bitmap>(160) {}

    val feedMoods: List<Pair<String, String>> = listOf(
        "Trending" to "trending hindi english songs official audio",
        "Bollywood" to "latest bollywood romantic songs audio",
        "Lo-Fi" to "hindi lofi chill songs slow reverb",
        "Punjabi" to "latest punjabi hit songs audio",
        "English" to "top english pop hit songs official audio",
        "Phonk" to "best phonk music bass boosted",
        "Chill" to "chill vibe relaxing songs audio"
    )

    // Multi-query rotation per mood so infinite scrolling stays fresh across hundreds/thousands of unique songs
    private val moodSubQueries: Map<String, List<String>> = mapOf(
        "Trending" to listOf(
            "trending hindi english songs official audio",
            "top chart songs india 2025 audio",
            "viral instagram reels songs full audio",
            "new release hindi songs official audio",
            "most played songs youtube music india",
            "trending pop hip hop songs audio",
            "superhit new songs official music audio"
        ),
        "Bollywood" to listOf(
            "latest bollywood romantic songs audio",
            "arijit singh best hit songs audio",
            "evergreen bollywood love songs audio",
            "90s bollywood classic hit songs audio",
            "new hindi movie songs official audio",
            "atif aslam shreya ghoshal hit songs audio",
            "bollywood party dance songs audio",
            "sad bollywood heartbreak songs audio",
            "jubin nautiyal darshan raval songs audio"
        ),
        "Lo-Fi" to listOf(
            "hindi lofi chill songs slow reverb",
            "bollywood slowed and reverb songs",
            "indian lofi night drive aesthetic songs",
            "sad lofi hindi songs slow reverb",
            "punjabi lofi slowed reverb songs",
            "lofi hip hop study beats chill audio",
            "midnight rain hindi lofi songs",
            "acoustic lofi cover hindi songs",
            "arijit singh lofi slowed reverb"
        ),
        "Punjabi" to listOf(
            "latest punjabi hit songs audio",
            "diljit dosanjh ap dhillon karan aujla songs",
            "punjabi romantic songs official audio",
            "sidhu moose wala shubh hit songs audio",
            "new punjabi bhangra party songs audio",
            "old punjabi evergreen hit songs audio",
            "punjabi sad emotional songs audio",
            "punjabi chill drive songs audio",
            "harrdy sandhu b praak hit songs audio"
        ),
        "English" to listOf(
            "top english pop hit songs official audio",
            "billboard hot 100 songs audio",
            "best english romantic songs audio",
            "the weeknd dua lipa taylor swift songs",
            "electronic edm dance hit songs audio",
            "2010s nostalgic english pop songs audio",
            "english rap hip hop hit songs audio",
            "indie acoustic english songs audio",
            "night drive english synth pop songs"
        ),
        "Phonk" to listOf(
            "best phonk music bass boosted",
            "brazilian phonk viral audio",
            "drift phonk gym workout music",
            "aggressive phonk montage audio",
            "slowed phonk night drive music",
            "house phonk funk music audio",
            "sigma phonk trending beats audio"
        ),
        "Chill" to listOf(
            "chill vibe relaxing songs audio",
            "soft acoustic indie songs audio",
            "late night drive relaxing music audio",
            "indian indie chill songs audio",
            "ambient study relaxing music audio",
            "coffee shop acoustic songs audio",
            "rainy day peaceful songs hindi english",
            "sunset tropical chill house songs"
        )
    )

    private const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"

    private fun buildMusicQuery(rawQuery: String): String {
        val cleanQuery = rawQuery.trim()
        val lower = cleanQuery.lowercase()
        return if (
            lower.contains("song") ||
            lower.contains("music") ||
            lower.contains("audio") ||
            lower.contains("lofi") ||
            lower.contains("lo-fi") ||
            lower.contains("phonk") ||
            lower.contains("reverb") ||
            lower.contains("beats") ||
            lower.contains("remix")
        ) {
            cleanQuery
        } else {
            "$cleanQuery song audio"
        }
    }

    /**
     * Backwards-compatible single-page search helper.
     */
    fun searchTracks(
        rawQuery: String,
        limit: Int = 35,
        onResult: (List<MusicTrack>, String?) -> Unit
    ) {
        searchPage(rawQuery, continuationToken = null, limit = limit) { page ->
            onResult(page.tracks, page.error)
        }
    }

    /**
     * Paginated search: pass continuationToken = null for page 1,
     * and the returned MusicPage.continuationToken for page 2, 3, 4...
     */
    fun searchPage(
        rawQuery: String,
        continuationToken: String? = null,
        limit: Int = 40,
        onResult: (MusicPage) -> Unit
    ) {
        val cleanQuery = rawQuery.trim()
        if (cleanQuery.isEmpty()) {
            onResult(MusicPage(emptyList(), null, hasMore = false))
            return
        }
        executor.execute {
            try {
                val page = if (!continuationToken.isNullOrBlank()) {
                    fetchViaInnerTube(query = null, continuationToken = continuationToken, limit = limit)
                } else {
                    val musicQuery = buildMusicQuery(cleanQuery)
                    var first = fetchViaInnerTube(query = musicQuery, continuationToken = null, limit = limit)
                    if (first.tracks.isEmpty()) {
                        first = fetchViaResultsHtml(musicQuery, limit)
                    }
                    if (first.tracks.isEmpty() && musicQuery != cleanQuery) {
                        first = fetchViaInnerTube(query = cleanQuery, continuationToken = null, limit = limit)
                    }
                    if (first.tracks.isEmpty() && musicQuery != cleanQuery) {
                        first = fetchViaResultsHtml(cleanQuery, limit)
                    }
                    first
                }

                val hasMore = !page.continuationToken.isNullOrBlank()
                val err = if (page.tracks.isEmpty() && continuationToken.isNullOrBlank()) {
                    "No songs found"
                } else {
                    null
                }
                mainHandler.post {
                    onResult(
                        MusicPage(
                            tracks = page.tracks,
                            continuationToken = page.continuationToken,
                            nextQueryIndex = 0,
                            hasMore = hasMore,
                            error = err
                        )
                    )
                }
            } catch (_: Exception) {
                mainHandler.post {
                    onResult(
                        MusicPage(
                            tracks = emptyList(),
                            continuationToken = continuationToken,
                            hasMore = true,
                            error = "Check internet connection"
                        )
                    )
                }
            }
        }
    }

    /**
     * Backwards-compatible single-page feed helper.
     */
    fun loadFeed(
        moodLabel: String,
        limit: Int = 35,
        onResult: (List<MusicTrack>, String?) -> Unit
    ) {
        loadFeedPage(moodLabel, continuationToken = null, queryIndex = 0, limit = limit) { page ->
            onResult(page.tracks, page.error)
        }
    }

    fun feedQueryCount(moodLabel: String, extraSeedQueries: List<String> = emptyList()): Int =
        buildFeedQueryPool(moodLabel, extraSeedQueries).size

    private fun buildFeedQueryPool(moodLabel: String, extraSeedQueries: List<String>): List<String> {
        val base = moodSubQueries[moodLabel]
            ?: listOf(
                feedMoods.firstOrNull { it.first == moodLabel }?.second
                    ?: "trending music songs official audio"
            )
        if (extraSeedQueries.isEmpty() || moodLabel != "Trending") return base
        val merged = ArrayList<String>(base.size + extraSeedQueries.size)
        extraSeedQueries.take(4).forEach { seed ->
            val clean = seed.trim()
            if (clean.isNotEmpty()) {
                val musicSeed = buildMusicQuery(clean)
                if (merged.none { it.equals(musicSeed, ignoreCase = true) }) {
                    merged.add(musicSeed)
                }
            }
        }
        base.forEach { q ->
            if (merged.none { it.equals(q, ignoreCase = true) }) merged.add(q)
        }
        return merged
    }

    fun loadFeedPage(
        moodLabel: String,
        continuationToken: String? = null,
        queryIndex: Int = 0,
        limit: Int = 40,
        onResult: (MusicPage) -> Unit
    ) {
        loadFeedPage(
            moodLabel = moodLabel,
            continuationToken = continuationToken,
            queryIndex = queryIndex,
            limit = limit,
            extraSeedQueries = emptyList(),
            onResult = onResult
        )
    }

    /**
     * Infinite feed pagination:
     * 1) Follows YouTube InnerTube continuation tokens for deep scrolling inside the current mood query.
     * 2) Automatically rotates to the next curated sub-query (plus personalized YouTube search seeds)
     *    once a continuation ends, so users always get fresh unique songs on every session.
     */
    fun loadFeedPage(
        moodLabel: String,
        continuationToken: String?,
        queryIndex: Int,
        limit: Int,
        extraSeedQueries: List<String>,
        onResult: (MusicPage) -> Unit
    ) {
        val queries = buildFeedQueryPool(moodLabel, extraSeedQueries)
        val safeIdx = queryIndex.coerceAtLeast(0) % queries.size
        val activeQuery = queries[safeIdx]

        executor.execute {
            try {
                // Step 1: If we have a continuation token, fetch next page from YouTube directly
                if (!continuationToken.isNullOrBlank()) {
                    val contPage = fetchViaInnerTube(query = null, continuationToken = continuationToken, limit = limit)
                    if (contPage.tracks.isNotEmpty()) {
                        val nextToken = contPage.continuationToken
                        val nextIdx = if (!nextToken.isNullOrBlank()) safeIdx else (safeIdx + 1) % queries.size
                        mainHandler.post {
                            onResult(
                                MusicPage(
                                    tracks = contPage.tracks,
                                    continuationToken = nextToken,
                                    nextQueryIndex = nextIdx,
                                    hasMore = true,
                                    error = null
                                )
                            )
                        }
                        return@execute
                    }
                    // If continuation returned empty (token expired or ended), seamlessly advance to next sub-query
                    val rotatedIdx = (safeIdx + 1) % queries.size
                    val rotatedPage = fetchFreshFeedQuery(queries[rotatedIdx], limit)
                    val nextToken = rotatedPage.continuationToken
                    val nextIdx = if (!nextToken.isNullOrBlank()) rotatedIdx else (rotatedIdx + 1) % queries.size
                    mainHandler.post {
                        onResult(
                            MusicPage(
                                tracks = rotatedPage.tracks,
                                continuationToken = nextToken,
                                nextQueryIndex = nextIdx,
                                hasMore = true,
                                error = null
                            )
                        )
                    }
                    return@execute
                }

                // Step 2: Fresh query for this mood / rotated sub-query
                val freshPage = fetchFreshFeedQuery(activeQuery, limit)
                val nextToken = freshPage.continuationToken
                val nextIdx = if (!nextToken.isNullOrBlank()) safeIdx else (safeIdx + 1) % queries.size
                mainHandler.post {
                    onResult(
                        MusicPage(
                            tracks = freshPage.tracks,
                            continuationToken = nextToken,
                            nextQueryIndex = nextIdx,
                            hasMore = true,
                            error = if (freshPage.tracks.isEmpty()) "No songs found" else null
                        )
                    )
                }
            } catch (_: Exception) {
                mainHandler.post {
                    onResult(
                        MusicPage(
                            tracks = emptyList(),
                            continuationToken = null,
                            nextQueryIndex = (safeIdx + 1) % queries.size,
                            hasMore = true,
                            error = "Check internet connection"
                        )
                    )
                }
            }
        }
    }

    private fun fetchFreshFeedQuery(query: String, limit: Int): ExtractResult {
        var result = fetchViaInnerTube(query = query, continuationToken = null, limit = limit)
        if (result.tracks.isEmpty()) {
            result = fetchViaResultsHtml(query, limit)
        }
        return result
    }

    private data class ExtractResult(
        val tracks: List<MusicTrack>,
        val continuationToken: String?
    )

    private fun fetchViaInnerTube(
        query: String?,
        continuationToken: String?,
        limit: Int
    ): ExtractResult {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("https://www.youtube.com/youtubei/v1/search?prettyPrint=false")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 6500
                readTimeout = 8500
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("User-Agent", DESKTOP_UA)
                setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                setRequestProperty("Origin", "https://www.youtube.com")
                setRequestProperty("Referer", "https://www.youtube.com/")
            }

            val payload = JSONObject().apply {
                put(
                    "context",
                    JSONObject().put(
                        "client",
                        JSONObject()
                            .put("clientName", "WEB")
                            .put("clientVersion", "2.20241120.00.00")
                            .put("hl", "en")
                            .put("gl", "IN")
                    )
                )
                if (!continuationToken.isNullOrBlank()) {
                    put("continuation", continuationToken)
                } else {
                    put("query", query.orEmpty())
                    // Video filter only (skip channels/playlists so every row is directly playable music)
                    put("params", "EgIQAQ==")
                }
            }

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
                writer.flush()
            }

            val code = conn.responseCode
            if (code !in 200..299) return ExtractResult(emptyList(), null)
            val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            val json = JSONObject(body)
            extractTracksAndContinuation(json, limit)
        } catch (_: Exception) {
            ExtractResult(emptyList(), null)
        } finally {
            conn?.disconnect()
        }
    }

    private fun fetchViaResultsHtml(query: String, limit: Int): ExtractResult {
        var conn: HttpURLConnection? = null
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = URL("https://www.youtube.com/results?search_query=$encoded&sp=EgIQAQ%253D%253D")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 9000
                readTimeout = 12000
                setRequestProperty("User-Agent", DESKTOP_UA)
                setRequestProperty("Accept-Language", "en-US,en;q=0.9")
            }
            if (conn.responseCode !in 200..299) return ExtractResult(emptyList(), null)
            val html = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            val markers = listOf("var ytInitialData = ", "window[\"ytInitialData\"] = ")
            var jsonStr: String? = null
            for (marker in markers) {
                val start = html.indexOf(marker)
                if (start >= 0) {
                    val jsonStart = start + marker.length
                    val end = html.indexOf(";</script>", jsonStart)
                    if (end > jsonStart) {
                        jsonStr = html.substring(jsonStart, end)
                        break
                    }
                }
            }
            if (jsonStr.isNullOrBlank()) return ExtractResult(emptyList(), null)
            extractTracksAndContinuation(JSONObject(jsonStr), limit)
        } catch (_: Exception) {
            ExtractResult(emptyList(), null)
        } finally {
            conn?.disconnect()
        }
    }

    private fun extractTracksAndContinuation(root: JSONObject, limit: Int): ExtractResult {
        val out = mutableListOf<MusicTrack>()
        val seenIds = HashSet<String>()
        var continuationToken: String? = null

        fun extractTokenFromItem(itemObj: JSONObject?): String? {
            if (itemObj == null) return null
            val cmd = itemObj
                .optJSONObject("continuationEndpoint")
                ?.optJSONObject("continuationCommand")
            val token = cmd?.optString("token", "").orEmpty().trim()
            return token.takeIf { it.length > 10 }
        }

        fun walk(node: Any?) {
            if (node == null) return
            when (node) {
                is JSONObject -> {
                    if (out.size < limit && node.has("videoRenderer")) {
                        parseVideoRenderer(node.optJSONObject("videoRenderer"))?.let { track ->
                            if (seenIds.add(track.videoId)) {
                                out.add(track)
                            }
                        }
                    }
                    if (node.has("continuationItemRenderer")) {
                        extractTokenFromItem(node.optJSONObject("continuationItemRenderer"))?.let { tok ->
                            continuationToken = tok
                        }
                    }
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        if (key != "videoRenderer" && key != "continuationItemRenderer") {
                            walk(node.opt(key))
                        }
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        walk(node.opt(i))
                    }
                }
            }
        }

        walk(root)
        return ExtractResult(out, continuationToken)
    }

    private fun parseVideoRenderer(vr: JSONObject?): MusicTrack? {
        if (vr == null) return null
        val videoId = vr.optString("videoId", "").trim()
        if (videoId.length < 6) return null

        val title = readTextObject(vr.optJSONObject("title")).trim()
        if (title.isBlank()) return null

        val artist = readTextObject(vr.optJSONObject("ownerText"))
            .ifBlank { readTextObject(vr.optJSONObject("longBylineText")) }
            .ifBlank { "YouTube Music" }
            .replace(Regex("\\s*-\\s*Topic$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*VEVO$", RegexOption.IGNORE_CASE), "")
            .trim()

        val duration = vr.optJSONObject("lengthText")?.optString("simpleText", "").orEmpty().trim()
        // Filter out live streams (no duration) and ultra-long multi-hour compilations (>25 min)
        if (duration.isBlank()) return null
        val seconds = parseDurationSeconds(duration)
        if (seconds in 1..15 || seconds > 90 * 60) return null

        val thumbs = vr.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        var thumbUrl = ""
        if (thumbs != null && thumbs.length() > 0) {
            thumbUrl = thumbs.optJSONObject(thumbs.length() - 1)?.optString("url", "").orEmpty()
        }
        if (thumbUrl.isBlank()) {
            thumbUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
        }

        return MusicTrack(
            videoId = videoId,
            title = title,
            artist = artist,
            duration = duration,
            thumbnailUrl = thumbUrl
        )
    }

    private fun readTextObject(obj: JSONObject?): String {
        if (obj == null) return ""
        val simple = obj.optString("simpleText", "")
        if (simple.isNotBlank()) return simple
        val runs = obj.optJSONArray("runs") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            sb.append(runs.optJSONObject(i)?.optString("text", "").orEmpty())
        }
        return sb.toString()
    }

    fun parseDurationSeconds(duration: String): Int {
        val parts = duration.trim().split(":").mapNotNull { it.toIntOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> 0
        }
    }

    fun formatTime(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        val mins = safe / 60
        val secs = safe % 60
        return String.format("%d:%02d", mins, secs)
    }

    fun loadThumbnail(url: String, imageView: ImageView, fallbackRes: Int = R.drawable.ic_youtube_music) {
        imageView.tag = url
        if (url.isBlank()) {
            imageView.setImageResource(fallbackRes)
            return
        }
        val cached = thumbCache.get(url)
        if (cached != null && !cached.isRecycled) {
            imageView.setImageBitmap(cached)
            return
        }
        imageView.setImageResource(fallbackRes)
        executor.execute {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 6000
                    readTimeout = 7000
                    setRequestProperty("User-Agent", DESKTOP_UA)
                }
                if (conn.responseCode in 200..299) {
                    val bmp = conn.inputStream.use { BitmapFactory.decodeStream(it) }
                    if (bmp != null) {
                        thumbCache.put(url, bmp)
                        mainHandler.post {
                            if (imageView.tag == url) {
                                imageView.setImageBitmap(bmp)
                            }
                        }
                    }
                }
            } catch (_: Exception) {
            } finally {
                conn?.disconnect()
            }
        }
    }
}
