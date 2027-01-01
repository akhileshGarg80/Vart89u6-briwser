package com.omnix.browser

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.random.Random

/**
 * Built-in Spotify-style YouTube Music app overlay inside Nexora.
 * - Top Nav strictly contains 3 items: Search, Likes (with live count), and Feed.
 * - Pulls real live YouTube music data with zero API key needed.
 * - Plays pure ad-free background audio via a dedicated headless Chromium WebView
 *   guarded by AdBlockEngine + youtubeAdKillerJs + backgroundKeepAliveJs.
 */
class YouTubeMusicPlayerController(
    private val activity: Activity,
    private val store: BrowserStore,
    private val overlayRoot: FrameLayout,
    private val audioHost: FrameLayout,
    private val miniPlayerContainer: FrameLayout,
    private val hasWallpaperProvider: () -> Boolean,
    private val onVisibilityChanged: () -> Unit,
    private val onTrackStateChanged: (track: MusicTrack?, isPlaying: Boolean) -> Unit,
    private val onRequestNotificationPermission: () -> Unit,
    private val canShowExternalMiniPlayer: () -> Boolean = { true }
) {

    enum class MusicTab { FEED, SEARCH, LIKES }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var audioWebView: WebView? = null
    private var uiBuilt = false
    private var lastNotifiedVideoId: String = ""
    private var lastNotifiedPlaying: Boolean = false
    private var playerHotReady = false
    private var hasAudioDocStart = false
    private var activeSwitchSeq = 0
    private var ytMusicPrewarmed = false

    var isOpen: Boolean = false
        private set
    var isNowPlayingOpen: Boolean = false
        private set
    var isPlaying: Boolean = false
        private set
    var isBuffering: Boolean = false
        private set

    private var activeTab: MusicTab = MusicTab.FEED
    private var activeMood: String = YouTubeMusicEngine.feedMoods.first().first

    // Feed infinite-scroll state
    private val feedTracks: MutableList<MusicTrack> = mutableListOf()
    private val feedSeenIds: HashSet<String> = HashSet()
    private var feedContinuationToken: String? = null
    private var feedQueryIndex: Int = 0
    private var feedHasMore: Boolean = true
    private var feedGeneration: Int = 0
    private var isLoadingFeed = false
    private var isLoadingMoreFeed = false
    private var feedError: String? = null
    private var feedLoadMoreError: String? = null
    private var feedEmptyStreak: Int = 0
    private var lastFeedFetchAtMs: Long = 0L
    private var feedSeedQueries: List<String> = emptyList()

    // Search infinite-scroll state
    private val searchTracks: MutableList<MusicTrack> = mutableListOf()
    private val searchSeenIds: HashSet<String> = HashSet()
    private var lastSearchQuery: String = ""
    private var searchContinuationToken: String? = null
    private var searchHasMore: Boolean = false
    private var searchGeneration: Int = 0
    private var isLoadingSearch = false
    private var isLoadingMoreSearch = false
    private var searchError: String? = null
    private var searchLoadMoreError: String? = null

    private enum class QueueSource { NONE, FEED, SEARCH, LIKES, RECENT }
    private var queueSource: QueueSource = QueueSource.NONE
    private var queueMood: String = ""
    private var queueSearchQuery: String = ""

    private var queue: MutableList<MusicTrack> = mutableListOf()
    private var queueIndex: Int = -1
    var currentTrack: MusicTrack? = null
        private set
    private var currentSec: Int = 0
    private var durationSec: Int = 0
    private var shuffleEnabled = false
    private var repeatMode = 0 // 0=Off, 1=All, 2=One
    private var lastEndedVideoId: String = ""
    private var isUserSeeking = false
    private var hasLoadedInitialFeed = false

    // RecyclerView list model
    private sealed class ListItem {
        data class Header(val title: String) : ListItem()
        data class TrackRow(
            val track: MusicTrack,
            val sourceList: List<MusicTrack>,
            val sourceIndex: Int,
            val sourceType: QueueSource
        ) : ListItem()
        data class Footer(
            val isLoading: Boolean,
            val errorText: String?,
            val loadedCount: Int,
            val hasMore: Boolean
        ) : ListItem()
    }
    private val listItems: MutableList<ListItem> = mutableListOf()
    private lateinit var trackAdapter: TrackListAdapter

    // Overlay views
    private lateinit var tabSearchBtn: LinearLayout
    private lateinit var tabLikesBtn: LinearLayout
    private lateinit var tabFeedBtn: LinearLayout
    private lateinit var tabLikesText: TextView
    private lateinit var tabSearchText: TextView
    private lateinit var tabFeedText: TextView
    private lateinit var searchBarContainer: LinearLayout
    private lateinit var searchInput: EditText
    private lateinit var moodStripScroll: HorizontalScrollView
    private lateinit var moodStripContainer: LinearLayout
    private lateinit var listRecyclerView: RecyclerView
    private lateinit var listLayoutManager: LinearLayoutManager
    private lateinit var loadingBar: ProgressBar
    private lateinit var emptyStateText: TextView

    // In-app bottom mini player bar
    private lateinit var inAppBar: LinearLayout
    private lateinit var inAppProgress: ProgressBar
    private lateinit var inAppThumb: ImageView
    private lateinit var inAppTitle: TextView
    private lateinit var inAppArtist: TextView
    private lateinit var inAppLikeBtn: ImageButton
    private lateinit var inAppPlayBtn: ImageButton
    private lateinit var inAppNextBtn: ImageButton

    // Full-screen Spotify-style Now Playing sheet
    private lateinit var nowPlayingSheet: FrameLayout
    private lateinit var npArt: ImageView
    private lateinit var npTitle: TextView
    private lateinit var npArtist: TextView
    private lateinit var npLikeBtn: ImageButton
    private lateinit var npLikeCountLabel: TextView
    private lateinit var npSeekBar: SeekBar
    private lateinit var npCurrentTime: TextView
    private lateinit var npTotalTime: TextView
    private lateinit var npShuffleBtn: ImageButton
    private lateinit var npPrevBtn: ImageButton
    private lateinit var npPlayBtn: ImageButton
    private lateinit var npNextBtn: ImageButton
    private lateinit var npRepeatBtn: ImageButton
    private lateinit var npRepeatOneBadge: TextView
    private lateinit var npStatusPill: TextView

    // Floating Mini-Player (outside overlay, above Nexora bottom dock)
    private var extMiniBuilt = false
    private lateinit var extProgress: ProgressBar
    private lateinit var extThumb: ImageView
    private lateinit var extTitle: TextView
    private lateinit var extArtist: TextView
    private lateinit var extPlayBtn: ImageButton
    private lateinit var extNextBtn: ImageButton

    private val accentColor: Int
        get() = Color.parseColor("#FF2E5B")

    private fun dp(value: Int): Int = (value * activity.resources.displayMetrics.density).toInt()

    fun openOverlay(initialTab: MusicTab? = null) {
        ensureUiBuilt()
        if (initialTab != null) activeTab = initialTab
        isOpen = true
        applyGlassTheme()
        overlayRoot.alpha = 0f
        overlayRoot.visibility = View.VISIBLE
        overlayRoot.bringToFront()
        overlayRoot.animate().alpha(1f).setDuration(160).start()
        updateTopNavUi()
        updatePlaybackViews()
        renderActiveTab()
        onVisibilityChanged()
        // Pre-warm audio renderer & TLS connections the instant YT Music opens so first tap plays super fast!
        prewarmMusicEngine()

        val now = System.currentTimeMillis()
        val staleFeed = hasLoadedInitialFeed &&
            (now - lastFeedFetchAtMs) > 120_000L &&
            !(isPlaying && queueSource == QueueSource.FEED)
        if (!hasLoadedInitialFeed || staleFeed) {
            hasLoadedInitialFeed = true
            fetchFeed(activeMood)
        }
    }

    private fun prewarmMusicEngine() {
        ensureAudioWebView()
        if (ytMusicPrewarmed) return
        ytMusicPrewarmed = true
        Thread {
            val urls = arrayOf(
                "https://m.youtube.com/favicon.ico",
                "https://redirector.googlevideo.com",
                "https://youtubei.googleapis.com"
            )
            urls.forEach { u ->
                try {
                    val conn = (URL(u).openConnection() as HttpURLConnection).apply {
                        requestMethod = "HEAD"
                        connectTimeout = 2200
                        readTimeout = 2200
                        instanceFollowRedirects = false
                    }
                    conn.connect()
                    conn.disconnect()
                } catch (_: Exception) {
                }
            }
        }.apply {
            isDaemon = true
            name = "OmniX-YTMusicWarm"
            start()
        }
    }

    fun closeOverlay() {
        if (!isOpen) return
        hideKeyboard()
        if (isNowPlayingOpen) {
            closeNowPlayingSheet()
        }
        overlayRoot.animate().alpha(0f).setDuration(130).withEndAction {
            overlayRoot.visibility = View.GONE
            isOpen = false
            updateExternalMiniPlayer()
            onVisibilityChanged()
        }.start()
    }

    fun handleBack(): Boolean {
        if (!isOpen) return false
        if (isNowPlayingOpen) {
            closeNowPlayingSheet()
            return true
        }
        closeOverlay()
        return true
    }

    fun onHostPause() {
        // Keep audioWebView alive so playback continues uninterrupted when screen turns off or app goes to background
        if (currentTrack != null && isPlaying) {
            try {
                audioWebView?.onResume()
                audioWebView?.resumeTimers()
            } catch (_: Exception) {
            }
        }
    }

    fun onHostResume() {
        try {
            audioWebView?.onResume()
            audioWebView?.resumeTimers()
        } catch (_: Exception) {
        }
    }

    fun onHostDestroy() {
        try {
            audioWebView?.stopLoading()
            audioWebView?.destroy()
        } catch (_: Exception) {
        }
        audioWebView = null
        playerHotReady = false
        activeSwitchSeq++
        mainHandler.removeCallbacksAndMessages(null)
    }

    fun mediaTogglePlayPause() {
        mainHandler.post { togglePlayPause() }
    }

    fun mediaNext() {
        mainHandler.post { playNext() }
    }

    fun mediaPrev() {
        mainHandler.post { playPrev() }
    }

    fun stopPlayback() {
        mainHandler.post { stopAndDismiss() }
    }

    private fun emitTrackState(force: Boolean = false) {
        val vid = currentTrack?.videoId.orEmpty()
        if (force || vid != lastNotifiedVideoId || isPlaying != lastNotifiedPlaying) {
            lastNotifiedVideoId = vid
            lastNotifiedPlaying = isPlaying
            onTrackStateChanged(currentTrack, isPlaying)
        }
    }

    fun refreshTheme() {
        if (!uiBuilt) return
        applyGlassTheme()
        updateExternalMiniPlayer()
    }

    private fun applyGlassTheme() {
        val hasWp = hasWallpaperProvider()
        overlayRoot.setBackgroundColor(
            if (hasWp) Color.parseColor("#42050912") else Color.parseColor("#F5070A10")
        )
        nowPlayingSheet.setBackgroundColor(
            if (hasWp) Color.parseColor("#D9070B14") else Color.parseColor("#FA070A10")
        )
        inAppBar.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(18).toFloat()
            setColor(if (hasWp) Color.parseColor("#C20F172A") else Color.parseColor("#F2111827"))
            setStroke(dp(1), Color.parseColor("#38FFFFFF"))
        }
        searchBarContainer.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(16).toFloat()
            setColor(if (hasWp) Color.parseColor("#750E1523") else Color.parseColor("#E6161F31"))
            setStroke(dp(1), Color.parseColor("#38FFFFFF"))
        }
    }

    private fun ensureUiBuilt() {
        if (uiBuilt) return
        uiBuilt = true
        overlayRoot.removeAllViews()

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setPadding(dp(14), dp(26), dp(14), dp(14))
        }

        // Top Navigation Bar — strictly 3 main items: Search, Likes (with count), Feed (+ compact close)
        val topNavRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(44)
            ).apply { bottomMargin = dp(12) }
        }

        val tabsPill = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24).toFloat()
                setColor(Color.parseColor("#7A0E1523"))
                setStroke(dp(1), Color.parseColor("#36FFFFFF"))
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f).apply {
                marginEnd = dp(8)
            }
        }

        val searchTabPair = buildTopTab(R.drawable.ic_nav_search, "Search") {
            switchTab(MusicTab.SEARCH)
            searchInput.requestFocus()
            showKeyboard(searchInput)
        }
        tabSearchBtn = searchTabPair.first
        tabSearchText = searchTabPair.second

        val likesTabPair = buildTopTab(R.drawable.ic_music_heart_filled, "Likes ${store.getLikedTrackCount()}") {
            hideKeyboard()
            switchTab(MusicTab.LIKES)
        }
        tabLikesBtn = likesTabPair.first
        tabLikesText = likesTabPair.second

        val feedTabPair = buildTopTab(R.drawable.ic_music_note, "Feed") {
            hideKeyboard()
            switchTab(MusicTab.FEED)
        }
        tabFeedBtn = feedTabPair.first
        tabFeedText = feedTabPair.second

        tabsPill.addView(tabSearchBtn)
        tabsPill.addView(tabLikesBtn)
        tabsPill.addView(tabFeedBtn)

        val closeBtn = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_nav_close)
            setColorFilter(Color.WHITE)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(11), dp(11), dp(11), dp(11))
            contentDescription = "Minimize YouTube Music"
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#7A0E1523"))
                setStroke(dp(1), Color.parseColor("#36FFFFFF"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
            setOnClickListener { closeOverlay() }
        }

        topNavRow.addView(tabsPill)
        topNavRow.addView(closeBtn)
        root.addView(topNavRow)

        // Search Bar (shown on Search tab)
        searchBarContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), 0, dp(8), 0)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(46)
            ).apply { bottomMargin = dp(10) }
            visibility = View.GONE
        }

        val searchIcon = ImageView(activity).apply {
            setImageResource(R.drawable.ic_nav_search)
            setColorFilter(Color.parseColor("#CBD5E1"))
            layoutParams = LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginEnd = dp(10) }
        }

        searchInput = EditText(activity).apply {
            hint = "Search songs, artists on YouTube..."
            setHintTextColor(Color.parseColor("#94A3B8"))
            setTextColor(Color.WHITE)
            textSize = 14f
            background = null
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            setOnEditorActionListener { _, actionId, event ->
                val enter = actionId == EditorInfo.IME_ACTION_SEARCH ||
                    (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
                if (enter) {
                    performSearch(text.toString())
                    true
                } else {
                    false
                }
            }
        }

        val searchGoBtn = TextView(activity).apply {
            text = "Go"
            textSize = 12.5f
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(7), dp(14), dp(7))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(accentColor)
            }
            setOnClickListener { performSearch(searchInput.text.toString()) }
        }

        searchBarContainer.addView(searchIcon)
        searchBarContainer.addView(searchInput)
        searchBarContainer.addView(searchGoBtn)
        root.addView(searchBarContainer)

        // Mood Pills Strip (shown on Feed tab)
        moodStripScroll = HorizontalScrollView(activity).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        moodStripContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        moodStripScroll.addView(moodStripContainer)
        root.addView(moodStripScroll)

        // Slim loading indicator
        loadingBar = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(3)
            ).apply { bottomMargin = dp(6) }
            visibility = View.GONE
        }
        root.addView(loadingBar)

        // Content List
        val contentFrame = FrameLayout(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        listLayoutManager = LinearLayoutManager(activity)
        trackAdapter = TrackListAdapter()
        listRecyclerView = RecyclerView(activity).apply {
            layoutManager = listLayoutManager
            adapter = trackAdapter
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            setPadding(0, dp(2), 0, dp(20))
            itemAnimator = null
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    super.onScrolled(recyclerView, dx, dy)
                    val total = listLayoutManager.itemCount
                    val lastVisible = listLayoutManager.findLastVisibleItemPosition()
                    if (total > 0 && lastVisible >= total - 12) {
                        maybeTriggerLoadMore()
                    }
                }
            })
        }

        emptyStateText = TextView(activity).apply {
            textSize = 13.5f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(dp(24), dp(40), dp(24), dp(24))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply { gravity = Gravity.CENTER }
            visibility = View.GONE
        }

        contentFrame.addView(listRecyclerView)
        contentFrame.addView(emptyStateText)
        root.addView(contentFrame)

        // In-App Spotify-Style Persistent Mini Playback Bar
        inAppBar = buildInAppPlaybackBar()
        root.addView(inAppBar)

        overlayRoot.addView(root)

        // Full-Screen Spotify-Style Now Playing Sheet
        nowPlayingSheet = buildNowPlayingSheet()
        nowPlayingSheet.visibility = View.GONE
        overlayRoot.addView(nowPlayingSheet)
    }

    private fun buildTopTab(iconRes: Int, label: String, onClick: () -> Unit): Pair<LinearLayout, TextView> {
        val tab = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(6), dp(8), dp(6))
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            setOnClickListener { onClick() }
        }
        val icon = ImageView(activity).apply {
            setImageResource(iconRes)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(15), dp(15)).apply { marginEnd = dp(5) }
        }
        val text = TextView(activity).apply {
            text = label
            textSize = 12f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
        }
        tab.addView(icon)
        tab.addView(text)
        return tab to text
    }

    private fun buildInAppPlaybackBar(): LinearLayout {
        val outer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            clipToOutline = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
            visibility = View.GONE
            setOnClickListener { openNowPlayingSheet() }
        }

        inAppProgress = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            progress = 0
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(2)
            )
            progressDrawable.setColorFilter(accentColor, android.graphics.PorterDuff.Mode.SRC_IN)
        }

        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(8), dp(8))
        }

        val artFrame = FrameLayout(activity).apply {
            clipToOutline = true
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10).toFloat()
                setColor(Color.parseColor("#1E293B"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(10) }
        }
        inAppThumb = ImageView(activity).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageResource(R.drawable.ic_youtube_music)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        artFrame.addView(inAppThumb)

        val meta = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        inAppTitle = TextView(activity).apply {
            textSize = 13f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
        }
        inAppArtist = TextView(activity).apply {
            textSize = 11f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(Color.parseColor("#CBD5E1"))
        }
        meta.addView(inAppTitle)
        meta.addView(inAppArtist)

        inAppLikeBtn = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_music_heart)
            background = null
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36))
            setOnClickListener { currentTrack?.let { toggleLike(it) } }
        }

        inAppPlayBtn = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_music_play)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(9), dp(9), dp(9), dp(9))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accentColor)
            }
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginStart = dp(4) }
            setOnClickListener { togglePlayPause() }
        }

        inAppNextBtn = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_music_next)
            background = null
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginStart = dp(2) }
            setOnClickListener { playNext() }
        }

        row.addView(artFrame)
        row.addView(meta)
        row.addView(inAppLikeBtn)
        row.addView(inAppPlayBtn)
        row.addView(inAppNextBtn)

        outer.addView(inAppProgress)
        outer.addView(row)
        return outer
    }

    private fun buildNowPlayingSheet(): FrameLayout {
        val sheet = FrameLayout(activity).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            isClickable = true
            isFocusable = true
        }

        val col = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(32), dp(24), dp(28))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        // Top Bar of Now Playing
        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(20) }
        }

        val downBtn = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_nav_close)
            setColorFilter(Color.WHITE)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#33FFFFFF"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(38))
            setOnClickListener { closeNowPlayingSheet() }
        }

        val playingLabelCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        playingLabelCol.addView(TextView(activity).apply {
            text = "NOW PLAYING · AD-FREE"
            textSize = 10.5f
            letterSpacing = 0.08f
            setTextColor(Color.parseColor("#CBD5E1"))
            setTypeface(typeface, Typeface.BOLD)
        })
        npStatusPill = TextView(activity).apply {
            text = "YouTube Music Audio"
            textSize = 11.5f
            setTextColor(accentColor)
            setTypeface(typeface, Typeface.BOLD)
        }
        playingLabelCol.addView(npStatusPill)

        npLikeCountLabel = TextView(activity).apply {
            text = "♥ ${store.getLikedTrackCount()}"
            textSize = 12f
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(10), dp(5), dp(10), dp(5))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
                setColor(Color.parseColor("#2AFFFFFF"))
            }
            setOnClickListener {
                closeNowPlayingSheet()
                switchTab(MusicTab.LIKES)
            }
        }

        header.addView(downBtn)
        header.addView(playingLabelCol)
        header.addView(npLikeCountLabel)
        col.addView(header)

        col.addView(View(activity).apply {
            layoutParams = LinearLayout.LayoutParams(0, 0, 1f)
        })

        // Large Spotify-Style Square Album Artwork
        val artCard = FrameLayout(activity).apply {
            clipToOutline = true
            elevation = dp(16).toFloat()
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24).toFloat()
                setColor(Color.parseColor("#111827"))
                setStroke(dp(1), Color.parseColor("#38FFFFFF"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(278), dp(278)).apply {
                bottomMargin = dp(26)
            }
        }
        npArt = ImageView(activity).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageResource(R.drawable.ic_youtube_music)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        artCard.addView(npArt)
        col.addView(artCard)

        // Title + Artist + Like Button
        val infoRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(16) }
        }
        val titleCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        npTitle = TextView(activity).apply {
            text = "Pick a song"
            textSize = 20f
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
        }
        npArtist = TextView(activity).apply {
            text = "YouTube Music"
            textSize = 14f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(Color.parseColor("#CBD5E1"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4) }
        }
        titleCol.addView(npTitle)
        titleCol.addView(npArtist)

        npLikeBtn = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_music_heart)
            background = null
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(dp(46), dp(46)).apply { marginStart = dp(10) }
            setOnClickListener { currentTrack?.let { toggleLike(it) } }
        }

        infoRow.addView(titleCol)
        infoRow.addView(npLikeBtn)
        col.addView(infoRow)

        // Interactive SeekBar
        npSeekBar = SeekBar(activity).apply {
            max = 100
            progress = 0
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            progressDrawable.setColorFilter(accentColor, android.graphics.PorterDuff.Mode.SRC_IN)
            thumb.setColorFilter(Color.WHITE, android.graphics.PorterDuff.Mode.SRC_IN)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        npCurrentTime.text = YouTubeMusicEngine.formatTime(progress)
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {
                    isUserSeeking = true
                }
                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    isUserSeeking = false
                    val sec = seekBar?.progress ?: 0
                    currentSec = sec
                    seekAudioTo(sec)
                }
            })
        }
        col.addView(npSeekBar)

        val timeRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(2)
                bottomMargin = dp(20)
            }
        }
        npCurrentTime = TextView(activity).apply {
            text = "0:00"
            textSize = 11.5f
            setTextColor(Color.parseColor("#94A3B8"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        npTotalTime = TextView(activity).apply {
            text = "0:00"
            textSize = 11.5f
            setTextColor(Color.parseColor("#94A3B8"))
        }
        timeRow.addView(npCurrentTime)
        timeRow.addView(npTotalTime)
        col.addView(timeRow)

        // Spotify-Style Controls Row
        val controls = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        npShuffleBtn = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_music_shuffle)
            background = null
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
            setOnClickListener {
                shuffleEnabled = !shuffleEnabled
                updatePlaybackViews()
                Toast.makeText(activity, if (shuffleEnabled) "Shuffle ON" else "Shuffle OFF", Toast.LENGTH_SHORT).show()
            }
        }

        npPrevBtn = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_music_prev)
            background = null
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = LinearLayout.LayoutParams(dp(50), dp(50)).apply {
                marginStart = dp(12)
                marginEnd = dp(14)
            }
            setOnClickListener { playPrev() }
        }

        npPlayBtn = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_music_play)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(18), dp(18), dp(18), dp(18))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accentColor)
            }
            elevation = dp(8).toFloat()
            layoutParams = LinearLayout.LayoutParams(dp(70), dp(70))
            setOnClickListener { togglePlayPause() }
        }

        npNextBtn = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_music_next)
            background = null
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = LinearLayout.LayoutParams(dp(50), dp(50)).apply {
                marginStart = dp(14)
                marginEnd = dp(12)
            }
            setOnClickListener { playNext() }
        }

        val repeatWrap = FrameLayout(activity).apply {
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
        }
        npRepeatBtn = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_music_repeat)
            background = null
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setOnClickListener {
                repeatMode = (repeatMode + 1) % 3
                updatePlaybackViews()
                val label = when (repeatMode) {
                    1 -> "Repeat All"
                    2 -> "Repeat One"
                    else -> "Repeat OFF"
                }
                Toast.makeText(activity, label, Toast.LENGTH_SHORT).show()
            }
        }
        npRepeatOneBadge = TextView(activity).apply {
            text = "1"
            textSize = 9f
            setTextColor(accentColor)
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.TOP or Gravity.END
                topMargin = dp(4)
                marginEnd = dp(4)
            }
            visibility = View.GONE
        }
        repeatWrap.addView(npRepeatBtn)
        repeatWrap.addView(npRepeatOneBadge)

        controls.addView(npShuffleBtn)
        controls.addView(npPrevBtn)
        controls.addView(npPlayBtn)
        controls.addView(npNextBtn)
        controls.addView(repeatWrap)
        col.addView(controls)

        col.addView(View(activity).apply {
            layoutParams = LinearLayout.LayoutParams(0, 0, 1f)
        })

        sheet.addView(col)
        return sheet
    }

    private fun openNowPlayingSheet() {
        if (currentTrack == null) return
        hideKeyboard()
        isNowPlayingOpen = true
        updatePlaybackViews()
        nowPlayingSheet.alpha = 0f
        nowPlayingSheet.translationY = dp(40).toFloat()
        nowPlayingSheet.visibility = View.VISIBLE
        nowPlayingSheet.bringToFront()
        nowPlayingSheet.animate().alpha(1f).translationY(0f).setDuration(180).start()
    }

    private fun closeNowPlayingSheet() {
        if (!isNowPlayingOpen) return
        nowPlayingSheet.animate().alpha(0f).translationY(dp(40).toFloat()).setDuration(140).withEndAction {
            nowPlayingSheet.visibility = View.GONE
            isNowPlayingOpen = false
        }.start()
    }

    private fun switchTab(tab: MusicTab) {
        activeTab = tab
        updateTopNavUi()
        renderActiveTab()
        if (tab == MusicTab.FEED && feedTracks.isEmpty() && !isLoadingFeed) {
            fetchFeed(activeMood)
        }
    }

    private fun updateTopNavUi() {
        val likeCount = store.getLikedTrackCount()
        tabLikesText.text = if (likeCount > 0) "Likes $likeCount" else "Likes"
        npLikeCountLabel.text = "♥ $likeCount"

        fun styleTab(btn: LinearLayout, text: TextView, selected: Boolean) {
            btn.background = if (selected) {
                GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(18).toFloat()
                    setColor(accentColor)
                }
            } else null
            text.setTextColor(if (selected) Color.WHITE else Color.parseColor("#CBD5E1"))
        }

        styleTab(tabSearchBtn, tabSearchText, activeTab == MusicTab.SEARCH)
        styleTab(tabLikesBtn, tabLikesText, activeTab == MusicTab.LIKES)
        styleTab(tabFeedBtn, tabFeedText, activeTab == MusicTab.FEED)

        searchBarContainer.visibility = if (activeTab == MusicTab.SEARCH) View.VISIBLE else View.GONE
        moodStripScroll.visibility = if (activeTab == MusicTab.FEED) View.VISIBLE else View.GONE
        if (activeTab == MusicTab.FEED) renderMoodPills()
    }

    private fun renderMoodPills() {
        moodStripContainer.removeAllViews()
        YouTubeMusicEngine.feedMoods.forEach { (label, _) ->
            val selected = label == activeMood
            val pill = TextView(activity).apply {
                text = label
                textSize = 12f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(if (selected) Color.WHITE else Color.parseColor("#E2E8F0"))
                setPadding(dp(14), dp(7), dp(14), dp(7))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(999).toFloat()
                    setColor(if (selected) accentColor else Color.parseColor("#660E1523"))
                    setStroke(dp(1), if (selected) accentColor else Color.parseColor("#33FFFFFF"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(8) }
                setOnClickListener {
                    if (activeMood != label || feedTracks.isEmpty()) {
                        activeMood = label
                        renderMoodPills()
                        fetchFeed(label)
                    }
                }
            }
            moodStripContainer.addView(pill)
        }
    }

    private fun maybeTriggerLoadMore() {
        when (activeTab) {
            MusicTab.FEED -> {
                if (!isLoadingFeed && !isLoadingMoreFeed && feedHasMore && feedTracks.isNotEmpty() && feedLoadMoreError == null) {
                    loadMoreFeed()
                }
            }
            MusicTab.SEARCH -> {
                if (!isLoadingSearch && !isLoadingMoreSearch && searchHasMore && searchTracks.isNotEmpty() && searchLoadMoreError == null) {
                    loadMoreSearch()
                }
            }
            MusicTab.LIKES -> Unit
        }
    }

    private fun prioritizeFreshTracks(tracks: List<MusicTrack>, previouslySeen: Set<String>): List<MusicTrack> {
        if (tracks.isEmpty()) return tracks
        val fresh = ArrayList<MusicTrack>()
        val seen = ArrayList<MusicTrack>()
        tracks.forEach { t ->
            if (previouslySeen.contains(t.videoId)) seen.add(t) else fresh.add(t)
        }
        val rng = java.util.Random(System.nanoTime())
        if (fresh.size > 1) java.util.Collections.shuffle(fresh, rng)
        if (seen.size > 1) java.util.Collections.shuffle(seen, rng)
        val merged = ArrayList<MusicTrack>(tracks.size)
        merged.addAll(fresh)
        merged.addAll(seen)
        return merged
    }

    private fun fetchFeed(mood: String) {
        val gen = ++feedGeneration
        isLoadingFeed = true
        isLoadingMoreFeed = false
        feedError = null
        feedLoadMoreError = null
        feedTracks.clear()
        feedSeenIds.clear()
        feedContinuationToken = null
        feedSeedQueries = if (mood == "Trending") store.getYouTubeSearchHistory() else emptyList()
        val poolSize = YouTubeMusicEngine.feedQueryCount(mood, feedSeedQueries)
        val startQueryIdx = store.nextMusicQueryIndex(mood, poolSize)
        feedQueryIndex = startQueryIdx
        feedHasMore = true
        feedEmptyStreak = 0
        lastFeedFetchAtMs = System.currentTimeMillis()
        val previouslySeen = store.getSeenMusicTrackIds()
        if (activeTab == MusicTab.FEED) {
            listRecyclerView.scrollToPosition(0)
            renderActiveTab()
        }
        YouTubeMusicEngine.loadFeedPage(
            moodLabel = mood,
            continuationToken = null,
            queryIndex = startQueryIdx,
            limit = 40,
            extraSeedQueries = feedSeedQueries
        ) { page ->
            if (gen != feedGeneration) return@loadFeedPage
            isLoadingFeed = false
            val ordered = prioritizeFreshTracks(page.tracks, previouslySeen)
            val added = appendUniqueTracks(feedTracks, feedSeenIds, ordered)
            if (feedTracks.isNotEmpty()) {
                store.recordSeenMusicTrackIds(feedTracks.take(18).map { it.videoId })
            }
            feedContinuationToken = page.continuationToken
            feedQueryIndex = page.nextQueryIndex
            feedHasMore = page.hasMore
            feedError = if (feedTracks.isEmpty()) page.error ?: "No songs found" else null
            if (activeTab == MusicTab.FEED) renderActiveTab()
            // Always auto-load more if first page didn't fill screen deeply enough
            if (feedHasMore && (feedTracks.size < 24 || !listRecyclerView.canScrollVertically(1))) {
                if (added > 0 || feedEmptyStreak < 3) {
                    if (added == 0) feedEmptyStreak += 1 else feedEmptyStreak = 0
                    loadMoreFeed()
                }
            }
        }
    }

    private fun loadMoreFeed() {
        if (isLoadingFeed || isLoadingMoreFeed || !feedHasMore) return
        val gen = feedGeneration
        val mood = activeMood
        isLoadingMoreFeed = true
        feedLoadMoreError = null
        if (activeTab == MusicTab.FEED) updateFooterOnly()

        YouTubeMusicEngine.loadFeedPage(
            moodLabel = mood,
            continuationToken = feedContinuationToken,
            queryIndex = feedQueryIndex,
            limit = 40,
            extraSeedQueries = feedSeedQueries
        ) { page ->
            if (gen != feedGeneration) return@loadFeedPage
            isLoadingMoreFeed = false
            feedContinuationToken = page.continuationToken
            feedQueryIndex = page.nextQueryIndex
            feedHasMore = page.hasMore

            if (page.error != null && page.tracks.isEmpty()) {
                feedLoadMoreError = page.error
                if (activeTab == MusicTab.FEED) updateFooterOnly()
                return@loadFeedPage
            }

            val addedTracks = mutableListOf<MusicTrack>()
            page.tracks.forEach { t ->
                if (feedSeenIds.add(t.videoId)) {
                    feedTracks.add(t)
                    addedTracks.add(t)
                }
            }

            // Keep active playback queue synced seamlessly when playing from this feed mood
            if (addedTracks.isNotEmpty() && queueSource == QueueSource.FEED && queueMood == mood) {
                queue.addAll(addedTracks)
            }

            if (addedTracks.isEmpty()) {
                feedEmptyStreak += 1
                if (feedEmptyStreak <= 4 && feedHasMore) {
                    // Rotate cleanly to next sub-query without bothering the user
                    feedContinuationToken = null
                    if (activeTab == MusicTab.FEED) updateFooterOnly()
                    loadMoreFeed()
                    return@loadFeedPage
                } else {
                    feedEmptyStreak = 0
                }
            } else {
                feedEmptyStreak = 0
            }

            if (activeTab == MusicTab.FEED) {
                if (addedTracks.isNotEmpty()) {
                    appendTracksToRecycler(addedTracks, QueueSource.FEED, feedTracks)
                } else {
                    updateFooterOnly()
                }
                // Keep auto-loading right away if the viewport is still short or near the bottom
                listRecyclerView.post {
                    if (gen != feedGeneration || activeTab != MusicTab.FEED) return@post
                    val total = listLayoutManager.itemCount
                    val lastVis = listLayoutManager.findLastVisibleItemPosition()
                    if (feedHasMore && feedLoadMoreError == null &&
                        (feedTracks.size < 24 || !listRecyclerView.canScrollVertically(1) || lastVis >= total - 10)
                    ) {
                        loadMoreFeed()
                    }
                }
            }
        }
    }

    private fun performSearch(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        hideKeyboard()
        val gen = ++searchGeneration
        lastSearchQuery = clean
        isLoadingSearch = true
        isLoadingMoreSearch = false
        searchError = null
        searchLoadMoreError = null
        searchTracks.clear()
        searchSeenIds.clear()
        searchContinuationToken = null
        searchHasMore = false
        if (activeTab == MusicTab.SEARCH) {
            listRecyclerView.scrollToPosition(0)
            renderActiveTab()
        }
        YouTubeMusicEngine.searchPage(clean, continuationToken = null, limit = 40) { page ->
            if (gen != searchGeneration) return@searchPage
            isLoadingSearch = false
            appendUniqueTracks(searchTracks, searchSeenIds, page.tracks)
            searchContinuationToken = page.continuationToken
            searchHasMore = page.hasMore
            searchError = if (searchTracks.isEmpty()) page.error ?: "No songs found" else null
            if (activeTab == MusicTab.SEARCH) renderActiveTab()
            if (searchHasMore && searchTracks.size < 20) {
                loadMoreSearch()
            }
        }
    }

    private fun loadMoreSearch() {
        if (isLoadingSearch || isLoadingMoreSearch || !searchHasMore || lastSearchQuery.isBlank()) return
        val gen = searchGeneration
        val q = lastSearchQuery
        isLoadingMoreSearch = true
        searchLoadMoreError = null
        if (activeTab == MusicTab.SEARCH) updateFooterOnly()

        YouTubeMusicEngine.searchPage(q, continuationToken = searchContinuationToken, limit = 40) { page ->
            if (gen != searchGeneration) return@searchPage
            isLoadingMoreSearch = false
            searchContinuationToken = page.continuationToken
            searchHasMore = page.hasMore

            if (page.error != null && page.tracks.isEmpty()) {
                searchLoadMoreError = page.error
                if (activeTab == MusicTab.SEARCH) updateFooterOnly()
                return@searchPage
            }

            val addedTracks = mutableListOf<MusicTrack>()
            page.tracks.forEach { t ->
                if (searchSeenIds.add(t.videoId)) {
                    searchTracks.add(t)
                    addedTracks.add(t)
                }
            }

            if (addedTracks.isNotEmpty() && queueSource == QueueSource.SEARCH && queueSearchQuery == q) {
                queue.addAll(addedTracks)
            }

            if (activeTab == MusicTab.SEARCH) {
                if (addedTracks.isNotEmpty()) {
                    appendTracksToRecycler(addedTracks, QueueSource.SEARCH, searchTracks)
                } else {
                    updateFooterOnly()
                }
            }
        }
    }

    private fun appendUniqueTracks(
        target: MutableList<MusicTrack>,
        seen: HashSet<String>,
        incoming: List<MusicTrack>
    ): Int {
        var added = 0
        incoming.forEach { track ->
            if (seen.add(track.videoId)) {
                target.add(track)
                added += 1
            }
        }
        return added
    }

    private fun currentFeedHeaderLabel(): String =
        if (activeMood == "Trending") "Fresh Picks · ${feedTracks.size} songs" else "$activeMood · ${feedTracks.size} songs"

    private fun currentSearchHeaderLabel(): String =
        "Results · \"$lastSearchQuery\" (${searchTracks.size})"

    private fun appendTracksToRecycler(
        addedTracks: List<MusicTrack>,
        sourceType: QueueSource,
        backingList: List<MusicTrack>
    ) {
        if (!uiBuilt) return
        val footerIdx = listItems.indexOfLast { it is ListItem.Footer }
        val startIndexInBacking = backingList.size - addedTracks.size
        val newRows = addedTracks.mapIndexed { offset, track ->
            ListItem.TrackRow(track, backingList, startIndexInBacking + offset, sourceType)
        }
        if (footerIdx >= 0) {
            listItems.addAll(footerIdx, newRows)
            trackAdapter.notifyItemRangeInserted(footerIdx, newRows.size)
        } else {
            val insertAt = listItems.size
            listItems.addAll(newRows)
            trackAdapter.notifyItemRangeInserted(insertAt, newRows.size)
        }
        // Update live count in the matching section header without resetting scroll
        val headerLabel = if (sourceType == QueueSource.FEED) currentFeedHeaderLabel() else currentSearchHeaderLabel()
        val headerIdx = listItems.indexOfLast { it is ListItem.Header }
        if (headerIdx >= 0) {
            listItems[headerIdx] = ListItem.Header(headerLabel)
            trackAdapter.notifyItemChanged(headerIdx)
        }
        updateFooterOnly()
    }

    private fun updateFooterOnly() {
        if (!uiBuilt) return
        val footerIdx = listItems.indexOfLast { it is ListItem.Footer }
        val footer = buildCurrentFooter() ?: return
        if (footerIdx >= 0) {
            listItems[footerIdx] = footer
            trackAdapter.notifyItemChanged(footerIdx)
        } else {
            listItems.add(footer)
            trackAdapter.notifyItemInserted(listItems.size - 1)
        }
    }

    private fun buildCurrentFooter(): ListItem.Footer? = when (activeTab) {
        MusicTab.FEED -> if (feedTracks.isNotEmpty()) {
            ListItem.Footer(
                isLoading = isLoadingMoreFeed,
                errorText = feedLoadMoreError,
                loadedCount = feedTracks.size,
                hasMore = feedHasMore
            )
        } else null
        MusicTab.SEARCH -> if (searchTracks.isNotEmpty()) {
            ListItem.Footer(
                isLoading = isLoadingMoreSearch,
                errorText = searchLoadMoreError,
                loadedCount = searchTracks.size,
                hasMore = searchHasMore
            )
        } else null
        MusicTab.LIKES -> null
    }

    private fun renderActiveTab() {
        listItems.clear()
        when (activeTab) {
            MusicTab.FEED -> {
                loadingBar.visibility = if (isLoadingFeed) View.VISIBLE else View.GONE
                if (isLoadingFeed && feedTracks.isEmpty()) {
                    trackAdapter.notifyDataSetChanged()
                    showEmpty("Loading $activeMood music from YouTube...")
                    return
                }
                if (feedTracks.isEmpty()) {
                    trackAdapter.notifyDataSetChanged()
                    showEmpty(feedError ?: "Tap a mood above to load music")
                    return
                }
                hideEmpty()
                listItems.add(ListItem.Header(currentFeedHeaderLabel()))
                feedTracks.forEachIndexed { idx, track ->
                    listItems.add(ListItem.TrackRow(track, feedTracks, idx, QueueSource.FEED))
                }
                val recent = store.getRecentMusicTracks().take(6)
                if (recent.isNotEmpty() && activeMood == "Trending") {
                    listItems.add(ListItem.Header("Recently Played"))
                    recent.forEachIndexed { idx, track ->
                        listItems.add(ListItem.TrackRow(track, recent, idx, QueueSource.RECENT))
                    }
                }
                buildCurrentFooter()?.let { listItems.add(it) }
            }

            MusicTab.SEARCH -> {
                loadingBar.visibility = if (isLoadingSearch) View.VISIBLE else View.GONE
                if (isLoadingSearch) {
                    trackAdapter.notifyDataSetChanged()
                    showEmpty("Searching YouTube for \"$lastSearchQuery\"...")
                    return
                }
                if (searchTracks.isEmpty()) {
                    trackAdapter.notifyDataSetChanged()
                    val hint = if (lastSearchQuery.isBlank()) {
                        "Search any song, singer, or mood\nAd-free Spotify-style audio from real YouTube"
                    } else {
                        searchError ?: "No songs found for \"$lastSearchQuery\""
                    }
                    showEmpty(hint)
                    return
                }
                hideEmpty()
                listItems.add(ListItem.Header(currentSearchHeaderLabel()))
                searchTracks.forEachIndexed { idx, track ->
                    listItems.add(ListItem.TrackRow(track, searchTracks, idx, QueueSource.SEARCH))
                }
                buildCurrentFooter()?.let { listItems.add(it) }
            }

            MusicTab.LIKES -> {
                loadingBar.visibility = View.GONE
                val liked = store.getLikedTracks()
                if (liked.isEmpty()) {
                    trackAdapter.notifyDataSetChanged()
                    showEmpty("No liked songs yet.\nTap the heart ♥ on any song to save it here.")
                    return
                }
                hideEmpty()
                listItems.add(ListItem.Header("Liked Songs (${liked.size})"))
                liked.forEachIndexed { idx, track ->
                    listItems.add(ListItem.TrackRow(track, liked, idx, QueueSource.LIKES))
                }
            }
        }
        trackAdapter.notifyDataSetChanged()
    }

    private fun showEmpty(text: String) {
        emptyStateText.text = text
        emptyStateText.visibility = View.VISIBLE
    }

    private fun hideEmpty() {
        emptyStateText.visibility = View.GONE
    }

    private fun notifyTrackUpdated(videoId: String?) {
        if (videoId.isNullOrBlank() || !uiBuilt) return
        listItems.forEachIndexed { idx, item ->
            if (item is ListItem.TrackRow && item.track.videoId == videoId) {
                trackAdapter.notifyItemChanged(idx)
            }
        }
    }

    private inner class TrackListAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        private val typeHeader = 0
        private val typeTrack = 1
        private val typeFooter = 2

        override fun getItemCount(): Int = listItems.size

        override fun getItemViewType(position: Int): Int = when (listItems[position]) {
            is ListItem.Header -> typeHeader
            is ListItem.TrackRow -> typeTrack
            is ListItem.Footer -> typeFooter
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            return when (viewType) {
                typeHeader -> HeaderVH(TextView(activity).apply {
                    textSize = 12.5f
                    setTextColor(Color.parseColor("#E2E8F0"))
                    setTypeface(typeface, Typeface.BOLD)
                    setPadding(dp(4), dp(8), dp(4), dp(8))
                    layoutParams = RecyclerView.LayoutParams(
                        RecyclerView.LayoutParams.MATCH_PARENT,
                        RecyclerView.LayoutParams.WRAP_CONTENT
                    )
                })
                typeFooter -> {
                    val wrap = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER
                        setPadding(dp(14), dp(14), dp(14), dp(14))
                        layoutParams = RecyclerView.LayoutParams(
                            RecyclerView.LayoutParams.MATCH_PARENT,
                            RecyclerView.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = dp(4) }
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = dp(14).toFloat()
                            setColor(Color.parseColor("#440E1523"))
                            setStroke(dp(1), Color.parseColor("#22FFFFFF"))
                        }
                    }
                    val spinner = ProgressBar(activity).apply {
                        isIndeterminate = true
                        layoutParams = LinearLayout.LayoutParams(dp(18), dp(18)).apply {
                            marginEnd = dp(10)
                        }
                    }
                    val label = TextView(activity).apply {
                        textSize = 12f
                        setTextColor(Color.parseColor("#CBD5E1"))
                        setTypeface(typeface, Typeface.BOLD)
                    }
                    wrap.addView(spinner)
                    wrap.addView(label)
                    FooterVH(wrap, spinner, label)
                }
                else -> {
                    val row = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(10), dp(9), dp(8), dp(9))
                        layoutParams = RecyclerView.LayoutParams(
                            RecyclerView.LayoutParams.MATCH_PARENT,
                            RecyclerView.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = dp(8) }
                        isClickable = true
                        isFocusable = true
                    }

                    val artFrame = FrameLayout(activity).apply {
                        clipToOutline = true
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = dp(10).toFloat()
                            setColor(Color.parseColor("#1E293B"))
                        }
                        layoutParams = LinearLayout.LayoutParams(dp(50), dp(50)).apply { marginEnd = dp(12) }
                    }
                    val thumb = ImageView(activity).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        layoutParams = FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT
                        )
                    }
                    artFrame.addView(thumb)

                    val meta = LinearLayout(activity).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    }
                    val title = TextView(activity).apply {
                        textSize = 13.5f
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        setTypeface(typeface, Typeface.BOLD)
                    }
                    val subtitle = TextView(activity).apply {
                        textSize = 11.5f
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        setTextColor(Color.parseColor("#CBD5E1"))
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = dp(2) }
                    }
                    meta.addView(title)
                    meta.addView(subtitle)

                    val heartBtn = ImageButton(activity).apply {
                        background = null
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        setPadding(dp(8), dp(8), dp(8), dp(8))
                        contentDescription = "Like song"
                        layoutParams = LinearLayout.LayoutParams(dp(38), dp(38))
                    }

                    row.addView(artFrame)
                    row.addView(meta)
                    row.addView(heartBtn)
                    TrackVH(row, thumb, title, subtitle, heartBtn)
                }
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (val item = listItems[position]) {
                is ListItem.Header -> (holder as HeaderVH).text.text = item.title
                is ListItem.Footer -> {
                    val vh = holder as FooterVH
                    val autoReady = item.hasMore && item.errorText == null
                    vh.spinner.visibility = if (item.isLoading || autoReady) View.VISIBLE else View.GONE
                    vh.label.text = when {
                        item.isLoading -> "Loading more songs... (${item.loadedCount} loaded)"
                        item.errorText != null -> "Couldn't load more · Tap to retry"
                        item.hasMore -> "Loading more songs... (${item.loadedCount} loaded)"
                        else -> "All ${item.loadedCount} songs loaded"
                    }
                    // Auto-trigger loading whenever the footer enters view (no manual tap needed!)
                    if (autoReady && !item.isLoading) {
                        vh.root.post {
                            if (activeTab == MusicTab.FEED && !isLoadingFeed && !isLoadingMoreFeed && feedHasMore && feedLoadMoreError == null) {
                                loadMoreFeed()
                            } else if (activeTab == MusicTab.SEARCH && !isLoadingSearch && !isLoadingMoreSearch && searchHasMore && searchLoadMoreError == null) {
                                loadMoreSearch()
                            }
                        }
                    }
                    vh.root.setOnClickListener {
                        if (activeTab == MusicTab.FEED && !isLoadingMoreFeed && feedHasMore) {
                            feedLoadMoreError = null
                            loadMoreFeed()
                        } else if (activeTab == MusicTab.SEARCH && !isLoadingMoreSearch && searchHasMore) {
                            searchLoadMoreError = null
                            loadMoreSearch()
                        }
                    }
                }
                is ListItem.TrackRow -> {
                    val vh = holder as TrackVH
                    val track = item.track
                    val isCurrent = currentTrack?.videoId == track.videoId
                    val hasWp = hasWallpaperProvider()
                    vh.root.background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(15).toFloat()
                        setColor(
                            when {
                                isCurrent -> Color.parseColor("#59FF2E5B")
                                hasWp -> Color.parseColor("#660E1523")
                                else -> Color.parseColor("#E6111827")
                            }
                        )
                        setStroke(
                            dp(1),
                            if (isCurrent) accentColor else Color.parseColor("#2BFFFFFF")
                        )
                    }
                    vh.title.text = track.title
                    vh.title.setTextColor(if (isCurrent) Color.WHITE else Color.parseColor("#F1F5F9"))
                    vh.subtitle.text = if (track.duration.isNotBlank()) "${track.artist} · ${track.duration}" else track.artist
                    YouTubeMusicEngine.loadThumbnail(track.thumbnailUrl, vh.thumb)
                    val liked = store.isTrackLiked(track.videoId)
                    vh.heart.setImageResource(if (liked) R.drawable.ic_music_heart_filled else R.drawable.ic_music_heart)
                    vh.heart.setOnClickListener { toggleLike(track) }
                    vh.root.setOnClickListener {
                        playTrackFromList(item.sourceList, item.sourceIndex, openSheet = false, sourceType = item.sourceType)
                    }
                }
            }
        }
    }

    private class HeaderVH(val text: TextView) : RecyclerView.ViewHolder(text)
    private class FooterVH(val root: LinearLayout, val spinner: ProgressBar, val label: TextView) : RecyclerView.ViewHolder(root)
    private class TrackVH(
        val root: LinearLayout,
        val thumb: ImageView,
        val title: TextView,
        val subtitle: TextView,
        val heart: ImageButton
    ) : RecyclerView.ViewHolder(root)

    private fun toggleLike(track: MusicTrack) {
        val nowLiked = store.toggleLikedTrack(track)
        updateTopNavUi()
        updatePlaybackViews()
        if (activeTab == MusicTab.LIKES) {
            renderActiveTab()
        } else {
            notifyTrackUpdated(track.videoId)
        }
        Toast.makeText(
            activity,
            if (nowLiked) "Added to Likes" else "Removed from Likes",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun playTrackFromList(
        source: List<MusicTrack>,
        index: Int,
        openSheet: Boolean,
        sourceType: QueueSource = QueueSource.NONE
    ) {
        if (source.isEmpty() || index !in source.indices) return
        queue = source.toMutableList()
        queueIndex = index
        queueSource = sourceType
        queueMood = if (sourceType == QueueSource.FEED) activeMood else ""
        queueSearchQuery = if (sourceType == QueueSource.SEARCH) lastSearchQuery else ""
        playCurrentTrack()
        if (openSheet) openNowPlayingSheet()
    }

    private fun playCurrentTrack() {
        val prevId = currentTrack?.videoId
        val track = queue.getOrNull(queueIndex) ?: return
        currentTrack = track
        lastEndedVideoId = ""
        currentSec = 0
        durationSec = YouTubeMusicEngine.parseDurationSeconds(track.duration)
        isBuffering = true
        isPlaying = true
        store.recordRecentMusicTrack(track)

        ensureAudioWebView()
        val seq = ++activeSwitchSeq
        val vid = track.videoId.replace("'", "").replace("\"", "")
        if (playerHotReady) {
            // INSTANT zero-reload song switch (~0.3s) inside the already-hot YouTube player!
            audioWebView?.evaluateJavascript(
                """
                (function(){
                    window.__tbUserPaused=false;
                    if(window.__omnixSetTargetVideo) window.__omnixSetTargetVideo('$vid');
                    var p=document.querySelector('#movie_player,.html5-video-player');
                    if(p&&typeof p.loadVideoById==='function'){
                        try{
                            p.loadVideoById({videoId:'$vid',startSeconds:0,suggestedQuality:'tiny'});
                            if(typeof p.setPlaybackQualityRange==='function') p.setPlaybackQualityRange('tiny','small');
                            if(typeof p.setPlaybackQuality==='function') p.setPlaybackQuality('tiny');
                            if(typeof p.playVideo==='function') p.playVideo();
                            return 'HOT';
                        }catch(e){}
                    }
                    return 'COLD';
                })();
                """.trimIndent()
            ) { res ->
                if (seq != activeSwitchSeq) return@evaluateJavascript
                if (res == null || !res.contains("HOT")) {
                    playerHotReady = false
                    audioWebView?.loadUrl("https://m.youtube.com/watch?v=$vid&autoplay=1")
                } else {
                    // Safety check: if hot switch didn't actually start the new video in 2.6s, fallback cleanly
                    mainHandler.postDelayed({
                        if (seq != activeSwitchSeq || currentTrack?.videoId != vid) return@postDelayed
                        audioWebView?.evaluateJavascript(
                            "(function(){var p=document.querySelector('#movie_player,.html5-video-player');var v=document.querySelector('video');var id=p&&p.getVideoData?p.getVideoData().video_id:'';return (id==='$vid'&&v&&v.readyState>=1)?'OK':'FAIL';})();"
                        ) { checkRes ->
                            if (seq == activeSwitchSeq && currentTrack?.videoId == vid && (checkRes == null || !checkRes.contains("OK"))) {
                                playerHotReady = false
                                audioWebView?.loadUrl("https://m.youtube.com/watch?v=$vid&autoplay=1")
                            }
                        }
                    }, 2600L)
                }
            }
        } else {
            audioWebView?.loadUrl("https://m.youtube.com/watch?v=$vid&autoplay=1")
        }
        onRequestNotificationPermission()

        updatePlaybackViews()
        updateExternalMiniPlayer()
        notifyTrackUpdated(prevId)
        notifyTrackUpdated(track.videoId)
        emitTrackState(force = true)

        // Prefetch next batch automatically when playback nears the end of loaded queue
        if (queueIndex >= queue.size - 4) {
            if (queueSource == QueueSource.FEED && queueMood == activeMood) {
                loadMoreFeed()
            } else if (queueSource == QueueSource.SEARCH && queueSearchQuery == lastSearchQuery) {
                loadMoreSearch()
            }
        }
    }

    private fun playNext() {
        if (queue.isEmpty()) return
        queueIndex = when {
            shuffleEnabled && queue.size > 1 -> {
                var candidate = Random.nextInt(queue.size)
                if (candidate == queueIndex) candidate = (candidate + 1) % queue.size
                candidate
            }
            queueIndex + 1 < queue.size -> queueIndex + 1
            repeatMode == 1 -> 0
            else -> {
                isPlaying = false
                updatePlaybackViews()
                return
            }
        }
        playCurrentTrack()
    }

    private fun playPrev() {
        if (queue.isEmpty()) return
        if (currentSec > 4) {
            seekAudioTo(0)
            currentSec = 0
            updatePlaybackViews()
            return
        }
        queueIndex = if (queueIndex - 1 >= 0) queueIndex - 1 else queue.size - 1
        playCurrentTrack()
    }

    private fun togglePlayPause() {
        if (currentTrack == null) {
            if (feedTracks.isNotEmpty()) playTrackFromList(feedTracks, 0, openSheet = false)
            return
        }
        val targetPlay = !isPlaying
        isPlaying = targetPlay
        audioWebView?.evaluateJavascript(
            if (targetPlay) {
                "(function(){window.__tbUserPaused=false;var v=document.querySelector('video');if(v){v.muted=false;v.play().catch(function(){});}})();"
            } else {
                "(function(){window.__tbUserPaused=true;var v=document.querySelector('video');if(v){v.pause();}})();"
            },
            null
        )
        updatePlaybackViews()
        updateExternalMiniPlayer()
        emitTrackState(force = true)
    }

    private fun seekAudioTo(seconds: Int) {
        audioWebView?.evaluateJavascript(
            "(function(){var v=document.querySelector('video');if(v&&isFinite(v.duration)){v.currentTime=${seconds.coerceAtLeast(0)};}})();",
            null
        )
    }

    private fun updatePlaybackViews() {
        val track = currentTrack
        if (!uiBuilt) return
        if (track == null) {
            inAppBar.visibility = View.GONE
            return
        }
        inAppBar.visibility = View.VISIBLE
        inAppTitle.text = track.title
        inAppArtist.text = track.artist
        YouTubeMusicEngine.loadThumbnail(track.thumbnailUrl, inAppThumb)

        val liked = store.isTrackLiked(track.videoId)
        val heartRes = if (liked) R.drawable.ic_music_heart_filled else R.drawable.ic_music_heart
        inAppLikeBtn.setImageResource(heartRes)
        npLikeBtn.setImageResource(heartRes)

        val playRes = if (isPlaying) R.drawable.ic_music_pause else R.drawable.ic_music_play
        inAppPlayBtn.setImageResource(playRes)
        npPlayBtn.setImageResource(playRes)

        npTitle.text = track.title
        npArtist.text = track.artist
        npStatusPill.text = when {
            isBuffering -> "Buffering ad-free audio..."
            isPlaying -> "Playing · Ad-Free Audio"
            else -> "Paused"
        }
        YouTubeMusicEngine.loadThumbnail(track.thumbnailUrl, npArt)

        val safeDur = durationSec.coerceAtLeast(1)
        val safeCur = currentSec.coerceIn(0, safeDur)
        inAppProgress.max = safeDur
        inAppProgress.progress = safeCur

        if (!isUserSeeking) {
            npSeekBar.max = safeDur
            npSeekBar.progress = safeCur
            npCurrentTime.text = YouTubeMusicEngine.formatTime(safeCur)
        }
        npTotalTime.text = YouTubeMusicEngine.formatTime(durationSec)

        npShuffleBtn.setColorFilter(if (shuffleEnabled) accentColor else Color.parseColor("#CBD5E1"))
        npRepeatBtn.setColorFilter(if (repeatMode > 0) accentColor else Color.parseColor("#CBD5E1"))
        npRepeatOneBadge.visibility = if (repeatMode == 2) View.VISIBLE else View.GONE
    }

    private fun ensureExternalMiniPlayerBuilt() {
        if (extMiniBuilt) return
        extMiniBuilt = true
        miniPlayerContainer.removeAllViews()

        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            clipToOutline = true
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(12)
                marginEnd = dp(12)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(16).toFloat()
                setColor(Color.parseColor("#DE0E1523"))
                setStroke(dp(1), Color.parseColor("#44FFFFFF"))
            }
            elevation = dp(10).toFloat()
            setOnClickListener { openOverlay() }
        }

        extProgress = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(2)
            )
            progressDrawable.setColorFilter(accentColor, android.graphics.PorterDuff.Mode.SRC_IN)
        }

        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(7), dp(6), dp(7))
        }

        val artFrame = FrameLayout(activity).apply {
            clipToOutline = true
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(9).toFloat()
                setColor(Color.parseColor("#1E293B"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(38)).apply { marginEnd = dp(10) }
        }
        extThumb = ImageView(activity).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageResource(R.drawable.ic_youtube_music)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        artFrame.addView(extThumb)

        val meta = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        extTitle = TextView(activity).apply {
            textSize = 12.5f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
        }
        extArtist = TextView(activity).apply {
            textSize = 10.5f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(Color.parseColor("#CBD5E1"))
        }
        meta.addView(extTitle)
        meta.addView(extArtist)

        extPlayBtn = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_music_play)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accentColor)
            }
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
            setOnClickListener { togglePlayPause() }
        }

        extNextBtn = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_music_next)
            background = null
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = LinearLayout.LayoutParams(dp(32), dp(32))
            setOnClickListener { playNext() }
        }

        val closeBtn = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_nav_close)
            setColorFilter(Color.parseColor("#CBD5E1"))
            background = null
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(9), dp(9), dp(9), dp(9))
            layoutParams = LinearLayout.LayoutParams(dp(30), dp(30))
            setOnClickListener { stopAndDismiss() }
        }

        row.addView(artFrame)
        row.addView(meta)
        row.addView(extPlayBtn)
        row.addView(extNextBtn)
        row.addView(closeBtn)

        card.addView(extProgress)
        card.addView(row)
        miniPlayerContainer.addView(card)
    }

    fun updateExternalMiniPlayer() {
        val track = currentTrack
        val shouldShow = !isOpen && track != null && canShowExternalMiniPlayer()
        if (!shouldShow) {
            miniPlayerContainer.visibility = View.GONE
            return
        }
        ensureExternalMiniPlayerBuilt()
        miniPlayerContainer.visibility = View.VISIBLE
        extTitle.text = track!!.title
        extArtist.text = track.artist
        YouTubeMusicEngine.loadThumbnail(track.thumbnailUrl, extThumb)
        extPlayBtn.setImageResource(if (isPlaying) R.drawable.ic_music_pause else R.drawable.ic_music_play)
        val safeDur = durationSec.coerceAtLeast(1)
        extProgress.max = safeDur
        extProgress.progress = currentSec.coerceIn(0, safeDur)
    }

    private fun stopAndDismiss() {
        isPlaying = false
        isBuffering = false
        currentTrack = null
        currentSec = 0
        durationSec = 0
        playerHotReady = false
        activeSwitchSeq++
        audioWebView?.loadUrl("about:blank")
        miniPlayerContainer.visibility = View.GONE
        if (uiBuilt) updatePlaybackViews()
        emitTrackState(force = true)
    }

    /**
     * Custom WebView subclass that keeps Chromium reporting VISIBLE even when the
     * Activity pauses or the phone screen turns OFF, preventing YouTube audio suspension.
     */
    private inner class BackgroundAudioWebView(ctx: Context) : WebView(ctx) {
        override fun onWindowVisibilityChanged(visibility: Int) {
            if (currentTrack != null && isPlaying) {
                super.onWindowVisibilityChanged(View.VISIBLE)
            } else {
                super.onWindowVisibilityChanged(visibility)
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun ensureAudioWebView() {
        if (audioWebView != null) return
        val wv = BackgroundAudioWebView(activity).apply {
            layoutParams = FrameLayout.LayoutParams(dp(1), dp(1))
            alpha = 0.01f
            visibility = View.VISIBLE
            setBackgroundColor(Color.TRANSPARENT)
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false
                // Huge speed boost: invisible 1px audio player NEVER needs to download images/thumbnails/avatars!
                loadsImagesAutomatically = false
                blockNetworkImage = true
                cacheMode = WebSettings.LOAD_DEFAULT
                mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                userAgentString =
                    "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                try {
                    setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true)
                } catch (_: Exception) {
                }
            }
            addJavascriptInterface(MusicBridge(), "TurboMusicBridge")
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val uri = request?.url
                    if (uri != null && !request.isForMainFrame) {
                        val host = uri.host?.lowercase().orEmpty()
                        // Drop heavy thumbnails, avatars & fonts inside the invisible audio-only WebView so audio starts instantly!
                        if (host.endsWith("ytimg.com") || host.endsWith("ggpht.com") || host.endsWith("fonts.gstatic.com")) {
                            return WebResourceResponse("image/gif", "utf-8", ByteArrayInputStream(ByteArray(0)))
                        }
                    }
                    if (store.adBlockEnabled && AdBlockEngine.shouldBlock(request)) {
                        return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    injectAudioController(view)
                }

                override fun onPageCommitVisible(view: WebView?, url: String?) {
                    super.onPageCommitVisible(view, url)
                    injectAudioController(view)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    injectAudioController(view)
                }
            }
        }
        hasAudioDocStart = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
        if (hasAudioDocStart) {
            try {
                WebViewCompat.addDocumentStartJavaScript(
                    wv,
                    AdBlockEngine.preconnectJs + "\n" +
                        AdBlockEngine.youtubeAdKillerJs + "\n" +
                        AdBlockEngine.backgroundKeepAliveJs + "\n" +
                        AUDIO_CONTROLLER_JS,
                    setOf("https://*.youtube.com", "https://youtube.com", "https://m.youtube.com")
                )
            } catch (_: Exception) {
                hasAudioDocStart = false
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            wv.settings.offscreenPreRaster = false
        }
        audioHost.removeAllViews()
        audioHost.addView(wv)
        audioWebView = wv
    }

    private fun injectAudioController(view: WebView?) {
        if (view == null) return
        if (!hasAudioDocStart) {
            view.evaluateJavascript(AdBlockEngine.preconnectJs, null)
            view.evaluateJavascript(AdBlockEngine.youtubeAdKillerJs, null)
            view.evaluateJavascript(AdBlockEngine.backgroundKeepAliveJs, null)
        }
        view.evaluateJavascript(AdBlockEngine.cosmeticFilterJs, null)
        view.evaluateJavascript(AUDIO_CONTROLLER_JS, null)
    }

    private inner class MusicBridge {
        @JavascriptInterface
        fun onPlayerReady() {
            mainHandler.post { playerHotReady = true }
        }

        @JavascriptInterface
        fun onState(curSec: Int, durSec: Int, playing: Boolean, buffering: Boolean) {
            mainHandler.post {
                if (currentTrack == null) return@post
                if (!isUserSeeking) currentSec = curSec.coerceAtLeast(0)
                if (durSec > 0) durationSec = durSec
                isPlaying = playing
                isBuffering = buffering
                updatePlaybackViews()
                updateExternalMiniPlayer()
                emitTrackState()
            }
        }

        @JavascriptInterface
        fun onTrackEnded() {
            mainHandler.post {
                val vid = currentTrack?.videoId ?: return@post
                if (lastEndedVideoId == vid) return@post
                lastEndedVideoId = vid
                if (repeatMode == 2) {
                    lastEndedVideoId = ""
                    currentSec = 0
                    seekAudioTo(0)
                    audioWebView?.evaluateJavascript(
                        "(function(){var v=document.querySelector('video');if(v){v.muted=false;v.play().catch(function(){});}})();",
                        null
                    )
                } else {
                    playNext()
                }
            }
        }
    }

    private fun showKeyboard(view: View) {
        try {
            val imm = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
        } catch (_: Exception) {
        }
    }

    private fun hideKeyboard() {
        try {
            val imm = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(overlayRoot.windowToken, 0)
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val AUDIO_CONTROLLER_JS = """
            (function() {
                if (window.__tbMusicBridgeApplied) return;
                window.__tbMusicBridgeApplied = true;
                var sentEnded = false;
                var lastHref = location.href;
                var reportedHot = false;
                window.__omnixSetTargetVideo = function() {
                    sentEnded = false;
                    window.__tbUserPaused = false;
                };

                try {
                    window.addEventListener('pagehide', function(e) { e.stopImmediatePropagation(); }, true);
                    window.addEventListener('freeze', function(e) { e.stopImmediatePropagation(); }, true);
                    document.addEventListener('webkitvisibilitychange', function(e) { e.stopImmediatePropagation(); }, true);
                } catch (e) {}

                function forceAudioTiny(player) {
                    try {
                        if (!player) return;
                        if (typeof player.setPlaybackQualityRange === 'function') player.setPlaybackQualityRange('tiny', 'small');
                        if (typeof player.setPlaybackQuality === 'function') player.setPlaybackQuality('tiny');
                    } catch (e) {}
                }

                function tryStartVideo(v) {
                    if (!v) return;
                    try {
                        var player = document.querySelector('#movie_player, .html5-video-player');
                        if (player && !reportedHot && typeof player.loadVideoById === 'function') {
                            reportedHot = true;
                            if (window.TurboMusicBridge && window.TurboMusicBridge.onPlayerReady) {
                                window.TurboMusicBridge.onPlayerReady();
                            }
                        }
                        var isAd = player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting'));
                        if (!isAd) {
                            forceAudioTiny(player);
                            v.muted = false;
                            v.volume = 1.0;
                            if (v.paused && !window.__tbUserPaused) {
                                var playBtn = document.querySelector('.ytp-large-play-button, button[aria-label="Play"]');
                                if (playBtn) { try { playBtn.click(); } catch (e) {} }
                                v.play().catch(function() {});
                            }
                        }
                    } catch (e) {}
                }

                // Dismiss annoying mobile YouTube popups (Open app / Sign in / Consent)
                function dismissPopups() {
                    try {
                        var selectors = [
                            'ytm-mealbar-promo-renderer button',
                            'button[aria-label="Dismiss"]',
                            'button[aria-label="Close"]',
                            '.ytm-promo-renderer-dismiss-button'
                        ];
                        for (var i = 0; i < selectors.length; i++) {
                            var el = document.querySelector(selectors[i]);
                            if (el && el.offsetParent !== null) {
                                el.click();
                            }
                        }
                    } catch (e) {}
                }

                setInterval(function() {
                    if (location.href !== lastHref) {
                        lastHref = location.href;
                        sentEnded = false;
                    }
                    dismissPopups();
                    var v = document.querySelector('video');
                    if (!v) {
                        if (window.TurboMusicBridge) {
                            window.TurboMusicBridge.onState(0, 0, true, true);
                        }
                        return;
                    }
                    if (!v.__tbEndHook) {
                        v.__tbEndHook = true;
                        // Instant millisecond auto-play hooks instead of waiting for next poll!
                        ['loadedmetadata', 'loadeddata', 'canplay'].forEach(function(evt) {
                            v.addEventListener(evt, function() { tryStartVideo(v); }, { passive: true });
                        });
                        v.addEventListener('ended', function() {
                            var player = document.querySelector('#movie_player, .html5-video-player');
                            var isAd = player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting'));
                            if (!isAd && !sentEnded && window.TurboMusicBridge) {
                                sentEnded = true;
                                window.TurboMusicBridge.onTrackEnded();
                            }
                        });
                    }
                    var player = document.querySelector('#movie_player, .html5-video-player');
                    var isAd = player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting'));
                    if (isAd) {
                        if (window.TurboMusicBridge) {
                            window.TurboMusicBridge.onState(0, 0, true, true);
                        }
                        return;
                    }
                    tryStartVideo(v);
                    var cur = isFinite(v.currentTime) ? Math.floor(v.currentTime) : 0;
                    var dur = isFinite(v.duration) && v.duration > 0 ? Math.floor(v.duration) : 0;
                    var playing = !v.paused && !v.ended;
                    var buffering = v.readyState < 3 && playing;
                    if (dur > 2 && cur >= dur - 1 && !sentEnded && !v.paused) {
                        sentEnded = true;
                        if (window.TurboMusicBridge) {
                            window.TurboMusicBridge.onTrackEnded();
                        }
                        return;
                    }
                    if (window.TurboMusicBridge) {
                        window.TurboMusicBridge.onState(cur, dur, playing, buffering);
                    }
                }, 260);
            })();
        """
    }
}
