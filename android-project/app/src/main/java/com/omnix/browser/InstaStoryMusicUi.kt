package com.omnix.browser

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.Window
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Instagram-style Story Music UI:
 * 1) 3-tab bottom sheet picker: Local (MediaStore direct scan) | YT Music | Free (Apple iTunes 30s previews)
 *    - Tap right Play/Pause button to preview inside the sheet
 *    - Tap anywhere else on a song row to select & jump straight into the trimmer
 *    - Mini bottom Now Playing bar with Play/Pause + Use (→) button
 * 2) Fullscreen Instagram-style interactive Waveform Trimmer:
 *    - Drag scrollable waveform left/right to select exact song snippet
 *    - Cycle duration circle (15s / 30s / 60s / 90s / Full)
 *    - Live playback cursor & seamless loop inside selected window
 *    - Top bar Cancel | Delete (Trash) | Title | Done
 */
object InstaStoryMusicUi {

    data class StorySongItem(
        val id: String,
        val source: String, // "local" | "yt" | "itunes"
        val title: String,
        val artist: String,
        val durationMs: Int,
        val thumbUrl: String = "",
        val localUri: Uri? = null,
        val streamUrl: String = "",
        val ytVideoId: String = ""
    ) {
        fun formattedDuration(): String = formatMs(durationMs.toLong())
    }

    private data class CachedMusicPage(
        val items: List<StorySongItem>,
        val continuationToken: String?,
        val nextQueryIndex: Int,
        val hasMore: Boolean,
        val cachedAtMs: Long = System.currentTimeMillis()
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val ytStreamUrlCache = ConcurrentHashMap<String, String>()
    private val ytFeedCache = ConcurrentHashMap<String, CachedMusicPage>()
    private val ytSearchCache = ConcurrentHashMap<String, CachedMusicPage>()
    private val itunesSearchCache = ConcurrentHashMap<String, List<StorySongItem>>()
    private val preResolveExecutor = Executors.newFixedThreadPool(3)
    private val preResolveInFlight = ConcurrentHashMap.newKeySet<String>()
    private const val PAGE_CACHE_TTL_MS = 10 * 60_000L
    private var activePickerRefreshLocal: (() -> Unit)? = null

    private fun preResolveTopYtStreams(items: List<StorySongItem>, limit: Int = 6) {
        items.asSequence()
            .filter { it.source == "yt" && it.ytVideoId.isNotBlank() }
            .filter { !ytStreamUrlCache.containsKey(it.ytVideoId) }
            .take(limit)
            .forEach { song ->
                val vid = song.ytVideoId
                if (preResolveInFlight.add(vid)) {
                    preResolveExecutor.execute {
                        try {
                            val (directUrl, _) = resolveYouTubeAudioFastInnerTube(vid)
                            if (!directUrl.isNullOrBlank()) {
                                ytStreamUrlCache[vid] = directUrl
                            }
                        } catch (_: Exception) {
                        } finally {
                            preResolveInFlight.remove(vid)
                        }
                    }
                }
            }
    }

    private fun mapYtTracksToStoryItems(tracks: List<MusicTrack>): List<StorySongItem> {
        return tracks.map { t ->
            StorySongItem(
                id = "yt_${t.videoId}",
                source = "yt",
                title = t.title,
                artist = t.artist,
                durationMs = parseDurationMs(t.duration),
                thumbUrl = t.thumbnailUrl,
                ytVideoId = t.videoId
            )
        }
    }

    fun notifyAudioPermissionResult(granted: Boolean) {
        if (granted) {
            mainHandler.post { activePickerRefreshLocal?.invoke() }
        }
    }

    fun hasAudioPermission(context: Context): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestAudioPermission(activity: Activity) {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        ActivityCompat.requestPermissions(activity, arrayOf(perm), MainActivity.REQUEST_READ_AUDIO)
    }

    private fun dp(context: Context, v: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics
    ).toInt()

    fun formatMs(ms: Long): String {
        val totalSec = max(0L, ms / 1000L)
        val m = totalSec / 60L
        val s = totalSec % 60L
        return "$m:${s.toString().padStart(2, '0')}"
    }

    // -------------------------------------------------------------------------
    // 1. Instagram-Style 3-Tab Bottom Sheet Music Picker
    // -------------------------------------------------------------------------

    fun isYtUpdateRequiredError(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        val msg = raw.lowercase()
        val signals = listOf(
            "403", "forbidden", "nsig", "signature", "player response",
            "unable to extract", "update", "outdated", "http error 400",
            "requested format", "format is not available", "sabr", "cipher",
            "video unavailable", "precondition check failed"
        )
        return signals.any { msg.contains(it) }
    }

    fun showYtUpdateDialog(activity: Activity, onUpdated: () -> Unit) {
        if (activity.isFinishing || activity.isDestroyed) return
        AlertDialog.Builder(activity)
            .setTitle("YT Engine Update Needed")
            .setMessage("YouTube ne player update manga hai. Neeche Update button dabao — app ke andar hi update hoke song turant chal jayega.")
            .setPositiveButton("Update") { _, _ ->
                Toast.makeText(activity, "Updating YT engine… please wait", Toast.LENGTH_LONG).show()
                TurboSaverEngine.updateYtDlpEngine(activity) { success, msg ->
                    if (activity.isFinishing || activity.isDestroyed) return@updateYtDlpEngine
                    Toast.makeText(activity, msg, Toast.LENGTH_LONG).show()
                    if (success) {
                        ytStreamUrlCache.clear()
                        onUpdated()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    fun openPickerSheet(
        activity: Activity,
        initialTab: String = "local",
        onPauseBackgroundAudio: () -> Unit = {},
        onSelectSong: (StorySongItem) -> Unit,
        onBrowseFileFallback: () -> Unit
    ) {
        // Stop any background music immediately so preview audio never clashes
        onPauseBackgroundAudio()
        val dialog = Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.window?.let { win ->
            win.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            win.setGravity(Gravity.FILL)
            win.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
            WindowCompat.setDecorFitsSystemWindows(win, false)
            // ADJUST_NOTHING prevents Android OEMs from panning the whole Dialog upward and hiding the search bar
            win.setSoftInputMode(
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING or
                    WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
            )
        }

        var previewPlayer: MediaPlayer? = null
        var previewWebView: WebView? = null
        var isWebPreviewActive = false
        var previewSongId: String? = null
        var previewSong: StorySongItem? = null
        var previewLoadingId: String? = null
        var isPreviewPlaying = false
        var activeTab = initialTab
        var allLocalSongs: List<StorySongItem> = emptyList()
        var currentDisplayedTracks: List<StorySongItem> = emptyList()
        var ytContinuation: String? = null
        var ytQueryIndex = 0
        var ytHasMore = true
        var ytIsLoadingMore = false
        var ytActiveQuery = ""
        val ytSeenIds = LinkedHashSet<String>()
        var ytRequestGen = 0
        var itunesOffset = 0
        var itunesHasMore = true
        var itunesIsLoadingMore = false
        var itunesActiveQuery = "trending hindi songs"
        val itunesSeenIds = LinkedHashSet<String>()
        var itunesRequestGen = 0
        var loadMoreFooter: TextView? = null

        fun releasePreview() {
            try {
                previewPlayer?.stop()
            } catch (_: Exception) {
            }
            try {
                previewPlayer?.release()
            } catch (_: Exception) {
            }
            previewPlayer = null
            previewWebView?.let { wv ->
                try {
                    wv.stopLoading()
                    wv.loadUrl("about:blank")
                    (wv.parent as? ViewGroup)?.removeView(wv)
                    wv.destroy()
                } catch (_: Exception) {
                }
            }
            previewWebView = null
            isWebPreviewActive = false
            previewSongId = null
            previewLoadingId = null
            isPreviewPlaying = false
        }

        val backdrop = FrameLayout(activity).apply {
            setBackgroundColor(Color.parseColor("#99000000"))
            setOnClickListener { dialog.dismiss() }
        }

        val sheetHeight = (activity.resources.displayMetrics.heightPixels * 0.78f).toInt()
        val sheet = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            isFocusable = true
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadii = floatArrayOf(
                    dp(activity, 26).toFloat(), dp(activity, 26).toFloat(),
                    dp(activity, 26).toFloat(), dp(activity, 26).toFloat(),
                    0f, 0f, 0f, 0f
                )
                setColor(Color.parseColor("#14171F"))
            }
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                sheetHeight,
                Gravity.BOTTOM
            )
        }

        // Drag handle
        val handleWrap = FrameLayout(activity).apply {
            setPadding(0, dp(activity, 10), 0, dp(activity, 8))
        }
        handleWrap.addView(View(activity).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(activity, 999).toFloat()
                setColor(Color.parseColor("#55FFFFFF"))
            }
            layoutParams = FrameLayout.LayoutParams(dp(activity, 42), dp(activity, 4), Gravity.CENTER)
        })
        sheet.addView(handleWrap)

        // Search Bar
        val searchRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(activity, 14), dp(activity, 2), dp(activity, 14), dp(activity, 10))
        }
        val searchBox = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(activity, 12), 0, dp(activity, 10), 0)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(activity, 14).toFloat()
                setColor(Color.parseColor("#232732"))
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(activity, 42), 1f)
        }
        searchBox.addView(TextView(activity).apply {
            text = "⌕"
            setTextColor(Color.parseColor("#9CA3AF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            setPadding(0, 0, dp(activity, 8), 0)
        })
        val searchInput = EditText(activity).apply {
            hint = "Search songs…"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#8A90A0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            background = null
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val clearSearchBtn = TextView(activity).apply {
            text = "×"
            setTextColor(Color.parseColor("#9CA3AF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setPadding(dp(activity, 6), 0, dp(activity, 2), 0)
            visibility = View.GONE
        }
        searchBox.addView(searchInput)
        searchBox.addView(clearSearchBtn)
        searchRow.addView(searchBox)
        sheet.addView(searchRow)

        // 3 Pill Tabs: Local | YT Music | Free
        val tabBar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(activity, 14), 0, dp(activity, 14), dp(activity, 10))
        }
        val tabViews = mutableMapOf<String, TextView>()
        val tabDefs = listOf(
            "local" to "Local",
            "yt" to "YT Music",
            "itunes" to "Free"
        )
        tabDefs.forEach { (key, label) ->
            val tv = TextView(activity).apply {
                text = label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTypeface(typeface, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(dp(activity, 16), dp(activity, 8), dp(activity, 16), dp(activity, 8))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(activity, 8) }
            }
            tabViews[key] = tv
            tabBar.addView(tv)
        }
        val sourceHintTv = TextView(activity).apply {
            text = ""
            setTextColor(Color.parseColor("#71717A"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        tabBar.addView(sourceHintTv)
        sheet.addView(tabBar)

        // Status Line
        val statusTv = TextView(activity).apply {
            text = ""
            setTextColor(Color.parseColor("#9CA3AF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(dp(activity, 16), 0, dp(activity, 16), dp(activity, 8))
            visibility = View.GONE
        }
        sheet.addView(statusTv)

        // Song List
        val listContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(activity, 10), 0, dp(activity, 10), dp(activity, 80))
        }
        val scroll = ScrollView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
            addView(listContainer)
        }
        sheet.addView(scroll)

        // Mini Now-Playing Bar (pinned at bottom of sheet, like Instagram!)
        val miniBar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(activity, 18).toFloat()
                setColor(Color.parseColor("#1D212C"))
                setStroke(dp(activity, 1), Color.parseColor("#2AFFFFFF"))
            }
            elevation = dp(activity, 10).toFloat()
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            ).apply {
                leftMargin = dp(activity, 12)
                rightMargin = dp(activity, 12)
                bottomMargin = dp(activity, 14)
            }
        }
        val miniThumb = ImageView(activity).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(activity, 8).toFloat()
                setColor(Color.parseColor("#2B3040"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(activity, 40), dp(activity, 40)).apply {
                marginEnd = dp(activity, 10)
            }
        }
        val miniInfo = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val miniTitle = TextView(activity).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val miniArtist = TextView(activity).apply {
            setTextColor(Color.parseColor("#A1A1AA"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        miniInfo.addView(miniTitle)
        miniInfo.addView(miniArtist)
        val miniPlayBtn = TextView(activity).apply {
            text = "❚❚"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(activity, 36), dp(activity, 36)).apply {
                marginEnd = dp(activity, 6)
            }
        }
        val miniUseBtn = TextView(activity).apply {
            text = "→"
            setTextColor(Color.parseColor("#111318"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.WHITE)
            }
            layoutParams = LinearLayout.LayoutParams(dp(activity, 36), dp(activity, 36))
        }
        miniBar.addView(miniThumb)
        miniBar.addView(miniInfo)
        miniBar.addView(miniPlayBtn)
        miniBar.addView(miniUseBtn)

        val sheetFrame = FrameLayout(activity).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                sheetHeight,
                Gravity.BOTTOM
            )
        }
        sheet.layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        )
        sheetFrame.addView(sheet)
        sheetFrame.addView(miniBar)
        backdrop.addView(sheetFrame)
        dialog.setContentView(backdrop)

        // Lock Search bar + Tabs strictly between status bar & keyboard across ALL Android OEMs
        var lastImeInsetBottom = 0
        var lastSysTop = 0
        var lastSysBottom = 0
        val activityRoot = activity.window.decorView

        fun applySheetBounds() {
            val rect = Rect()
            activityRoot.getWindowVisibleDisplayFrame(rect)
            val screenH = activity.resources.displayMetrics.heightPixels
            val globalImeBottom = (screenH - rect.bottom).coerceAtLeast(0)
            val effectiveImeBottom = max(lastImeInsetBottom, globalImeBottom)
            val safeTop = max(lastSysTop, rect.top)
            val imeOpen = effectiveImeBottom > dp(activity, 90)
            backdrop.setPadding(0, safeTop + dp(activity, 4), 0, max(effectiveImeBottom, lastSysBottom))
            val sfLp = sheetFrame.layoutParams as FrameLayout.LayoutParams
            val availH = (screenH - safeTop - max(effectiveImeBottom, lastSysBottom) - dp(activity, 4)).coerceAtLeast(dp(activity, 240))
            val targetH = if (imeOpen) availH else min(sheetHeight, availH)
            if (sfLp.height != targetH) {
                sfLp.height = targetH
                sheetFrame.layoutParams = sfLp
            }
            val mbLp = miniBar.layoutParams as FrameLayout.LayoutParams
            val targetBottom = if (imeOpen) dp(activity, 8) else dp(activity, 14)
            if (mbLp.bottomMargin != targetBottom) {
                mbLp.bottomMargin = targetBottom
                miniBar.layoutParams = mbLp
            }
            handleWrap.setPadding(0, dp(activity, if (imeOpen) 6 else 10), 0, dp(activity, if (imeOpen) 4 else 8))
        }

        ViewCompat.setOnApplyWindowInsetsListener(backdrop) { _, insets ->
            val imeInsets = insets.getInsets(WindowInsetsCompat.Type.ime())
            val sysInsets = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            lastImeInsetBottom = imeInsets.bottom
            lastSysTop = sysInsets.top
            lastSysBottom = sysInsets.bottom
            applySheetBounds()
            insets
        }
        val globalLayoutListener = ViewTreeObserver.OnGlobalLayoutListener {
            if (dialog.isShowing) applySheetBounds()
        }
        activityRoot.viewTreeObserver.addOnGlobalLayoutListener(globalLayoutListener)
        ViewCompat.requestApplyInsets(backdrop)
        backdrop.post { applySheetBounds() }

        lateinit var renderSongList: (List<StorySongItem>) -> Unit

        fun updateMiniBar() {
            val s = previewSong
            if (s == null) {
                miniBar.visibility = View.GONE
                return
            }
            miniBar.visibility = View.VISIBLE
            miniTitle.text = s.title
            miniArtist.text = s.artist
            miniPlayBtn.text = if (previewLoadingId == s.id) "…" else if (isPreviewPlaying) "❚❚" else "▶"
            if (s.thumbUrl.isNotBlank()) {
                YouTubeMusicEngine.loadThumbnail(s.thumbUrl, miniThumb, R.drawable.ic_youtube_music)
            } else {
                miniThumb.setImageResource(R.drawable.ic_youtube_music)
            }
        }

        fun updateTabStyling() {
            tabViews.forEach { (key, tv) ->
                val active = key == activeTab
                tv.setTextColor(if (active) Color.parseColor("#111318") else Color.parseColor("#E4E4E7"))
                tv.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(activity, 999).toFloat()
                    setColor(if (active) Color.WHITE else Color.parseColor("#232732"))
                }
            }
            sourceHintTv.text = when (activeTab) {
                "local" -> "Phone Music"
                "yt" -> "YouTube Music"
                else -> "Apple 30s Free"
            }
        }

        lateinit var webPreviewFn: (StorySongItem) -> Unit

        fun startStreamPlayback(song: StorySongItem, uriOrUrl: String, isLocal: Boolean) {
            onPauseBackgroundAudio()
            releasePreview()
            previewSong = song
            previewSongId = song.id
            previewLoadingId = song.id
            updateMiniBar()
            renderSongList(currentDisplayedTracks)
            try {
                previewPlayer = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    if (isLocal && song.localUri != null) {
                        setDataSource(activity, song.localUri)
                    } else {
                        setDataSource(uriOrUrl)
                    }
                    setOnPreparedListener { mp ->
                        if (previewSongId != song.id) {
                            try { mp.release() } catch (_: Exception) {}
                            return@setOnPreparedListener
                        }
                        previewLoadingId = null
                        isPreviewPlaying = true
                        mp.start()
                        updateMiniBar()
                        renderSongList(currentDisplayedTracks)
                    }
                    setOnCompletionListener {
                        if (previewSongId == song.id) {
                            isPreviewPlaying = false
                            updateMiniBar()
                            renderSongList(currentDisplayedTracks)
                        }
                    }
                    setOnErrorListener { _, _, _ ->
                        if (previewSongId == song.id) {
                            if (song.source == "yt" && song.ytVideoId.isNotBlank()) {
                                ytStreamUrlCache.remove(song.ytVideoId)
                                webPreviewFn(song)
                            } else {
                                previewLoadingId = null
                                isPreviewPlaying = false
                                updateMiniBar()
                                renderSongList(currentDisplayedTracks)
                                Toast.makeText(activity, "Preview unavailable", Toast.LENGTH_SHORT).show()
                            }
                        }
                        true
                    }
                    prepareAsync()
                }
            } catch (_: Exception) {
                if (song.source == "yt" && song.ytVideoId.isNotBlank()) {
                    ytStreamUrlCache.remove(song.ytVideoId)
                    webPreviewFn(song)
                } else {
                    previewLoadingId = null
                    isPreviewPlaying = false
                    updateMiniBar()
                    renderSongList(currentDisplayedTracks)
                }
            }
        }

        fun startWebStreamPreview(song: StorySongItem) {
            onPauseBackgroundAudio()
            releasePreview()
            previewSong = song
            previewSongId = song.id
            previewLoadingId = song.id
            isWebPreviewActive = true
            updateMiniBar()
            renderSongList(currentDisplayedTracks)
            try {
                val wv = WebView(activity).apply {
                    alpha = 0f
                    isClickable = false
                    isFocusable = false
                    layoutParams = FrameLayout.LayoutParams(1, 1, Gravity.BOTTOM or Gravity.START)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.cacheMode = WebSettings.LOAD_DEFAULT
                    settings.userAgentString = "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                    addJavascriptInterface(object {
                        @JavascriptInterface
                        fun onState(state: String) {
                            mainHandler.post {
                                if (!dialog.isShowing || previewSongId != song.id) return@post
                                when (state) {
                                    "playing" -> {
                                        previewLoadingId = null
                                        isPreviewPlaying = true
                                    }
                                    "paused" -> {
                                        previewLoadingId = null
                                        isPreviewPlaying = false
                                    }
                                }
                                updateMiniBar()
                                renderSongList(currentDisplayedTracks)
                            }
                        }
                    }, "StoryPreviewBridge")
                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                            if (request != null && AdBlockEngine.shouldBlock(request)) {
                                return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                            }
                            return null
                        }
                        override fun onPageFinished(view: WebView?, url: String?) {
                            val js = """
                                (function(){
                                  function kick(){
                                    var v = document.querySelector('video');
                                    if (!v) return false;
                                    v.muted = false;
                                    v.volume = 1;
                                    if (!v.__tbHooked){
                                      v.__tbHooked = true;
                                      v.addEventListener('playing', function(){ try{StoryPreviewBridge.onState('playing');}catch(e){} });
                                      v.addEventListener('pause', function(){ try{StoryPreviewBridge.onState('paused');}catch(e){} });
                                    }
                                    var p = v.play();
                                    if (p && p.then) { p.then(function(){ try{StoryPreviewBridge.onState('playing');}catch(e){} }).catch(function(){}); }
                                    return true;
                                  }
                                  var n = 0;
                                  var t = setInterval(function(){
                                    n++;
                                    var skip = document.querySelector('.ytp-ad-skip-button, .ytp-skip-ad-button');
                                    if (skip) skip.click();
                                    var unmute = document.querySelector('.ytp-unmute');
                                    if (unmute) unmute.click();
                                    if (kick() && n > 10) clearInterval(t);
                                    if (n > 24) clearInterval(t);
                                  }, 450);
                                })();
                            """.trimIndent()
                            view?.evaluateJavascript(js, null)
                        }
                    }
                    loadUrl("https://m.youtube.com/watch?v=${song.ytVideoId}&autoplay=1")
                }
                previewWebView = wv
                backdrop.addView(wv)
                // Safety clear spinner after 10s if network is dead
                mainHandler.postDelayed({
                    if (dialog.isShowing && previewSongId == song.id && previewLoadingId == song.id) {
                        previewLoadingId = null
                        updateMiniBar()
                        renderSongList(currentDisplayedTracks)
                    }
                }, 10_000L)
            } catch (_: Exception) {
                previewLoadingId = null
                isPreviewPlaying = false
                isWebPreviewActive = false
                updateMiniBar()
                renderSongList(currentDisplayedTracks)
            }
        }

        webPreviewFn = { s -> startWebStreamPreview(s) }

        fun togglePreview(song: StorySongItem) {
            // Pause / Resume currently active song (MediaPlayer OR WebView streamer)
            if (previewSongId == song.id && previewLoadingId == null) {
                if (isWebPreviewActive && previewWebView != null) {
                    if (isPreviewPlaying) {
                        previewWebView?.evaluateJavascript("var v=document.querySelector('video');if(v)v.pause();", null)
                        isPreviewPlaying = false
                    } else {
                        onPauseBackgroundAudio()
                        previewWebView?.evaluateJavascript("var v=document.querySelector('video');if(v){v.muted=false;v.play();}", null)
                        isPreviewPlaying = true
                    }
                    updateMiniBar()
                    renderSongList(currentDisplayedTracks)
                    return
                }
                val mp = previewPlayer
                if (mp != null) {
                    if (isPreviewPlaying) {
                        try { mp.pause() } catch (_: Exception) {}
                        isPreviewPlaying = false
                    } else {
                        onPauseBackgroundAudio()
                        try { mp.start() } catch (_: Exception) {}
                        isPreviewPlaying = true
                    }
                    updateMiniBar()
                    renderSongList(currentDisplayedTracks)
                    return
                }
            }

            when (song.source) {
                "local" -> {
                    val u = song.localUri ?: return
                    startStreamPlayback(song, u.toString(), isLocal = true)
                }
                "itunes" -> {
                    if (song.streamUrl.isBlank()) return
                    startStreamPlayback(song, song.streamUrl, isLocal = false)
                }
                "yt" -> {
                    val cachedUrl = ytStreamUrlCache[song.ytVideoId]
                    if (!cachedUrl.isNullOrBlank()) {
                        startStreamPlayback(song, cachedUrl, isLocal = false)
                        return
                    }
                    // Instant streaming preview via InnerTube (0.4s) -> headless WebView fallback (~1s). ZERO download until → is tapped!
                    onPauseBackgroundAudio()
                    releasePreview()
                    previewSong = song
                    previewSongId = song.id
                    previewLoadingId = song.id
                    updateMiniBar()
                    renderSongList(currentDisplayedTracks)
                    Thread {
                        val (directUrl, _) = resolveYouTubeAudioFastInnerTube(song.ytVideoId)
                        mainHandler.post {
                            if (!dialog.isShowing || previewSongId != song.id) return@post
                            if (!directUrl.isNullOrBlank()) {
                                ytStreamUrlCache[song.ytVideoId] = directUrl
                                startStreamPlayback(song, directUrl, isLocal = false)
                            } else {
                                startWebStreamPreview(song)
                            }
                        }
                    }.start()
                }
            }
        }

        miniPlayBtn.setOnClickListener {
            previewSong?.let { togglePreview(it) }
        }
        miniUseBtn.setOnClickListener {
            val s = previewSong ?: return@setOnClickListener
            onPauseBackgroundAudio()
            releasePreview()
            dialog.dismiss()
            onSelectSong(s)
        }

        fun buildSongRow(song: StorySongItem): View {
            val isCurrent = previewSongId == song.id
            val isLoading = previewLoadingId == song.id
            val isPlayingThis = isCurrent && isPreviewPlaying

            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(activity, 8), dp(activity, 8), dp(activity, 6), dp(activity, 8))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(activity, 14).toFloat()
                    setColor(if (isCurrent) Color.parseColor("#232A38") else Color.TRANSPARENT)
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(activity, 2) }
                // Tap anywhere on the song row -> play/pause preview (use bottom → button to add!)
                setOnClickListener {
                    togglePreview(song)
                }
            }

            val thumb = ImageView(activity).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                clipToOutline = true
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(activity, 9).toFloat()
                    setColor(Color.parseColor("#262B38"))
                }
                layoutParams = LinearLayout.LayoutParams(dp(activity, 48), dp(activity, 48)).apply {
                    marginEnd = dp(activity, 12)
                }
            }
            if (song.thumbUrl.isNotBlank()) {
                YouTubeMusicEngine.loadThumbnail(song.thumbUrl, thumb, R.drawable.ic_youtube_music)
            } else {
                thumb.setImageResource(R.drawable.ic_youtube_music)
                thumb.setPadding(dp(activity, 10), dp(activity, 10), dp(activity, 10), dp(activity, 10))
            }

            val infoCol = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            infoCol.addView(TextView(activity).apply {
                text = if (isPlayingThis) "ılı  ${song.title}" else song.title
                setTextColor(if (isCurrent) Color.parseColor("#7FB3FF") else Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                setTypeface(typeface, Typeface.BOLD)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            infoCol.addView(TextView(activity).apply {
                val dur = if (song.durationMs > 0) " · ${song.formattedDuration()}" else ""
                text = "${song.artist}$dur"
                setTextColor(Color.parseColor("#9CA3AF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, dp(activity, 2), 0, 0)
            })

            // Right-side dedicated PLAY / PAUSE preview button!
            val playBtn = TextView(activity).apply {
                text = if (isLoading) "…" else if (isPlayingThis) "❚❚" else "▶"
                setTextColor(if (isCurrent) Color.WHITE else Color.parseColor("#F5F5F7"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTypeface(typeface, Typeface.BOLD)
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (isPlayingThis) Color.parseColor("#FF4D2A") else Color.parseColor("#2A2F3D"))
                }
                layoutParams = LinearLayout.LayoutParams(dp(activity, 38), dp(activity, 38)).apply {
                    marginStart = dp(activity, 8)
                    marginEnd = dp(activity, 4)
                }
                setOnClickListener { togglePreview(song) }
            }

            row.addView(thumb)
            row.addView(infoCol)
            row.addView(playBtn)
            return row
        }

        fun setLoadMoreFooter(text: String?) {
            loadMoreFooter?.let { existing ->
                (existing.parent as? ViewGroup)?.removeView(existing)
            }
            if (text.isNullOrBlank()) {
                loadMoreFooter = null
                return
            }
            val tv = TextView(activity).apply {
                this.text = text
                setTextColor(Color.parseColor("#9CA3AF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                gravity = Gravity.CENTER
                setPadding(0, dp(activity, 14), 0, dp(activity, 18))
            }
            loadMoreFooter = tv
            listContainer.addView(tv)
        }

        fun appendSongRows(newSongs: List<StorySongItem>) {
            if (newSongs.isEmpty()) return
            val footer = loadMoreFooter
            if (footer != null && footer.parent === listContainer) {
                listContainer.removeView(footer)
            }
            currentDisplayedTracks = currentDisplayedTracks + newSongs
            newSongs.forEach { song ->
                listContainer.addView(buildSongRow(song))
            }
            if (footer != null) {
                listContainer.addView(footer)
            }
        }

        renderSongList = { songs ->
            val savedY = scroll.scrollY
            val footerText = loadMoreFooter?.text?.toString()
            currentDisplayedTracks = songs
            listContainer.removeAllViews()
            loadMoreFooter = null
            songs.forEach { song ->
                listContainer.addView(buildSongRow(song))
            }
            if (!footerText.isNullOrBlank()) {
                setLoadMoreFooter(footerText)
            }
            if (savedY > 0) {
                scroll.post { scroll.scrollTo(0, savedY) }
            }
        }

        fun showStatus(msg: String?) {
            if (msg.isNullOrBlank()) {
                statusTv.visibility = View.GONE
            } else {
                statusTv.text = msg
                statusTv.visibility = View.VISIBLE
            }
        }

        fun showLocalPermissionPrompt() {
            listContainer.removeAllViews()
            showStatus(null)
            val box = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(activity, 20), dp(activity, 36), dp(activity, 20), dp(activity, 24))
            }
            box.addView(TextView(activity).apply {
                text = "Show Phone Music Directly"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setTypeface(typeface, Typeface.BOLD)
            })
            box.addView(TextView(activity).apply {
                text = "Allow audio permission to see & preview all songs directly here without opening File Manager."
                setTextColor(Color.parseColor("#9CA3AF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                gravity = Gravity.CENTER
                setPadding(0, dp(activity, 8), 0, dp(activity, 18))
            })
            box.addView(TextView(activity).apply {
                text = "Allow Music Access"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(activity, 20), dp(activity, 11), dp(activity, 20), dp(activity, 11))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(activity, 999).toFloat()
                    setColor(Color.parseColor("#FF4D2A"))
                }
                setOnClickListener { requestAudioPermission(activity) }
            })
            box.addView(TextView(activity).apply {
                text = "Or pick single file manually ›"
                setTextColor(Color.parseColor("#A1A1AA"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(dp(activity, 10), dp(activity, 16), dp(activity, 10), dp(activity, 6))
                setOnClickListener {
                    releasePreview()
                    dialog.dismiss()
                    onBrowseFileFallback()
                }
            })
            listContainer.addView(box)
        }

        fun loadLocalSongs(filter: String = "") {
            if (!hasAudioPermission(activity)) {
                showLocalPermissionPrompt()
                return
            }
            if (allLocalSongs.isEmpty()) {
                showStatus("Loading songs from phone…")
                Thread {
                    val scanned = scanLocalAudioMediaStore(activity)
                    mainHandler.post {
                        if (!dialog.isShowing || activeTab != "local") return@post
                        allLocalSongs = scanned
                        val q = searchInput.text.toString().trim()
                        val filtered = if (q.isEmpty()) scanned else scanned.filter {
                            it.title.contains(q, true) || it.artist.contains(q, true)
                        }
                        if (filtered.isEmpty()) {
                            showStatus("No local songs found on phone")
                        } else {
                            showStatus("${filtered.size} songs · Tap any song to listen · Tap → below to add")
                        }
                        renderSongList(filtered)
                    }
                }.start()
            } else {
                val q = filter.trim()
                val filtered = if (q.isEmpty()) allLocalSongs else allLocalSongs.filter {
                    it.title.contains(q, true) || it.artist.contains(q, true)
                }
                showStatus(
                    if (filtered.isEmpty()) "No matching local songs"
                    else "${filtered.size} songs · Tap any song to listen · Tap → below to add"
                )
                renderSongList(filtered)
            }
        }

        fun loadYtMusic(query: String) {
            val q = query.trim()
            val cacheKey = q.lowercase()
            ytActiveQuery = q
            ytIsLoadingMore = false
            val gen = ++ytRequestGen
            setLoadMoreFooter(null)

            val cached = if (q.isEmpty()) ytFeedCache["trending"] else ytSearchCache[cacheKey]
            val now = System.currentTimeMillis()
            if (cached != null && cached.items.isNotEmpty() && (now - cached.cachedAtMs) < PAGE_CACHE_TTL_MS) {
                ytContinuation = cached.continuationToken
                ytQueryIndex = cached.nextQueryIndex
                ytHasMore = cached.hasMore
                ytSeenIds.clear()
                cached.items.forEach { ytSeenIds.add(it.id) }
                showStatus("Instant · Tap any song to listen · Tap → below to add")
                scroll.scrollTo(0, 0)
                renderSongList(cached.items)
                preResolveTopYtStreams(cached.items, 6)
                return
            }

            listContainer.removeAllViews()
            scroll.scrollTo(0, 0)
            ytSeenIds.clear()
            ytContinuation = null
            ytQueryIndex = 0
            ytHasMore = true
            showStatus(if (q.isEmpty()) "Loading trending YT Music…" else "Searching YT Music for \"$q\"…")

            val cb: (MusicPage) -> Unit = { page ->
                mainHandler.post {
                    if (!dialog.isShowing || gen != ytRequestGen) return@post
                    val items = mapYtTracksToStoryItems(page.tracks).distinctBy { it.id }
                    ytContinuation = page.continuationToken
                    ytQueryIndex = page.nextQueryIndex
                    ytHasMore = page.hasMore && items.isNotEmpty()
                    ytSeenIds.clear()
                    items.forEach { ytSeenIds.add(it.id) }
                    if (items.isNotEmpty()) {
                        val entry = CachedMusicPage(items, ytContinuation, ytQueryIndex, ytHasMore)
                        if (q.isEmpty()) ytFeedCache["trending"] = entry else ytSearchCache[cacheKey] = entry
                        preResolveTopYtStreams(items, 6)
                    }
                    if (activeTab != "yt") return@post
                    if (items.isEmpty()) {
                        showStatus(page.error?.takeIf { it.isNotBlank() } ?: "No songs found")
                    } else {
                        showStatus("Tap any song to listen · Scroll for more · Tap → to add")
                    }
                    renderSongList(items)
                }
            }
            if (q.isEmpty()) {
                YouTubeMusicEngine.loadFeedPage("Trending", null, 0, 25, cb)
            } else {
                YouTubeMusicEngine.searchPage(q, null, 25, cb)
            }
        }

        fun loadMoreYtMusic() {
            if (activeTab != "yt" || ytIsLoadingMore || !ytHasMore) return
            val gen = ytRequestGen
            val q = ytActiveQuery
            ytIsLoadingMore = true
            setLoadMoreFooter("Loading more songs…")
            val cb: (MusicPage) -> Unit = { page ->
                mainHandler.post {
                    if (!dialog.isShowing || gen != ytRequestGen) {
                        ytIsLoadingMore = false
                        return@post
                    }
                    ytIsLoadingMore = false
                    val fresh = mapYtTracksToStoryItems(page.tracks).filter { ytSeenIds.add(it.id) }
                    ytContinuation = page.continuationToken
                    ytQueryIndex = page.nextQueryIndex
                    ytHasMore = page.hasMore && (fresh.isNotEmpty() || !page.continuationToken.isNullOrBlank())
                    if (activeTab != "yt") return@post
                    if (fresh.isNotEmpty()) {
                        appendSongRows(fresh)
                        preResolveTopYtStreams(fresh, 3)
                        setLoadMoreFooter(if (ytHasMore) "Scroll for more…" else null)
                    } else {
                        setLoadMoreFooter(null)
                    }
                }
            }
            if (q.isEmpty()) {
                YouTubeMusicEngine.loadFeedPage("Trending", ytContinuation, ytQueryIndex, 25, cb)
            } else {
                YouTubeMusicEngine.searchPage(q, ytContinuation, 25, cb)
            }
        }

        fun loadItunesFree(query: String) {
            val q = query.trim().ifEmpty { "trending hindi songs" }
            val cacheKey = q.lowercase()
            itunesActiveQuery = q
            itunesIsLoadingMore = false
            val gen = ++itunesRequestGen
            setLoadMoreFooter(null)

            val cached = itunesSearchCache[cacheKey]
            if (!cached.isNullOrEmpty()) {
                itunesOffset = cached.size
                itunesHasMore = cached.size >= 15
                itunesSeenIds.clear()
                cached.forEach { itunesSeenIds.add(it.id) }
                showStatus("Instant 30s free preview · Scroll for more · Tap → to add")
                scroll.scrollTo(0, 0)
                renderSongList(cached)
                return
            }

            listContainer.removeAllViews()
            scroll.scrollTo(0, 0)
            itunesSeenIds.clear()
            itunesOffset = 0
            itunesHasMore = true
            showStatus(if (query.isBlank()) "Loading Apple Free 30s Previews…" else "Searching Apple Free for \"$q\"…")
            Thread {
                val items = searchItunesTracks(q, 25, 0)
                mainHandler.post {
                    if (!dialog.isShowing || gen != itunesRequestGen) return@post
                    val deduped = items.distinctBy { it.id }
                    itunesOffset = deduped.size
                    itunesHasMore = deduped.size >= 15
                    itunesSeenIds.clear()
                    deduped.forEach { itunesSeenIds.add(it.id) }
                    if (deduped.isNotEmpty()) {
                        itunesSearchCache[cacheKey] = deduped
                    }
                    if (activeTab != "itunes") return@post
                    if (deduped.isEmpty()) {
                        showStatus("No free previews found · Try another search")
                    } else {
                        showStatus("Instant 30s free preview · Scroll for more · Tap → to add")
                    }
                    renderSongList(deduped)
                }
            }.start()
        }

        fun loadMoreItunesFree() {
            if (activeTab != "itunes" || itunesIsLoadingMore || !itunesHasMore) return
            val gen = itunesRequestGen
            val q = itunesActiveQuery
            val nextOffset = itunesOffset
            itunesIsLoadingMore = true
            setLoadMoreFooter("Loading more free previews…")
            Thread {
                val items = searchItunesTracks(q, 25, nextOffset)
                mainHandler.post {
                    if (!dialog.isShowing || gen != itunesRequestGen) {
                        itunesIsLoadingMore = false
                        return@post
                    }
                    itunesIsLoadingMore = false
                    itunesOffset += items.size
                    val fresh = items.filter { itunesSeenIds.add(it.id) }
                    itunesHasMore = items.size >= 15
                    if (activeTab != "itunes") return@post
                    if (fresh.isNotEmpty()) {
                        appendSongRows(fresh)
                        setLoadMoreFooter(if (itunesHasMore) "Scroll for more…" else null)
                    } else {
                        setLoadMoreFooter(null)
                    }
                }
            }.start()
        }

        fun switchTab(tab: String) {
            activeTab = tab
            updateTabStyling()
            val q = searchInput.text.toString().trim()
            when (tab) {
                "local" -> loadLocalSongs(q)
                "yt" -> loadYtMusic(q)
                "itunes" -> loadItunesFree(q)
            }
        }

        tabViews.forEach { (key, tv) ->
            tv.setOnClickListener { switchTab(key) }
        }

        clearSearchBtn.setOnClickListener {
            searchInput.setText("")
            switchTab(activeTab)
        }

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val txt = s?.toString().orEmpty()
                clearSearchBtn.visibility = if (txt.isEmpty()) View.GONE else View.VISIBLE
                if (activeTab == "local") {
                    loadLocalSongs(txt)
                }
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        searchInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                switchTab(activeTab)
                true
            } else false
        }

        activePickerRefreshLocal = {
            if (dialog.isShowing && activeTab == "local") {
                allLocalSongs = emptyList()
                loadLocalSongs(searchInput.text.toString())
            }
        }

        val infiniteScrollListener = ViewTreeObserver.OnScrollChangedListener {
            if (!dialog.isShowing) return@OnScrollChangedListener
            val child = listContainer
            if (child.height <= 0 || scroll.height <= 0) return@OnScrollChangedListener
            val distFromBottom = child.height - (scroll.scrollY + scroll.height)
            if (distFromBottom <= dp(activity, 260)) {
                when (activeTab) {
                    "yt" -> loadMoreYtMusic()
                    "itunes" -> loadMoreItunesFree()
                }
            }
        }
        scroll.viewTreeObserver.addOnScrollChangedListener(infiniteScrollListener)

        dialog.setOnDismissListener {
            try {
                activityRoot.viewTreeObserver.removeOnGlobalLayoutListener(globalLayoutListener)
            } catch (_: Exception) {
            }
            try {
                scroll.viewTreeObserver.removeOnScrollChangedListener(infiniteScrollListener)
            } catch (_: Exception) {
            }
            activePickerRefreshLocal = null
            releasePreview()
        }

        dialog.show()
        switchTab(initialTab)

        // Background pre-warm both YT Music Trending & Apple Free so tab switches & taps are instant (<1s)
        val nowMs = System.currentTimeMillis()
        val ytCached = ytFeedCache["trending"]
        if (initialTab != "yt" && (ytCached == null || (nowMs - ytCached.cachedAtMs) >= PAGE_CACHE_TTL_MS)) {
            YouTubeMusicEngine.loadFeedPage("Trending", null, 0, 25) { page ->
                val items = mapYtTracksToStoryItems(page.tracks).distinctBy { it.id }
                if (items.isNotEmpty()) {
                    ytFeedCache["trending"] = CachedMusicPage(items, page.continuationToken, page.nextQueryIndex, page.hasMore)
                    preResolveTopYtStreams(items, 6)
                }
            }
        }
        if (initialTab != "itunes" && itunesSearchCache["trending hindi songs"].isNullOrEmpty()) {
            Thread {
                val items = searchItunesTracks("trending hindi songs", 25, 0).distinctBy { it.id }
                if (items.isNotEmpty()) {
                    itunesSearchCache["trending hindi songs"] = items
                }
            }.start()
        }
    }

    // -------------------------------------------------------------------------
    // 2. Instagram-Style Fullscreen Interactive Waveform Trimmer
    // -------------------------------------------------------------------------

    fun openTrimmerSheet(
        activity: Activity,
        songTitle: String,
        thumbUrl: String,
        musicPlayer: MediaPlayer?,
        totalDurationMs: Int,
        initialStartMs: Int,
        initialLengthMs: Int,
        onApply: (startMs: Int, lengthMs: Int) -> Unit,
        onDelete: () -> Unit,
        onDismiss: (() -> Unit)? = null
    ) {
        val safeTotal = max(15_000, totalDurationMs)
        var selectedStartMs = initialStartMs.coerceIn(0, max(0, safeTotal - 1000))
        val presetsSec = listOf(15, 30, 60, 90, 0) // 0 = Full
        var selectedLengthMs = initialLengthMs
        var isPlaying = true
        val dialog = Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)

        fun effectiveLenMs(): Int = if (selectedLengthMs <= 0) safeTotal else min(safeTotal, selectedLengthMs)

        val root = FrameLayout(activity).apply {
            setBackgroundColor(Color.parseColor("#B8000000"))
        }

        // Top Bar: Cancel | Trash | Song Pill | Done
        val topBar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(activity, 14), dp(activity, 16), dp(activity, 14), dp(activity, 10))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
            )
        }
        val cancelBtn = TextView(activity).apply {
            text = "Cancel"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(activity, 6), dp(activity, 8), dp(activity, 10), dp(activity, 8))
        }
        val trashBtn = TextView(activity).apply {
            text = "🗑"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#44FF4D2A"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(activity, 36), dp(activity, 36)).apply {
                marginStart = dp(activity, 6)
            }
        }
        val songPill = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(activity, 8), dp(activity, 5), dp(activity, 12), dp(activity, 5))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(activity, 12).toFloat()
                setColor(Color.parseColor("#33FFFFFF"))
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(activity, 10)
                marginEnd = dp(activity, 10)
            }
        }
        val pillThumb = ImageView(activity).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(activity, 6).toFloat()
                setColor(Color.parseColor("#252936"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(activity, 28), dp(activity, 28)).apply {
                marginEnd = dp(activity, 8)
            }
        }
        if (thumbUrl.isNotBlank()) {
            YouTubeMusicEngine.loadThumbnail(thumbUrl, pillThumb, R.drawable.ic_youtube_music)
        } else {
            pillThumb.setImageResource(R.drawable.ic_youtube_music)
        }
        val pillTitle = TextView(activity).apply {
            text = songTitle
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        songPill.addView(pillThumb)
        songPill.addView(pillTitle)

        val doneBtn = TextView(activity).apply {
            text = "Done"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(activity, 16), dp(activity, 8), dp(activity, 16), dp(activity, 8))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(activity, 999).toFloat()
                setColor(Color.parseColor("#FF4D2A"))
            }
        }
        topBar.addView(cancelBtn)
        topBar.addView(trashBtn)
        topBar.addView(songPill)
        topBar.addView(doneBtn)
        root.addView(topBar)

        // Center clean indicator ("Music Only" — matches screenshot!)
        root.addView(TextView(activity).apply {
            text = "Music Only"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(typeface, Typeface.BOLD)
            setShadowLayer(8f, 0f, 2f, Color.parseColor("#AA000000"))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        })

        // Bottom Trimmer Panel
        val bottomPanel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(activity, 16), dp(activity, 10), dp(activity, 16), dp(activity, 26))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        }

        // Control row: Duration circle | time label | Play/Pause circle
        val ctrlRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(activity, 16) }
        }
        val durationCircle = TextView(activity).apply {
            text = if (selectedLengthMs <= 0) "All" else "${selectedLengthMs / 1000}"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(activity, 2), Color.WHITE)
                setColor(Color.parseColor("#33000000"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(activity, 46), dp(activity, 46))
        }
        val rangeTv = TextView(activity).apply {
            text = "${formatMs(selectedStartMs.toLong())} – ${formatMs((selectedStartMs + effectiveLenMs()).toLong())}"
            setTextColor(Color.parseColor("#F5F5F7"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val playPauseCircle = TextView(activity).apply {
            text = "❚❚"
            setTextColor(Color.parseColor("#111318"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.WHITE)
            }
            layoutParams = LinearLayout.LayoutParams(dp(activity, 46), dp(activity, 46))
        }
        ctrlRow.addView(durationCircle)
        ctrlRow.addView(rangeTv)
        ctrlRow.addView(playPauseCircle)
        bottomPanel.addView(ctrlRow)

        // Draggable Instagram-style Waveform Scrubber
        val waveform = WaveformScrubberView(
            context = activity,
            seed = songTitle.hashCode(),
            totalDurationMs = safeTotal,
            windowLenMs = effectiveLenMs(),
            initialStartMs = selectedStartMs
        ) { newStart, finished ->
            selectedStartMs = newStart.coerceIn(0, max(0, safeTotal - 1000))
            val endMs = min(safeTotal, selectedStartMs + effectiveLenMs())
            rangeTv.text = "${formatMs(selectedStartMs.toLong())} – ${formatMs(endMs.toLong())}"
            if (finished) {
                try {
                    musicPlayer?.seekTo(selectedStartMs)
                    if (isPlaying) musicPlayer?.start()
                } catch (_: Exception) {
                }
            }
        }
        waveform.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(activity, 88)
        )
        bottomPanel.addView(waveform)

        bottomPanel.addView(TextView(activity).apply {
            text = "Drag waveform left or right to choose the exact part"
            setTextColor(Color.parseColor("#B3FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            gravity = Gravity.CENTER
            setPadding(0, dp(activity, 12), 0, 0)
        })

        root.addView(bottomPanel)
        dialog.setContentView(root)

        val tickRunnable = object : Runnable {
            override fun run() {
                if (!dialog.isShowing) return
                val mp = musicPlayer
                if (mp != null && isPlaying) {
                    try {
                        val pos = mp.currentPosition
                        val endMs = min(safeTotal, selectedStartMs + effectiveLenMs())
                        if (pos >= endMs || pos < selectedStartMs - 400) {
                            mp.seekTo(selectedStartMs)
                        }
                        waveform.setPlayheadMs(pos)
                    } catch (_: Exception) {
                    }
                }
                mainHandler.postDelayed(this, 60L)
            }
        }

        durationCircle.setOnClickListener {
            val curSec = selectedLengthMs / 1000
            val idx = presetsSec.indexOf(curSec).let { if (it < 0) 1 else it }
            val nextSec = presetsSec[(idx + 1) % presetsSec.size]
            selectedLengthMs = nextSec * 1000
            durationCircle.text = if (nextSec == 0) "All" else "$nextSec"
            waveform.updateWindowLenMs(effectiveLenMs())
            val maxStart = max(0, safeTotal - min(safeTotal, effectiveLenMs()))
            if (selectedStartMs > maxStart) selectedStartMs = maxStart
            waveform.setStartMs(selectedStartMs)
            rangeTv.text = "${formatMs(selectedStartMs.toLong())} – ${formatMs(min(safeTotal, selectedStartMs + effectiveLenMs()).toLong())}"
            try { musicPlayer?.seekTo(selectedStartMs) } catch (_: Exception) {}
        }

        playPauseCircle.setOnClickListener {
            val mp = musicPlayer ?: return@setOnClickListener
            if (isPlaying) {
                try { mp.pause() } catch (_: Exception) {}
                isPlaying = false
                playPauseCircle.text = "▶"
            } else {
                try {
                    if (mp.currentPosition < selectedStartMs || mp.currentPosition >= selectedStartMs + effectiveLenMs()) {
                        mp.seekTo(selectedStartMs)
                    }
                    mp.start()
                } catch (_: Exception) {}
                isPlaying = true
                playPauseCircle.text = "❚❚"
            }
        }

        cancelBtn.setOnClickListener { dialog.dismiss() }
        trashBtn.setOnClickListener {
            dialog.dismiss()
            onDelete()
        }
        doneBtn.setOnClickListener {
            dialog.dismiss()
            onApply(selectedStartMs, selectedLengthMs)
        }

        dialog.setOnDismissListener {
            mainHandler.removeCallbacks(tickRunnable)
            onDismiss?.invoke()
        }

        // Jump right to selected start and begin looping
        try {
            musicPlayer?.seekTo(selectedStartMs)
            musicPlayer?.start()
        } catch (_: Exception) {
        }
        dialog.show()
        mainHandler.postDelayed(tickRunnable, 80L)
    }

    /**
     * Custom Instagram-style draggable waveform scrubber view.
     * Selection window sits centered; user drags waveform bars horizontally beneath it.
     */
    class WaveformScrubberView(
        context: Context,
        seed: Int,
        private val totalDurationMs: Int,
        private var windowLenMs: Int,
        initialStartMs: Int,
        private val onStartChanged: (startMs: Int, finished: Boolean) -> Unit
    ) : View(context) {

        private val barHeights: FloatArray
        private var startMs: Int = initialStartMs
        private var playheadMs: Int = initialStartMs
        private var lastTouchX = 0f

        private val bgBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#55FFFFFF")
            strokeCap = Paint.Cap.ROUND
        }
        private val activeBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D4D4D8")
            strokeCap = Paint.Cap.ROUND
        }
        private val playheadBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF4D2A")
            strokeCap = Paint.Cap.ROUND
        }
        private val windowBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F5F5F7")
        }
        private val windowStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = dp(context, 3).toFloat()
        }
        private val progressLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FACC15")
            strokeWidth = dp(context, 3).toFloat()
        }

        private val barRect = RectF()
        private val barGap = dp(context, 7).toFloat()
        private val barW = dp(context, 3).toFloat()

        init {
            val rnd = Random(seed)
            val count = max(48, min(220, totalDurationMs / 1200))
            barHeights = FloatArray(count) { i ->
                val wave = 0.25f + 0.35f * abs(kotlin.math.sin(i * 0.37f))
                (wave + rnd.nextFloat() * 0.42f).coerceIn(0.18f, 0.96f)
            }
        }

        fun updateWindowLenMs(newLen: Int) {
            windowLenMs = max(3_000, min(totalDurationMs, newLen))
            invalidate()
        }

        fun setStartMs(ms: Int) {
            startMs = ms.coerceIn(0, max(0, totalDurationMs - windowLenMs))
            invalidate()
        }

        fun setPlayheadMs(ms: Int) {
            playheadMs = ms
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            val winW = w * 0.56f
            val winLeft = (w - winW) / 2f
            val winRight = winLeft + winW
            val winTop = dp(context, 8).toFloat()
            val winBottom = h - dp(context, 8).toFloat()
            val corner = dp(context, 12).toFloat()

            // White rounded selection card (Instagram style!)
            canvas.drawRoundRect(winLeft, winTop, winRight, winBottom, corner, corner, windowBgPaint)

            // Calculate pixels per ms so window spans exactly winLenMs
            val effectiveWin = max(1, min(totalDurationMs, windowLenMs)).toFloat()
            val pxPerMs = winW / effectiveWin
            val totalWaveW = totalDurationMs * pxPerMs
            val waveOffsetX = winLeft - (startMs * pxPerMs)

            val centerY = h / 2f
            val maxBarH = (winBottom - winTop) * 0.62f

            val n = barHeights.size
            for (i in 0 until n) {
                val frac = i.toFloat() / max(1, n - 1).toFloat()
                val x = waveOffsetX + frac * totalWaveW
                if (x < -barW || x > w + barW) continue
                val bh = barHeights[i] * maxBarH
                val top = centerY - bh / 2f
                val bottom = centerY + bh / 2f
                val inside = x in winLeft..winRight
                val barTimeMs = (frac * totalDurationMs).toInt()
                val paint = when {
                    inside && barTimeMs <= playheadMs -> playheadBarPaint
                    inside -> activeBarPaint
                    else -> bgBarPaint
                }
                barRect.set(x - barW / 2f, top, x + barW / 2f, bottom)
                canvas.drawRoundRect(barRect, barW / 2f, barW / 2f, paint)
            }

            // Crisp border + moving playback indicator bar inside window
            canvas.drawRoundRect(winLeft, winTop, winRight, winBottom, corner, corner, windowStrokePaint)
            val playFrac = ((playheadMs - startMs).toFloat() / effectiveWin).coerceIn(0f, 1f)
            val px = winLeft + playFrac * winW
            canvas.drawLine(px, winTop + dp(context, 4), px, winBottom - dp(context, 4), progressLinePaint)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastTouchX = event.x
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.x - lastTouchX
                    lastTouchX = event.x
                    val winW = max(1f, width * 0.56f)
                    val effectiveWin = max(1, min(totalDurationMs, windowLenMs)).toFloat()
                    val deltaMs = (-dx / winW * effectiveWin).toInt()
                    val maxStart = max(0, totalDurationMs - min(totalDurationMs, windowLenMs))
                    startMs = (startMs + deltaMs).coerceIn(0, maxStart)
                    playheadMs = startMs
                    invalidate()
                    onStartChanged(startMs, false)
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    onStartChanged(startMs, true)
                    return true
                }
            }
            return super.onTouchEvent(event)
        }
    }

    // -------------------------------------------------------------------------
    // 3. Real Data Sources: MediaStore Local | Apple iTunes Free | YT Music URL
    // -------------------------------------------------------------------------

    private fun scanLocalAudioMediaStore(context: Context): List<StorySongItem> {
        val out = mutableListOf<StorySongItem>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.DURATION} >= 5000"
        val sort = "${MediaStore.Audio.Media.DATE_ADDED} DESC"
        try {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                sort
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                while (cursor.moveToNext() && out.size < 250) {
                    val id = cursor.getLong(idCol)
                    val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() } ?: continue
                    val rawArtist = cursor.getString(artistCol).orEmpty()
                    val artist = if (rawArtist.isBlank() || rawArtist == "<unknown>") "Local Audio" else rawArtist
                    val dur = cursor.getInt(durCol)
                    if (dur < 3000) continue
                    val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    out.add(
                        StorySongItem(
                            id = "loc_$id",
                            source = "local",
                            title = title,
                            artist = artist,
                            durationMs = dur,
                            localUri = uri
                        )
                    )
                }
            }
        } catch (_: Exception) {
        }
        return out
    }

    private fun searchItunesTracks(query: String, limit: Int = 25, offset: Int = 0): List<StorySongItem> {
        var conn: HttpURLConnection? = null
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = URL("https://itunes.apple.com/search?term=$encoded&media=music&entity=song&limit=$limit&offset=$offset")
            conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
                setRequestProperty("User-Agent", "Mozilla/5.0 RyftStory/4.7")
            }
            if (conn.responseCode !in 200..299) return emptyList()
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(body)
            val arr = json.optJSONArray("results") ?: return emptyList()
            val list = mutableListOf<StorySongItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val previewUrl = obj.optString("previewUrl", "")
                if (previewUrl.isBlank()) continue
                val trackId = obj.optLong("trackId", i.toLong())
                val title = obj.optString("trackName", "Unknown")
                val artist = obj.optString("artistName", "Artist")
                val thumb = obj.optString("artworkUrl100", "").replace("100x100bb", "200x200bb")
                list.add(
                    StorySongItem(
                        id = "it_$trackId",
                        source = "itunes",
                        title = title,
                        artist = artist,
                        durationMs = 30_000, // Apple official free preview clip is 30s
                        thumbUrl = thumb,
                        streamUrl = previewUrl
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        } finally {
            try { conn?.disconnect() } catch (_: Exception) {}
        }
    }

    fun downloadDirectAudioToCache(cacheDir: File, urlString: String, prefix: String = "itunes"): File? {
        var conn: HttpURLConnection? = null
        return try {
            val folder = File(cacheDir, "ryft_story_music").apply { if (!exists()) mkdirs() }
            val outFile = File(folder, "${prefix}_${System.currentTimeMillis()}.m4a")
            val url = URL(urlString)
            conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 15000
                instanceFollowRedirects = true
            }
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output, 16 * 1024)
                }
            }
            if (outFile.exists() && outFile.length() > 2048L) outFile else null
        } catch (_: Exception) {
            null
        } finally {
            try { conn?.disconnect() } catch (_: Exception) {}
        }
    }

    /**
     * Ultra-fast direct InnerTube streaming URL resolver (~0.4s, zero Python/yt-dlp, zero file download).
     * Prefers audio/mp4 (itag 140/139) so MediaPlayer starts streaming almost instantaneously even for long mixes.
     */
    private fun resolveYouTubeAudioFastInnerTube(videoId: String): Pair<String?, String?> {
        if (videoId.isBlank()) return null to null
        val clients = listOf(
            Triple("IOS", "19.29.1", "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15"),
            Triple("ANDROID", "19.29.37", "com.google.android.youtube/19.29.37 (Linux; U; Android 13) gzip")
        )
        val winnerUrl = AtomicReference<String?>(null)
        val lastErr = AtomicReference<String?>(null)
        val doneLatch = CountDownLatch(1)
        val remaining = AtomicInteger(clients.size)

        clients.forEach { (clientName, clientVersion, ua) ->
            Thread {
                var conn: HttpURLConnection? = null
                try {
                    if (winnerUrl.get() != null) return@Thread
                    val endpoint = URL("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
                    conn = (endpoint.openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 2800
                        readTimeout = 3200
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json")
                        setRequestProperty("User-Agent", ua)
                    }
                    val body = JSONObject().apply {
                        put("videoId", videoId)
                        put("contentCheckOk", true)
                        put("racyCheckOk", true)
                        put("context", JSONObject().apply {
                            put("client", JSONObject().apply {
                                put("clientName", clientName)
                                put("clientVersion", clientVersion)
                                put("hl", "en")
                                put("gl", "IN")
                            })
                        })
                    }.toString()
                    OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body) }
                    if (conn.responseCode in 200..299 && winnerUrl.get() == null) {
                        val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        val json = JSONObject(raw)
                        val adaptive = json.optJSONObject("streamingData")?.optJSONArray("adaptiveFormats")
                        if (adaptive != null) {
                            var bestUrl: String? = null
                            var bestScore = -1
                            for (i in 0 until adaptive.length()) {
                                val fmt = adaptive.optJSONObject(i) ?: continue
                                val url = fmt.optString("url")
                                if (url.isBlank()) continue
                                val mime = fmt.optString("mimeType")
                                if (!mime.startsWith("audio/")) continue
                                val itag = fmt.optInt("itag", 0)
                                val score = when {
                                    itag == 140 -> 100 // m4a 128k (fastest MediaPlayer compatibility)
                                    mime.contains("audio/mp4") -> 80
                                    itag == 139 -> 70
                                    mime.contains("audio/webm") -> 50
                                    else -> 20
                                }
                                if (score > bestScore) {
                                    bestScore = score
                                    bestUrl = url
                                }
                            }
                            if (!bestUrl.isNullOrBlank() && winnerUrl.compareAndSet(null, bestUrl)) {
                                doneLatch.countDown()
                            }
                        }
                    } else if (conn.responseCode !in 200..299) {
                        lastErr.compareAndSet(null, "HTTP ${conn.responseCode}")
                    }
                } catch (e: Exception) {
                    lastErr.compareAndSet(null, e.message)
                } finally {
                    try { conn?.disconnect() } catch (_: Exception) {}
                    if (remaining.decrementAndGet() == 0) {
                        doneLatch.countDown()
                    }
                }
            }.start()
        }

        try {
            doneLatch.await(3800, TimeUnit.MILLISECONDS)
        } catch (_: Exception) {
        }
        return winnerUrl.get() to lastErr.get()
    }

    private fun resolveYouTubeAudioUrl(appContext: Context, videoId: String): Pair<String?, String?> {
        if (videoId.isBlank()) return null to null
        return try {
            if (!TurboSaverEngine.ensureYtDlpReady(appContext)) return null to "Audio engine init failed"
            val request = YoutubeDLRequest("https://www.youtube.com/watch?v=$videoId").apply {
                addOption("--no-playlist")
                addOption("-f", "bestaudio[ext=m4a]/bestaudio")
                addOption("-g")
            }
            val resp = YoutubeDL.getInstance().execute(request, "story_prev_${System.currentTimeMillis()}") { _, _, _ -> }
            val url = resp.out?.lineSequence()?.firstOrNull { it.trim().startsWith("http") }?.trim()
            if (!url.isNullOrBlank()) url to null else null to resp.err
        } catch (e: Exception) {
            null to e.message
        }
    }

    private fun parseDurationMs(raw: String): Int {
        if (raw.isBlank()) return 0
        val parts = raw.trim().split(":").mapNotNull { it.toIntOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60 + parts[1]) * 1000
            3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1000
            else -> 0
        }
    }
}
