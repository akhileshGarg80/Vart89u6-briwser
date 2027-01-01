package com.omnix.browser

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.speech.tts.TextToSpeech
import android.text.TextUtils
import java.util.Locale
import android.view.ActionMode
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearSnapHelper
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.RecyclerView
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.UUID
import kotlin.math.abs

class MainActivity : AppCompatActivity() {

    private lateinit var store: BrowserStore
    private lateinit var tabManager: TabManager

    private lateinit var urlInput: EditText
    private lateinit var urlInputContainer: LinearLayout
    private lateinit var btnReload: ImageButton
    private lateinit var btnPageMenu: ImageButton
    private lateinit var btnHomeEdit: ImageButton
    private var homeEditMode = false
    private var selectedSpaceFilter = "all"
    private val groupScrollPositions = mutableMapOf<String, Int>()
    private var recentsTabIndices: List<Int> = emptyList()
    private lateinit var appWallpaperBg: ImageView
    private lateinit var appWallpaperScrim: View
    private var hasActiveWallpaper = false
    private val wallpaperPickerLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) {
                saveAndApplyCustomWallpaper(uri)
            }
        }
    private var pendingExamImagePurpose: String = ExamStudioController.PURPOSE_PHOTO
    private val videoExportSessions = java.util.concurrent.ConcurrentHashMap<String, java.io.File>()
    private var alarmPreviewPlayer: android.media.MediaPlayer? = null
    private var alarmPreviewStopRunnable: Runnable? = null
    private val alarmPreviewHandler = Handler(Looper.getMainLooper())
    private val examImagePickerLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null && ::examStudioController.isInitialized) {
                examStudioController.onImagePicked(uri, pendingExamImagePurpose)
            }
        }
    private lateinit var instaStoryController: InstaStoryController
    private val storyMediaPickerLauncher =
        registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris ->
            if (uris.isNotEmpty() && ::instaStoryController.isInitialized) {
                instaStoryController.onMediaPicked(uris)
            }
        }
    private val storyAudioPickerLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null && ::instaStoryController.isInitialized) {
                instaStoryController.onAudioPicked(uri)
            }
        }
    private lateinit var pageProgress: ProgressBar
    private lateinit var webViewContainer: FrameLayout
    private lateinit var homeScreen: View
    private lateinit var quickSitesContainer: LinearLayout
    private lateinit var recentSection: LinearLayout
    private lateinit var recentSectionTitle: TextView
    private lateinit var recentSitesContainer: LinearLayout
    private lateinit var bottomDockOuter: LinearLayout
    private lateinit var bottomBar: LinearLayout
    private lateinit var btnTabs: Button
    private lateinit var dockHoldProgress: View
    private val defaultMobileUserAgent: String by lazy { WebSettings.getDefaultUserAgent(this) }

    // Recent-Apps Style Horizontal Tab Carousel
    private lateinit var recentsOverlay: FrameLayout
    private lateinit var recentsRecyclerView: RecyclerView
    private lateinit var recentsSpaceRail: LinearLayout
    private lateinit var recentsAdapter: RecentsCarouselAdapter
    private lateinit var recentsMiniStrip: RecyclerView
    private lateinit var recentsMiniAdapter: RecentsMiniStripAdapter
    private var focusedRecentsIndex = 0
    private var miniSnapHelper: LinearSnapHelper? = null
    private var isScrubbingMini = false
    private var isUserDraggingBig = false
    private lateinit var recentsCloseAllBtn: ImageButton
    private lateinit var cbRecentsLiveMode: CheckBox
    private lateinit var recentsPrivateBtn: Button
    private lateinit var recentsNewTabBtn: Button
    private lateinit var recentsDoneBtn: Button
    private lateinit var btnHomeApps: LinearLayout
    private lateinit var btnHomeAppsIcon: ImageView
    private lateinit var btnHomeAppsLabel: TextView
    private lateinit var btnHomeThemeToggle: ImageButton
    private lateinit var btnHomeSettings: ImageButton
    private lateinit var rootShellFrame: FrameLayout
    private lateinit var homeBrandTitle: TextView
    private lateinit var homeBrandSubtitle: TextView
    private lateinit var homeDefaultHero: LinearLayout
    private lateinit var homeTopRightBar: LinearLayout
    private lateinit var homeContentColumn: LinearLayout
    private lateinit var homeGestureTip: TextView
    private var heroSlideIndex: Int = 0
    private lateinit var urlSearchIcon: ImageView
    private lateinit var btnHome: ImageButton
    private lateinit var settingsOverlay: FrameLayout
    private lateinit var settingsTitle: TextView
    private lateinit var settingsItemsContainer: LinearLayout
    private lateinit var btnSettingsClose: ImageButton
    private var isSettingsOpen = false
    private var customFullscreenView: View? = null
    private var customFullscreenContainer: FrameLayout? = null
    private var customFullscreenCallback: WebChromeClient.CustomViewCallback? = null
    private var prevRequestedOrientation: Int = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    private var pendingWebPermissionRequest: PermissionRequest? = null
    private val webMediaPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            val req = pendingWebPermissionRequest ?: return@registerForActivityResult
            pendingWebPermissionRequest = null
            try {
                val allowed = req.resources.filter { res ->
                    when (res) {
                        PermissionRequest.RESOURCE_VIDEO_CAPTURE ->
                            ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                        PermissionRequest.RESOURCE_AUDIO_CAPTURE ->
                            ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        else -> true
                    }
                }.toTypedArray()
                if (allowed.isNotEmpty()) req.grant(allowed) else req.deny()
            } catch (_: Exception) {
                try { req.deny() } catch (_: Exception) {}
            }
        }
    private var pendingFilePathCallback: ValueCallback<Array<Uri>>? = null
    private val webFileChooserLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val callback = pendingFilePathCallback ?: return@registerForActivityResult
            pendingFilePathCallback = null
            if (result.resultCode != Activity.RESULT_OK) {
                callback.onReceiveValue(null)
                return@registerForActivityResult
            }
            val data = result.data
            val uris = mutableListOf<Uri>()
            try {
                val clip = data?.clipData
                if (clip != null && clip.itemCount > 0) {
                    for (i in 0 until clip.itemCount) {
                        clip.getItemAt(i)?.uri?.let { uris.add(it) }
                    }
                } else {
                    data?.data?.let { uris.add(it) }
                }
            } catch (_: Exception) {}
            callback.onReceiveValue(if (uris.isNotEmpty()) uris.toTypedArray() else null)
        }

    private fun handleWebFileChooser(
        filePathCallback: ValueCallback<Array<Uri>>?,
        fileChooserParams: WebChromeClient.FileChooserParams?
    ): Boolean {
        if (filePathCallback == null) return false
        pendingFilePathCallback?.onReceiveValue(null)
        pendingFilePathCallback = filePathCallback
        return try {
            val rawTypes = fileChooserParams?.acceptTypes
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                .orEmpty()
            val primaryMime = when {
                rawTypes.isEmpty() -> "*/*"
                rawTypes.size == 1 -> rawTypes.first()
                else -> "*/*"
            }
            val pickIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = primaryMime
                if (rawTypes.size > 1) {
                    putExtra(Intent.EXTRA_MIME_TYPES, rawTypes.toTypedArray())
                }
                if (fileChooserParams?.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                }
            }
            val title = when {
                primaryMime.startsWith("video/") -> "Select Video"
                primaryMime.startsWith("image/") -> "Select Photo"
                primaryMime.startsWith("audio/") -> "Select Song / Audio"
                else -> "Choose File"
            }
            webFileChooserLauncher.launch(Intent.createChooser(pickIntent, title))
            true
        } catch (_: Exception) {
            pendingFilePathCallback?.onReceiveValue(null)
            pendingFilePathCallback = null
            Toast.makeText(this, "Could not open file picker", Toast.LENGTH_SHORT).show()
            false
        }
    }
    private var kidsTts: TextToSpeech? = null
    private var kidsTtsReady = false

    private fun ensureKidsTts(onReady: (() -> Unit)? = null) {
        if (kidsTts != null) {
            if (kidsTtsReady) onReady?.invoke()
            return
        }
        try {
            kidsTts = TextToSpeech(this) { status ->
                kidsTtsReady = (status == TextToSpeech.SUCCESS)
                if (kidsTtsReady) {
                    try {
                        kidsTts?.setSpeechRate(0.92f)
                        kidsTts?.setPitch(1.06f)
                    } catch (_: Exception) {}
                    onReady?.invoke()
                }
            }
        } catch (_: Exception) {
            kidsTtsReady = false
        }
    }

    private fun speakKidsText(rawText: String, langTag: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        val doSpeak = {
            try {
                val tts = kidsTts
                if (tts != null && kidsTtsReady) {
                    val targetLocale = if (langTag.startsWith("hi", ignoreCase = true)) {
                        Locale("hi", "IN")
                    } else {
                        Locale("en", "IN")
                    }
                    val res = tts.isLanguageAvailable(targetLocale)
                    if (res >= TextToSpeech.LANG_AVAILABLE) {
                        tts.language = targetLocale
                    } else if (langTag.startsWith("hi", ignoreCase = true)) {
                        tts.language = Locale("hi")
                    } else {
                        tts.language = Locale.US
                    }
                    tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "vx_kids_${System.currentTimeMillis()}")
                }
            } catch (_: Exception) {}
        }
        if (kidsTtsReady) doSpeak() else ensureKidsTts { doSpeak() }
    }
    private lateinit var appsHubOverlay: FrameLayout
    private lateinit var appsHubTitle: TextView
    private lateinit var appsHubSubtitle: TextView
    private lateinit var appsHubItemsContainer: LinearLayout
    private lateinit var btnAppsHubClose: ImageButton
    private var isAppsHubOpen = false
    private var isExploreOpen = false
    private var exploreOverlay: FrameLayout? = null
    private var exploreWebView: WebView? = null
    private var explorePageReady = false
    private var exploreDirectLaunch = false
    private var pendingExploreLaunchId: String? = null
    private var pendingGeoOrigin: String? = null
    private var pendingGeoCallback: GeolocationPermissions.Callback? = null
    private lateinit var ytMusicController: YouTubeMusicPlayerController
    private lateinit var turboSaverController: TurboSaverController
    private lateinit var examStudioController: ExamStudioController
    private val uiHandler = Handler(Looper.getMainLooper())
    private val persistTabsRunnable = Runnable {
        if (!::tabManager.isInitialized) return@Runnable
        val (tabs, activeIdx) = tabManager.exportPersistableTabs()
        store.saveOpenTabs(tabs, activeIdx, flush = false)
        store.lastSelectedSpaceId = selectedSpaceFilter
    }
    private var isRecentsOpen = false
    private var recentsLiveMode = false
    private val recentsLiveRefreshRunnable = object : Runnable {
        override fun run() {
            if (!isRecentsOpen || !recentsLiveMode) return
            refreshLiveCardsPixelCopy()
            uiHandler.postDelayed(this, RECENTS_LIVE_REFRESH_MS)
        }
    }
    private var dockHoldActive = false
    private var dockSwipeCandidate = false
    private var dockHoldTriggered = false
    private var dockDownRawX = 0f
    private var dockDownRawY = 0f
    private var dockDownTime = 0L
    private val dockLocation = IntArray(2)
    private val dockRect = android.graphics.Rect()
    // YouTube Full-Screen Bottom-Zone Hold-to-Home (0.25s hold anywhere in bottom ~72dp)
    private var ytBottomHoldActive = false
    private var ytBottomHoldTriggered = false
    private var ytBottomDownRawX = 0f
    private var ytBottomDownRawY = 0f
    private var ytBottomDownTime = 0L
    private val ytBottomHoldTriggerRunnable = Runnable {
        if (!ytBottomHoldActive || !isYouTubeFullscreenActive()) return@Runnable
        ytBottomHoldTriggered = true
        ytBottomHoldActive = false

        val cancelEvent = MotionEvent.obtain(
            ytBottomDownTime,
            android.os.SystemClock.uptimeMillis(),
            MotionEvent.ACTION_CANCEL,
            ytBottomDownRawX,
            ytBottomDownRawY,
            0
        )
        super.dispatchTouchEvent(cancelEvent)
        cancelEvent.recycle()

        val active = tabManager.activeTab ?: return@Runnable
        val isYt = AdBlockEngine.isYouTubeHost(active.url)
        val isHubApp = !isYt && FocusStore.isHubWebAppUrl(active.url)
        window.decorView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        // Keep tab alive & logged in / playing in background
        tabManager.captureActiveSnapshot()
        persistOpenTabs()
        if (isHubApp) {
            // 30 App-Store Web Apps: 0.25s bottom hold returns straight to OmniX App Store
            active.showingHome = true
            syncUi()
            openExploreHub()
        } else {
            // YouTube: 0.25s bottom hold minimizes straight to Main Home Screen
            active.showingHome = true
            syncUi()
        }
    }

    // 3x3 Pattern App Lock Overlay
    private enum class LockMode { UNLOCK, SET_PATTERN, CONFIRM_PATTERN, VERIFY_TO_DISABLE, VERIFY_TO_CHANGE }
    private lateinit var appLockOverlay: FrameLayout
    private lateinit var lockTitle: TextView
    private lateinit var lockSubtitle: TextView
    private lateinit var patternLockView: PatternLockView
    private lateinit var btnLockReset: Button
    private lateinit var btnLockCancel: Button
    private var lockMode: LockMode = LockMode.UNLOCK
    private var isLockOverlayOpen = false
    private var pendingPattern: List<Int>? = null
    private var isSessionUnlocked = false
    private var appLockManagerDialog: AppLockManagerDialog? = null
    private var pendingRefreshAppLock = false

    private val dockHoldShowRunnable = Runnable {
        if (!dockHoldActive || isRecentsOpen) return@Runnable
        dockHoldProgress.pivotX = 0f
        dockHoldProgress.scaleX = 0f
        dockHoldProgress.alpha = 1f
        dockHoldProgress.animate()
            .scaleX(1f)
            .setDuration(HOLD_OPEN_TABS_MS - HOLD_VISUAL_DELAY_MS)
            .setInterpolator(LinearInterpolator())
            .start()
    }

    private val dockHoldTriggerRunnable = Runnable {
        if (!dockHoldActive || isRecentsOpen) return@Runnable
        dockHoldTriggered = true
        dockHoldActive = false
        dockSwipeCandidate = false
        uiHandler.removeCallbacks(dockHoldShowRunnable)
        dockHoldProgress.animate().cancel()
        dockHoldProgress.alpha = 0f
        dockHoldProgress.scaleX = 0f

        // Cancel every active child touch/ripple/long-press immediately
        val cancelEvent = MotionEvent.obtain(
            dockDownTime,
            android.os.SystemClock.uptimeMillis(),
            MotionEvent.ACTION_CANCEL,
            dockDownRawX,
            dockDownRawY,
            0
        )
        super.dispatchTouchEvent(cancelEvent)
        cancelEvent.recycle()

        urlInput.clearFocus()
        urlInput.isCursorVisible = false
        hideSoftKeyboard()
        bottomBar.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        openRecentsOverlay()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        store = BrowserStore(this)
        AlarmRingService.ensureChannel(this)
        if (store.uiVersionMigrated < 3) {
            store.homeTemplate = BrowserStore.TEMPLATE_SIMPLE
            store.uiVersionMigrated = 3
        }

        urlInput = findViewById(R.id.urlInput)
        urlInputContainer = findViewById(R.id.urlInputContainer)
        btnReload = findViewById(R.id.btnReload)
        btnPageMenu = findViewById(R.id.btnPageMenu)
        btnHomeEdit = findViewById(R.id.btnHomeEdit)
        appWallpaperBg = findViewById(R.id.appWallpaperBg)
        appWallpaperScrim = findViewById(R.id.appWallpaperScrim)
        pageProgress = findViewById(R.id.pageProgress)
        webViewContainer = findViewById(R.id.webViewContainer)
        homeScreen = findViewById(R.id.homeScreen)
        quickSitesContainer = findViewById(R.id.quickSitesContainer)
        recentSection = findViewById(R.id.recentSection)
        recentSectionTitle = findViewById(R.id.recentSectionTitle)
        recentSitesContainer = findViewById(R.id.recentSitesContainer)
        bottomDockOuter = findViewById(R.id.bottomDockOuter)
        bottomBar = findViewById(R.id.bottomBar)
        btnTabs = findViewById(R.id.btnTabs)
        dockHoldProgress = findViewById(R.id.dockHoldProgress)

        recentsOverlay = findViewById(R.id.recentsOverlay)
        recentsSpaceRail = findViewById(R.id.recentsSpaceRail)
        recentsRecyclerView = findViewById(R.id.recentsRecyclerView)
        recentsMiniStrip = findViewById(R.id.recentsMiniStrip)
        recentsCloseAllBtn = findViewById(R.id.btnRecentsCloseAll)
        cbRecentsLiveMode = findViewById(R.id.cbRecentsLiveMode)
        recentsPrivateBtn = findViewById(R.id.btnRecentsPrivate)
        recentsNewTabBtn = findViewById(R.id.btnRecentsNewTab)
        recentsDoneBtn = findViewById(R.id.btnRecentsDone)
        btnHomeApps = findViewById(R.id.btnHomeApps)
        btnHomeAppsIcon = findViewById(R.id.btnHomeAppsIcon)
        btnHomeAppsLabel = findViewById(R.id.btnHomeAppsLabel)
        btnHomeThemeToggle = findViewById(R.id.btnHomeThemeToggle)
        btnHomeSettings = findViewById(R.id.btnHomeSettings)
        rootShellFrame = findViewById(R.id.rootShellFrame)
        homeBrandTitle = findViewById(R.id.homeBrandTitle)
        homeBrandSubtitle = findViewById(R.id.homeBrandSubtitle)
        homeDefaultHero = findViewById(R.id.homeDefaultHero)
        homeTopRightBar = findViewById(R.id.homeTopRightBar)
        homeContentColumn = findViewById(R.id.homeContentColumn)
        homeGestureTip = findViewById(R.id.homeGestureTip)
        urlSearchIcon = findViewById(R.id.urlSearchIcon)
        btnHome = findViewById(R.id.btnHome)
        btnHomeApps.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(999).toFloat()
            setColor(Color.parseColor("#520E1523"))
            setStroke(dp(1), Color.parseColor("#3DFFFFFF"))
        }
        settingsOverlay = findViewById(R.id.settingsOverlay)
        settingsTitle = findViewById(R.id.settingsTitle)
        settingsItemsContainer = findViewById(R.id.settingsItemsContainer)
        btnSettingsClose = findViewById(R.id.btnSettingsClose)
        btnSettingsClose.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#33FFFFFF"))
            setStroke(dp(1), Color.parseColor("#33FFFFFF"))
        }
        btnSettingsClose.setOnClickListener { closeSettingsOverlay() }
        appsHubOverlay = findViewById(R.id.appsHubOverlay)
        appsHubTitle = findViewById(R.id.appsHubTitle)
        appsHubSubtitle = findViewById(R.id.appsHubSubtitle)
        appsHubItemsContainer = findViewById(R.id.appsHubItemsContainer)
        btnAppsHubClose = findViewById(R.id.btnAppsHubClose)
        btnAppsHubClose.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#33FFFFFF"))
            setStroke(dp(1), Color.parseColor("#33FFFFFF"))
        }
        btnAppsHubClose.setOnClickListener { closeAppsHubOverlay() }
        ytMusicController = YouTubeMusicPlayerController(
            activity = this,
            store = store,
            overlayRoot = findViewById(R.id.ytMusicOverlay),
            audioHost = findViewById(R.id.musicAudioHost),
            miniPlayerContainer = findViewById(R.id.musicMiniPlayerContainer),
            hasWallpaperProvider = { hasActiveWallpaper },
            canShowExternalMiniPlayer = { isOnMainHomeScreen() },
            onVisibilityChanged = {
                val ytIdx = tabManager.findYtMusicTabIndex()
                if (ytIdx in tabManager.tabs.indices && !ytMusicController.isOpen) {
                    tabManager.tabs[ytIdx].showingHome = true
                }
                syncUi()
            },
            onTrackStateChanged = { track, playing ->
                val ytIdx = tabManager.findYtMusicTabIndex()
                if (ytIdx in tabManager.tabs.indices) {
                    tabManager.tabs[ytIdx].title = if (track != null) {
                        "YouTube Music · ${track.title}"
                    } else {
                        "YouTube Music"
                    }
                    if (isRecentsOpen) {
                        recentsAdapter.notifyItemChanged(ytIdx)
                        recentsMiniAdapter.notifyItemChanged(ytIdx)
                    }
                }
                if (track != null && playing) {
                    BackgroundPlayService.startOrUpdateMusic(this, track.title, track.artist, true)
                } else if (track != null && !playing) {
                    BackgroundPlayService.startOrUpdateMusic(this, track.title, track.artist, false)
                } else {
                    stopBackgroundService()
                }
            },
            onRequestNotificationPermission = {
                requestNotificationPermissionIfNeeded()
            }
        )
        BackgroundPlayService.mediaCommandListener = { action ->
            if (::ytMusicController.isInitialized) {
                when (action) {
                    BackgroundPlayService.ACTION_PREV -> ytMusicController.mediaPrev()
                    BackgroundPlayService.ACTION_TOGGLE -> ytMusicController.mediaTogglePlayPause()
                    BackgroundPlayService.ACTION_NEXT -> ytMusicController.mediaNext()
                    BackgroundPlayService.ACTION_STOP -> ytMusicController.stopPlayback()
                }
            }
        }
        turboSaverController = TurboSaverController(
            activity = this,
            store = store,
            overlayRoot = findViewById(R.id.turboSaverOverlay),
            hasWallpaperProvider = { hasActiveWallpaper },
            onOpenInBrowser = { targetUrl ->
                tabManager.createTab(initialUrl = targetUrl, isIncognito = false, switchToTab = true, initialDesktopMode = store.desktopMode)
                persistOpenTabs()
                syncUi()
            },
            onVisibilityChanged = {
                val idx = tabManager.findBuiltInAppTabIndex(BrowserStore.APP_URI_TURBO_SAVER)
                if (idx in tabManager.tabs.indices && !turboSaverController.isOpen) {
                    tabManager.tabs[idx].showingHome = true
                }
                syncUi()
            }
        )
        examStudioController = ExamStudioController(
            activity = this,
            store = store,
            overlayRoot = findViewById(R.id.examStudioOverlay),
            hasWallpaperProvider = { hasActiveWallpaper },
            onPickImage = { purpose ->
                pendingExamImagePurpose = purpose
                examImagePickerLauncher.launch("image/*")
            },
            onVisibilityChanged = {
                val idx = tabManager.findBuiltInAppTabIndex(BrowserStore.APP_URI_EXAM_STUDIO)
                if (idx in tabManager.tabs.indices && !examStudioController.isOpen) {
                    tabManager.tabs[idx].showingHome = true
                }
                syncUi()
            }
        )
        instaStoryController = InstaStoryController(
            activity = this,
            store = store,
            overlayRoot = findViewById(R.id.instaStoryOverlay),
            onPickMedia = {
                storyMediaPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                )
            },
            onPickAudio = {
                storyAudioPickerLauncher.launch("audio/*")
            },
            onPauseBackgroundAudio = {
                if (::ytMusicController.isInitialized) {
                    ytMusicController.stopPlayback()
                }
                stopBackgroundService()
            },
            onVisibilityChanged = {
                val idx = tabManager.findBuiltInAppTabIndex(BrowserStore.APP_URI_INSTA_STORY)
                if (idx in tabManager.tabs.indices && !instaStoryController.isOpen) {
                    tabManager.tabs[idx].showingHome = true
                }
                syncUi()
            }
        )
        recentsLiveMode = store.recentsLiveMode
        cbRecentsLiveMode.isChecked = recentsLiveMode

        appLockOverlay = findViewById(R.id.appLockOverlay)
        lockTitle = findViewById(R.id.lockTitle)
        lockSubtitle = findViewById(R.id.lockSubtitle)
        patternLockView = findViewById(R.id.patternLockView)
        btnLockReset = findViewById(R.id.btnLockReset)
        btnLockCancel = findViewById(R.id.btnLockCancel)

        styleDockAndRecentsChrome()
        setupPatternLock()

        tabManager = TabManager(this, webViewContainer) { isIncognito, profileId ->
            createConfiguredWebView(isIncognito, profileId)
        }

        val savedSpace = store.lastSelectedSpaceId
        val bootGroups = store.getAccountGroups()
        selectedSpaceFilter = if (savedSpace != "all" && bootGroups.any { it.id == savedSpace }) {
            savedSpace
        } else {
            "all"
        }

        val (savedTabs, savedActiveIdx) = store.loadSavedTabs()
        val restored = tabManager.restoreTabs(savedTabs, savedActiveIdx)
        val initialIntentUrl = intent?.dataString.orEmpty()
        if (initialIntentUrl.isNotBlank()) {
            tabManager.createTab(
                initialUrl = if (store.desktopMode) toDesktopUrl(initialIntentUrl) else initialIntentUrl,
                isIncognito = false,
                switchToTab = true,
                initialDesktopMode = store.desktopMode
            )
            persistOpenTabs()
        } else if (!restored) {
            tabManager.createTab(
                initialUrl = "",
                isIncognito = false,
                initialDesktopMode = store.desktopMode
            )
        }

        setupRecentsCarousel()
        setupControls()
        updateHomeEditButtonUi()
        applyWallpaperUi()
        renderQuickSites()
        syncUi()

        val sharedOnLaunch = extractSharedUrlFromIntent(intent)
        if (!sharedOnLaunch.isNullOrBlank()) {
            uiHandler.post { openTurboSaverApp(sharedOnLaunch) }
        }

        isSessionUnlocked = savedInstanceState?.getBoolean(KEY_SESSION_UNLOCKED, false) ?: false
        if (store.appLockEnabled && store.hasAppLockPattern() && !isSessionUnlocked) {
            showLockOverlay(LockMode.UNLOCK)
        }
        AppLockService.syncState(this, store)
        prewarmBrowserNetwork()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (isLockOverlayOpen) {
                    if (lockMode == LockMode.UNLOCK) {
                        moveTaskToBack(true)
                    } else {
                        hideLockOverlay()
                    }
                } else if (exitVideoFullscreen()) {
                    // Exited HTML5 video fullscreen cleanly
                } else if (::ytMusicController.isInitialized && ytMusicController.handleBack()) {
                    // Handled cleanly inside YouTube Music overlay (minimizes while audio keeps playing)
                } else if (::turboSaverController.isInitialized && turboSaverController.handleBack()) {
                    // Minimized Turbo Saver cleanly
                } else if (::examStudioController.isInitialized && examStudioController.handleBack()) {
                    // Minimized Exam Studio cleanly
                } else if (::instaStoryController.isInitialized && instaStoryController.handleBack()) {
                    // Minimized InstaStory cleanly
                } else if (isExploreOpen) {
                    handleExploreBack()
                } else if (isAppsHubOpen) {
                    closeAppsHubOverlay()
                } else if (isSettingsOpen) {
                    closeSettingsOverlay()
                } else if (isRecentsOpen) {
                    closeRecentsOverlay()
                } else {
                    handleBackAction()
                }
            }
        })
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun isLightUi(): Boolean = !store.darkMode

    private fun uiTextPrimary(): Int =
        if (isLightUi()) Color.parseColor("#0F172A") else Color.WHITE

    private fun uiTextSecondary(): Int =
        if (isLightUi()) Color.parseColor("#475569") else Color.parseColor("#CBD5E1")

    private fun uiTextMuted(): Int =
        if (isLightUi()) Color.parseColor("#64748B") else Color.parseColor("#94A3B8")

    private fun uiSurfaceSolid(): Int =
        if (isLightUi()) Color.parseColor("#F4F6FB") else ContextCompat.getColor(this, R.color.tb_background)

    private fun uiCardFill(strong: Boolean = false): Int = when {
        isLightUi() && hasActiveWallpaper -> Color.parseColor(if (strong) "#DCEEF2F9" else "#C2F8FAFC")
        isLightUi() -> Color.parseColor("#FFFFFF")
        hasActiveWallpaper -> Color.parseColor(if (strong) "#6E0E1523" else "#5C0E1523")
        else -> Color.parseColor("#E6111827")
    }

    private fun uiCardStroke(): Int = when {
        isLightUi() && hasActiveWallpaper -> Color.parseColor("#2E0F172A")
        isLightUi() -> Color.parseColor("#1A0F172A")
        hasActiveWallpaper -> Color.parseColor("#38FFFFFF")
        else -> Color.parseColor("#243045")
    }

    private fun uiOverlayBgColor(): Int = when {
        isLightUi() && hasActiveWallpaper -> Color.parseColor("#4DF8FAFC")
        isLightUi() -> Color.parseColor("#F5F4F6FB")
        hasActiveWallpaper -> Color.parseColor("#38050912")
        else -> Color.parseColor("#F5070A10")
    }

    private fun applySystemThemeChrome() {
        val light = isLightUi()
        val bgSolid = uiSurfaceSolid()
        val textPrimary = uiTextPrimary()
        val textSecondary = uiTextSecondary()
        val textMuted = uiTextMuted()

        if (::rootShellFrame.isInitialized) rootShellFrame.setBackgroundColor(bgSolid)
        if (::appWallpaperScrim.isInitialized) {
            appWallpaperScrim.setBackgroundColor(
                if (light) Color.parseColor("#62F8FAFC") else Color.parseColor("#3D070B14")
            )
        }
        if (::homeBrandTitle.isInitialized) homeBrandTitle.setTextColor(textPrimary)
        if (::homeBrandSubtitle.isInitialized) homeBrandSubtitle.setTextColor(textSecondary)
        if (::homeGestureTip.isInitialized) homeGestureTip.setTextColor(textMuted)
        if (::recentSectionTitle.isInitialized) recentSectionTitle.setTextColor(textSecondary)
        if (::btnHomeApps.isInitialized) {
            btnHomeApps.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
                setColor(
                    when {
                        light && hasActiveWallpaper -> Color.parseColor("#C2F8FAFC")
                        light -> Color.parseColor("#E2E8F0")
                        else -> Color.parseColor("#520E1523")
                    }
                )
                setStroke(
                    dp(1),
                    if (light) Color.parseColor("#240F172A") else Color.parseColor("#3DFFFFFF")
                )
            }
        }
        if (::btnHomeAppsIcon.isInitialized) btnHomeAppsIcon.setColorFilter(textPrimary)
        if (::btnHomeAppsLabel.isInitialized) btnHomeAppsLabel.setTextColor(textPrimary)
        if (::btnHomeThemeToggle.isInitialized) btnHomeThemeToggle.setColorFilter(textSecondary)
        if (::btnHomeSettings.isInitialized) btnHomeSettings.setColorFilter(textSecondary)
        if (::settingsTitle.isInitialized) settingsTitle.setTextColor(textPrimary)
        if (::appsHubTitle.isInitialized) appsHubTitle.setTextColor(textPrimary)
        if (::appsHubSubtitle.isInitialized) appsHubSubtitle.setTextColor(textSecondary)

        val closeBgColor = if (light) Color.parseColor("#180F172A") else Color.parseColor("#33FFFFFF")
        val closeStrokeColor = if (light) Color.parseColor("#240F172A") else Color.parseColor("#33FFFFFF")
        if (::btnSettingsClose.isInitialized) {
            btnSettingsClose.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(closeBgColor)
                setStroke(dp(1), closeStrokeColor)
            }
            btnSettingsClose.setColorFilter(textPrimary)
        }
        if (::btnAppsHubClose.isInitialized) {
            btnAppsHubClose.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(closeBgColor)
                setStroke(dp(1), closeStrokeColor)
            }
            btnAppsHubClose.setColorFilter(textPrimary)
        }
        if (::urlInput.isInitialized) {
            urlInput.setTextColor(textPrimary)
            urlInput.setHintTextColor(textMuted)
        }
        if (::urlSearchIcon.isInitialized) urlSearchIcon.setColorFilter(textSecondary)
        if (::btnReload.isInitialized) btnReload.setColorFilter(textSecondary)
        if (::btnHome.isInitialized) btnHome.setColorFilter(textPrimary)
        if (::btnTabs.isInitialized) btnTabs.setTextColor(textPrimary)
        if (::btnHomeEdit.isInitialized) updateHomeEditButtonUi()

        @Suppress("DEPRECATION")
        window.statusBarColor = bgSolid
        @Suppress("DEPRECATION")
        window.navigationBarColor = bgSolid
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
    }

    private fun styleDockAndRecentsChrome() {
        val accentColor = ContextCompat.getColor(this, R.color.tb_accent)
        val light = isLightUi()
        applySystemThemeChrome()

        bottomBar.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(28).toFloat()
            setColor(if (light) Color.parseColor("#F5FFFFFF") else Color.parseColor("#11131A"))
            setStroke(dp(1), if (light) Color.parseColor("#1F09090B") else Color.parseColor("#24FFFFFF"))
        }

        urlInputContainer.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(20).toFloat()
            setColor(if (light) Color.parseColor("#F1F2F6") else Color.parseColor("#1B1E28"))
        }

        btnTabs.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(8).toFloat()
            setColor(Color.TRANSPARENT)
            setStroke(dp(2), uiTextPrimary())
        }

        recentsCloseAllBtn.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#3DFFFFFF"))
            setStroke(dp(1), Color.parseColor("#33FFFFFF"))
        }

        recentsPrivateBtn.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(24).toFloat()
            setColor(Color.parseColor("#2A7C3AED"))
            setStroke(dp(1), Color.parseColor("#55A78BFA"))
        }

        recentsNewTabBtn.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(24).toFloat()
            setColor(accentColor)
        }

        recentsDoneBtn.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(24).toFloat()
            setColor(Color.parseColor("#1E293B"))
            setStroke(dp(1), Color.parseColor("#33FFFFFF"))
        }
        recentsDoneBtn.setTextColor(Color.WHITE)

        dockHoldProgress.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(2).toFloat()
            setColor(accentColor)
        }

        btnPageMenu.background = null
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupRecentsCarousel() {
        val layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        recentsRecyclerView.layoutManager = layoutManager

        val screenW = resources.displayMetrics.widthPixels
        val cardW = (screenW * 0.78f).toInt()
        val sidePad = ((screenW - cardW) / 2).coerceAtLeast(dp(18))
        recentsRecyclerView.setPadding(sidePad, 0, sidePad, 0)

        val snapHelper = PagerSnapHelper()
        snapHelper.attachToRecyclerView(recentsRecyclerView)

        recentsRecyclerView.setHasFixedSize(true)
        recentsRecyclerView.setItemViewCacheSize(6)

        recentsAdapter = RecentsCarouselAdapter(
            cardWidth = cardW,
            onSelectTab = { adapterPos ->
                val realIdx = recentsTabIndices.getOrNull(adapterPos) ?: return@RecentsCarouselAdapter
                tabManager.restoreAllWebViewsToContainer()
                val tab = tabManager.tabs.getOrNull(realIdx)
                tabManager.switchTo(realIdx)
                if (tab != null && BrowserStore.isBuiltInAppUrl(tab.url)) {
                    tab.showingHome = false
                    persistOpenTabs()
                    closeRecentsOverlay()
                    openBuiltInApp(tab.url)
                    return@RecentsCarouselAdapter
                }
                // Tapping a card that has a website opens directly back into the live site!
                if (tab != null && tab.url.isNotBlank() && tab.url != "about:blank") {
                    tab.showingHome = false
                }
                persistOpenTabs()
                syncUi()
                closeRecentsOverlay()
            },
            onCloseTab = { adapterPos ->
                val realIdx = recentsTabIndices.getOrNull(adapterPos) ?: return@RecentsCarouselAdapter
                val closing = tabManager.tabs.getOrNull(realIdx)
                if (closing != null && BrowserStore.isYtMusicUrl(closing.url) && ::ytMusicController.isInitialized) {
                    ytMusicController.stopPlayback()
                    stopBackgroundService()
                }
                tabManager.closeTab(realIdx)
                refreshRecentsTabIndices()
                val activePos = recentsTabIndices.indexOf(tabManager.activeIndex)
                focusedRecentsIndex = if (activePos >= 0) activePos else 0.coerceAtMost((recentsTabIndices.size - 1).coerceAtLeast(0))
                updateMiniStripPadding()
                renderRecentsSpaceRail()
                recentsAdapter.notifyDataSetChanged()
                recentsMiniAdapter.notifyDataSetChanged()
                persistOpenTabs()
                syncUi()
            }
        )
        recentsRecyclerView.adapter = recentsAdapter

        val miniLayoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        recentsMiniStrip.layoutManager = miniLayoutManager
        recentsMiniStrip.setHasFixedSize(true)
        recentsMiniStrip.itemAnimator = null
        recentsMiniStrip.setItemViewCacheSize(14)
        val snapMini = LinearSnapHelper()
        snapMini.attachToRecyclerView(recentsMiniStrip)
        miniSnapHelper = snapMini

        recentsMiniAdapter = RecentsMiniStripAdapter { adapterPos ->
            val realIdx = recentsTabIndices.getOrNull(adapterPos) ?: return@RecentsMiniStripAdapter
            if (adapterPos == focusedRecentsIndex) {
                tabManager.restoreAllWebViewsToContainer()
                val tab = tabManager.tabs.getOrNull(realIdx)
                tabManager.switchTo(realIdx)
                if (tab != null && BrowserStore.isBuiltInAppUrl(tab.url)) {
                    tab.showingHome = false
                    persistOpenTabs()
                    closeRecentsOverlay()
                    openBuiltInApp(tab.url)
                    return@RecentsMiniStripAdapter
                }
                if (tab != null && tab.url.isNotBlank() && tab.url != "about:blank") {
                    tab.showingHome = false
                }
                persistOpenTabs()
                syncUi()
                closeRecentsOverlay()
            } else {
                val prev = focusedRecentsIndex
                focusedRecentsIndex = adapterPos
                recentsMiniStrip.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                recentsMiniAdapter.notifyItemChanged(prev)
                recentsMiniAdapter.notifyItemChanged(adapterPos)
                centerMiniPosition(adapterPos, smooth = true)
                recentsRecyclerView.smoothScrollToPosition(adapterPos)
            }
        }
        recentsMiniStrip.adapter = recentsMiniAdapter

        recentsMiniStrip.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING) {
                    isScrubbingMini = true
                    isUserDraggingBig = false
                } else if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                    if (isScrubbingMini) {
                        val snapped = snapMini.findSnapView(miniLayoutManager)
                        val pos = if (snapped != null) miniLayoutManager.getPosition(snapped) else RecyclerView.NO_POSITION
                        if (pos != RecyclerView.NO_POSITION) {
                            layoutManager.scrollToPositionWithOffset(pos, 0)
                            recentsRecyclerView.post { applyCarouselScale(recentsRecyclerView) }
                        }
                    }
                    isScrubbingMini = false
                }
            }

            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                applyMiniStripScale(recyclerView)
                if (!isScrubbingMini || isUserDraggingBig) return
                val snapped = snapMini.findSnapView(miniLayoutManager)
                val pos = if (snapped != null) miniLayoutManager.getPosition(snapped) else RecyclerView.NO_POSITION
                if (pos != RecyclerView.NO_POSITION && pos != focusedRecentsIndex) {
                    val prev = focusedRecentsIndex
                    focusedRecentsIndex = pos
                    recentsMiniStrip.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    recentsMiniAdapter.notifyItemChanged(prev)
                    recentsMiniAdapter.notifyItemChanged(pos)
                    // Instantly sync big card above with zero click required!
                    layoutManager.scrollToPositionWithOffset(pos, 0)
                    recentsRecyclerView.post { applyCarouselScale(recentsRecyclerView) }
                }
            }
        })

        recentsRecyclerView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING) {
                    isUserDraggingBig = true
                    isScrubbingMini = false
                } else if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                    isUserDraggingBig = false
                }
            }

            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                applyCarouselScale(recyclerView)
                if (isScrubbingMini) return
                val snapped = snapHelper.findSnapView(layoutManager)
                val pos = if (snapped != null) layoutManager.getPosition(snapped) else RecyclerView.NO_POSITION
                if (pos != RecyclerView.NO_POSITION && pos != focusedRecentsIndex) {
                    val prev = focusedRecentsIndex
                    focusedRecentsIndex = pos
                    recentsMiniAdapter.notifyItemChanged(prev)
                    recentsMiniAdapter.notifyItemChanged(pos)
                    centerMiniPosition(pos, smooth = true)
                }
            }
        })

        cbRecentsLiveMode.setOnCheckedChangeListener { _, checked ->
            if (recentsLiveMode == checked) return@setOnCheckedChangeListener
            if (checked) {
                recentsLiveMode = true
                store.recentsLiveMode = true
                recentsAdapter.notifyDataSetChanged()
                uiHandler.removeCallbacks(recentsLiveRefreshRunnable)
                uiHandler.postDelayed(recentsLiveRefreshRunnable, 650L)
                Toast.makeText(this, "Live mode ON — use sites inside cards", Toast.LENGTH_SHORT).show()
            } else {
                // Capture REAL GPU pixels of every currently visible live card BEFORE moving WebViews back!
                uiHandler.removeCallbacks(recentsLiveRefreshRunnable)
                snapshotVisibleLiveCardsThen {
                    recentsLiveMode = false
                    store.recentsLiveMode = false
                    tabManager.restoreAllWebViewsToContainer()
                    recentsAdapter.notifyDataSetChanged()
                    recentsMiniAdapter.notifyDataSetChanged()
                    Toast.makeText(this, "Live mode OFF — tap card to open full", Toast.LENGTH_SHORT).show()
                }
            }
        }

        findViewById<Button>(R.id.btnRecentsDone).setOnClickListener {
            closeRecentsOverlay()
        }

        recentsCloseAllBtn.setOnClickListener {
            val activeSpaceGroup = selectedSpaceGroup()
            if (activeSpaceGroup == null) {
                if (::ytMusicController.isInitialized) {
                    ytMusicController.stopPlayback()
                }
                stopBackgroundService()
                tabManager.closeAllTabs()
                persistOpenTabs(flush = true)
                syncUi()
                closeRecentsOverlay()
                Toast.makeText(this, "All tabs closed", Toast.LENGTH_SHORT).show()
            } else {
                val toClose = visibleTabIndicesForSpace(activeSpaceGroup.id).sortedDescending()
                if (toClose.isEmpty()) {
                    Toast.makeText(this, "No tabs in ${activeSpaceGroup.name}", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                toClose.forEach { idx ->
                    val closing = tabManager.tabs.getOrNull(idx)
                    if (closing != null && BrowserStore.isYtMusicUrl(closing.url) && ::ytMusicController.isInitialized) {
                        ytMusicController.stopPlayback()
                        stopBackgroundService()
                    }
                    tabManager.closeTab(idx)
                }
                persistOpenTabs(flush = true)
                refreshRecentsTabIndices()
                renderRecentsSpaceRail()
                recentsAdapter.notifyDataSetChanged()
                recentsMiniAdapter.notifyDataSetChanged()
                syncUi()
                Toast.makeText(this, "Closed ${activeSpaceGroup.name} tabs", Toast.LENGTH_SHORT).show()
            }
        }

        recentsNewTabBtn.setOnClickListener {
            tabManager.restoreAllWebViewsToContainer()
            val grp = selectedSpaceGroup()
            val pid = if (grp != null) safeProfileName(grp.profileId) else "default"
            val plabel = if (grp != null && !grp.isOther) grp.name else ""
            tabManager.createTab(
                initialUrl = "",
                isIncognito = false,
                switchToTab = true,
                profileId = pid,
                profileLabel = plabel,
                initialDesktopMode = store.desktopMode
            )
            persistOpenTabs(flush = true)
            syncUi()
            closeRecentsOverlay()
        }

        recentsPrivateBtn.setOnClickListener {
            tabManager.restoreAllWebViewsToContainer()
            val grp = selectedSpaceGroup()
            val pid = if (grp != null) safeProfileName(grp.profileId) else "default"
            val plabel = if (grp != null && !grp.isOther) grp.name else ""
            tabManager.createTab(
                initialUrl = "",
                isIncognito = true,
                switchToTab = true,
                profileId = pid,
                profileLabel = plabel,
                initialDesktopMode = store.desktopMode
            )
            persistOpenTabs(flush = true)
            syncUi()
            closeRecentsOverlay()
        }

        // Completely block native Android floating Paste / Clipboard / AI Creation / Selection popups
        val noOpActionMode = object : ActionMode.Callback {
            override fun onCreateActionMode(mode: ActionMode?, menu: Menu?): Boolean = false
            override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?): Boolean = false
            override fun onActionItemClicked(mode: ActionMode?, item: MenuItem?): Boolean = false
            override fun onDestroyActionMode(mode: ActionMode?) = Unit
        }
        urlInput.isLongClickable = false
        urlInput.setTextIsSelectable(false)
        urlInput.isCursorVisible = false
        urlInput.customSelectionActionModeCallback = noOpActionMode
        urlInput.customInsertionActionModeCallback = noOpActionMode
        urlInput.setOnLongClickListener { true }
        urlInput.setOnFocusChangeListener { _, hasFocus ->
            urlInput.isCursorVisible = hasFocus
        }

        // Dedicated touch handler for the Search/URL bar:
        // Returns true on ACTION_DOWN so Android's EditText cursor/handle/Paste menu NEVER triggers while holding.
        // Clean short tap opens the keyboard; Activity.dispatchTouchEvent handles the 0.25s hold everywhere on the dock.
        urlInput.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> true
                MotionEvent.ACTION_MOVE -> true
                MotionEvent.ACTION_UP -> {
                    if (!dockHoldTriggered) {
                        val movedX = abs(event.rawX - dockDownRawX)
                        val movedY = abs(event.rawY - dockDownRawY)
                        if (movedX <= dp(24) && movedY <= dp(24)) {
                            urlInput.requestFocus()
                            urlInput.isCursorVisible = true
                            urlInput.setSelection(urlInput.text?.length ?: 0)
                            showSoftKeyboard()
                        }
                    }
                    true
                }
                else -> true
            }
        }

        // Normal short tap on Tabs count opens Recent Tabs instantly
        btnTabs.setOnClickListener {
            openRecentsOverlay()
        }
    }

    private fun startDockHold(rawX: Float, rawY: Float, downTime: Long) {
        cancelDockHold()
        dockHoldTriggered = false
        dockHoldActive = true
        dockDownRawX = rawX
        dockDownRawY = rawY
        dockDownTime = downTime
        uiHandler.postDelayed(dockHoldShowRunnable, HOLD_VISUAL_DELAY_MS)
        uiHandler.postDelayed(dockHoldTriggerRunnable, HOLD_OPEN_TABS_MS)
    }

    private fun cancelDockHold() {
        dockHoldActive = false
        uiHandler.removeCallbacks(dockHoldShowRunnable)
        uiHandler.removeCallbacks(dockHoldTriggerRunnable)
        if (::dockHoldProgress.isInitialized) {
            dockHoldProgress.animate().cancel()
            dockHoldProgress.alpha = 0f
            dockHoldProgress.scaleX = 0f
        }
    }

    private fun isInsideBottomDock(rawX: Float, rawY: Float): Boolean {
        if (!::bottomDockOuter.isInitialized || bottomDockOuter.visibility != View.VISIBLE) return false
        bottomDockOuter.getLocationOnScreen(dockLocation)
        dockRect.set(
            dockLocation[0],
            dockLocation[1] - dp(8),
            dockLocation[0] + bottomDockOuter.width,
            dockLocation[1] + bottomDockOuter.height + dp(8)
        )
        return dockRect.contains(rawX.toInt(), rawY.toInt())
    }

    private fun isOnMainHomeScreen(): Boolean {
        if (isRecentsOpen || isSettingsOpen || isAppsHubOpen || isExploreOpen || isLockOverlayOpen) return false
        if (::ytMusicController.isInitialized && ytMusicController.isOpen) return false
        if (::turboSaverController.isInitialized && turboSaverController.isOpen) return false
        if (::examStudioController.isInitialized && examStudioController.isOpen) return false
        if (::instaStoryController.isInitialized && instaStoryController.isOpen) return false
        val active = tabManager.activeTab ?: return true
        val hasRealUrl = active.url.isNotBlank() && active.url != "about:blank" && !BrowserStore.isBuiltInAppUrl(active.url)
        return active.showingHome || !hasRealUrl
    }

    private fun isYouTubeFullscreenActive(): Boolean {
        if (isRecentsOpen || isSettingsOpen || isAppsHubOpen || isExploreOpen || isLockOverlayOpen) return false
        if (customFullscreenView != null) return false
        if (::ytMusicController.isInitialized && ytMusicController.isOpen) return false
        if (::turboSaverController.isInitialized && turboSaverController.isOpen) return false
        if (::examStudioController.isInitialized && examStudioController.isOpen) return false
        if (::instaStoryController.isInitialized && instaStoryController.isOpen) return false
        val active = tabManager.activeTab ?: return false
        return !active.showingHome && (AdBlockEngine.isYouTubeHost(active.url) || FocusStore.isHubWebAppUrl(active.url))
    }

    private fun isInsideYouTubeBottomHoldZone(rawY: Float): Boolean {
        val totalH = window.decorView.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
        return rawY >= (totalH - dp(72))
    }

    private fun startYtBottomHold(rawX: Float, rawY: Float, downTime: Long) {
        ytBottomHoldActive = true
        ytBottomHoldTriggered = false
        ytBottomDownRawX = rawX
        ytBottomDownRawY = rawY
        ytBottomDownTime = downTime
        uiHandler.removeCallbacks(ytBottomHoldTriggerRunnable)
        uiHandler.postDelayed(ytBottomHoldTriggerRunnable, YT_BOTTOM_HOLD_HOME_MS)
    }

    private fun cancelYtBottomHold() {
        ytBottomHoldActive = false
        uiHandler.removeCallbacks(ytBottomHoldTriggerRunnable)
    }

    /**
     * Intercepts ALL touches at the Activity level BEFORE any child view sees them.
     * - On normal screens: holding ANYWHERE on the bottom nav dock for 0.25s opens Recent Tabs.
     * - In full-screen YouTube: holding ANYWHERE in the bottom ~72dp strip for 0.25s
     *   (even when YouTube's own bottom bar is auto-hidden) minimizes YouTube straight to
     *   OmniX Home while keeping YouTube playing/alive in the background.
     */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (isLockOverlayOpen) {
            cancelYtBottomHold()
            return super.dispatchTouchEvent(ev)
        }
        if (isYouTubeFullscreenActive()) {
            cancelDockHold()
            dockSwipeCandidate = false
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (isInsideYouTubeBottomHoldZone(ev.rawY)) {
                        startYtBottomHold(ev.rawX, ev.rawY, ev.downTime)
                    } else {
                        cancelYtBottomHold()
                    }
                }
                MotionEvent.ACTION_MOVE -> {
                    if (ytBottomHoldActive) {
                        val moved = abs(ev.rawX - ytBottomDownRawX) > dp(18) ||
                            abs(ev.rawY - ytBottomDownRawY) > dp(18)
                        if (moved) cancelYtBottomHold()
                    }
                }
                MotionEvent.ACTION_UP -> {
                    val wasTriggered = ytBottomHoldTriggered
                    cancelYtBottomHold()
                    if (wasTriggered) {
                        ytBottomHoldTriggered = false
                        return true
                    }
                }
                MotionEvent.ACTION_CANCEL -> {
                    cancelYtBottomHold()
                }
            }
            return super.dispatchTouchEvent(ev)
        } else if (ytBottomHoldActive || ytBottomHoldTriggered) {
            cancelYtBottomHold()
            if (ev.actionMasked == MotionEvent.ACTION_UP && ytBottomHoldTriggered) {
                ytBottomHoldTriggered = false
                return true
            }
        }
        if (!isRecentsOpen) {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (isInsideBottomDock(ev.rawX, ev.rawY)) {
                        dockSwipeCandidate = true
                        startDockHold(ev.rawX, ev.rawY, ev.downTime)
                    } else {
                        dockSwipeCandidate = false
                        cancelDockHold()
                    }
                }
                MotionEvent.ACTION_MOVE -> {
                    if (dockHoldActive) {
                        val moved = abs(ev.rawX - dockDownRawX) > dp(48) ||
                            abs(ev.rawY - dockDownRawY) > dp(48)
                        if (moved) cancelDockHold()
                    }
                }
                MotionEvent.ACTION_UP -> {
                    val wasTriggered = dockHoldTriggered
                    val wasSwipeCandidate = dockSwipeCandidate
                    dockSwipeCandidate = false
                    cancelDockHold()
                    if (wasTriggered) {
                        dockHoldTriggered = false
                        return true
                    }
                    if (wasSwipeCandidate) {
                        val deltaX = ev.rawX - dockDownRawX
                        val deltaY = ev.rawY - dockDownRawY
                        val spaceIndices = visibleTabIndicesForSpace(selectedSpaceFilter)
                        if (abs(deltaX) > dp(64) && abs(deltaX) > abs(deltaY) * 1.4f && spaceIndices.size > 1) {
                            val cancelEvent = MotionEvent.obtain(
                                dockDownTime,
                                ev.eventTime,
                                MotionEvent.ACTION_CANCEL,
                                ev.rawX,
                                ev.rawY,
                                0
                            )
                            super.dispatchTouchEvent(cancelEvent)
                            cancelEvent.recycle()

                            val curPos = spaceIndices.indexOf(tabManager.activeIndex).let { if (it >= 0) it else 0 }
                            val nextPos = if (deltaX < 0) {
                                (curPos + 1) % spaceIndices.size
                            } else {
                                (curPos - 1 + spaceIndices.size) % spaceIndices.size
                            }
                            val nextIdx = spaceIndices[nextPos]
                            bottomBar.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            tabManager.switchTo(nextIdx)
                            persistOpenTabs()
                            syncUi()
                            return true
                        }
                    }
                }
                MotionEvent.ACTION_CANCEL -> {
                    dockSwipeCandidate = false
                    cancelDockHold()
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun showSoftKeyboard() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showSoftInput(urlInput, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun hideSoftKeyboard() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(urlInput.windowToken, 0)
    }

    private fun applyCarouselScale(recyclerView: RecyclerView) {
        val centerX = recyclerView.width / 2f
        for (i in 0 until recyclerView.childCount) {
            val child = recyclerView.getChildAt(i) ?: continue
            val childCenter = (child.left + child.right) / 2f
            val dist = abs(centerX - childCenter) / recyclerView.width.coerceAtLeast(1)
            val scale = (1f - dist * 0.24f).coerceIn(0.86f, 1f)
            val alpha = (1f - dist * 0.45f).coerceIn(0.70f, 1f)
            child.scaleX = scale
            child.scaleY = scale
            child.alpha = alpha
        }
    }

    private fun applyMiniStripScale(recyclerView: RecyclerView) {
        val centerX = recyclerView.width / 2f
        if (centerX <= 0f) return
        for (i in 0 until recyclerView.childCount) {
            val child = recyclerView.getChildAt(i) ?: continue
            val childCenter = (child.left + child.right) / 2f
            val dist = (abs(centerX - childCenter) / (dp(MINI_ITEM_STRIDE_DP) * 2.4f)).coerceIn(0f, 1f)
            val scale = 1.12f - dist * 0.22f
            val alpha = 1f - dist * 0.42f
            child.scaleX = scale
            child.scaleY = scale
            child.alpha = alpha
        }
    }

    private fun centerMiniPosition(pos: Int, smooth: Boolean) {
        val lm = recentsMiniStrip.layoutManager as? LinearLayoutManager ?: return
        if (smooth) {
            recentsMiniStrip.smoothScrollToPosition(pos)
            recentsMiniStrip.postDelayed({
                if (!isScrubbingMini && focusedRecentsIndex == pos) {
                    lm.scrollToPositionWithOffset(pos, 0)
                    applyMiniStripScale(recentsMiniStrip)
                }
            }, 220L)
        } else {
            lm.scrollToPositionWithOffset(pos, 0)
            recentsMiniStrip.post { applyMiniStripScale(recentsMiniStrip) }
        }
    }

    private fun updateMiniStripPadding() {
        val screenW = resources.displayMetrics.widthPixels
        val itemW = dp(MINI_CARD_W_DP + MINI_CARD_SIDE_MARGIN_DP * 2)
        // Always pad both sides to half-screen so even 1, 2, 4, or 5 tabs scrub freely across the exact center!
        val sidePad = ((screenW - itemW) / 2).coerceAtLeast(dp(16))
        recentsMiniStrip.setPadding(sidePad, 0, sidePad, 0)
    }

    private fun refreshLiveCardsPixelCopy() {
        if (!isRecentsOpen || !recentsLiveMode) return
        val lm = recentsRecyclerView.layoutManager as? LinearLayoutManager ?: return
        if (recentsTabIndices.isEmpty()) return
        val first = lm.findFirstVisibleItemPosition().coerceAtLeast(0)
        val last = lm.findLastVisibleItemPosition().coerceAtMost(recentsTabIndices.lastIndex)
        if (last < first) return

        for (pos in first..last) {
            val realIdx = recentsTabIndices.getOrNull(pos) ?: continue
            val tab = tabManager.tabs.getOrNull(realIdx) ?: continue
            if (tab.url.isBlank() || tab.url == "about:blank") continue
            val cardHolder = recentsRecyclerView.findViewHolderForAdapterPosition(pos) as? RecentsCarouselAdapter.CardHolder ?: continue
            if (cardHolder.mountedTabId != tab.id) continue
            tabManager.captureViewWithPixelCopy(window, cardHolder.liveWebHost, tab, uiHandler) { bmp ->
                if (bmp == null || bmp.isRecycled) return@captureViewWithPixelCopy
                val miniHolder = recentsMiniStrip.findViewHolderForAdapterPosition(pos) as? RecentsMiniStripAdapter.MiniHolder
                if (miniHolder != null) {
                    miniHolder.previewImg.setImageBitmap(bmp)
                    miniHolder.previewImg.visibility = View.VISIBLE
                    miniHolder.iconBg.visibility = View.GONE
                }
            }
        }
    }

    private fun snapshotVisibleLiveCardsThen(onAllDone: () -> Unit) {
        val lm = recentsRecyclerView.layoutManager as? LinearLayoutManager
        if (lm == null || recentsTabIndices.isEmpty()) {
            onAllDone()
            return
        }
        val first = lm.findFirstVisibleItemPosition().coerceAtLeast(0)
        val last = lm.findLastVisibleItemPosition().coerceAtMost(recentsTabIndices.lastIndex)
        val targets = mutableListOf<Pair<BrowserTab, View>>()
        for (pos in first..last) {
            val realIdx = recentsTabIndices.getOrNull(pos) ?: continue
            val tab = tabManager.tabs.getOrNull(realIdx) ?: continue
            if (tab.url.isBlank() || tab.url == "about:blank") continue
            val cardHolder = recentsRecyclerView.findViewHolderForAdapterPosition(pos) as? RecentsCarouselAdapter.CardHolder ?: continue
            if (cardHolder.mountedTabId == tab.id && cardHolder.liveWebHost.isShown) {
                targets.add(tab to cardHolder.liveWebHost)
            }
        }
        if (targets.isEmpty()) {
            onAllDone()
            return
        }
        var finished = false
        var remaining = targets.size
        val finishOnce = {
            if (!finished) {
                finished = true
                onAllDone()
            }
        }
        uiHandler.postDelayed({ finishOnce() }, 120L)
        targets.forEach { (tab, view) ->
            tabManager.captureViewWithPixelCopy(window, view, tab, uiHandler) {
                remaining--
                if (remaining <= 0) {
                    finishOnce()
                }
            }
        }
    }

    private fun selectedSpaceGroup(): AccountGroup? {
        if (selectedSpaceFilter == "all") return null
        return store.getAccountGroups().find { it.id == selectedSpaceFilter }
    }

    private fun visibleTabIndicesForSpace(spaceId: String): List<Int> {
        if (!::tabManager.isInitialized) return emptyList()
        if (spaceId == "all") return tabManager.tabs.indices.toList()
        val groups = store.getAccountGroups()
        val group = groups.find { it.id == spaceId } ?: return tabManager.tabs.indices.toList()
        val targetProfile = safeProfileName(group.profileId)
        return tabManager.tabs.mapIndexedNotNull { idx, tab ->
            val tabProfile = safeProfileName(tab.profileId)
            val isBuiltIn = BrowserStore.isBuiltInAppUrl(tab.url) || BrowserStore.isP2pChatUrl(tab.url)
            val matches = when {
                isBuiltIn -> group.isOther
                tabProfile == targetProfile -> true
                group.isOther && tabProfile == "default" -> true
                else -> false
            }
            if (matches) idx else null
        }
    }

    private fun refreshRecentsTabIndices() {
        recentsTabIndices = visibleTabIndicesForSpace(selectedSpaceFilter)
    }

    private fun setSelectedSpace(spaceId: String, rerenderHome: Boolean = true) {
        val groups = store.getAccountGroups()
        val resolved = if (spaceId != "all" && groups.any { it.id == spaceId }) spaceId else "all"
        selectedSpaceFilter = resolved
        store.lastSelectedSpaceId = resolved
        refreshRecentsTabIndices()
        if (rerenderHome && ::quickSitesContainer.isInitialized) {
            renderQuickSites()
        }
        if (::btnTabs.isInitialized) {
            btnTabs.text = visibleTabIndicesForSpace(selectedSpaceFilter).size.toString()
        }
    }

    private fun renderRecentsSpaceRail() {
        if (!::recentsSpaceRail.isInitialized) return
        recentsSpaceRail.removeAllViews()
        val groups = store.getAccountGroups()

        fun makeRecentsPill(label: String, count: Int, spaceId: String, dotColor: Int?) {
            val selected = selectedSpaceFilter == spaceId
            val pill = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
                setPadding(dp(10), dp(6), dp(10), dp(6))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(999).toFloat()
                    if (selected) {
                        setColor(dotColor ?: Color.parseColor("#F4F4F5"))
                    } else {
                        setColor(Color.parseColor("#1C2230"))
                        setStroke(dp(1), Color.parseColor("#2A3244"))
                    }
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(6) }
                setOnClickListener {
                    setSelectedSpace(spaceId, rerenderHome = true)
                    tabManager.restoreAllWebViewsToContainer()
                    refreshRecentsTabIndices()
                    val activePos = recentsTabIndices.indexOf(tabManager.activeIndex)
                    focusedRecentsIndex = if (activePos >= 0) activePos else 0
                    renderRecentsSpaceRail()
                    updateMiniStripPadding()
                    recentsAdapter.notifyDataSetChanged()
                    recentsMiniAdapter.notifyDataSetChanged()
                    if (recentsTabIndices.isNotEmpty()) {
                        recentsRecyclerView.scrollToPosition(focusedRecentsIndex)
                        centerMiniPosition(focusedRecentsIndex, smooth = false)
                    }
                }
            }

            if (dotColor != null && !selected) {
                pill.addView(View(this).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(dotColor)
                    }
                    layoutParams = LinearLayout.LayoutParams(dp(6), dp(6)).apply { marginEnd = dp(6) }
                })
            }

            val textColor = when {
                selected && dotColor == null -> Color.parseColor("#09090B")
                selected -> Color.WHITE
                else -> Color.parseColor("#CBD5E1")
            }

            pill.addView(TextView(this).apply {
                text = if (count > 0) "$label · $count" else label
                textSize = 11f
                maxLines = 1
                setTextColor(textColor)
                setTypeface(typeface, if (selected) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
            })
            recentsSpaceRail.addView(pill)
        }

        makeRecentsPill("All", tabManager.tabs.size, "all", null)
        groups.forEachIndexed { idx, group ->
            val shortName = if (group.isOther) "Other" else group.name
            val count = visibleTabIndicesForSpace(group.id).size
            makeRecentsPill(shortName, count, group.id, parseGroupColor(group.colorHex))
        }
    }

    private fun openRecentsOverlay() {
        val showOverlayNow = {
            recentsLiveMode = store.recentsLiveMode
            cbRecentsLiveMode.isChecked = recentsLiveMode
            refreshRecentsTabIndices()
            renderRecentsSpaceRail()
            val activePos = recentsTabIndices.indexOf(tabManager.activeIndex)
            val target = if (activePos >= 0) activePos else 0.coerceAtMost((recentsTabIndices.size - 1).coerceAtLeast(0))
            focusedRecentsIndex = target
            updateMiniStripPadding()
            recentsAdapter.notifyDataSetChanged()
            recentsMiniAdapter.notifyDataSetChanged()
            recentsOverlay.alpha = 0f
            recentsOverlay.visibility = View.VISIBLE
            recentsOverlay.animate().alpha(1f).setDuration(170).start()
            isRecentsOpen = true
            // Hide Home screen, bottom search bar, and floating site button so ONLY the pure wallpaper shows behind Recents!
            homeScreen.visibility = View.GONE
            bottomDockOuter.visibility = View.GONE
            btnPageMenu.visibility = View.GONE
            pageProgress.visibility = View.GONE
            webViewContainer.visibility = View.INVISIBLE
            if (hasActiveWallpaper) {
                appWallpaperBg.visibility = View.VISIBLE
                appWallpaperScrim.visibility = View.VISIBLE
                recentsOverlay.setBackgroundColor(Color.parseColor("#38050912"))
            } else {
                recentsOverlay.setBackgroundColor(Color.parseColor("#F5070A10"))
            }

            if (recentsTabIndices.isNotEmpty()) {
                recentsRecyclerView.scrollToPosition(target)
                centerMiniPosition(target, smooth = false)
            }
            recentsRecyclerView.post {
                applyCarouselScale(recentsRecyclerView)
                applyMiniStripScale(recentsMiniStrip)
            }

            uiHandler.removeCallbacks(recentsLiveRefreshRunnable)
            if (recentsLiveMode) {
                uiHandler.postDelayed(recentsLiveRefreshRunnable, 650L)
            }
        }

        val active = tabManager.activeTab
        if (active != null && !active.showingHome && active.url.isNotBlank() && active.url != "about:blank" && active.webView.visibility == View.VISIBLE) {
            var launched = false
            val launchOnce = {
                if (!launched) {
                    launched = true
                    showOverlayNow()
                }
            }
            uiHandler.postDelayed({ launchOnce() }, 70L)
            tabManager.captureViewWithPixelCopy(window, active.webView, active, uiHandler) {
                launchOnce()
            }
        } else {
            showOverlayNow()
        }
    }

    private fun closeRecentsOverlay() {
        uiHandler.removeCallbacks(recentsLiveRefreshRunnable)
        tabManager.restoreAllWebViewsToContainer()
        recentsOverlay.animate().alpha(0f).setDuration(140).withEndAction {
            recentsOverlay.visibility = View.GONE
            isRecentsOpen = false
            syncUi()
        }.start()
    }

    private fun setupPatternLock() {
        btnLockCancel.setOnClickListener {
            if (lockMode != LockMode.UNLOCK) {
                hideLockOverlay()
            }
        }
        btnLockReset.setOnClickListener {
            if (lockMode == LockMode.CONFIRM_PATTERN) {
                pendingPattern = null
                showLockOverlay(LockMode.SET_PATTERN)
            }
        }
        patternLockView.onPatternComplete = { pattern ->
            handlePatternCompleted(pattern)
        }
    }

    private fun showLockOverlay(mode: LockMode, errorMessage: String? = null) {
        cancelDockHold()
        dockSwipeCandidate = false
        urlInput.clearFocus()
        hideSoftKeyboard()

        lockMode = mode
        isLockOverlayOpen = true
        if (mode == LockMode.SET_PATTERN || mode == LockMode.UNLOCK) {
            pendingPattern = null
        }

        lockTitle.text = when (mode) {
            LockMode.UNLOCK -> "${getString(R.string.app_name)} Locked"
            LockMode.SET_PATTERN -> "Set Pattern Lock"
            LockMode.CONFIRM_PATTERN -> "Confirm Pattern"
            LockMode.VERIFY_TO_DISABLE -> "Draw Current Pattern"
            LockMode.VERIFY_TO_CHANGE -> "Verify Current Pattern"
        }

        val defaultMsg = when (mode) {
            LockMode.UNLOCK -> "Draw your 3×3 pattern to unlock"
            LockMode.SET_PATTERN -> "Connect at least 4 dots to lock the app"
            LockMode.CONFIRM_PATTERN -> "Draw the same pattern again to confirm"
            LockMode.VERIFY_TO_DISABLE -> "Confirm your pattern to turn off App Lock"
            LockMode.VERIFY_TO_CHANGE -> "Draw your current pattern before setting a new one"
        }

        lockSubtitle.text = errorMessage ?: defaultMsg
        lockSubtitle.setTextColor(
            if (errorMessage != null) Color.parseColor("#F87171")
            else ContextCompat.getColor(this, R.color.tb_text_secondary)
        )

        btnLockCancel.visibility = if (mode == LockMode.UNLOCK) View.GONE else View.VISIBLE
        btnLockReset.visibility = if (mode == LockMode.CONFIRM_PATTERN) View.VISIBLE else View.GONE

        patternLockView.reset()
        appLockOverlay.visibility = View.VISIBLE
        appLockOverlay.bringToFront()
        appLockOverlay.alpha = 1f
    }

    private fun hideLockOverlay() {
        pendingPattern = null
        patternLockView.reset()
        appLockOverlay.visibility = View.GONE
        isLockOverlayOpen = false
    }

    private fun setLockError(msg: String) {
        lockSubtitle.text = msg
        lockSubtitle.setTextColor(Color.parseColor("#F87171"))
        patternLockView.showError()
    }

    private fun handlePatternCompleted(pattern: List<Int>) {
        when (lockMode) {
            LockMode.UNLOCK -> {
                if (store.verifyAppLockPattern(pattern)) {
                    isSessionUnlocked = true
                    patternLockView.showSuccess(180L)
                    uiHandler.postDelayed({ hideLockOverlay() }, 180L)
                } else {
                    setLockError("Wrong pattern — try again")
                }
            }
            LockMode.SET_PATTERN -> {
                if (pattern.size < 4) {
                    setLockError("Connect at least 4 dots")
                } else {
                    pendingPattern = pattern
                    patternLockView.showSuccess(180L)
                    uiHandler.postDelayed({
                        showLockOverlay(LockMode.CONFIRM_PATTERN)
                    }, 180L)
                }
            }
            LockMode.CONFIRM_PATTERN -> {
                val first = pendingPattern
                if (first != null && first == pattern) {
                    store.saveAppLockPattern(pattern)
                    isSessionUnlocked = true
                    patternLockView.showSuccess(220L)
                    uiHandler.postDelayed({
                        hideLockOverlay()
                        Toast.makeText(this, "Pattern lock enabled", Toast.LENGTH_SHORT).show()
                    }, 220L)
                } else {
                    setLockError("Patterns didn't match — try again")
                }
            }
            LockMode.VERIFY_TO_DISABLE -> {
                if (store.verifyAppLockPattern(pattern)) {
                    store.clearAppLockPattern()
                    patternLockView.showSuccess(200L)
                    uiHandler.postDelayed({
                        hideLockOverlay()
                        Toast.makeText(this, "Pattern lock turned OFF", Toast.LENGTH_SHORT).show()
                    }, 200L)
                } else {
                    setLockError("Wrong pattern — try again")
                }
            }
            LockMode.VERIFY_TO_CHANGE -> {
                if (store.verifyAppLockPattern(pattern)) {
                    patternLockView.showSuccess(180L)
                    uiHandler.postDelayed({
                        showLockOverlay(LockMode.SET_PATTERN)
                    }, 180L)
                } else {
                    setLockError("Wrong pattern — try again")
                }
            }
        }
    }

    private fun handleAppLockMenuAction() {
        if (!store.appLockEnabled || !store.hasAppLockPattern()) {
            showLockOverlay(LockMode.SET_PATTERN)
            return
        }
        AlertDialog.Builder(this)
            .setTitle("App Lock (Pattern)")
            .setItems(arrayOf("Turn OFF Pattern Lock", "Change Pattern", "Cancel")) { _, choice ->
                when (choice) {
                    0 -> showLockOverlay(LockMode.VERIFY_TO_DISABLE)
                    1 -> showLockOverlay(LockMode.VERIFY_TO_CHANGE)
                }
            }
            .show()
    }

    private val emptyVideoPosterBitmap: Bitmap by lazy {
        Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    }
    private var lastYtFocusApplied = false

    private fun openExternalAppLockManager() {
        val manager = AppLockManagerDialog(
            activity = this,
            store = store,
            onNeedPatternSetup = { showLockOverlay(LockMode.SET_PATTERN) },
            onPermissionLaunch = { pendingRefreshAppLock = true }
        )
        appLockManagerDialog = manager
        manager.show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(KEY_SESSION_UNLOCKED, isSessionUnlocked)
        super.onSaveInstanceState(outState)
    }

    private fun prewarmBrowserNetwork() {
        Thread {
            val hosts = arrayOf(
                "m.youtube.com",
                "music.youtube.com",
                "www.youtube.com",
                "youtubei.googleapis.com",
                "redirector.googlevideo.com",
                "jnn-pa.googleapis.com",
                "suggestqueries-clients6.youtube.com",
                "i.ytimg.com",
                "yt3.ggpht.com",
                "www.instagram.com",
                "static.cdninstagram.com",
                "m.facebook.com",
                "static.xx.fbcdn.net",
                "x.com",
                "pbs.twimg.com",
                "web.whatsapp.com",
                "mail.google.com",
                "www.google.com"
            )
            hosts.forEach { host ->
                try {
                    java.net.InetAddress.getByName(host)
                } catch (_: Exception) {
                }
            }
            // Also warm TCP + TLS handshakes for YouTube & YT Music so the very first tap plays instantly!
            val tlsUrls = arrayOf(
                "https://m.youtube.com/favicon.ico",
                "https://youtubei.googleapis.com",
                "https://redirector.googlevideo.com",
                "https://i.ytimg.com/vi/dQw4w9WgXcQ/default.jpg"
            )
            tlsUrls.forEach { rawUrl ->
                try {
                    val conn = (java.net.URL(rawUrl).openConnection() as java.net.HttpURLConnection).apply {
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
            name = "OmniX-DnsWarm"
            start()
        }
    }

    @Volatile
    private var lastCookieFlushMs: Long = 0L

    private fun flushAllCookies() {
        val now = System.currentTimeMillis()
        if (now - lastCookieFlushMs < 1500L) return
        lastCookieFlushMs = now
        val accountGroups = try { store.getAccountGroups() } catch (_: Exception) { emptyList() }
        Thread {
            try {
                CookieManager.getInstance().flush()
            } catch (_: Exception) {
            }
            if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                try {
                    val profileStore = ProfileStore.getInstance()
                    val seen = HashSet<String>()
                    accountGroups.forEach { grp ->
                        val safe = safeProfileName(grp.profileId)
                        if (safe != "default" && seen.add(safe)) {
                            try {
                                profileStore.getOrCreateProfile(safe).cookieManager.flush()
                            } catch (_: Exception) {
                            }
                        }
                    }
                } catch (_: Exception) {
                }
            }
        }.apply {
            isDaemon = true
            name = "OmniX-CookieFlush"
            start()
        }
    }

    private fun captureYouTubeSearchFromUrl(url: String?) {
        if (url.isNullOrBlank() || !AdBlockEngine.isYouTubeHost(url)) return
        try {
            val uri = Uri.parse(url)
            val q = uri.getQueryParameter("search_query")?.trim().orEmpty()
            if (q.length >= 2) {
                store.recordYouTubeSearchQuery(q)
            }
        } catch (_: Exception) {
        }
    }

    override fun onPause() {
        super.onPause()
        persistOpenTabs(flush = true)
        flushAllCookies()
        if (::ytMusicController.isInitialized && ytMusicController.isPlaying) {
            ytMusicController.onHostPause()
            val track = ytMusicController.currentTrack
            if (track != null && !isFinishing) {
                BackgroundPlayService.startOrUpdateMusic(this, track.title, track.artist, true)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val hasMusicActive = ::ytMusicController.isInitialized && ytMusicController.currentTrack != null && ytMusicController.isPlaying
        if (!hasMusicActive) {
            stopBackgroundService()
        }
        // Keep active & warm tabs (chat / Gmail / OTP) awake without waking hibernated ones
        tabManager.tabs.forEach { t ->
            if (!t.isHibernated && t.pendingUrl.isBlank()) {
                try {
                    t.webView.onResume()
                } catch (_: Exception) {
                }
            }
        }
        try {
            tabManager.activeTab?.webView?.resumeTimers()
        } catch (_: Exception) {
        }
        if (::ytMusicController.isInitialized) {
            ytMusicController.onHostResume()
        }
        if (pendingRefreshAppLock) {
            pendingRefreshAppLock = false
            appLockManagerDialog?.takeIf { it.isShowing() }?.refreshPermissions()
        }
        AppLockService.syncState(this, store)
    }

    override fun onStop() {
        super.onStop()
        persistOpenTabs(flush = true)
        flushAllCookies()
        val hasActivePage = !tabManager.activeTab?.url.isNullOrBlank() &&
            tabManager.activeTab?.url != "about:blank" &&
            !BrowserStore.isBuiltInAppUrl(tabManager.activeTab?.url)
        val track = if (::ytMusicController.isInitialized) ytMusicController.currentTrack else null
        val hasMusicPlaying = ::ytMusicController.isInitialized && ytMusicController.isPlaying && track != null
        if (hasMusicPlaying && track != null && !isFinishing) {
            BackgroundPlayService.startOrUpdateMusic(this, track.title, track.artist, true)
        } else if (store.backgroundPlayEnabled && hasActivePage && !isFinishing) {
            startBackgroundServiceIfAllowed()
        }
    }

    override fun onDestroy() {
        exitVideoFullscreen()
        persistOpenTabs(flush = true)
        uiHandler.removeCallbacksAndMessages(null)
        BackgroundPlayService.mediaCommandListener = null
        if (::ytMusicController.isInitialized) {
            ytMusicController.onHostDestroy()
        }
        destroyExploreWebView()
        try { kidsTts?.stop(); kidsTts?.shutdown() } catch (_: Exception) {}
        kidsTts = null
        kidsTtsReady = false
        stopAlarmPreviewPlayback()
        stopBackgroundService()
        super.onDestroy()
    }

    private fun enterVideoFullscreen(view: View, callback: WebChromeClient.CustomViewCallback?) {
        if (customFullscreenView != null) {
            try { callback?.onCustomViewHidden() } catch (_: Exception) {}
            return
        }
        prevRequestedOrientation = requestedOrientation
        customFullscreenView = view
        customFullscreenCallback = callback
        val decor = window.decorView as? FrameLayout ?: return
        val container = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            keepScreenOn = true
            isClickable = true
            isFocusable = true
            addView(
                view,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }
        customFullscreenContainer = container
        decor.addView(
            container,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        try {
            WindowInsetsControllerCompat(window, window.decorView).apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
        } catch (_: Exception) {
        }
        try {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } catch (_: Exception) {
        }
    }

    private fun exitVideoFullscreen(): Boolean {
        val view = customFullscreenView ?: return false
        val container = customFullscreenContainer
        val callback = customFullscreenCallback
        customFullscreenView = null
        customFullscreenContainer = null
        customFullscreenCallback = null
        try {
            container?.removeView(view)
            (window.decorView as? FrameLayout)?.removeView(container)
        } catch (_: Exception) {
        }
        try {
            WindowInsetsControllerCompat(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
        } catch (_: Exception) {
        }
        try {
            requestedOrientation = prevRequestedOrientation
        } catch (_: Exception) {
        }
        try {
            callback?.onCustomViewHidden()
        } catch (_: Exception) {
        }
        return true
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(BackgroundPlayService.EXTRA_OPEN_MUSIC, false)) {
            openYouTubeMusicApp()
            return
        }
        val sharedUrl = extractSharedUrlFromIntent(intent)
        if (!sharedUrl.isNullOrBlank()) {
            openTurboSaverApp(sharedUrl)
            return
        }
        val incomingUrl = intent.dataString
        if (!incomingUrl.isNullOrBlank()) {
            tabManager.createTab(initialUrl = incomingUrl, isIncognito = false, switchToTab = true)
            persistOpenTabs()
            syncUi()
        }
    }

    private fun extractSharedUrlFromIntent(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_SEND) return null
        val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
        if (sharedText.isBlank()) return null
        val url = TurboSaverEngine.extractFirstUrl(sharedText)
        return url.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
    }

    private fun startBackgroundServiceIfAllowed() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        try {
            ContextCompat.startForegroundService(this, Intent(this, BackgroundPlayService::class.java))
        } catch (_: Exception) {
        }
    }

    private fun stopBackgroundService() {
        try {
            stopService(Intent(this, BackgroundPlayService::class.java))
        } catch (_: Exception) {
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    REQUEST_NOTIFICATIONS
                )
            }
        }
    }

    private fun safeProfileName(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_")
        if (cleaned.isBlank() || cleaned.equals("Default", ignoreCase = true) || cleaned == "default") {
            return "default"
        }
        return cleaned.take(40)
    }

    private fun profileColorFor(profileId: String): Int {
        val palette = intArrayOf(
            Color.parseColor("#10B981"),
            Color.parseColor("#F59E0B"),
            Color.parseColor("#EC4899"),
            Color.parseColor("#06B6D4"),
            Color.parseColor("#F97316"),
            Color.parseColor("#8B5CF6")
        )
        val idx = (profileId.hashCode() and Int.MAX_VALUE) % palette.size
        return palette[idx]
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createConfiguredWebView(isIncognito: Boolean, profileId: String = "default"): WebView {
        val webView = BackgroundWebView(this) { store.backgroundPlayEnabled }

        // Bind isolated WebView profile BEFORE any loadUrl() or CookieManager access
        val safeName = safeProfileName(profileId)
        var appliedIsolatedProfile = false
        if (!isIncognito && safeName != "default" && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            try {
                val profile = ProfileStore.getInstance().getOrCreateProfile(safeName)
                WebViewCompat.setProfile(webView, safeName)
                profile.cookieManager.setAcceptCookie(true)
                profile.cookieManager.setAcceptThirdPartyCookies(webView, true)
                appliedIsolatedProfile = true
            } catch (_: Exception) {
                appliedIsolatedProfile = false
            }
        }

        val settings = webView.settings

        settings.javaScriptEnabled = true
        settings.domStorageEnabled = !isIncognito
        settings.databaseEnabled = !isIncognito
        settings.loadsImagesAutomatically = true
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.setSupportZoom(true)
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.mediaPlaybackRequiresUserGesture = false

        settings.setSupportMultipleWindows(true)
        settings.javaScriptCanOpenWindowsAutomatically = false

        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            settings.offscreenPreRaster = true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                // Keep active WebView compositor at full priority so Reels/Shorts never drop frames
                webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true)
            } catch (_: Exception) {
            }
        }
        webView.overScrollMode = View.OVER_SCROLL_NEVER
        webView.isVerticalScrollBarEnabled = false
        webView.isHorizontalScrollBarEnabled = false
        // Use LAYER_TYPE_NONE with manifest hardwareAccelerated="true" so Chromium composites
        // YouTube Shorts/Instagram Reels hardware overlays directly (zero stutter / zero black frame).
        webView.setLayerType(View.LAYER_TYPE_NONE, null)
        if (store.desktopMode) {
            settings.userAgentString = DESKTOP_USER_AGENT
        } else {
            // Strip "; wv" and "Version/X.X" so Google, Gmail, Instagram, Facebook & X serve full native-feel mobile apps
            val rawUa = settings.userAgentString.orEmpty()
            val cleanUa = rawUa
                .replace("; wv", "")
                .replace(Regex("Version/\\d+\\.\\d+\\s*"), "")
                .replace(Regex("\\s{2,}"), " ")
                .trim()
            if (cleanUa.isNotEmpty() && cleanUa != rawUa) {
                settings.userAgentString = cleanUa
            }
        }

        if (!appliedIsolatedProfile) {
            try {
                val cm = CookieManager.getInstance()
                cm.setAcceptCookie(!isIncognito)
                cm.setAcceptThirdPartyCookies(webView, !isIncognito)
            } catch (_: Exception) {
            }
        }

        val hasDocStartScript = store.adBlockEnabled && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
        if (hasDocStartScript) {
            try {
                WebViewCompat.addDocumentStartJavaScript(
                    webView,
                    AdBlockEngine.cosmeticFilterJs + "\n" + AdBlockEngine.youtubeAdKillerJs,
                    setOf("https://*.youtube.com", "https://youtube.com", "https://m.youtube.com", "https://music.youtube.com")
                )
            } catch (_: Exception) {
            }
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            try {
                WebViewCompat.addDocumentStartJavaScript(
                    webView,
                    AdBlockEngine.preconnectJs + "\n" + AdBlockEngine.socialTurboJs + "\n" + AdBlockEngine.youtubeRocketJs,
                    setOf(
                        "https://*.instagram.com",
                        "https://instagram.com",
                        "https://www.instagram.com",
                        "https://*.youtube.com",
                        "https://youtube.com",
                        "https://m.youtube.com",
                        "https://www.youtube.com",
                        "https://music.youtube.com"
                    )
                )
            } catch (_: Exception) {
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val uri = request?.url ?: return false
                val scheme = uri.scheme?.lowercase() ?: ""
                if (scheme == "http" || scheme == "https") {
                    val tab = tabManager.tabs.find { it.webView === view }
                    if (tab?.isDesktopMode == true && request.isForMainFrame) {
                        val original = uri.toString()
                        val forcedDesktop = toDesktopUrl(original)
                        if (forcedDesktop != original) {
                            view?.loadUrl(forcedDesktop)
                            return true
                        }
                    }
                    return false
                }
                return try {
                    startActivity(Intent(Intent.ACTION_VIEW, uri))
                    true
                } catch (_: Exception) {
                    true
                }
            }

            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                if (store.adBlockEnabled && AdBlockEngine.shouldBlock(request)) {
                    return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                if (url.isNullOrBlank() || url == "about:blank") return
                val tab = tabManager.tabs.find { it.webView === view }
                if (tab != null && !BrowserStore.isBuiltInAppUrl(tab.url)) {
                    tab.url = url
                    tab.showingHome = false
                    if (!tab.isIncognito) {
                        captureYouTubeSearchFromUrl(url)
                        persistOpenTabs()
                    }
                    if (AdBlockEngine.isYouTubeHost(url)) {
                        applyYouTubeFocusMode(view)
                    } else {
                        checkAndShowFocusShieldIfBlocked(url)
                    }
                }
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                // CRITICAL FIX: Never let about:blank overwrite a tab's real URL or title!
                if (url.isNullOrBlank() || url == "about:blank") return
                val tab = tabManager.tabs.find { it.webView === view }
                if (tab != null) {
                    tab.url = url
                    tab.showingHome = false
                    if (!tab.isIncognito) captureYouTubeSearchFromUrl(url)
                    if (tab.isDesktopMode) {
                        view?.evaluateJavascript(DESKTOP_VIEWPORT_JS, null)
                    }
                }
                if (store.adBlockEnabled && !hasDocStartScript && AdBlockEngine.isYouTubeHost(url)) {
                    view?.evaluateJavascript(AdBlockEngine.youtubeAdKillerJs, null)
                }
                if (!hasDocStartScript || (!AdBlockEngine.isYouTubeHost(url) && !url.contains("instagram.com"))) {
                    view?.evaluateJavascript(AdBlockEngine.preconnectJs, null)
                }
                if (!hasDocStartScript && (url.contains("instagram.com") || AdBlockEngine.isYouTubeHost(url))) {
                    view?.evaluateJavascript(AdBlockEngine.socialTurboJs, null)
                    if (AdBlockEngine.isYouTubeHost(url)) {
                        view?.evaluateJavascript(AdBlockEngine.youtubeRocketJs, null)
                    }
                }
                if (AdBlockEngine.isYouTubeHost(url)) {
                    applyYouTubeFocusMode(view)
                } else {
                    checkAndShowFocusShieldIfBlocked(url)
                }
                if (store.backgroundPlayEnabled) {
                    view?.evaluateJavascript(AdBlockEngine.backgroundKeepAliveJs, null)
                }
                if (view === tabManager.activeTab?.webView) {
                    pageProgress.visibility = View.VISIBLE
                    syncUi()
                }
            }

            override fun onPageCommitVisible(view: WebView?, url: String?) {
                if (url.isNullOrBlank() || url == "about:blank") return
                val tab = tabManager.tabs.find { it.webView === view }
                if (tab?.isDesktopMode == true) {
                    view?.evaluateJavascript(DESKTOP_VIEWPORT_JS, null)
                }
                if (store.adBlockEnabled && (!hasDocStartScript || !AdBlockEngine.isYouTubeHost(url))) {
                    view?.evaluateJavascript(AdBlockEngine.cosmeticFilterJs, null)
                    if (!hasDocStartScript && AdBlockEngine.isYouTubeHost(url)) {
                        view?.evaluateJavascript(AdBlockEngine.youtubeAdKillerJs, null)
                    }
                }
                if (view === tabManager.activeTab?.webView) {
                    uiHandler.postDelayed({ tabManager.captureActiveSnapshot() }, 280L)
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (url.isNullOrBlank() || url == "about:blank") return
                val tab = tabManager.tabs.find { it.webView === view }
                if (tab != null) {
                    tab.url = url
                    val pageTitle = view?.title?.trim().orEmpty()
                    if (pageTitle.isNotBlank() && pageTitle != "about:blank") {
                        tab.title = pageTitle
                    } else {
                        tab.title = FaviconLoader.hostOf(url).ifBlank { url }
                    }
                    if (!tab.isIncognito) {
                        captureYouTubeSearchFromUrl(url)
                        store.addHistory(tab.title, tab.url)
                        persistOpenTabs()
                        flushAllCookies()
                    }
                    if (tab.isDesktopMode) {
                        view?.evaluateJavascript(DESKTOP_VIEWPORT_JS, null)
                    }
                }
                if (store.adBlockEnabled && (!hasDocStartScript || !AdBlockEngine.isYouTubeHost(url))) {
                    view?.evaluateJavascript(AdBlockEngine.cosmeticFilterJs, null)
                    if (!hasDocStartScript && AdBlockEngine.isYouTubeHost(url)) {
                        view?.evaluateJavascript(AdBlockEngine.youtubeAdKillerJs, null)
                    }
                }
                if (AdBlockEngine.isYouTubeHost(url)) {
                    applyYouTubeFocusMode(view)
                }
                if (store.backgroundPlayEnabled) {
                    view?.evaluateJavascript(AdBlockEngine.backgroundKeepAliveJs, null)
                }
                tabManager.hibernateIdleTabsIfNeeded()
                if (view === tabManager.activeTab?.webView) {
                    pageProgress.visibility = View.GONE
                    syncUi()
                    val finishedTab = tabManager.activeTab
                    uiHandler.postDelayed({
                        if (finishedTab != null && !isRecentsOpen && !isSettingsOpen && finishedTab === tabManager.activeTab && !finishedTab.showingHome) {
                            tabManager.captureViewWithPixelCopy(window, finishedTab.webView, finishedTab, uiHandler) { }
                        }
                    }, 450L)
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun getDefaultVideoPoster(): Bitmap {
                // Eliminates Android WebView's giant ugly grey/black play-button circle while YouTube buffers
                return emptyVideoPosterBitmap
            }

            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (view === tabManager.activeTab?.webView) {
                    pageProgress.progress = newProgress
                    pageProgress.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
                }
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                val cleaned = title?.trim().orEmpty()
                if (cleaned.isBlank() || cleaned == "about:blank") return
                val tab = tabManager.tabs.find { it.webView === view }
                if (tab != null) {
                    tab.title = cleaned
                }
            }

            override fun onReceivedIcon(view: WebView?, icon: Bitmap?) {
                if (icon == null || icon.isRecycled) return
                val tab = tabManager.tabs.find { it.webView === view }
                if (tab != null) {
                    tab.faviconBitmap = icon
                    FaviconLoader.putCached(tab.url, icon)
                }
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                if (store.popupBlockEnabled && !isUserGesture) return false
                val parentTab = tabManager.tabs.find { it.webView === view }
                val sourceIncognito = parentTab?.isIncognito ?: false
                val sourceProfileId = parentTab?.profileId ?: "default"
                val sourceProfileLabel = parentTab?.profileLabel ?: ""
                val newTab = tabManager.createTab(
                    initialUrl = "",
                    isIncognito = sourceIncognito,
                    switchToTab = true,
                    profileId = sourceProfileId,
                    profileLabel = sourceProfileLabel
                )
                newTab.showingHome = false
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                transport.webView = newTab.webView
                resultMsg.sendToTarget()
                if (!newTab.isIncognito) persistOpenTabs()
                syncUi()
                return true
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (view == null) {
                    super.onShowCustomView(view, callback)
                    return
                }
                enterVideoFullscreen(view, callback)
            }

            override fun onHideCustomView() {
                if (!exitVideoFullscreen()) {
                    super.onHideCustomView()
                }
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                if (request == null) return
                runOnUiThread {
                    val host = request.origin?.host?.lowercase().orEmpty()
                    val isHttps = request.origin?.scheme.equals("https", ignoreCase = true)
                    if (!isHttps && !host.contains("localhost")) {
                        request.deny()
                        return@runOnUiThread
                    }
                    val needed = mutableListOf<String>()
                    request.resources.forEach { res ->
                        if (res == PermissionRequest.RESOURCE_VIDEO_CAPTURE &&
                            ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
                        ) {
                            needed.add(Manifest.permission.CAMERA)
                        }
                        if (res == PermissionRequest.RESOURCE_AUDIO_CAPTURE &&
                            ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
                        ) {
                            needed.add(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                    if (needed.isEmpty()) {
                        try { request.grant(request.resources) } catch (_: Exception) {}
                    } else {
                        pendingWebPermissionRequest = request
                        webMediaPermissionLauncher.launch(needed.distinct().toTypedArray())
                    }
                }
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                return handleWebFileChooser(filePathCallback, fileChooserParams)
            }
        }

        return webView
    }

    private fun setupControls() {
        // Non-destructive Home toggle: keeps the live site & history stack intact!
        // Tap once -> shows Speed Dial Home. Tap again -> returns straight back to your site!
        findViewById<ImageButton>(R.id.btnHome).setOnClickListener {
            val active = tabManager.activeTab ?: return@setOnClickListener
            if (!active.showingHome) {
                tabManager.captureActiveSnapshot()
                active.showingHome = true
            } else if (active.url.isNotBlank() && active.url != "about:blank") {
                active.showingHome = false
            }
            persistOpenTabs()
            syncUi()
        }

        btnReload.setOnClickListener {
            val active = tabManager.activeTab ?: return@setOnClickListener
            if (active.url.isNotBlank() && active.url != "about:blank") {
                active.showingHome = false
                active.webView.reload()
                syncUi()
            }
        }

        btnPageMenu.setOnClickListener { showPageMenu() }
        btnHomeEdit.setOnClickListener { toggleHomeEditMode() }
        btnHomeApps.setOnClickListener { openExploreHub() }
        btnHomeThemeToggle.setOnClickListener {
            store.darkMode = !store.darkMode
            styleDockAndRecentsChrome()
            applyWallpaperUi()
            renderQuickSites()
            syncUi()
            Toast.makeText(this, "${if (store.darkMode) "Dark" else "Light"} mode enabled", Toast.LENGTH_SHORT).show()
        }
        findViewById<ImageButton>(R.id.btnHomeSettings).setOnClickListener { showSettingsHubDialog() }

        urlInput.setOnEditorActionListener { _, actionId, event ->
            val isGo = actionId == EditorInfo.IME_ACTION_GO ||
                (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            if (isGo) {
                navigateActiveTab(urlInput.text.toString())
                true
            } else {
                false
            }
        }
    }

    private fun toDesktopUrl(rawUrl: String): String {
        return try {
            val uri = Uri.parse(rawUrl)
            val host = uri.host?.lowercase() ?: return rawUrl
            val isYouTube = host == "m.youtube.com" || host == "youtube.com" || host == "www.youtube.com"
            if (isYouTube) {
                val builder = uri.buildUpon().authority("www.youtube.com").clearQuery()
                for (name in uri.queryParameterNames) {
                    if (name.equals("app", true) || name.equals("persist_app", true)) continue
                    uri.getQueryParameters(name).forEach { v -> builder.appendQueryParameter(name, v) }
                }
                builder.appendQueryParameter("persist_app", "1")
                builder.appendQueryParameter("app", "desktop")
                return builder.build().toString()
            }
            val newHost = when {
                host == "mobile.twitter.com" || host == "m.twitter.com" -> "x.com"
                host.contains(".m.wikipedia.org") -> host.replace(".m.wikipedia.org", ".wikipedia.org")
                host.startsWith("m.") && host.length > 2 -> "www." + host.removePrefix("m.")
                else -> return rawUrl
            }
            uri.buildUpon().authority(newHost).build().toString()
        } catch (_: Exception) {
            rawUrl
        }
    }

    private fun toMobileUrl(rawUrl: String): String {
        return try {
            val uri = Uri.parse(rawUrl)
            val host = uri.host?.lowercase() ?: return rawUrl
            val isYouTube = host == "www.youtube.com" || host == "youtube.com" || host == "m.youtube.com"
            if (isYouTube) {
                val builder = uri.buildUpon().authority("m.youtube.com").clearQuery()
                for (name in uri.queryParameterNames) {
                    if (name.equals("app", true) || name.equals("persist_app", true)) continue
                    uri.getQueryParameters(name).forEach { v -> builder.appendQueryParameter(name, v) }
                }
                builder.appendQueryParameter("persist_app", "1")
                builder.appendQueryParameter("app", "m")
                return builder.build().toString()
            }
            if (host == "www.facebook.com") {
                return uri.buildUpon().authority("m.facebook.com").build().toString()
            }
            rawUrl
        } catch (_: Exception) {
            rawUrl
        }
    }

    private fun applyDesktopModeToTab(tab: BrowserTab, enabled: Boolean, reloadNow: Boolean = true) {
        tab.isDesktopMode = enabled
        val settings = tab.webView.settings
        settings.userAgentString = if (enabled) DESKTOP_USER_AGENT else defaultMobileUserAgent
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.setSupportZoom(true)
        settings.builtInZoomControls = true
        settings.displayZoomControls = false

        if (!reloadNow) return
        val current = tab.url
        if (current.isBlank() || current == "about:blank") return

        val targetUrl = if (enabled) toDesktopUrl(current) else toMobileUrl(current)
        tab.url = targetUrl
        tab.showingHome = false
        tab.previewBitmap?.recycle()
        tab.previewBitmap = null
        tab.webView.stopLoading()
        tab.webView.loadUrl(targetUrl, mapOf("Cache-Control" to "no-cache", "Pragma" to "no-cache"))
        persistOpenTabs()
        syncUi()
    }

    private fun openYouTubeMusicApp() {
        if (!::ytMusicController.isInitialized) return
        val existingIdx = tabManager.findYtMusicTabIndex()
        val track = ytMusicController.currentTrack
        val label = if (track != null) "YouTube Music · ${track.title}" else "YouTube Music"
        if (existingIdx >= 0) {
            tabManager.switchTo(existingIdx)
            tabManager.tabs[existingIdx].title = label
            tabManager.tabs[existingIdx].showingHome = false
        } else {
            tabManager.createTab(
                initialUrl = BrowserStore.APP_URI_YT_MUSIC,
                isIncognito = false,
                switchToTab = true,
                profileId = "default",
                profileLabel = "APP",
                initialDesktopMode = false,
                initialTitle = label,
                initialShowingHome = false,
                loadImmediately = false
            )
        }
        persistOpenTabs()
        urlInput.clearFocus()
        ytMusicController.openOverlay()
    }

    private fun openBuiltInApp(appUri: String) {
        when {
            BrowserStore.isYtMusicUrl(appUri) -> { store.recordRecentQuickApp("ytmusic"); openYouTubeMusicApp() }
            BrowserStore.isTurboSaverUrl(appUri) -> { store.recordRecentQuickApp("saver"); openTurboSaverApp() }
            BrowserStore.isExamStudioUrl(appUri) -> { store.recordRecentQuickApp("exam"); openExamStudioApp() }
            BrowserStore.isInstaStoryUrl(appUri) -> { store.recordRecentQuickApp("story"); openInstaStoryApp() }
            BrowserStore.isP2pChatUrl(appUri) -> { store.recordRecentQuickApp("p2p"); openP2pChatApp() }
            BrowserStore.isTurboNotesUrl(appUri) -> { store.recordRecentQuickApp("notes"); showQuickNotesDialog() }
            BrowserStore.isTurboCalcUrl(appUri) -> { store.recordRecentQuickApp("calc"); showQuickCalculatorDialog() }
            BrowserStore.isExploreUrl(appUri) -> openExploreHub()
            BrowserStore.isAppLockUrl(appUri) -> { store.recordRecentQuickApp("applock"); openExternalAppLockManager() }
        }
    }

    private fun showQuickCalculatorDialog() {
        val light = isLightUi()
        val display = TextView(this).apply {
            text = "0"
            textSize = 30f
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.START
            setTextColor(if (light) Color.parseColor("#0F172A") else Color.WHITE)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
                setColor(if (light) Color.parseColor("#F1F5F9") else Color.parseColor("#0F172A"))
                setStroke(dp(1), if (light) Color.parseColor("#CBD5E1") else Color.parseColor("#334155"))
            }
        }
        var current = "0"
        var stored = 0.0
        var pendingOp = ""
        var resetNext = false

        fun fmt(v: Double): String = if (v.isNaN() || v.isInfinite()) "Error"
            else if (v == v.toLong().toDouble()) v.toLong().toString()
            else String.format(java.util.Locale.US, "%.6f", v).trimEnd('0').trimEnd('.')

        fun compute(a: Double, b: Double, op: String): Double = when (op) {
            "+" -> a + b
            "-" -> a - b
            "×" -> a * b
            "÷" -> if (b == 0.0) Double.NaN else a / b
            else -> b
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(8))
            addView(display, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(68)).apply { bottomMargin = dp(10) })
        }

        val keys = listOf(
            listOf("C", "⌫", "÷", "×"),
            listOf("7", "8", "9", "-"),
            listOf("4", "5", "6", "+"),
            listOf("1", "2", "3", "="),
            listOf("0", ".", "%", "AC")
        )
        keys.forEach { rowKeys ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(50)).apply { bottomMargin = dp(6) }
            }
            rowKeys.forEach { key ->
                val isOp = key in listOf("÷", "×", "-", "+", "=")
                val isClear = key in listOf("C", "AC", "⌫")
                val btn = TextView(this).apply {
                    text = key
                    textSize = 17f
                    gravity = Gravity.CENTER
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    setTextColor(
                        when {
                            isOp -> Color.WHITE
                            isClear -> Color.parseColor("#EF4444")
                            light -> Color.parseColor("#0F172A")
                            else -> Color.WHITE
                        }
                    )
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(12).toFloat()
                        setColor(
                            when {
                                key == "=" -> Color.parseColor("#8B5CF6")
                                isOp -> Color.parseColor("#6366F1")
                                light -> Color.parseColor("#E2E8F0")
                                else -> Color.parseColor("#1E293B")
                            }
                        )
                    }
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                        marginStart = dp(3); marginEnd = dp(3)
                    }
                    setOnClickListener {
                        when (key) {
                            "C", "AC" -> { current = "0"; stored = 0.0; pendingOp = ""; resetNext = false }
                            "⌫" -> { current = if (current.length > 1) current.dropLast(1) else "0" }
                            "%" -> { current = fmt((current.toDoubleOrNull() ?: 0.0) / 100.0); resetNext = true }
                            "+", "-", "×", "÷" -> {
                                val v = current.toDoubleOrNull() ?: 0.0
                                stored = if (pendingOp.isNotEmpty() && !resetNext) compute(stored, v, pendingOp) else v
                                pendingOp = key
                                current = fmt(stored)
                                resetNext = true
                            }
                            "=" -> {
                                if (pendingOp.isNotEmpty()) {
                                    val v = current.toDoubleOrNull() ?: 0.0
                                    current = fmt(compute(stored, v, pendingOp))
                                    pendingOp = ""
                                    resetNext = true
                                }
                            }
                            "." -> {
                                if (resetNext) { current = "0."; resetNext = false }
                                else if (!current.contains(".")) current += "."
                            }
                            else -> {
                                current = if (resetNext || current == "0") { resetNext = false; key } else current + key
                            }
                        }
                        display.text = current
                    }
                }
                row.addView(btn)
            }
            container.addView(row)
        }

        AlertDialog.Builder(this)
            .setTitle("Calculator")
            .setView(container)
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showQuickNotesDialog() {
        val light = isLightUi()
        val input = EditText(this).apply {
            setText(store.quickNotesText)
            hint = "Write quick notes, links, or reminders..."
            gravity = Gravity.TOP or Gravity.START
            minLines = 7
            maxLines = 14
            textSize = 14.5f
            setTextColor(if (light) Color.parseColor("#0F172A") else Color.parseColor("#F8FAFC"))
            setHintTextColor(if (light) Color.parseColor("#64748B") else Color.parseColor("#94A3B8"))
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
                setColor(if (light) Color.parseColor("#F1F5F9") else Color.parseColor("#0F172A"))
                setStroke(dp(1), if (light) Color.parseColor("#CBD5E1") else Color.parseColor("#334155"))
            }
        }
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(6))
            addView(
                input,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }
        AlertDialog.Builder(this)
            .setTitle("Quick Notes")
            .setView(wrapper)
            .setPositiveButton("Save") { _, _ ->
                store.quickNotesText = input.text?.toString() ?: ""
                Toast.makeText(this, "Note saved", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("Clear") { _, _ ->
                store.quickNotesText = ""
                Toast.makeText(this, "Note cleared", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun openOrCreateAppTab(appUri: String, title: String) {
        val existingIdx = tabManager.findBuiltInAppTabIndex(appUri)
        if (existingIdx >= 0) {
            tabManager.switchTo(existingIdx)
            tabManager.tabs[existingIdx].title = title
            tabManager.tabs[existingIdx].showingHome = false
        } else {
            tabManager.createTab(
                initialUrl = appUri,
                isIncognito = false,
                switchToTab = true,
                profileId = "default",
                profileLabel = "APP",
                initialDesktopMode = false,
                initialTitle = title,
                initialShowingHome = false,
                loadImmediately = false
            )
        }
        persistOpenTabs()
        urlInput.clearFocus()
    }

    private fun openTurboSaverApp(sharedUrl: String? = null) {
        if (!::turboSaverController.isInitialized) return
        openOrCreateAppTab(BrowserStore.APP_URI_TURBO_SAVER, "Turbo Saver")
        turboSaverController.openOverlay(sharedUrl)
    }

    private fun openExamStudioApp() {
        if (!::examStudioController.isInitialized) return
        openOrCreateAppTab(BrowserStore.APP_URI_EXAM_STUDIO, "Exam Studio")
        examStudioController.openOverlay()
    }

    private fun openInstaStoryApp() {
        if (!::instaStoryController.isInitialized) return
        openOrCreateAppTab(BrowserStore.APP_URI_INSTA_STORY, "InstaStory")
        instaStoryController.openOverlay()
    }

    private fun openP2pChatApp() {
        val existingIdx = tabManager.tabs.indexOfFirst { BrowserStore.isP2pChatUrl(it.url) }
        if (existingIdx >= 0) {
            tabManager.switchTo(existingIdx)
            tabManager.tabs[existingIdx].title = "P2P Chat"
            tabManager.tabs[existingIdx].showingHome = false
        } else {
            tabManager.createTab(
                initialUrl = BrowserStore.URL_P2P_CHAT,
                isIncognito = false,
                switchToTab = true,
                profileId = "default",
                profileLabel = "APP",
                initialDesktopMode = false,
                initialTitle = "P2P Chat",
                initialShowingHome = false,
                loadImmediately = true
            )
        }
        persistOpenTabs()
        urlInput.clearFocus()
        syncUi()
    }

    private fun navigateSite(site: QuickSite) {
        if (BrowserStore.isBuiltInAppUrl(site.url) || BrowserStore.isP2pChatUrl(site.url)) {
            openBuiltInApp(site.url)
            return
        }
        val rawTarget = resolveInputToUrl(site.url)
        val group = store.getAccountGroups().find { it.id == site.groupId }
        val resolvedProfileId = group?.profileId ?: site.profileId
        val resolvedLabel = when {
            group != null && !group.isOther -> group.name
            else -> site.profileLabel
        }
        val siteProfile = safeProfileName(resolvedProfileId)
        if (AdBlockEngine.isYouTubeHost(rawTarget)) {
            val existingYtIdx = tabManager.tabs.indexOfLast {
                !it.isIncognito &&
                    AdBlockEngine.isYouTubeHost(it.url.ifBlank { it.pendingUrl }) &&
                    safeProfileName(it.profileId) == siteProfile
            }
            if (existingYtIdx >= 0) {
                tabManager.switchTo(existingYtIdx)
                tabManager.tabs[existingYtIdx].showingHome = false
                persistOpenTabs()
                urlInput.clearFocus()
                syncUi()
                return
            }
        }
        val active = tabManager.activeTab
        val activeIsEmptyBlank = active != null &&
            !active.isIncognito &&
            (active.url.isBlank() || active.url == "about:blank") &&
            active.pendingUrl.isBlank() &&
            safeProfileName(active.profileId) == siteProfile

        if (activeIsEmptyBlank && active != null) {
            val target = if (active.isDesktopMode) toDesktopUrl(rawTarget) else rawTarget
            active.url = target
            active.showingHome = false
            active.title = FaviconLoader.hostOf(target).ifBlank { site.name }
            active.previewBitmap = null
            active.webView.loadUrl(target)
        } else {
            val target = if (store.desktopMode) toDesktopUrl(rawTarget) else rawTarget
            // Always create a dedicated tab per app shortcut so pressing Back returns cleanly to Home
            // instead of navigating backwards into a previously opened app in the same account.
            tabManager.createTab(
                initialUrl = target,
                isIncognito = false,
                switchToTab = true,
                profileId = siteProfile,
                profileLabel = resolvedLabel,
                initialDesktopMode = store.desktopMode
            )
        }
        persistOpenTabs()
        urlInput.clearFocus()
        syncUi()
    }

    private fun navigateActiveTab(rawInput: String) {
        val rawTarget = resolveInputToUrl(rawInput)
        val grp = selectedSpaceGroup()
        val desiredProfile = if (grp != null) safeProfileName(grp.profileId) else null
        val desiredLabel = if (grp != null && !grp.isOther) grp.name else ""
        val currentActive = tabManager.activeTab
        val active = if (
            desiredProfile != null &&
            (currentActive == null || currentActive.showingHome && safeProfileName(currentActive.profileId) != desiredProfile)
        ) {
            tabManager.createTab(
                initialUrl = "",
                isIncognito = false,
                switchToTab = true,
                profileId = desiredProfile,
                profileLabel = desiredLabel,
                initialDesktopMode = store.desktopMode
            )
        } else {
            currentActive ?: tabManager.createTab(
                profileId = desiredProfile ?: "default",
                profileLabel = desiredLabel,
                initialDesktopMode = store.desktopMode
            )
        }
        val target = if (active.isDesktopMode) toDesktopUrl(rawTarget) else rawTarget
        active.url = target
        active.showingHome = false
        active.title = FaviconLoader.hostOf(target).ifBlank { target }
        active.previewBitmap = null
        active.webView.loadUrl(target)
        persistOpenTabs()
        urlInput.clearFocus()
        syncUi()
    }

    private fun resolveInputToUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "https://www.google.com"
        if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) return trimmed
        if (trimmed.contains(".") && !trimmed.contains(" ")) return "https://$trimmed"
        return store.searchEngineUrl + URLEncoder.encode(trimmed, "UTF-8")
    }

    private fun handleBackAction() {
        val active = tabManager.activeTab ?: return
        if (!active.showingHome && active.webView.canGoBack()) {
            active.webView.goBack()
        } else if (!active.showingHome && active.url.isNotBlank()) {
            // Keep snapshot & full WebView history intact — return cleanly to Home
            tabManager.captureActiveSnapshot()
            active.showingHome = true
            persistOpenTabs()
        } else {
            finish()
        }
        syncUi()
    }

    private fun syncUi() {
        val active = tabManager.activeTab
        val hasRealUrl = !active?.url.isNullOrBlank() &&
            active?.url != "about:blank" &&
            !BrowserStore.isBuiltInAppUrl(active?.url)
        val showWeb = active != null && !active.showingHome && hasRealUrl

        val musicOpen = ::ytMusicController.isInitialized && ytMusicController.isOpen
        val saverOpen = ::turboSaverController.isInitialized && turboSaverController.isOpen
        val examOpen = ::examStudioController.isInitialized && examStudioController.isOpen
        val storyOpen = ::instaStoryController.isInitialized && instaStoryController.isOpen
        val isP2pAppActive = showWeb && BrowserStore.isP2pChatUrl(active?.url)
        val isYouTubeAppActive = showWeb && AdBlockEngine.isYouTubeHost(active?.url)
        val isHubWebAppActive = showWeb && FocusStore.isHubWebAppUrl(active?.url)
        val overlayCovering = isRecentsOpen || isSettingsOpen || isAppsHubOpen || isExploreOpen || musicOpen || saverOpen || examOpen || storyOpen
        homeScreen.visibility = if (showWeb || overlayCovering) View.GONE else View.VISIBLE
        bottomDockOuter.visibility = if (overlayCovering || isP2pAppActive || isYouTubeAppActive || isHubWebAppActive) View.GONE else View.VISIBLE
        webViewContainer.visibility = if (showWeb && !overlayCovering) View.VISIBLE else if (showWeb) View.INVISIBLE else View.GONE
        val isCosmicSimpleHome = !isLightUi() &&
            (store.homeTemplate == BrowserStore.TEMPLATE_SIMPLE || store.homeTemplate == BrowserStore.TEMPLATE_CLEAN_GRID) &&
            !hasActiveWallpaper
        val showWallpaper = (hasActiveWallpaper || isCosmicSimpleHome) && (!showWeb || overlayCovering)
        if (showWallpaper) {
            if (isCosmicSimpleHome) {
                appWallpaperBg.setImageResource(R.drawable.bg_nexora_cosmic)
                appWallpaperScrim.setBackgroundColor(Color.parseColor("#1805060E"))
            }
            appWallpaperBg.visibility = View.VISIBLE
            appWallpaperScrim.visibility = View.VISIBLE
        } else {
            appWallpaperBg.visibility = View.GONE
            appWallpaperScrim.visibility = View.GONE
        }
        btnReload.visibility = if (showWeb && !overlayCovering) View.VISIBLE else View.GONE
        btnPageMenu.visibility = if (showWeb && !overlayCovering) View.VISIBLE else View.GONE
        btnPageMenu.setColorFilter(uiTextPrimary())
        if (::ytMusicController.isInitialized) {
            if (overlayCovering || showWeb) {
                findViewById<FrameLayout>(R.id.musicMiniPlayerContainer).visibility = View.GONE
            } else {
                ytMusicController.updateExternalMiniPlayer()
            }
        }

        val displayHost = if (showWeb) {
            FaviconLoader.hostOf(active?.url.orEmpty()).ifBlank { active?.url.orEmpty() }
        } else {
            ""
        }
        if (!urlInput.hasFocus()) {
            urlInput.setText(displayHost)
        }
        btnTabs.text = visibleTabIndicesForSpace(selectedSpaceFilter).size.toString()

        val light = isLightUi()
        if (isCosmicSimpleHome && !showWeb) {
            bottomDockOuter.setBackgroundColor(Color.parseColor("#24050512"))
        } else if (showWallpaper) {
            bottomDockOuter.setBackgroundColor(if (light) Color.parseColor("#38F8FAFC") else Color.parseColor("#2E070B14"))
        } else {
            bottomDockOuter.setBackgroundColor(uiSurfaceSolid())
        }

        val dockBg = bottomBar.background as? GradientDrawable
        dockBg?.setColor(
            when {
                active?.isIncognito == true && showWallpaper -> Color.parseColor("#B32E1065")
                active?.isIncognito == true -> Color.parseColor("#2E1065")
                light && showWallpaper -> Color.parseColor("#D9FFFFFF")
                light -> Color.parseColor("#F5FFFFFF")
                isCosmicSimpleHome && !showWeb -> Color.parseColor("#C20C0C1E")
                showWallpaper -> Color.parseColor("#BA0D0F16")
                else -> Color.parseColor("#11131A")
            }
        )
        dockBg?.setStroke(
            dp(1),
            when {
                light && showWallpaper -> Color.parseColor("#2209090B")
                light -> Color.parseColor("#1F09090B")
                isCosmicSimpleHome && !showWeb -> Color.parseColor("#668B5CF6")
                showWallpaper -> Color.parseColor("#38FFFFFF")
                else -> Color.parseColor("#24FFFFFF")
            }
        )
        val inputBg = urlInputContainer.background as? GradientDrawable
        inputBg?.setColor(
            when {
                light && showWallpaper -> Color.parseColor("#C8ECEEF2")
                light -> Color.parseColor("#F1F2F6")
                showWallpaper -> Color.parseColor("#5C1B1E28")
                else -> Color.parseColor("#1B1E28")
            }
        )
        val incognitoDock = active?.isIncognito == true
        val dockFg = if (incognitoDock) Color.WHITE else uiTextPrimary()
        val dockFgSub = if (incognitoDock) Color.parseColor("#DDD6FE") else uiTextSecondary()
        btnTabs.setTextColor(dockFg)
        (btnTabs.background as? GradientDrawable)?.setStroke(dp(2), dockFg)
        btnHome.setColorFilter(dockFg)
        urlSearchIcon.setColorFilter(dockFgSub)
        urlInput.setTextColor(dockFg)
        urlInput.setHintTextColor(if (incognitoDock) Color.parseColor("#C4B5FD") else uiTextMuted())
        if (!showWeb) {
            renderRecentEntries()
        }
    }

    private fun parseGroupColor(hex: String): Int {
        return try {
            Color.parseColor(hex)
        } catch (_: Exception) {
            Color.parseColor("#0EA5E9")
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun renderQuickSites() {
        quickSitesContainer.removeAllViews()
        val tpl = store.homeTemplate
        val isNoAccountsTemplate = tpl == BrowserStore.TEMPLATE_SIMPLE || tpl == BrowserStore.TEMPLATE_CLEAN_GRID
        if (::btnHomeEdit.isInitialized) {
            btnHomeEdit.visibility = if (isNoAccountsTemplate) View.GONE else View.VISIBLE
        }
        if (::btnHomeApps.isInitialized) {
            btnHomeApps.visibility = if (isNoAccountsTemplate) View.GONE else View.VISIBLE
        }
        if (::homeDefaultHero.isInitialized) {
            homeDefaultHero.visibility = if (isNoAccountsTemplate) View.GONE else View.VISIBLE
        }
        if (::homeTopRightBar.isInitialized) {
            homeTopRightBar.visibility = if (isNoAccountsTemplate) View.GONE else View.VISIBLE
        }
        if (::homeContentColumn.isInitialized) {
            homeContentColumn.setPadding(
                dp(14),
                dp(if (isNoAccountsTemplate) 10 else 24),
                dp(14),
                dp(if (isNoAccountsTemplate) 14 else 24)
            )
        }
        if (::homeGestureTip.isInitialized) {
            homeGestureTip.visibility = if (isNoAccountsTemplate) View.GONE else View.VISIBLE
            homeGestureTip.text = "Swipe rows left/right · Hold bottom bar 0.25s for tabs"
        }
        if (isNoAccountsTemplate) {
            homeEditMode = false
            renderSimpleHomeGrid(floatingNoCard = (tpl == BrowserStore.TEMPLATE_CLEAN_GRID))
            if (store.showLiveCricket) {
                quickSitesContainer.addView(
                    LiveCricketWidget.buildCarousel(this, isLightUi()) { url ->
                        navigateActiveTab(url)
                    }
                )
            }
            renderRecentEntries()
            return
        }

        val groups = store.getAccountGroups()
        val sites = store.getQuickSites()
        val light = isLightUi()

        if (groups.isEmpty()) {
            val emptyCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(22), dp(28), dp(22), dp(26))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(18).toFloat()
                    setColor(uiCardFill(strong = true))
                    setStroke(dp(1), uiCardStroke(), dp(5).toFloat(), dp(4).toFloat())
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(12); bottomMargin = dp(14) }
            }

            emptyCard.addView(TextView(this).apply {
                text = "Clean Home — No tabs yet"
                textSize = 15f
                gravity = Gravity.CENTER
                setTextColor(uiTextPrimary())
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })

            emptyCard.addView(TextView(this).apply {
                text = "Create your own account tabs and add only the apps you want."
                textSize = 12f
                gravity = Gravity.CENTER
                setTextColor(uiTextMuted())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(6) }
            })

            emptyCard.addView(Button(this).apply {
                text = "+ Create Account Tab"
                isAllCaps = false
                textSize = 13f
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(14).toFloat()
                    setColor(ContextCompat.getColor(this@MainActivity, R.color.tb_accent))
                }
                setPadding(dp(20), dp(10), dp(20), dp(10))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(16) }
                setOnClickListener { showAddOrEditGroupDialog(null) }
            })

            emptyCard.addView(TextView(this).apply {
                text = "Restore Default Tabs"
                textSize = 12f
                gravity = Gravity.CENTER
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.tb_accent))
                setPadding(dp(12), dp(10), dp(12), dp(4))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(4) }
                setOnClickListener {
                    store.restoreDefaultSpacesAndApps()
                    renderQuickSites()
                    Toast.makeText(this@MainActivity, "Default tabs restored", Toast.LENGTH_SHORT).show()
                }
            })

            quickSitesContainer.addView(emptyCard)
            renderRecentEntries()
            return
        }

        val otherGroupId = groups.find { it.isOther || it.id == "grp-other" }?.id ?: groups.lastOrNull()?.id ?: "grp-other"
        if (selectedSpaceFilter != "all" && groups.none { it.id == selectedSpaceFilter }) {
            selectedSpaceFilter = "all"
            store.lastSelectedSpaceId = "all"
        }
        val accentColor = ContextCompat.getColor(this, R.color.tb_accent)
        val iconPx = dp(40)
        val iconRadius = dp(12).toFloat()
        // Exact 5-column math: outer parent padding (28dp) + tray margins (12dp) + row padding (8dp) = 48dp
        // ALL 5 icons fit symmetrically edge-to-edge with ZERO clipping on every phone width!
        val fiveSlotWidth = ((resources.displayMetrics.widthPixels - dp(48)) / 5).coerceAtLeast(dp(52))

        fun spaceMonogram(group: AccountGroup, index: Int): String {
            return if (group.isOther) "∞" else String.format("%02d", index + 1)
        }

        // Helper to build one compact squircle app tile with crisp native brand icons
        fun buildSpaceAppTile(
            site: QuickSite,
            cellWidthPx: Int
        ): LinearLayout {
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                isClickable = true
                isFocusable = true
                setPadding(dp(2), dp(2), dp(2), dp(2))
                layoutParams = LinearLayout.LayoutParams(
                    cellWidthPx,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                setOnClickListener {
                    if (homeEditMode) {
                        showEditSiteDialog(site)
                    } else {
                        navigateSite(site)
                    }
                }
            }

            val iconFrame = FrameLayout(this).apply {
                clipToOutline = true
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = iconRadius
                    setColor(FaviconLoader.brandColorFor(site.url.ifBlank { site.name }))
                    if (homeEditMode) {
                        setStroke(dp(2), accentColor, dp(4).toFloat(), dp(3).toFloat())
                    }
                }
                layoutParams = LinearLayout.LayoutParams(iconPx, iconPx)
            }

            val letterFallback = TextView(this).apply {
                text = site.name.trim().firstOrNull()?.uppercase() ?: "W"
                textSize = 15f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            val faviconView = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(dp(7), dp(7), dp(7), dp(7))
                visibility = View.GONE
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            iconFrame.addView(letterFallback)
            iconFrame.addView(faviconView)

            val customBrand = FaviconLoader.getCustomBrandIcon(site.name, site.url)
            if (BrowserStore.isBuiltInAppUrl(site.url)) {
                val (bgHex, iconRes) = when {
                    BrowserStore.isYtMusicUrl(site.url) -> "#FF0033" to R.drawable.ic_youtube_music
                    BrowserStore.isTurboSaverUrl(site.url) -> "#0EA5E9" to R.drawable.ic_turbo_saver
                    else -> "#10B981" to R.drawable.ic_exam_studio
                }
                iconFrame.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = iconRadius
                    setColor(Color.parseColor(bgHex))
                    if (homeEditMode) {
                        setStroke(dp(2), accentColor, dp(4).toFloat(), dp(3).toFloat())
                    }
                }
                letterFallback.visibility = View.GONE
                faviconView.setPadding(dp(5), dp(5), dp(5), dp(5))
                faviconView.setImageResource(iconRes)
                faviconView.visibility = View.VISIBLE
            } else if (customBrand != null) {
                val (brandBmp, brandBg) = customBrand
                iconFrame.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = iconRadius
                    setColor(brandBg)
                    if (homeEditMode) {
                        setStroke(dp(2), accentColor, dp(4).toFloat(), dp(3).toFloat())
                    } else if (brandBg == Color.WHITE) {
                        setStroke(dp(1), if (light) Color.parseColor("#120F172A") else Color.parseColor("#1EFFFFFF"))
                    }
                }
                letterFallback.visibility = View.GONE
                faviconView.setPadding(dp(5), dp(5), dp(5), dp(5))
                faviconView.setImageBitmap(brandBmp)
                faviconView.visibility = View.VISIBLE
            } else {
                FaviconLoader.loadInto(site.url, faviconView) {
                    iconFrame.background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = iconRadius
                        setColor(Color.WHITE)
                        if (homeEditMode) {
                            setStroke(dp(2), accentColor, dp(4).toFloat(), dp(3).toFloat())
                        } else {
                            setStroke(dp(1), if (light) Color.parseColor("#120F172A") else Color.parseColor("#1EFFFFFF"))
                        }
                    }
                    letterFallback.visibility = View.GONE
                    faviconView.visibility = View.VISIBLE
                }
            }

            val label = TextView(this).apply {
                text = site.name
                textSize = 9.5f
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(if (light) Color.parseColor("#27272A") else Color.parseColor("#D4D4D8"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(4) }
            }

            cell.addView(iconFrame)
            cell.addView(label)
            return cell
        }

        fun buildAddSlotTile(groupId: String, groupColor: Int, cellWidthPx: Int): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                isClickable = true
                isFocusable = true
                setPadding(dp(2), dp(2), dp(2), dp(2))
                layoutParams = LinearLayout.LayoutParams(cellWidthPx, LinearLayout.LayoutParams.WRAP_CONTENT)
                setOnClickListener { showAddSiteDialog(preselectedGroupId = groupId) }

                addView(FrameLayout(this@MainActivity).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = iconRadius
                        setColor(Color.TRANSPARENT)
                        setStroke(dp(1), withAlpha(groupColor, 110), dp(4).toFloat(), dp(3).toFloat())
                    }
                    layoutParams = LinearLayout.LayoutParams(iconPx, iconPx)
                    addView(ImageView(this@MainActivity).apply {
                        setImageResource(R.drawable.ic_nav_plus)
                        setColorFilter(uiTextMuted())
                        layoutParams = FrameLayout.LayoutParams(dp(16), dp(16)).apply {
                            gravity = Gravity.CENTER
                        }
                    })
                })

                addView(TextView(this@MainActivity).apply {
                    text = "Add"
                    textSize = 9.5f
                    gravity = Gravity.CENTER
                    setTextColor(uiTextMuted())
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(4) }
                })
            }
        }

        // Compact Interactive Spaces Switcher Rail (All / 01 Account 1 / 02 Account 2 / 03 Account 3 / ∞ Other)
        val railScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        val railRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(1), 0, dp(2), 0)
        }

        fun addRailPill(prefix: String, label: String, spaceId: String, dotColor: Int?, countBadge: Int) {
            val selected = selectedSpaceFilter == spaceId
            val pillBg = when {
                selected && dotColor == null && light -> Color.parseColor("#09090B")
                selected && dotColor == null -> Color.parseColor("#F4F4F5")
                selected && dotColor != null -> dotColor
                light && hasActiveWallpaper -> Color.parseColor("#C8FFFFFF")
                light -> Color.parseColor("#FFFFFF")
                hasActiveWallpaper -> Color.parseColor("#8A11141C")
                else -> Color.parseColor("#131720")
            }
            val pillStroke = when {
                selected && dotColor != null -> dotColor
                selected -> pillBg
                light -> Color.parseColor("#180F172A")
                else -> Color.parseColor("#1EFFFFFF")
            }
            val fgColor = when {
                selected && dotColor == null && light -> Color.WHITE
                selected && dotColor == null -> Color.parseColor("#09090B")
                selected -> Color.WHITE
                light -> Color.parseColor("#27272A")
                else -> Color.parseColor("#E4E4E7")
            }

            val pill = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
                setPadding(dp(9), dp(5), dp(9), dp(5))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(999).toFloat()
                    setColor(pillBg)
                    setStroke(dp(1), pillStroke)
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(6) }
                setOnClickListener { setSelectedSpace(spaceId, rerenderHome = true) }
            }

            if (prefix.isNotEmpty()) {
                pill.addView(TextView(this).apply {
                    text = prefix
                    textSize = 9.5f
                    setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD)
                    setTextColor(
                        if (selected) withAlpha(fgColor, 220)
                        else (dotColor ?: uiTextMuted())
                    )
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = dp(4) }
                })
            }

            pill.addView(TextView(this).apply {
                text = label
                textSize = 10.5f
                maxLines = 1
                setTextColor(fgColor)
                setTypeface(typeface, if (selected) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
            })

            if (countBadge > 0) {
                pill.addView(TextView(this).apply {
                    text = countBadge.toString()
                    textSize = 9f
                    setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD)
                    setTextColor(if (selected) withAlpha(fgColor, 200) else uiTextMuted())
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { marginStart = dp(4) }
                })
            }

            railRow.addView(pill)
        }

        val totalTabsCount = if (::tabManager.isInitialized) tabManager.tabs.size else 0
        addRailPill("", "All", "all", null, totalTabsCount)
        groups.forEachIndexed { idx, grp ->
            val grpColor = parseGroupColor(grp.colorHex)
            val grpTabCount = visibleTabIndicesForSpace(grp.id).size
            addRailPill(spaceMonogram(grp, idx), grp.name, grp.id, grpColor, grpTabCount)
        }
        railScroll.addView(railRow)
        quickSitesContainer.addView(railScroll)

        val visibleGroups = if (selectedSpaceFilter == "all") {
            groups
        } else {
            groups.filter { it.id == selectedSpaceFilter }
        }

        for (group in visibleGroups) {
            val origIdx = groups.indexOfFirst { it.id == group.id }.coerceAtLeast(0)
            val isSpotlight = selectedSpaceFilter == group.id
            val groupColor = parseGroupColor(group.colorHex)
            val groupSites = sites.filter { s ->
                s.groupId == group.id || (s.groupId.isBlank() && group.id == otherGroupId)
            }
            val groupTabCount = visibleTabIndicesForSpace(group.id).size

            // Compact Spaces Deck Card with subtle tonal gradient wash & recessed app tray
            val baseColor = when {
                light && hasActiveWallpaper -> Color.parseColor("#E0FFFFFF")
                light -> Color.parseColor("#FFFFFF")
                hasActiveWallpaper -> Color.parseColor("#BA0F1219")
                else -> Color.parseColor("#11151E")
            }
            val tintWash = withAlpha(groupColor, if (light) 30 else 38)

            val spaceCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                clipToOutline = true
                background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(tintWash, baseColor, baseColor)
                ).apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(18).toFloat()
                    setStroke(
                        dp(1),
                        withAlpha(groupColor, if (light) 58 else 64)
                    )
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(9) }
            }

            // Compact Spaces Deck Header
            val headerRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(7), dp(8), dp(6))
            }

            val headerTap = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    setSelectedSpace(if (selectedSpaceFilter == group.id) "all" else group.id, rerenderHome = true)
                }
            }

            val monogramBadge = TextView(this).apply {
                text = spaceMonogram(group, origIdx)
                textSize = 10.5f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(9).toFloat()
                    setColor(groupColor)
                }
                layoutParams = LinearLayout.LayoutParams(dp(28), dp(28)).apply {
                    marginEnd = dp(9)
                }
            }

            val titleStack = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val titleText = TextView(this).apply {
                text = group.name
                textSize = 13f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(uiTextPrimary())
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            }

            val subtitleMeta = buildString {
                append("${groupSites.size} apps · ")
                append(if (group.isOther) "Shared web" else "Isolated login")
                if (groupTabCount > 0) {
                    append(" · $groupTabCount ${if (groupTabCount == 1) "tab" else "tabs"}")
                }
            }

            val subtitleText = TextView(this).apply {
                text = subtitleMeta
                textSize = 9.5f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(uiTextMuted())
            }

            titleStack.addView(titleText)
            titleStack.addView(subtitleText)
            headerTap.addView(monogramBadge)
            headerTap.addView(titleStack)

            val quickAddBtn = ImageView(this).apply {
                setImageResource(R.drawable.ic_nav_plus)
                setColorFilter(uiTextSecondary())
                setPadding(dp(6), dp(6), dp(6), dp(6))
                isClickable = true
                isFocusable = true
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(8).toFloat()
                    setColor(if (light) Color.parseColor("#0D0F172A") else Color.parseColor("#1AFFFFFF"))
                }
                layoutParams = LinearLayout.LayoutParams(dp(26), dp(26)).apply {
                    marginEnd = dp(5)
                }
                setOnClickListener { showAddSiteDialog(preselectedGroupId = group.id) }
            }

            val openPill = TextView(this).apply {
                text = if (isSpotlight) "‹ All" else "Open ›"
                textSize = 10f
                gravity = Gravity.CENTER
                setTextColor(if (light) Color.parseColor("#18181B") else Color.parseColor("#E4E4E7"))
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setPadding(dp(9), dp(4), dp(9), dp(4))
                isClickable = true
                isFocusable = true
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(8).toFloat()
                    setColor(if (light) Color.parseColor("#0D0F172A") else Color.parseColor("#1AFFFFFF"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    dp(26)
                )
                setOnClickListener {
                    setSelectedSpace(if (selectedSpaceFilter == group.id) "all" else group.id, rerenderHome = true)
                }
            }

            headerRow.addView(headerTap)
            headerRow.addView(quickAddBtn)
            headerRow.addView(openPill)
            spaceCard.addView(headerRow)

            // Recessed App Tray inside the Deck Card
            val trayOuter = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(13).toFloat()
                    setColor(if (light) Color.parseColor("#0B0F172A") else Color.parseColor("#4703060C"))
                    setStroke(dp(1), if (light) Color.parseColor("#0D0F172A") else Color.parseColor("#12FFFFFF"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginStart = dp(6)
                    marginEnd = dp(6)
                    bottomMargin = dp(6)
                }
            }

            if (isSpotlight) {
                // Clean 4-column expanded grid when focused
                val gridWrap = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(6), dp(8), dp(6), dp(10))
                }
                val entries: List<QuickSite?> = groupSites + listOf(null)
                val rows = entries.chunked(4)
                rows.forEachIndexed { rowIdx, rowItems ->
                    val rowLine = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.TOP
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { if (rowIdx > 0) topMargin = dp(10) }
                    }
                    for (col in 0 until 4) {
                        val slot = LinearLayout(this).apply {
                            orientation = LinearLayout.VERTICAL
                            gravity = Gravity.CENTER_HORIZONTAL
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        }
                        if (col < rowItems.size) {
                            val item = rowItems[col]
                            if (item != null) {
                                slot.addView(buildSpaceAppTile(item, fiveSlotWidth))
                            } else {
                                slot.addView(buildAddSlotTile(group.id, groupColor, fiveSlotWidth))
                            }
                        }
                        rowLine.addView(slot)
                    }
                    gridWrap.addView(rowLine)
                }
                trayOuter.addView(gridWrap)
            } else {
                // Edge-to-edge 5-icon swipeable row inside tray (ZERO clipping, hold-and-drag reorder preserved!)
                val hScroll = HorizontalScrollView(this).apply {
                    isHorizontalScrollBarEnabled = false
                    overScrollMode = View.OVER_SCROLL_NEVER
                    clipChildren = false
                    clipToPadding = false
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                }

                val rowStrip = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.TOP
                    clipChildren = false
                    clipToPadding = false
                    setPadding(dp(4), dp(6), dp(4), dp(6))
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                }

                val orderedSiteIds = groupSites.map { it.id }.toMutableList()
                val appCells = mutableListOf<View>()

                groupSites.forEachIndexed { startIdx, site ->
                    val cell = buildSpaceAppTile(site, fiveSlotWidth)
                    appCells.add(cell)
                    rowStrip.addView(cell)

                    attachHoldDragReorder(
                        cell = cell,
                        startIdx = startIdx,
                        site = site,
                        groupId = group.id,
                        hScroll = hScroll,
                        appCells = appCells,
                        orderedSiteIds = orderedSiteIds,
                        slotStepPx = fiveSlotWidth.toFloat()
                    )
                }

                rowStrip.addView(buildAddSlotTile(group.id, groupColor, fiveSlotWidth))

                hScroll.addView(rowStrip)
                val savedScroll = groupScrollPositions[group.id] ?: 0
                if (savedScroll > 0) {
                    hScroll.post { hScroll.scrollTo(savedScroll, 0) }
                }
                trayOuter.addView(hScroll)
            }

            spaceCard.addView(trayOuter)
            quickSitesContainer.addView(spaceCard)
        }
        if (store.showLiveCricket) {
            quickSitesContainer.addView(
                LiveCricketWidget.buildCarousel(this, isLightUi()) { url ->
                    navigateActiveTab(url)
                }
            )
        }
        renderRecentEntries()
    }

    /**
     * Cosmic Neon Nexora Home Launcher (matching user reference):
     * 1. Compact neon header (Nexora badge + title + [Moon | Gear] pill)
     * 2. Gradient-bordered glowing search bar with rocket GO pill
     * 3. 4-slide featured hero carousel banner (YouTube / YT Music / Media Saver / InstaStory)
     * 4. Flagship duo art cards (YT Music headphones + Media Saver folder)
     * 5. Quick Apps 4x2 glass container with View All ->
     */
    private fun renderSimpleHomeGrid(floatingNoCard: Boolean = false) {
        val light = isLightUi()
        val labelColor = if (light) Color.parseColor("#0F172A") else Color.WHITE
        val subColor = if (light) Color.parseColor("#475569") else Color.parseColor("#C4B5FD")

        val rootWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(0)
            }
        }

        // 1. Top Cosmic Brand Header (Nexora logo + title + [Moon | Gear] capsule)
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }

        val logoWrap = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#3B82F6"), Color.parseColor("#EC4899"))
            ).apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
            }
            setPadding(dp(1), dp(1), dp(1), dp(1))
            elevation = dp(6).toFloat()
            layoutParams = LinearLayout.LayoutParams(dp(46), dp(46)).apply { marginEnd = dp(12) }
            addView(ImageView(context).apply {
                setImageResource(R.drawable.nexora_logo)
                scaleType = ImageView.ScaleType.CENTER_CROP
                clipToOutline = true
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(13).toFloat()
                    setColor(Color.parseColor("#090A14"))
                }
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            })
        }

        val brandStack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            val titleLine = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            titleLine.addView(TextView(context).apply {
                text = getString(R.string.app_name)
                textSize = 26f
                letterSpacing = -0.03f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(labelColor)
            })
            titleLine.addView(TextView(context).apply {
                text = " ♛"
                textSize = 13f
                setTextColor(Color.parseColor("#FACC15"))
                translationY = -dp(5).toFloat()
            })
            addView(titleLine)
            addView(TextView(context).apply {
                text = "Superfast · Private · Ad-Free"
                textSize = 10.5f
                letterSpacing = 0.02f
                setTextColor(subColor)
            })
        }

        val actionsPill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(3), dp(4), dp(3))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
                setColor(if (light) Color.parseColor("#DDE2E8F0") else Color.parseColor("#88121226"))
                setStroke(dp(1), if (light) Color.parseColor("#240F172A") else Color.parseColor("#668B5CF6"))
            }
            addView(ImageButton(context).apply {
                setImageResource(R.drawable.ic_nav_theme)
                setColorFilter(if (light) Color.parseColor("#1E293B") else Color.parseColor("#E9D5FF"))
                background = null
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(dp(6), dp(6), dp(6), dp(6))
                layoutParams = LinearLayout.LayoutParams(dp(30), dp(28))
                setOnClickListener {
                    store.darkMode = !store.darkMode
                    styleDockAndRecentsChrome()
                    applyWallpaperUi()
                    renderQuickSites()
                    syncUi()
                    Toast.makeText(context, "${if (store.darkMode) "Dark" else "Light"} mode enabled", Toast.LENGTH_SHORT).show()
                }
            })
            addView(View(context).apply {
                setBackgroundColor(if (light) Color.parseColor("#260F172A") else Color.parseColor("#44FFFFFF"))
                layoutParams = LinearLayout.LayoutParams(dp(1), dp(14)).apply {
                    marginStart = dp(2)
                    marginEnd = dp(2)
                }
            })
            addView(ImageButton(context).apply {
                setImageResource(R.drawable.ic_nav_settings)
                setColorFilter(if (light) Color.parseColor("#1E293B") else Color.parseColor("#E9D5FF"))
                background = null
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(dp(6), dp(6), dp(6), dp(6))
                layoutParams = LinearLayout.LayoutParams(dp(30), dp(28))
                setOnClickListener { showSettingsHubDialog() }
            })
        }

        headerRow.addView(logoWrap)
        headerRow.addView(brandStack)
        headerRow.addView(actionsPill)
        rootWrap.addView(headerRow)

        // 2. Neon Gradient-Bordered Search Bar with Glowing GO Pill
        val searchGlowWrap = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(
                    Color.parseColor("#F472B6"),
                    Color.parseColor("#8B5CF6"),
                    Color.parseColor("#38BDF8")
                )
            ).apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
            }
            setPadding(dp(1) + 1, dp(1) + 1, dp(1) + 1, dp(1) + 1)
            elevation = dp(8).toFloat()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(46)
            ).apply { bottomMargin = dp(12) }
        }
        val searchBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), 0, dp(5), 0)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
                setColor(if (light) Color.parseColor("#F7FFFFFF") else Color.parseColor("#EB0C0D1C"))
            }
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        val searchIcon = ImageView(this).apply {
            setImageResource(R.drawable.ic_nav_search)
            setColorFilter(if (light) Color.parseColor("#6D28D9") else Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(dp(17), dp(17)).apply { marginEnd = dp(10) }
        }
        val homeSearchInput = EditText(this).apply {
            hint = "Search or enter URL…"
            setTextColor(labelColor)
            setHintTextColor(if (light) Color.parseColor("#64748B") else Color.parseColor("#CBD5E1"))
            textSize = 13f
            background = null
            setSingleLine(true)
            maxLines = 1
            imeOptions = EditorInfo.IME_ACTION_GO
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    if (hasFocus() && !urlInput.hasFocus()) {
                        urlInput.setText(s?.toString().orEmpty())
                    }
                }
                override fun afterTextChanged(s: android.text.Editable?) {}
            })
        }
        fun submitHomeSearch() {
            val query = homeSearchInput.text?.toString()?.trim().orEmpty()
            if (query.isEmpty()) {
                homeSearchInput.requestFocus()
                showSoftKeyboard()
                return
            }
            urlInput.setText(query)
            homeSearchInput.setText("")
            homeSearchInput.clearFocus()
            hideSoftKeyboard()
            navigateActiveTab(query)
        }
        homeSearchInput.setOnEditorActionListener { _, actionId, event ->
            val isGo = actionId == EditorInfo.IME_ACTION_GO ||
                actionId == EditorInfo.IME_ACTION_SEARCH ||
                actionId == EditorInfo.IME_ACTION_DONE ||
                (event?.keyCode == android.view.KeyEvent.KEYCODE_ENTER && event.action == android.view.KeyEvent.ACTION_DOWN)
            if (isGo) {
                submitHomeSearch()
                true
            } else {
                false
            }
        }
        val goBtn = TextView(this).apply {
            text = "GO"
            textSize = 11.5f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(7), dp(16), dp(7))
            isClickable = true
            isFocusable = true
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.parseColor("#A855F7"), Color.parseColor("#6366F1"))
            ).apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
            }
            setOnClickListener { submitHomeSearch() }
        }
        searchBar.setOnClickListener {
            homeSearchInput.requestFocus()
            showSoftKeyboard()
        }
        searchBar.addView(searchIcon)
        searchBar.addView(homeSearchInput)
        searchBar.addView(goBtn)
        searchGlowWrap.addView(searchBar)
        rootWrap.addView(searchGlowWrap)

        // 3. Featured Hero Carousel Card (YouTube + YT Music + Media Saver + InstaStory)
        data class HeroSlide(
            val tagLeft: String,
            val tagRight: String,
            val brand: String,
            val titleA: String,
            val titleB: String,
            val desc: String,
            val cta: String,
            val bgRes: Int,
            val action: () -> Unit
        )
        val slides = listOf(
            HeroSlide(
                "Hot", "Top Pick", "YouTube",
                "Watch ", "Videos",
                "Your favorite content\nanytime, anywhere.",
                "▸  Open YouTube  »",
                R.drawable.hero_youtube_3d
            ) { navigateSite(QuickSite("hero-yt", "YouTube", "https://m.youtube.com", "default", "", "")) },
            HeroSlide(
                "Live", "Ad-Free", "YT Music",
                "Play ", "Music",
                "Stream songs smoothly\neven with screen off.",
                "▸  Play Music  »",
                R.drawable.card_yt_music_bg
            ) { openBuiltInApp(BrowserStore.APP_URI_YT_MUSIC) },
            HeroSlide(
                "Fast", "HD", "Media Saver",
                "Save ", "Media",
                "Download Reels, Shorts,\nMP3 & 1000+ sites.",
                "▸  Open Saver  »",
                R.drawable.card_media_saver_bg
            ) { openBuiltInApp(BrowserStore.APP_URI_TURBO_SAVER) },
            HeroSlide(
                "New", "1080p", "InstaStory",
                "Create ", "Stories",
                "Mix photos, add music\n& export sharp HD.",
                "▸  Create Story  »",
                R.drawable.hero_youtube_3d
            ) { openBuiltInApp(BrowserStore.APP_URI_INSTA_STORY) }
        )
        val currentSlide = slides[heroSlideIndex.mod(slides.size)]

        val heroCard = FrameLayout(this).apply {
            clipToOutline = true
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(22).toFloat()
                setColor(Color.parseColor("#180A24"))
                setStroke(dp(1), Color.parseColor("#66F472B6"))
            }
            elevation = dp(10).toFloat()
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(152)
            ).apply { bottomMargin = dp(12) }
            setOnClickListener { currentSlide.action() }
        }
        heroCard.addView(ImageView(this).apply {
            setImageResource(currentSlide.bgRes)
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        })
        heroCard.addView(View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(
                    Color.parseColor("#0D000000"),
                    Color.parseColor("#6E0B071E"),
                    Color.parseColor("#B509081D")
                )
            )
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        })
        heroCard.addView(TextView(this).apply {
            text = currentSlide.tagLeft
            textSize = 9.5f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(dp(9), dp(3), dp(9), dp(3))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
                setColor(Color.parseColor("#CCEF4444"))
            }
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.START
            ).apply {
                leftMargin = dp(12)
                topMargin = dp(10)
            }
        })
        heroCard.addView(TextView(this).apply {
            text = currentSlide.tagRight
            textSize = 9.5f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(dp(9), dp(3), dp(9), dp(3))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
                setColor(Color.parseColor("#B36D28D9"))
                setStroke(dp(1), Color.parseColor("#55FFFFFF"))
            }
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.END
            ).apply {
                rightMargin = dp(12)
                topMargin = dp(10)
            }
        })
        val heroCopy = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
            layoutParams = FrameLayout.LayoutParams(
                dp(215),
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.END or Gravity.CENTER_VERTICAL
            ).apply {
                rightMargin = dp(12)
                topMargin = dp(14)
            }
            addView(TextView(context).apply {
                text = currentSlide.brand
                textSize = 13f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(Color.WHITE)
            })
            val headlineSpan = android.text.SpannableString(currentSlide.titleA + currentSlide.titleB).apply {
                setSpan(
                    android.text.style.ForegroundColorSpan(Color.parseColor("#F9A8D4")),
                    currentSlide.titleA.length,
                    length,
                    android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
            addView(TextView(context).apply {
                text = headlineSpan
                textSize = 19.5f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(Color.WHITE)
                maxLines = 1
            })
            addView(TextView(context).apply {
                text = currentSlide.desc
                textSize = 10.5f
                gravity = Gravity.END
                setTextColor(Color.parseColor("#E2E8F0"))
                setPadding(0, dp(2), 0, dp(8))
            })
            addView(TextView(context).apply {
                text = currentSlide.cta
                textSize = 11f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(Color.parseColor("#181028"))
                setPadding(dp(14), dp(6), dp(14), dp(6))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(999).toFloat()
                    setColor(Color.WHITE)
                }
                setOnClickListener { currentSlide.action() }
            })
        }
        heroCard.addView(heroCopy)
        val dotsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.START
            ).apply {
                leftMargin = dp(14)
                bottomMargin = dp(10)
            }
        }
        slides.indices.forEach { i ->
            val active = i == heroSlideIndex.mod(slides.size)
            dotsRow.addView(View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(999).toFloat()
                    setColor(if (active) Color.WHITE else Color.parseColor("#66FFFFFF"))
                }
                layoutParams = LinearLayout.LayoutParams(dp(if (active) 16 else 6), dp(6)).apply {
                    marginEnd = dp(5)
                }
                setOnClickListener {
                    heroSlideIndex = i
                    renderQuickSites()
                }
            })
        }
        heroCard.addView(dotsRow)
        rootWrap.addView(heroCard)

        // 4. Flagship Duo Art Cards (YT Music + Media Saver)
        val duoRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }

        fun makeCosmicArtCard(
            title: String,
            subtitle: String,
            cta: String,
            bgRes: Int,
            strokeHex: String,
            iconRes: Int,
            iconBgHex: String,
            iconTint: Int?,
            onClick: () -> Unit
        ): FrameLayout {
            return FrameLayout(this).apply {
                clipToOutline = true
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(20).toFloat()
                    setColor(Color.parseColor("#181028"))
                    setStroke(dp(1), Color.parseColor(strokeHex))
                }
                elevation = dp(8).toFloat()
                isClickable = true
                isFocusable = true
                layoutParams = LinearLayout.LayoutParams(0, dp(104), 1f)
                setOnClickListener { onClick() }

                addView(ImageView(context).apply {
                    setImageResource(bgRes)
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                })
                addView(View(context).apply {
                    background = GradientDrawable(
                        GradientDrawable.Orientation.LEFT_RIGHT,
                        intArrayOf(Color.parseColor("#8C0A0618"), Color.parseColor("#12000000"))
                    )
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                })
                val content = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(12), dp(11), dp(12), dp(11))
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                    val topRow = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            0,
                            1f
                        )
                    }
                    topRow.addView(FrameLayout(context).apply {
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(Color.parseColor(iconBgHex))
                        }
                        layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(8) }
                        addView(ImageView(context).apply {
                            setImageResource(iconRes)
                            if (iconTint != null) setColorFilter(iconTint)
                            setPadding(dp(7), dp(7), dp(7), dp(7))
                            layoutParams = FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT
                            )
                        })
                    })
                    val txtCol = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        addView(TextView(context).apply {
                            text = title
                            textSize = 13.5f
                            setTypeface(typeface, android.graphics.Typeface.BOLD)
                            setTextColor(Color.WHITE)
                            maxLines = 1
                        })
                        addView(TextView(context).apply {
                            text = subtitle
                            textSize = 9.5f
                            setTextColor(Color.parseColor("#E2E8F0"))
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                        })
                    }
                    topRow.addView(txtCol)
                    addView(topRow)

                    addView(TextView(context).apply {
                        text = cta
                        textSize = 10f
                        setTypeface(typeface, android.graphics.Typeface.BOLD)
                        setTextColor(Color.WHITE)
                        setPadding(dp(11), dp(4), dp(11), dp(4))
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = dp(999).toFloat()
                            setColor(Color.parseColor("#55090A1A"))
                            setStroke(dp(1), Color.parseColor("#55FFFFFF"))
                        }
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = dp(4) }
                    })
                }
                addView(content)
            }
        }

        val ytCard = makeCosmicArtCard(
            title = "YT Music",
            subtitle = "Background audio",
            cta = "Play Now  ▸",
            bgRes = R.drawable.card_yt_music_bg,
            strokeHex = "#88EC4899",
            iconRes = R.drawable.ic_youtube_music,
            iconBgHex = "#FFFFFF",
            iconTint = null
        ) { openBuiltInApp(BrowserStore.APP_URI_YT_MUSIC) }
        (ytCard.layoutParams as LinearLayout.LayoutParams).marginEnd = dp(5)

        val saverCard = makeCosmicArtCard(
            title = "Media Saver",
            subtitle = "Download & Save",
            cta = "Download  ↓",
            bgRes = R.drawable.card_media_saver_bg,
            strokeHex = "#8838BDF8",
            iconRes = R.drawable.ic_saver_download,
            iconBgHex = "#F97316",
            iconTint = Color.WHITE
        ) { openBuiltInApp(BrowserStore.APP_URI_TURBO_SAVER) }
        (saverCard.layoutParams as LinearLayout.LayoutParams).marginStart = dp(5)

        duoRow.addView(ytCard)
        duoRow.addView(saverCard)
        rootWrap.addView(duoRow)

        // 5. Quick Apps (Left: 4 Fixed Top + 4 Recent Bottom) + Glowing Apps Store Card (Right)
        val quickRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            isBaselineAligned = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val gridCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(11), dp(10), dp(13))
            if (!floatingNoCard) {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(22).toFloat()
                    setColor(
                        if (light) Color.parseColor("#ECFFFFFF") else Color.parseColor("#B80B0C22")
                    )
                    setStroke(
                        dp(1),
                        if (light) Color.parseColor("#240EA5E9") else Color.parseColor("#8838BDF8")
                    )
                }
                elevation = if (light) dp(2).toFloat() else dp(7).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            ).apply { marginEnd = dp(8) }
        }

        val qaHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), 0, dp(2), dp(10))
        }
        qaHeader.addView(TextView(this).apply {
            text = "⚡  Quick Apps"
            textSize = 13.5f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(labelColor)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        gridCard.addView(qaHeader)

        data class DockTile(
            val id: String,
            val label: String,
            val uri: String?,
            val startHex: String,
            val endHex: String,
            val iconRes: Int?,
            val iconTint: Int? = null,
            val glyphFallback: String? = null,
            val activeStroke: Boolean = false,
            val onClick: () -> Unit
        )

        val shieldOn = store.adBlockEnabled
        val allTiles = listOf(
            // Fixed Top Row (4 permanent apps)
            DockTile("story", "InstaStory", BrowserStore.APP_URI_INSTA_STORY, "#FF7A18", "#D916D9", R.drawable.ic_instastory) {
                openBuiltInApp(BrowserStore.APP_URI_INSTA_STORY)
            },
            DockTile("ludo", "Ludo", null, "#FF5E1A", "#FF9F0A", null, null, "🎲") {
                openExploreHub("ludo")
            },
            DockTile("p2p", "P2P", BrowserStore.APP_URI_P2P_CHAT, "#2563EB", "#3B82F6", R.drawable.ic_p2p_chat) {
                openBuiltInApp(BrowserStore.APP_URI_P2P_CHAT)
            },
            DockTile("kids", "Kids", null, "#22C55E", "#16A34A", null, null, "👶") {
                openExploreHub("kids")
            },
            // Recent Bottom Row defaults + full catalog
            DockTile("youtube", "YouTube", "https://m.youtube.com", "#FF0000", "#DC2626", null, null, "▶") {
                store.recordRecentQuickApp("youtube")
                navigateSite(QuickSite("quick-yt", "YouTube", "https://m.youtube.com", "default", "", ""))
            },
            DockTile("google", "Google", "https://www.google.com", "#FFFFFF", "#F1F5F9", null) {
                store.recordRecentQuickApp("google")
                navigateSite(QuickSite("simple-google", "Google", "https://www.google.com", "default", "", ""))
            },
            DockTile("gallery", "Gallery", null, "#A855F7", "#6366F1", R.drawable.ic_instastory, Color.WHITE) {
                store.recordRecentQuickApp("gallery")
                openBuiltInApp(BrowserStore.APP_URI_INSTA_STORY)
            },
            DockTile("whatsapp", "WhatsApp", "https://web.whatsapp.com", "#25D366", "#16A34A", null, null, "💬") {
                store.recordRecentQuickApp("whatsapp")
                navigateSite(QuickSite("quick-wa", "WhatsApp", "https://web.whatsapp.com", "default", "", ""))
            },
            DockTile("exam", "Exam", BrowserStore.APP_URI_EXAM_STUDIO, "#10B981", "#059669", R.drawable.ic_exam_studio) {
                store.recordRecentQuickApp("exam")
                openBuiltInApp(BrowserStore.APP_URI_EXAM_STUDIO)
            },
            DockTile("translate", "Translate", "https://translate.google.com", "#3B82F6", "#1D4ED8", null, null, "G文") {
                store.recordRecentQuickApp("translate")
                navigateSite(QuickSite("simple-tr", "Translate", "https://translate.google.com", "default", "", ""))
            },
            DockTile(
                "privacy", "Privacy", null,
                if (shieldOn) "#22C55E" else "#334155",
                if (shieldOn) "#15803D" else "#1E293B",
                null, null,
                if (shieldOn) "🛡" else "○",
                shieldOn
            ) {
                store.recordRecentQuickApp("privacy")
                store.adBlockEnabled = !store.adBlockEnabled
                Toast.makeText(
                    this,
                    "Ad Shield ${if (store.adBlockEnabled) "ON" else "OFF"}",
                    Toast.LENGTH_SHORT
                ).show()
                renderQuickSites()
            },
            DockTile("themes", "Themes", null, "#C026D3", "#7C3AED", R.drawable.ic_nav_theme, Color.WHITE) {
                store.recordRecentQuickApp("themes")
                showWallpaperPickerDialog()
            },
            DockTile("settings", "Settings", null, "#64748B", "#334155", R.drawable.ic_nav_settings, Color.WHITE) {
                store.recordRecentQuickApp("settings")
                showSettingsHubDialog()
            },
            DockTile("applock", "App Lock", BrowserStore.APP_URI_APP_LOCK, "#10B981", "#06B6D4", R.drawable.ic_app_lock) {
                store.recordRecentQuickApp("applock")
                openBuiltInApp(BrowserStore.APP_URI_APP_LOCK)
            },
            DockTile("ytmusic", "YT Music", BrowserStore.APP_URI_YT_MUSIC, "#FF0033", "#7F1D1D", R.drawable.ic_youtube_music) {
                store.recordRecentQuickApp("ytmusic")
                openBuiltInApp(BrowserStore.APP_URI_YT_MUSIC)
            },
            DockTile("saver", "Saver", BrowserStore.APP_URI_TURBO_SAVER, "#0EA5E9", "#0369A1", R.drawable.ic_turbo_saver) {
                store.recordRecentQuickApp("saver")
                openBuiltInApp(BrowserStore.APP_URI_TURBO_SAVER)
            },
            DockTile("carrom", "Carrom", null, "#D97706", "#92400E", null, null, "🎯") {
                store.recordRecentQuickApp("carrom")
                openExploreHub("carrom")
            },
            DockTile("snakes", "Snakes", null, "#10B981", "#EAB308", null, null, "🐍") {
                store.recordRecentQuickApp("snakes")
                openExploreHub("snakes")
            },
            DockTile("cyberdrift", "Drift", null, "#06B6D4", "#EC4899", null, null, "🏎️") {
                store.recordRecentQuickApp("cyberdrift")
                openExploreHub("cyberdrift")
            },
            DockTile("coin", "Coin", null, "#F59E0B", "#B45309", null, null, "🪙") {
                store.recordRecentQuickApp("coin")
                openExploreHub("coin")
            },
            DockTile("notes", "Notes", BrowserStore.APP_URI_TURBO_NOTES, "#EAB308", "#A16207", R.drawable.ic_turbo_notes) {
                store.recordRecentQuickApp("notes")
                openBuiltInApp(BrowserStore.APP_URI_TURBO_NOTES)
            },
            DockTile("painting", "Painting", null, "#EC4899", "#F97316", null, null, "🎨") {
                store.recordRecentQuickApp("painting")
                openExploreHub("painting")
            },
            DockTile("calc", "Calc", BrowserStore.APP_URI_TURBO_CALC, "#6366F1", "#312E81", R.drawable.ic_turbo_calc) {
                store.recordRecentQuickApp("calc")
                openBuiltInApp(BrowserStore.APP_URI_TURBO_CALC)
            }
        )
        val byId = allTiles.associateBy { it.id }
        val fixedTopIds = listOf("story", "ludo", "p2p", "kids")
        val recentDefaultIds = listOf("youtube", "google", "gallery", "whatsapp")
        val recentIds = store.getRecentQuickApps()
        val bottomIds = LinkedHashSet<String>()
        recentIds.forEach {
            if (byId.containsKey(it) && !fixedTopIds.contains(it) && bottomIds.size < 4) {
                bottomIds.add(it)
            }
        }
        recentDefaultIds.forEach {
            if (bottomIds.size < 4) bottomIds.add(it)
        }
        val tiles = (fixedTopIds + bottomIds.take(4)).mapNotNull { byId[it] }

        tiles.chunked(4).forEachIndexed { rIdx, rowItems ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { if (rIdx > 0) topMargin = dp(11) }
            }

            rowItems.forEach { tile ->
                val cell = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    isClickable = true
                    isFocusable = true
                    setPadding(dp(1), dp(1), dp(1), dp(1))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    setOnClickListener { tile.onClick() }
                }

                val iconFrame = FrameLayout(this).apply {
                    clipToOutline = true
                    background = GradientDrawable(
                        GradientDrawable.Orientation.TL_BR,
                        intArrayOf(Color.parseColor(tile.startHex), Color.parseColor(tile.endHex))
                    ).apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(14).toFloat()
                        setStroke(
                            dp(1),
                            when {
                                tile.activeStroke -> Color.parseColor("#884ADE80")
                                light -> Color.parseColor("#1809090B")
                                else -> Color.parseColor("#3DFFFFFF")
                            }
                        )
                    }
                    elevation = dp(4).toFloat()
                    layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
                }

                val letterFallback = TextView(this).apply {
                    text = tile.glyphFallback ?: tile.label.firstOrNull()?.uppercase() ?: "O"
                    textSize = if (tile.glyphFallback != null && tile.glyphFallback.length > 1) 14f else 19f
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                }

                val iconView = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    val p = if (tile.iconTint != null) dp(11) else dp(7)
                    setPadding(p, p, p, p)
                    visibility = View.GONE
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                }

                iconFrame.addView(letterFallback)
                iconFrame.addView(iconView)

                if (tile.iconRes != null) {
                    letterFallback.visibility = View.GONE
                    iconView.setImageResource(tile.iconRes)
                    if (tile.iconTint != null) iconView.setColorFilter(tile.iconTint)
                    iconView.visibility = View.VISIBLE
                } else if (tile.uri != null) {
                    val customBrand = FaviconLoader.getCustomBrandIcon(tile.label, tile.uri)
                    if (customBrand != null) {
                        val (bmp, bg) = customBrand
                        iconFrame.background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = dp(14).toFloat()
                            setColor(bg)
                        }
                        letterFallback.visibility = View.GONE
                        iconView.setImageBitmap(bmp)
                        iconView.visibility = View.VISIBLE
                    } else {
                        FaviconLoader.loadInto(tile.uri, iconView) {
                            iconFrame.background = GradientDrawable().apply {
                                shape = GradientDrawable.RECTANGLE
                                cornerRadius = dp(14).toFloat()
                                setColor(Color.WHITE)
                                setStroke(dp(1), Color.parseColor("#33FFFFFF"))
                            }
                            letterFallback.visibility = View.GONE
                            iconView.visibility = View.VISIBLE
                        }
                    }
                }

                val labelTv = TextView(this).apply {
                    text = tile.label
                    textSize = 9.8f
                    gravity = Gravity.CENTER
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setTextColor(labelColor)
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(4) }
                }

                cell.addView(iconFrame)
                cell.addView(labelTv)
                row.addView(cell)
            }

            gridCard.addView(row)
        }

        // Right: Vertical Glowing Apps Store Card
        val storeCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            setPadding(dp(8), dp(14), dp(8), dp(12))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    Color.parseColor("#2A0E5E"),
                    Color.parseColor("#1B0B47"),
                    Color.parseColor("#120A38")
                )
            ).apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(22).toFloat()
                setStroke(dp(1), Color.parseColor("#B0E879F9"))
            }
            elevation = dp(8).toFloat()
            layoutParams = LinearLayout.LayoutParams(
                dp(106),
                LinearLayout.LayoutParams.MATCH_PARENT
            )
            setOnClickListener { openExploreHub() }
        }

        val storeIconFrame = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    Color.parseColor("#F0ABFC"),
                    Color.parseColor("#EC4899"),
                    Color.parseColor("#22D3EE")
                )
            ).apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18).toFloat()
            }
            elevation = dp(6).toFloat()
            layoutParams = LinearLayout.LayoutParams(dp(54), dp(54)).apply { bottomMargin = dp(10) }
        }
        storeIconFrame.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_nav_apps)
            setColorFilter(Color.WHITE)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        })
        storeCard.addView(storeIconFrame)

        storeCard.addView(TextView(this).apply {
            text = "Apps Store"
            textSize = 13f
            gravity = Gravity.CENTER
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        storeCard.addView(TextView(this).apply {
            text = "Explore more apps"
            textSize = 9.2f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#DDD6FE"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(2)
                bottomMargin = dp(12)
            }
        })
        storeCard.addView(TextView(this).apply {
            text = "Open Store →"
            textSize = 9.5f
            gravity = Gravity.CENTER
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.parseColor("#8B5CF6"), Color.parseColor("#D946EF"))
            ).apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        })

        quickRow.addView(gridCard)
        quickRow.addView(storeCard)
        rootWrap.addView(quickRow)
        quickSitesContainer.addView(rootWrap)
    }

    private fun toggleHomeEditMode() {
        homeEditMode = !homeEditMode
        updateHomeEditButtonUi()
        renderQuickSites()
        Toast.makeText(
            this,
            if (homeEditMode) "Edit mode ON · Tap any app to edit or remove" else "Edit mode OFF",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun updateHomeEditButtonUi() {
        val accent = ContextCompat.getColor(this, R.color.tb_accent)
        val muted = uiTextSecondary()
        if (homeEditMode) {
            btnHomeEdit.alpha = 1f
            btnHomeEdit.setColorFilter(accent)
            btnHomeEdit.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(withAlpha(accent, 42))
                setStroke(dp(1), withAlpha(accent, 180))
            }
        } else {
            btnHomeEdit.alpha = 0.78f
            btnHomeEdit.setColorFilter(muted)
            btnHomeEdit.background = null
        }
    }

    private fun persistOpenTabs(flush: Boolean = false) {
        if (!::tabManager.isInitialized) return
        uiHandler.removeCallbacks(persistTabsRunnable)
        if (flush) {
            val (tabs, activeIdx) = tabManager.exportPersistableTabs()
            store.saveOpenTabs(tabs, activeIdx, flush = true)
            store.commitLastSelectedSpaceId(selectedSpaceFilter)
        } else {
            uiHandler.postDelayed(persistTabsRunnable, 350L)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachHoldDragReorder(
        cell: View,
        startIdx: Int,
        site: QuickSite,
        groupId: String,
        hScroll: HorizontalScrollView,
        appCells: List<View>,
        orderedSiteIds: MutableList<String>,
        slotStepPx: Float
    ) {
        val touchSlopPx = dp(10).toFloat()
        val edgeZonePx = dp(44).toFloat()
        val autoScrollStepPx = dp(7)
        val scrollLoc = IntArray(2)

        var downRawX = 0f
        var downRawY = 0f
        var dragStartRawX = 0f
        var dragStartScrollX = 0
        var lastRawX = 0f
        var currentIdx = startIdx
        var isDragging = false
        var pendingHold = false

        fun updatePositions(rawX: Float) {
            val deltaX = (rawX - dragStartRawX) + (hScroll.scrollX - dragStartScrollX)
            cell.translationX = deltaX
            val slotDelta = Math.round(deltaX / slotStepPx)
            val newIdx = (startIdx + slotDelta).coerceIn(0, appCells.lastIndex)
            if (newIdx != currentIdx) {
                currentIdx = newIdx
                cell.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                appCells.forEachIndexed { idx, sibling ->
                    if (idx == startIdx) return@forEachIndexed
                    val targetTx = when {
                        currentIdx > startIdx && idx in (startIdx + 1)..currentIdx -> -slotStepPx
                        currentIdx < startIdx && idx in currentIdx until startIdx -> slotStepPx
                        else -> 0f
                    }
                    sibling.animate().translationX(targetTx).setDuration(130).start()
                }
            }
        }

        val autoScrollRunnable = object : Runnable {
            override fun run() {
                if (!isDragging) return
                hScroll.getLocationOnScreen(scrollLoc)
                val localX = lastRawX - scrollLoc[0]
                var scrolled = false
                if (localX < edgeZonePx && hScroll.scrollX > 0) {
                    hScroll.scrollBy(-autoScrollStepPx, 0)
                    scrolled = true
                } else if (localX > hScroll.width - edgeZonePx && hScroll.canScrollHorizontally(1)) {
                    hScroll.scrollBy(autoScrollStepPx, 0)
                    scrolled = true
                }
                if (scrolled) {
                    updatePositions(lastRawX)
                }
                uiHandler.postDelayed(this, 16L)
            }
        }

        val holdStartRunnable = Runnable {
            if (!pendingHold || isDragging) return@Runnable
            if (appCells.size <= 1) return@Runnable
            isDragging = true
            pendingHold = false
            dragStartRawX = lastRawX
            dragStartScrollX = hScroll.scrollX
            currentIdx = startIdx
            hScroll.requestDisallowInterceptTouchEvent(true)
            homeScreen.parent?.requestDisallowInterceptTouchEvent(true)
            cell.parent?.requestDisallowInterceptTouchEvent(true)
            cell.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            cell.z = 120f
            cell.elevation = dp(12).toFloat()
            cell.animate().scaleX(1.15f).scaleY(1.15f).alpha(0.92f).setDuration(110).start()
            uiHandler.removeCallbacks(autoScrollRunnable)
            uiHandler.postDelayed(autoScrollRunnable, 16L)
        }

        cell.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    lastRawX = event.rawX
                    pendingHold = true
                    isDragging = false
                    uiHandler.removeCallbacks(holdStartRunnable)
                    uiHandler.postDelayed(holdStartRunnable, APP_DRAG_HOLD_MS)
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    lastRawX = event.rawX
                    if (isDragging) {
                        hScroll.requestDisallowInterceptTouchEvent(true)
                        updatePositions(event.rawX)
                        true
                    } else {
                        val moved = abs(event.rawX - downRawX) > touchSlopPx || abs(event.rawY - downRawY) > touchSlopPx
                        if (moved && pendingHold) {
                            pendingHold = false
                            uiHandler.removeCallbacks(holdStartRunnable)
                        }
                        false
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val wasDragging = isDragging
                    pendingHold = false
                    isDragging = false
                    uiHandler.removeCallbacks(holdStartRunnable)
                    uiHandler.removeCallbacks(autoScrollRunnable)
                    hScroll.requestDisallowInterceptTouchEvent(false)
                    cell.parent?.requestDisallowInterceptTouchEvent(false)
                    homeScreen.parent?.requestDisallowInterceptTouchEvent(false)

                    if (wasDragging) {
                        val finalIdx = currentIdx
                        if (finalIdx != startIdx && startIdx in orderedSiteIds.indices && finalIdx in orderedSiteIds.indices) {
                            val movedId = orderedSiteIds.removeAt(startIdx)
                            orderedSiteIds.add(finalIdx, movedId)
                            store.saveGroupSiteOrder(groupId, orderedSiteIds)
                            groupScrollPositions[groupId] = hScroll.scrollX
                            val targetTx = (finalIdx - startIdx) * slotStepPx
                            cell.animate()
                                .translationX(targetTx)
                                .scaleX(1f)
                                .scaleY(1f)
                                .alpha(1f)
                                .setDuration(100)
                                .withEndAction {
                                    cell.z = 0f
                                    cell.elevation = 0f
                                    renderQuickSites()
                                }
                                .start()
                        } else {
                            appCells.forEach { sib ->
                                sib.animate().translationX(0f).setDuration(100).start()
                            }
                            cell.animate()
                                .translationX(0f)
                                .scaleX(1f)
                                .scaleY(1f)
                                .alpha(1f)
                                .setDuration(110)
                                .withEndAction {
                                    cell.z = 0f
                                    cell.elevation = 0f
                                }
                                .start()
                        }
                        true
                    } else {
                        false
                    }
                }
                else -> false
            }
        }
    }

    private fun cellLongPressOptions(site: QuickSite) {
        val options = arrayOf("Move Left / Earlier (↑)", "Move Right / Later (↓)", "Edit App", "Remove Shortcut", "Cancel")
        AlertDialog.Builder(this)
            .setTitle(site.name)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        if (store.moveSiteInGroup(site.groupId, site.id, -1)) {
                            renderQuickSites()
                        } else {
                            Toast.makeText(this, "Already first in row", Toast.LENGTH_SHORT).show()
                        }
                    }
                    1 -> {
                        if (store.moveSiteInGroup(site.groupId, site.id, 1)) {
                            renderQuickSites()
                        } else {
                            Toast.makeText(this, "Already last in row", Toast.LENGTH_SHORT).show()
                        }
                    }
                    2 -> showEditSiteDialog(site)
                    3 -> {
                        val updated = store.getQuickSites().filterNot { it.id == site.id }
                        store.saveQuickSites(updated)
                        renderQuickSites()
                    }
                }
            }
            .show()
    }

    private fun renderRecentEntries() {
        val bookmarks = store.getBookmarks()
        val entries = if (bookmarks.isNotEmpty()) bookmarks else store.getHistory()
        val isCosmic = !isLightUi() &&
            (store.homeTemplate == BrowserStore.TEMPLATE_SIMPLE || store.homeTemplate == BrowserStore.TEMPLATE_CLEAN_GRID)
        if (entries.isEmpty()) {
            recentSection.visibility = View.GONE
            return
        }
        recentSection.visibility = View.VISIBLE
        recentSectionTitle.visibility = if (isCosmic) View.GONE else View.VISIBLE
        recentSectionTitle.text = if (bookmarks.isNotEmpty()) "Bookmarks" else "Recently Visited"
        recentSitesContainer.removeAllViews()

        val textPrimary = uiTextPrimary()
        val textSecondary = uiTextSecondary()

        if (isCosmic) {
            val header = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(4), 0, dp(4), dp(8))
            }
            header.addView(TextView(this).apply {
                text = if (bookmarks.isNotEmpty()) "★  Bookmarks" else "◷  Recently Visited"
                textSize = 13.5f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            header.addView(TextView(this).apply {
                text = "See All  →"
                textSize = 11f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(Color.parseColor("#C4B5FD"))
                setOnClickListener {
                    showEntriesDialog(
                        if (bookmarks.isNotEmpty()) "Bookmarks" else "History",
                        entries,
                        isHistory = bookmarks.isEmpty()
                    )
                }
            })
            recentSitesContainer.addView(header)
        }

        entries.take(if (isCosmic) 3 else 4).forEach { entry ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(if (isCosmic) 18 else 16).toFloat()
                    setColor(if (isCosmic) Color.parseColor("#A6100E24") else uiCardFill())
                    setStroke(dp(1), if (isCosmic) Color.parseColor("#598B5CF6") else uiCardStroke())
                }
                setPadding(dp(12), dp(10), dp(12), dp(10))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
                setOnClickListener { navigateActiveTab(entry.url) }
            }

            val iconBox = FrameLayout(this).apply {
                clipToOutline = true
                background = GradientDrawable().apply {
                    shape = if (isCosmic) GradientDrawable.OVAL else GradientDrawable.RECTANGLE
                    if (!isCosmic) cornerRadius = dp(10).toFloat()
                    setColor(if (isCosmic) Color.parseColor("#7C3AED") else FaviconLoader.brandColorFor(entry.url))
                }
                layoutParams = LinearLayout.LayoutParams(dp(36), dp(36))
            }

            val letter = TextView(this).apply {
                text = entry.title.trim().firstOrNull()?.uppercase() ?: "W"
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            val img = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(dp(6), dp(6), dp(6), dp(6))
                visibility = View.GONE
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }
            iconBox.addView(letter)
            iconBox.addView(img)
            val customBrand = FaviconLoader.getCustomBrandIcon(entry.title, entry.url)
            if (customBrand != null) {
                val (brandBmp, brandBg) = customBrand
                iconBox.background = GradientDrawable().apply {
                    shape = if (isCosmic) GradientDrawable.OVAL else GradientDrawable.RECTANGLE
                    if (!isCosmic) cornerRadius = dp(10).toFloat()
                    setColor(brandBg)
                }
                letter.visibility = View.GONE
                img.setImageBitmap(brandBmp)
                img.visibility = View.VISIBLE
            } else {
                FaviconLoader.loadInto(entry.url, img) {
                    iconBox.background = GradientDrawable().apply {
                        shape = if (isCosmic) GradientDrawable.OVAL else GradientDrawable.RECTANGLE
                        if (!isCosmic) cornerRadius = dp(10).toFloat()
                        setColor(Color.WHITE)
                    }
                    letter.visibility = View.GONE
                    img.visibility = View.VISIBLE
                }
            }

            val stack = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(12)
                }
            }
            stack.addView(TextView(this).apply {
                text = entry.title
                textSize = 13f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(textPrimary)
            })
            stack.addView(TextView(this).apply {
                text = FaviconLoader.hostOf(entry.url).ifBlank { entry.url }
                textSize = 11f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(if (isCosmic) Color.parseColor("#CBD5E1") else textSecondary)
            })

            card.addView(iconBox)
            card.addView(stack)
            if (isCosmic) {
                card.addView(TextView(this).apply {
                    text = "⋮"
                    textSize = 16f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    setTextColor(Color.parseColor("#CBD5E1"))
                    setPadding(dp(8), dp(2), dp(4), dp(2))
                    setOnClickListener {
                        showEntriesDialog(
                            if (bookmarks.isNotEmpty()) "Bookmarks" else "History",
                            entries,
                            isHistory = bookmarks.isEmpty()
                        )
                    }
                })
            }
            recentSitesContainer.addView(card)
        }
    }

    private fun showManageHomeDialog() {
        val groups = store.getAccountGroups()
        val sites = store.getQuickSites()
        val itemLabels = mutableListOf<String>()
        groups.forEach { grp ->
            val count = sites.count { it.groupId == grp.id }
            val tag = if (grp.isOther) "General" else "Own login"
            itemLabels.add("${grp.name}  ($count apps · $tag)")
        }
        val newTabIdx = itemLabels.size
        itemLabels.add("+ Create New Account Tab")
        val clearIdx = itemLabels.size
        itemLabels.add("Clear All Defaults (Clean Home)")
        val restoreIdx = itemLabels.size
        itemLabels.add("Restore Default Tabs")

        AlertDialog.Builder(this)
            .setTitle("Select Tab to Manage")
            .setItems(itemLabels.toTypedArray()) { _, which ->
                when {
                    which < groups.size -> showSelectedGroupManagerDialog(groups[which])
                    which == newTabIdx -> showAddOrEditGroupDialog(null)
                    which == clearIdx -> {
                        AlertDialog.Builder(this)
                            .setTitle("Clear All Tabs & Apps?")
                            .setMessage("This removes all default tabs and shortcuts so you can start with a completely clean Home screen.")
                            .setPositiveButton("Clear All") { _, _ ->
                                store.clearAllSpacesAndApps()
                                renderQuickSites()
                                Toast.makeText(this, "Home cleared — add your own tabs anytime", Toast.LENGTH_SHORT).show()
                            }
                            .setNegativeButton("Cancel", null)
                            .show()
                    }
                    which == restoreIdx -> {
                        store.restoreDefaultSpacesAndApps()
                        renderQuickSites()
                        Toast.makeText(this, "Default tabs restored", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showSelectedGroupManagerDialog(group: AccountGroup) {
        val freshGroup = store.getAccountGroups().find { it.id == group.id } ?: group
        val count = store.getQuickSites().count { it.groupId == freshGroup.id }
        val actions = arrayOf(
            "Manage & Reorder Apps ($count)",
            "Add App to ${freshGroup.name}",
            "Edit Tab Name / Color",
            "Delete Tab & Its Apps",
            "Back"
        )
        AlertDialog.Builder(this)
            .setTitle(freshGroup.name)
            .setItems(actions) { _, act ->
                when (act) {
                    0 -> showReorderGroupAppsDialog(freshGroup)
                    1 -> showAddSiteDialog(preselectedGroupId = freshGroup.id)
                    2 -> showAddOrEditGroupDialog(freshGroup)
                    3 -> {
                        AlertDialog.Builder(this)
                            .setTitle("Delete ${freshGroup.name}?")
                            .setMessage("This removes the tab and its $count apps.")
                            .setPositiveButton("Delete") { _, _ ->
                                val nextGroups = store.getAccountGroups().filterNot { it.id == freshGroup.id }
                                val nextSites = store.getQuickSites().filterNot { it.groupId == freshGroup.id }
                                store.saveAccountGroups(nextGroups)
                                store.saveQuickSites(nextSites)
                                renderQuickSites()
                                Toast.makeText(this, "Deleted ${freshGroup.name}", Toast.LENGTH_SHORT).show()
                            }
                            .setNegativeButton("Cancel", null)
                            .show()
                    }
                    4 -> showManageHomeDialog()
                }
            }
            .show()
    }

    private fun showReorderGroupAppsDialog(group: AccountGroup) {
        val groupSites = store.getQuickSites().filter { it.groupId == group.id }
        if (groupSites.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("${group.name} Apps")
                .setMessage("No apps inside ${group.name} yet.")
                .setPositiveButton("+ Add App") { _, _ -> showAddSiteDialog(preselectedGroupId = group.id) }
                .setNegativeButton("Back") { _, _ -> showSelectedGroupManagerDialog(group) }
                .show()
            return
        }

        val labels = groupSites.mapIndexed { idx, s ->
            "${idx + 1}. ${s.name}  (${FaviconLoader.hostOf(s.url)})"
        }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("${group.name} — Reorder Apps")
            .setItems(labels) { _, index ->
                val site = groupSites[index]
                val actions = arrayOf(
                    "Move Left / Earlier (↑)",
                    "Move Right / Later (↓)",
                    "Edit App",
                    "Remove App",
                    "Back"
                )
                AlertDialog.Builder(this)
                    .setTitle("${index + 1}. ${site.name}")
                    .setItems(actions) { _, act ->
                        when (act) {
                            0 -> {
                                if (store.moveSiteInGroup(group.id, site.id, -1)) {
                                    renderQuickSites()
                                } else {
                                    Toast.makeText(this, "Already first", Toast.LENGTH_SHORT).show()
                                }
                                showReorderGroupAppsDialog(group)
                            }
                            1 -> {
                                if (store.moveSiteInGroup(group.id, site.id, 1)) {
                                    renderQuickSites()
                                } else {
                                    Toast.makeText(this, "Already last", Toast.LENGTH_SHORT).show()
                                }
                                showReorderGroupAppsDialog(group)
                            }
                            2 -> showEditSiteDialog(site)
                            3 -> {
                                val updated = store.getQuickSites().filterNot { it.id == site.id }
                                store.saveQuickSites(updated)
                                renderQuickSites()
                                showReorderGroupAppsDialog(group)
                            }
                            4 -> showReorderGroupAppsDialog(group)
                        }
                    }
                    .show()
            }
            .setPositiveButton("+ Add App") { _, _ -> showAddSiteDialog(preselectedGroupId = group.id) }
            .setNegativeButton("Back") { _, _ -> showSelectedGroupManagerDialog(group) }
            .show()
    }

    private fun showAddOrEditGroupDialog(existing: AccountGroup?) {
        val palette = listOf("#0EA5E9", "#D946EF", "#22C55E", "#F59E0B", "#8B5CF6", "#F43F5E")
        val paletteNames = arrayOf("Cyan Blue", "Magenta", "Neon Green", "Amber Gold", "Violet", "Coral Rose")
        var selectedHex = existing?.colorHex ?: palette[(store.getAccountGroups().size) % palette.size]

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(6))
        }

        val nameInput = EditText(this).apply {
            hint = "Account / Gmail name (e.g. ZancyVerma)"
            setText(existing?.name.orEmpty())
        }
        val colorSpinner = Spinner(this)
        colorSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, paletteNames)
        val initialIdx = palette.indexOfFirst { it.equals(selectedHex, ignoreCase = true) }.coerceAtLeast(0)
        colorSpinner.setSelection(initialIdx)

        layout.addView(nameInput)
        layout.addView(TextView(this).apply {
            text = "Folder glow color"
            textSize = 12f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, dp(12), 0, dp(4))
        })
        layout.addView(colorSpinner)

        AlertDialog.Builder(this)
            .setTitle(if (existing == null) "New Account Tab" else "Edit Account Tab")
            .setView(layout)
            .setPositiveButton("Save") { _, _ ->
                val cleanName = nameInput.text.toString().trim()
                if (cleanName.isNotEmpty()) {
                    selectedHex = palette[colorSpinner.selectedItemPosition.coerceIn(palette.indices)]
                    val groups = store.getAccountGroups()
                    if (existing == null) {
                        val newId = "grp_${System.currentTimeMillis()}"
                        val newProfileId = "acct_${System.currentTimeMillis()}"
                        val newGrp = AccountGroup(newId, cleanName, selectedHex, newProfileId, false)
                        val otherIdx = groups.indexOfFirst { it.isOther || it.id == "grp-other" }
                        if (otherIdx >= 0) groups.add(otherIdx, newGrp) else groups.add(newGrp)
                        store.saveAccountGroups(groups)
                        Toast.makeText(this, "Added '$cleanName' tab", Toast.LENGTH_SHORT).show()
                    } else {
                        val idx = groups.indexOfFirst { it.id == existing.id }
                        if (idx >= 0) {
                            groups[idx] = existing.copy(name = cleanName, colorHex = selectedHex)
                            store.saveAccountGroups(groups)
                            val updatedSites = store.getQuickSites().map {
                                if (it.groupId == existing.id && !existing.isOther) it.copy(profileLabel = cleanName) else it
                            }
                            store.saveQuickSites(updatedSites)
                            Toast.makeText(this, "Updated '$cleanName'", Toast.LENGTH_SHORT).show()
                        }
                    }
                    renderQuickSites()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showManageAppsListDialog() {
        showManageHomeDialog()
    }

    private fun showEditSiteDialog(site: QuickSite) {
        val groups = store.getAccountGroups()
        val groupNames = groups.map { it.name }.toTypedArray()
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(6))
        }
        val nameInput = EditText(this).apply {
            hint = "App name"
            setText(site.name)
        }
        val urlField = EditText(this).apply {
            hint = "URL"
            setText(site.url)
        }
        val groupSpinner = Spinner(this)
        groupSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, groupNames)
        val initialIdx = groups.indexOfFirst { it.id == site.groupId }.coerceAtLeast(0)
        groupSpinner.setSelection(initialIdx)

        layout.addView(nameInput)
        layout.addView(urlField)
        layout.addView(TextView(this).apply {
            text = "Account tab"
            textSize = 12f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, dp(10), 0, dp(4))
        })
        layout.addView(groupSpinner)

        AlertDialog.Builder(this)
            .setTitle("Edit App")
            .setView(layout)
            .setPositiveButton("Save") { _, _ ->
                val name = nameInput.text.toString().trim()
                val rawUrl = urlField.text.toString().trim()
                if (name.isNotEmpty() && rawUrl.isNotEmpty()) {
                    val normalized = if (rawUrl.startsWith("http")) rawUrl else "https://$rawUrl"
                    val targetGroup = groups.getOrNull(groupSpinner.selectedItemPosition) ?: groups.first()
                    val updated = store.getQuickSites().map {
                        if (it.id == site.id) {
                            it.copy(
                                name = name,
                                url = normalized,
                                groupId = targetGroup.id,
                                profileId = targetGroup.profileId,
                                profileLabel = if (targetGroup.isOther) "" else targetGroup.name
                            )
                        } else {
                            it
                        }
                    }
                    store.saveQuickSites(updated)
                    renderQuickSites()
                    Toast.makeText(this, "App updated", Toast.LENGTH_SHORT).show()
                }
            }
            .setNeutralButton("Remove") { _, _ ->
                val updated = store.getQuickSites().filterNot { it.id == site.id }
                store.saveQuickSites(updated)
                renderQuickSites()
                Toast.makeText(this, "${site.name} removed", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showAddSiteDialog(preselectedGroupId: String? = null) {
        val groups = store.getAccountGroups()
        if (groups.isEmpty()) {
            Toast.makeText(this, "Create an account tab first", Toast.LENGTH_SHORT).show()
            showAddOrEditGroupDialog(null)
            return
        }
        val groupNames = groups.map { grp ->
            if (grp.isOther) "${grp.name} (General)" else "${grp.name} (Own login)"
        }.toTypedArray()

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(6))
        }
        val groupSpinner = Spinner(this)
        groupSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, groupNames)
        if (!preselectedGroupId.isNullOrBlank()) {
            val match = groups.indexOfFirst { it.id == preselectedGroupId }
            if (match >= 0) groupSpinner.setSelection(match)
        }
        val nameInput = EditText(this).apply { hint = "App name (e.g. Gmail, GitHub)" }
        val urlField = EditText(this).apply { hint = "URL (e.g. https://google.com)" }

        layout.addView(groupSpinner)
        layout.addView(nameInput)
        layout.addView(urlField)

        AlertDialog.Builder(this)
            .setTitle("Add App Shortcut")
            .setView(layout)
            .setPositiveButton("Save") { _, _ ->
                val name = nameInput.text.toString().trim()
                val rawUrl = urlField.text.toString().trim()
                if (name.isNotEmpty() && rawUrl.isNotEmpty()) {
                    val normalized = if (rawUrl.startsWith("http")) rawUrl else "https://$rawUrl"
                    val targetGroup = groups.getOrNull(groupSpinner.selectedItemPosition) ?: groups.first()
                    val updated = store.getQuickSites()
                    updated.add(
                        QuickSite(
                            id = UUID.randomUUID().toString(),
                            name = name,
                            url = normalized,
                            profileId = targetGroup.profileId,
                            profileLabel = if (targetGroup.isOther) "" else targetGroup.name,
                            groupId = targetGroup.id
                        )
                    )
                    store.saveQuickSites(updated)
                    renderQuickSites()
                    if (!targetGroup.isOther && !WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                        Toast.makeText(
                            this,
                            "Update Android System WebView to enable separate logins",
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        Toast.makeText(this, "Added to ${targetGroup.name}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /**
     * Minimal site-only menu triggered by the tiny floating top-left 3-dot icon
     * whenever a website or app is open.
     */
    private fun showPageMenu() {
        val active = tabManager.activeTab ?: return
        val hasUrl = active.url.isNotBlank() && active.url != "about:blank"
        if (!hasUrl) return
        val isSaved = store.isBookmarked(active.url)
        val desktopStatus = if (active.isDesktopMode) "ON" else "OFF"

        val options = arrayOf(
            if (isSaved) "Remove Bookmark" else "Bookmark This Page",
            "Desktop Site: $desktopStatus",
            "Reload Page",
            "Go Back",
            "Go Forward",
            "Add to Home Shortcut",
            "Share Link"
        )
        AlertDialog.Builder(this)
            .setTitle(FaviconLoader.hostOf(active.url).ifBlank { active.title })
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        val saved = store.toggleBookmark(active.title, active.url)
                        Toast.makeText(this, if (saved) "Bookmark saved" else "Bookmark removed", Toast.LENGTH_SHORT).show()
                    }
                    1 -> {
                        val nextDesktop = !active.isDesktopMode
                        applyDesktopModeToTab(active, nextDesktop, reloadNow = true)
                        Toast.makeText(
                            this,
                            if (nextDesktop) "Desktop view ON (reloading)" else "Mobile view ON (reloading)",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    2 -> {
                        active.webView.reload()
                        syncUi()
                    }
                    3 -> {
                        if (active.webView.canGoBack()) {
                            active.webView.goBack()
                            syncUi()
                        } else {
                            Toast.makeText(this, "No previous page", Toast.LENGTH_SHORT).show()
                        }
                    }
                    4 -> {
                        if (active.webView.canGoForward()) {
                            active.webView.goForward()
                            syncUi()
                        } else {
                            Toast.makeText(this, "No forward page", Toast.LENGTH_SHORT).show()
                        }
                    }
                    5 -> showAddSiteDialog()
                    6 -> {
                        try {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                action = Intent.ACTION_SEND
                                putExtra(Intent.EXTRA_TEXT, active.url)
                                type = "text/plain"
                            }
                            startActivity(Intent.createChooser(sendIntent, "Share link"))
                        } catch (_: Exception) {
                            Toast.makeText(this, "Unable to share link", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            .show()
    }

    /**
     * Full browser Settings hub opened from the tiny gear icon on the Home screen.
     * Contains all heavy tools moved out of the bottom dock.
     */
    private fun showSettingsHubDialog() {
        openSettingsOverlay()
    }

    private fun openSettingsOverlay() {
        isSettingsOpen = true
        renderSettingsOverlayItems()
        homeScreen.visibility = View.GONE
        bottomDockOuter.visibility = View.GONE
        btnPageMenu.visibility = View.GONE
        pageProgress.visibility = View.GONE
        webViewContainer.visibility = View.INVISIBLE
        if (hasActiveWallpaper) {
            appWallpaperBg.visibility = View.VISIBLE
            appWallpaperScrim.visibility = View.VISIBLE
        }
        settingsOverlay.setBackgroundColor(uiOverlayBgColor())
        settingsOverlay.alpha = 0f
        settingsOverlay.visibility = View.VISIBLE
        settingsOverlay.bringToFront()
        settingsOverlay.animate().alpha(1f).setDuration(160).start()
    }

    private fun closeSettingsOverlay() {
        if (!isSettingsOpen) return
        settingsOverlay.animate().alpha(0f).setDuration(130).withEndAction {
            settingsOverlay.visibility = View.GONE
            isSettingsOpen = false
            syncUi()
        }.start()
    }

    private fun openAppsHubOverlay() {
        isAppsHubOpen = true
        renderAppsHubItems()
        homeScreen.visibility = View.GONE
        bottomDockOuter.visibility = View.GONE
        btnPageMenu.visibility = View.GONE
        pageProgress.visibility = View.GONE
        webViewContainer.visibility = View.INVISIBLE
        if (hasActiveWallpaper) {
            appWallpaperBg.visibility = View.VISIBLE
            appWallpaperScrim.visibility = View.VISIBLE
        }
        appsHubOverlay.setBackgroundColor(uiOverlayBgColor())
        appsHubOverlay.alpha = 0f
        appsHubOverlay.visibility = View.VISIBLE
        appsHubOverlay.bringToFront()
        appsHubOverlay.animate().alpha(1f).setDuration(160).start()
        syncUi()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun ensureExploreOverlay(): FrameLayout {
        exploreOverlay?.let { return it }

        val overlay = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#05060E"))
            visibility = View.GONE
            isClickable = true
            isFocusable = true
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val wv = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#05060E"))
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                allowFileAccess = true
                allowContentAccess = true
                mediaPlaybackRequiresUserGesture = false
                setGeolocationEnabled(true)
                cacheMode = WebSettings.LOAD_DEFAULT
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            }
            addJavascriptInterface(object {
                @JavascriptInterface
                fun openApp(uri: String?) {
                    val target = uri?.trim().orEmpty()
                    if (target.isEmpty()) return
                    runOnUiThread {
                        if (target.startsWith("http://") || target.startsWith("https://")) {
                            val blocked = FocusStore.getBlockedAppInfo(this@MainActivity, target)
                            if (blocked != null) {
                                FocusShieldUi.show(
                                    activity = this@MainActivity,
                                    blockedAppName = blocked.second,
                                    onBackToStudy = { openExploreHub("focus") },
                                    onEmergencyExit = {
                                        closeExploreHub()
                                        openOrResumeHubWebApp(target)
                                    }
                                )
                                return@runOnUiThread
                            }
                            closeExploreHub()
                            openOrResumeHubWebApp(target)
                            return@runOnUiThread
                        }
                        closeExploreHub()
                        if (BrowserStore.isBuiltInAppUrl(target) || BrowserStore.isP2pChatUrl(target)) {
                            openBuiltInApp(target)
                        }
                    }
                }

                @JavascriptInterface
                fun getFocusStateJson(): String = FocusStore.getStateJson(this@MainActivity)

                @JavascriptInterface
                fun setFocusStateJson(json: String?): Boolean {
                    val raw = json?.trim().orEmpty()
                    if (raw.isEmpty()) return false
                    val ok = FocusStore.setStateJson(this@MainActivity, raw)
                    runOnUiThread {
                        AppLockService.syncState(this@MainActivity, store)
                        val active = tabManager.activeTab
                        if (active != null && AdBlockEngine.isYouTubeHost(active.url)) {
                            applyYouTubeFocusMode(active.webView, force = true)
                        }
                    }
                    return ok
                }

                @JavascriptInterface
                fun getFocusStatsJson(): String = FocusStore.getStatsJson(this@MainActivity)

                @JavascriptInterface
                fun saveFocusStatsJson(json: String?): Boolean {
                    val raw = json?.trim().orEmpty()
                    if (raw.isEmpty()) return false
                    return FocusStore.setStatsJson(this@MainActivity, raw)
                }

                @JavascriptInterface
                fun getInstalledPhoneAppsJson(): String {
                    return try {
                        val pm = packageManager
                        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                        val resolved = pm.queryIntentActivities(mainIntent, 0)
                        val seen = mutableSetOf<String>()
                        val entries = mutableListOf<Pair<String, String>>()
                        for (ri in resolved) {
                            val pkg = ri.activityInfo?.packageName ?: continue
                            if (pkg == packageName || !seen.add(pkg)) continue
                            val label = try {
                                ri.loadLabel(pm).toString()
                            } catch (_: Exception) {
                                pkg
                            }
                            entries.add(pkg to label)
                        }
                        entries.sortBy { it.second.lowercase() }
                        val arr = org.json.JSONArray()
                        for ((pkg, label) in entries) {
                            arr.put(
                                org.json.JSONObject()
                                    .put("pkg", pkg)
                                    .put("label", label)
                            )
                        }
                        arr.toString()
                    } catch (_: Exception) {
                        "[]"
                    }
                }

                @JavascriptInterface
                fun getFocusPermissionsJson(): String {
                    return try {
                        val usage = AppLockPermissions.hasUsageAccess(this@MainActivity)
                        val overlay = AppLockPermissions.hasOverlayPermission(this@MainActivity)
                        org.json.JSONObject()
                            .put("usage", usage)
                            .put("overlay", overlay)
                            .put("ready", usage && overlay)
                            .toString()
                    } catch (_: Exception) {
                        "{\"usage\":false,\"overlay\":false,\"ready\":false}"
                    }
                }

                @JavascriptInterface
                fun openFocusPermission(type: String?) {
                    runOnUiThread {
                        when (type?.trim()?.lowercase()) {
                            "usage" -> AppLockPermissions.openUsageAccessSettings(this@MainActivity)
                            "overlay" -> AppLockPermissions.openOverlaySettings(this@MainActivity)
                            "battery" -> AppLockPermissions.openBatterySettings(this@MainActivity)
                        }
                    }
                }

                @JavascriptInterface
                fun openSystemAppLock() {
                    runOnUiThread {
                        try { openExternalAppLockManager() } catch (_: Exception) {}
                    }
                }

                @JavascriptInterface
                fun recordRecentApp(id: String?) {
                    val clean = id?.trim().orEmpty()
                    if (clean.isEmpty()) return
                    store.recordRecentQuickApp(clean)
                    runOnUiThread { renderQuickSites() }
                }

                @JavascriptInterface
                fun speak(text: String?, lang: String?) {
                    val clean = text?.trim().orEmpty()
                    if (clean.isEmpty()) return
                    val cleanLang = lang?.trim().orEmpty().ifEmpty { "en-IN" }
                    runOnUiThread { speakKidsText(clean, cleanLang) }
                }

                @JavascriptInterface
                fun stopSpeak() {
                    runOnUiThread {
                        try { kidsTts?.stop() } catch (_: Exception) {}
                    }
                }

                @JavascriptInterface
                fun saveImageToGallery(base64DataUrl: String?, fileName: String?): Boolean {
                    val raw = base64DataUrl?.trim().orEmpty()
                    if (raw.isEmpty()) return false
                    return try {
                        val b64 = if (raw.contains(",")) raw.substringAfter(",") else raw
                        val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                        val cleanName = (fileName?.trim().orEmpty()
                            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                            .ifEmpty { "OmniX_Painting_${System.currentTimeMillis()}.png" })
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val values = android.content.ContentValues().apply {
                                put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, cleanName)
                                put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
                                put(
                                    android.provider.MediaStore.Images.Media.RELATIVE_PATH,
                                    "${android.os.Environment.DIRECTORY_PICTURES}/OmniXPainting"
                                )
                                put(android.provider.MediaStore.Images.Media.IS_PENDING, 1)
                            }
                            val resolver = applicationContext.contentResolver
                            val uri = resolver.insert(
                                android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                                values
                            ) ?: return false
                            resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return false
                            values.clear()
                            values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0)
                            resolver.update(uri, values, null, null)
                        } else {
                            @Suppress("DEPRECATION")
                            val dir = java.io.File(
                                android.os.Environment.getExternalStoragePublicDirectory(
                                    android.os.Environment.DIRECTORY_PICTURES
                                ),
                                "OmniXPainting"
                            )
                            if (!dir.exists()) dir.mkdirs()
                            val file = java.io.File(dir, cleanName)
                            java.io.FileOutputStream(file).use { it.write(bytes) }
                            android.media.MediaScannerConnection.scanFile(
                                applicationContext,
                                arrayOf(file.absolutePath),
                                arrayOf("image/png"),
                                null
                            )
                        }
                        runOnUiThread {
                            Toast.makeText(this@MainActivity, "Saved to Photos!", Toast.LENGTH_SHORT).show()
                        }
                        true
                    } catch (_: Exception) {
                        false
                    }
                }

                @JavascriptInterface
                fun beginVideoExport(fileName: String?, mimeType: String?): String {
                    return try {
                        val dir = java.io.File(cacheDir, "omnix_exports").apply { if (!exists()) mkdirs() }
                        // Clean up stale temp files older than 1 hour
                        val cutoff = System.currentTimeMillis() - 3_600_000L
                        dir.listFiles()?.forEach { f ->
                            if (f.isFile && f.lastModified() < cutoff) {
                                try { f.delete() } catch (_: Exception) {}
                            }
                        }
                        val sessionId = "vid_${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().take(6)}"
                        val ext = if ((mimeType ?: "").contains("mp4", ignoreCase = true) || (fileName ?: "").endsWith(".mp4", ignoreCase = true)) "mp4" else "webm"
                        val tempFile = java.io.File(dir, "$sessionId.$ext")
                        if (tempFile.exists()) tempFile.delete()
                        tempFile.createNewFile()
                        videoExportSessions[sessionId] = tempFile
                        sessionId
                    } catch (_: Exception) {
                        ""
                    }
                }

                @JavascriptInterface
                fun appendVideoExportChunk(sessionId: String?, base64Chunk: String?): Boolean {
                    val id = sessionId?.trim().orEmpty()
                    val chunk = base64Chunk?.trim().orEmpty()
                    if (id.isEmpty() || chunk.isEmpty()) return false
                    val tempFile = videoExportSessions[id] ?: return false
                    return try {
                        val b64 = if (chunk.contains(",")) chunk.substringAfter(",") else chunk
                        val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                        java.io.FileOutputStream(tempFile, true).use { it.write(bytes) }
                        true
                    } catch (_: Exception) {
                        false
                    }
                }

                @JavascriptInterface
                fun finishVideoExport(sessionId: String?, fileName: String?, mimeType: String?): String {
                    val id = sessionId?.trim().orEmpty()
                    val tempFile = videoExportSessions.remove(id)
                        ?: return org.json.JSONObject().apply {
                            put("ok", false)
                            put("error", "Export session not found")
                        }.toString()
                    if (!tempFile.exists() || tempFile.length() == 0L) {
                        try { tempFile.delete() } catch (_: Exception) {}
                        return org.json.JSONObject().apply {
                            put("ok", false)
                            put("error", "Empty video file")
                        }.toString()
                    }
                    val isMp4 = (mimeType ?: "").contains("mp4", ignoreCase = true) ||
                        (fileName ?: "").endsWith(".mp4", ignoreCase = true) ||
                        tempFile.name.endsWith(".mp4", ignoreCase = true)
                    val safeMime = if (isMp4) "video/mp4" else "video/webm"
                    val ext = if (isMp4) "mp4" else "webm"
                    val cleanName = (fileName?.trim().orEmpty()
                        .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                        .ifEmpty { "OmniXCut_${System.currentTimeMillis()}.$ext" })
                        .let { if (it.endsWith(".mp4", true) || it.endsWith(".webm", true)) it else "$it.$ext" }

                    return try {
                        val displayPath = "Movies/OmniXVideos/$cleanName"
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val values = android.content.ContentValues().apply {
                                put(android.provider.MediaStore.Video.Media.DISPLAY_NAME, cleanName)
                                put(android.provider.MediaStore.Video.Media.MIME_TYPE, safeMime)
                                put(
                                    android.provider.MediaStore.Video.Media.RELATIVE_PATH,
                                    "${android.os.Environment.DIRECTORY_MOVIES}/OmniXVideos"
                                )
                                put(android.provider.MediaStore.Video.Media.DATE_ADDED, System.currentTimeMillis() / 1000L)
                                put(android.provider.MediaStore.Video.Media.DATE_MODIFIED, System.currentTimeMillis() / 1000L)
                                put(android.provider.MediaStore.Video.Media.IS_PENDING, 1)
                            }
                            val resolver = applicationContext.contentResolver
                            val uri = resolver.insert(
                                android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                                values
                            ) ?: throw IllegalStateException("MediaStore insert failed")
                            resolver.openOutputStream(uri)?.use { out ->
                                java.io.FileInputStream(tempFile).use { input ->
                                    input.copyTo(out, 64 * 1024)
                                }
                            } ?: throw IllegalStateException("Could not open MediaStore stream")
                            values.clear()
                            values.put(android.provider.MediaStore.Video.Media.IS_PENDING, 0)
                            resolver.update(uri, values, null, null)
                        } else {
                            @Suppress("DEPRECATION")
                            val dir = java.io.File(
                                android.os.Environment.getExternalStoragePublicDirectory(
                                    android.os.Environment.DIRECTORY_MOVIES
                                ),
                                "OmniXVideos"
                            )
                            if (!dir.exists()) dir.mkdirs()
                            val dest = java.io.File(dir, cleanName)
                            java.io.FileInputStream(tempFile).use { input ->
                                java.io.FileOutputStream(dest).use { out ->
                                    input.copyTo(out, 64 * 1024)
                                }
                            }
                            android.media.MediaScannerConnection.scanFile(
                                applicationContext,
                                arrayOf(dest.absolutePath),
                                arrayOf(safeMime),
                                null
                            )
                        }
                        try { tempFile.delete() } catch (_: Exception) {}
                        runOnUiThread {
                            Toast.makeText(
                                this@MainActivity,
                                "Video saved to Movies/OmniXVideos!",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                        org.json.JSONObject().apply {
                            put("ok", true)
                            put("path", displayPath)
                            put("name", cleanName)
                        }.toString()
                    } catch (e: Exception) {
                        try { tempFile.delete() } catch (_: Exception) {}
                        org.json.JSONObject().apply {
                            put("ok", false)
                            put("error", e.message ?: "Save failed")
                        }.toString()
                    }
                }

                @JavascriptInterface
                fun cancelVideoExport(sessionId: String?) {
                    val id = sessionId?.trim().orEmpty()
                    val tempFile = videoExportSessions.remove(id)
                    try { tempFile?.delete() } catch (_: Exception) {}
                }

                @JavascriptInterface
                fun getAlarmsJson(): String = AlarmReminderStore.getAlarmsJson(this@MainActivity)

                @JavascriptInterface
                fun saveAlarmJson(json: String?): Boolean {
                    val raw = json?.trim().orEmpty()
                    if (raw.isEmpty()) return false
                    return try {
                        val item = AlarmItem.fromJson(org.json.JSONObject(raw))
                        AlarmReminderStore.saveAlarm(this@MainActivity, item)
                        AlarmScheduler.scheduleAlarm(this@MainActivity, item)
                        true
                    } catch (_: Exception) {
                        false
                    }
                }

                @JavascriptInterface
                fun deleteAlarm(id: String?): Boolean {
                    val clean = id?.trim().orEmpty()
                    if (clean.isEmpty()) return false
                    AlarmScheduler.cancelAlarm(this@MainActivity, clean)
                    AlarmReminderStore.deleteAlarm(this@MainActivity, clean)
                    return true
                }

                @JavascriptInterface
                fun toggleAlarm(id: String?, enabled: Boolean): Boolean {
                    val clean = id?.trim().orEmpty()
                    val existing = AlarmReminderStore.getAlarm(this@MainActivity, clean) ?: return false
                    val updated = existing.copy(enabled = enabled)
                    AlarmReminderStore.saveAlarm(this@MainActivity, updated)
                    AlarmScheduler.scheduleAlarm(this@MainActivity, updated)
                    return true
                }

                @JavascriptInterface
                fun pickAlarmMusic(initialTab: String?) {
                    val tab = initialTab?.trim().orEmpty().ifEmpty { "yt" }
                    runOnUiThread {
                        AlarmMusicPickerHelper.openPicker(
                            activity = this@MainActivity,
                            initialTab = tab,
                            onPauseBackgroundAudio = {
                                if (::ytMusicController.isInitialized) {
                                    try { ytMusicController.stopPlayback() } catch (_: Exception) {}
                                }
                            },
                            onPicked = { jsonObj ->
                                val encoded = org.json.JSONObject.quote(jsonObj.toString())
                                exploreWebView?.evaluateJavascript(
                                    "(function(){if(window.__omnixOnAlarmMusicPicked)window.__omnixOnAlarmMusicPicked(JSON.parse($encoded));})()",
                                    null
                                )
                            }
                        )
                    }
                }

                @JavascriptInterface
                fun trimAlarmMusic(filePath: String?, title: String?, artist: String?, thumbUrl: String?, startMs: Int, lengthMs: Int) {
                    val path = filePath?.trim().orEmpty()
                    if (path.isEmpty()) return
                    runOnUiThread {
                        AlarmMusicPickerHelper.openTrimmerForExistingFile(
                            activity = this@MainActivity,
                            filePath = path,
                            title = title.orEmpty(),
                            artist = artist.orEmpty(),
                            thumbUrl = thumbUrl.orEmpty(),
                            initialStartMs = startMs,
                            initialLengthMs = lengthMs,
                            onPicked = { jsonObj ->
                                val encoded = org.json.JSONObject.quote(jsonObj.toString())
                                exploreWebView?.evaluateJavascript(
                                    "(function(){if(window.__omnixOnAlarmMusicPicked)window.__omnixOnAlarmMusicPicked(JSON.parse($encoded));})()",
                                    null
                                )
                            }
                        )
                    }
                }

                @JavascriptInterface
                fun previewAlarmSound(json: String?) {
                    val raw = json?.trim().orEmpty()
                    if (raw.isEmpty()) return
                    runOnUiThread {
                        try {
                            val obj = org.json.JSONObject(raw)
                            val toneType = obj.optString("toneType", "builtin")
                            val builtinTone = obj.optString("builtinTone", "sunrise")
                            val musicFilePath = obj.optString("musicFilePath", "")
                            val startMs = obj.optInt("musicStartMs", 0).coerceAtLeast(0)
                            val lenMs = obj.optInt("musicLengthMs", 30_000).coerceAtLeast(0)
                            val vol = obj.optInt("volume", 85).coerceIn(5, 100) / 100f
                            val file = if (toneType == "music" && musicFilePath.isNotBlank()) {
                                java.io.File(musicFilePath).takeIf { it.exists() && it.length() > 1024L }
                            } else null
                            val src = file ?: ToneSynth.getOrCreateAlarmTone(this@MainActivity, builtinTone)
                            playAlarmPreviewFile(src, if (file != null) startMs else 0, if (file != null && lenMs > 0) lenMs.coerceAtMost(12_000) else 6_000, vol)
                        } catch (_: Exception) {}
                    }
                }

                @JavascriptInterface
                fun stopAlarmPreview() {
                    runOnUiThread { stopAlarmPreviewPlayback() }
                }

                @JavascriptInterface
                fun getRemindersJson(): String = AlarmReminderStore.getRemindersJson(this@MainActivity)

                @JavascriptInterface
                fun saveReminderJson(json: String?): Boolean {
                    val raw = json?.trim().orEmpty()
                    if (raw.isEmpty()) return false
                    return try {
                        val item = ReminderItem.fromJson(org.json.JSONObject(raw))
                        AlarmReminderStore.saveReminder(this@MainActivity, item)
                        AlarmScheduler.scheduleReminder(this@MainActivity, item)
                        true
                    } catch (_: Exception) {
                        false
                    }
                }

                @JavascriptInterface
                fun deleteReminder(id: String?): Boolean {
                    val clean = id?.trim().orEmpty()
                    if (clean.isEmpty()) return false
                    AlarmScheduler.cancelReminder(this@MainActivity, clean)
                    AlarmReminderStore.deleteReminder(this@MainActivity, clean)
                    return true
                }

                @JavascriptInterface
                fun toggleReminder(id: String?, enabled: Boolean): Boolean {
                    val clean = id?.trim().orEmpty()
                    val existing = AlarmReminderStore.getReminder(this@MainActivity, clean) ?: return false
                    val updated = existing.copy(enabled = enabled)
                    AlarmReminderStore.saveReminder(this@MainActivity, updated)
                    AlarmScheduler.scheduleReminder(this@MainActivity, updated)
                    return true
                }

                @JavascriptInterface
                fun previewReminder(json: String?) {
                    val raw = json?.trim().orEmpty()
                    if (raw.isEmpty()) return
                    runOnUiThread {
                        try {
                            val obj = org.json.JSONObject(raw)
                            val style = obj.optString("chimeStyle", "soft")
                            val note = obj.optString("note", "").ifBlank { "Aapka reminder hai" }
                            val lang = obj.optString("speakLang", "hi-IN").ifBlank { "hi-IN" }
                            val vol = obj.optInt("volume", 85).coerceIn(5, 100) / 100f
                            val chimeFile = ToneSynth.getOrCreateReminderChime(this@MainActivity, style)
                            stopAlarmPreviewPlayback()
                            var spoken = false
                            fun doSpeak() {
                                if (spoken) return
                                spoken = true
                                speakKidsText(note, lang)
                            }
                            alarmPreviewPlayer = android.media.MediaPlayer().apply {
                                setAudioAttributes(
                                    android.media.AudioAttributes.Builder()
                                        .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                        .build()
                                )
                                setVolume(vol, vol)
                                setDataSource(chimeFile.absolutePath)
                                setOnCompletionListener {
                                    stopAlarmPreviewPlayback()
                                    doSpeak()
                                }
                                setOnErrorListener { _, _, _ ->
                                    stopAlarmPreviewPlayback()
                                    doSpeak()
                                    true
                                }
                                prepare()
                                start()
                            }
                            val stopR = Runnable {
                                stopAlarmPreviewPlayback()
                                doSpeak()
                            }
                            alarmPreviewStopRunnable = stopR
                            alarmPreviewHandler.postDelayed(stopR, 5400L)
                        } catch (_: Exception) {}
                    }
                }

                @JavascriptInterface
                fun stopReminderPreview() {
                    runOnUiThread {
                        stopAlarmPreviewPlayback()
                        try { kidsTts?.stop() } catch (_: Exception) {}
                    }
                }

                @JavascriptInterface
                fun testFireAlarmNow(id: String?) {
                    val clean = id?.trim().orEmpty()
                    if (clean.isEmpty()) return
                    runOnUiThread {
                        val svc = Intent(this@MainActivity, AlarmRingService::class.java).apply {
                            action = AlarmScheduler.ACTION_ALARM_FIRE
                            putExtra(AlarmScheduler.EXTRA_ID, clean)
                            putExtra(AlarmScheduler.EXTRA_TEST_ONLY, true)
                        }
                        try { androidx.core.content.ContextCompat.startForegroundService(this@MainActivity, svc) } catch (_: Exception) {}
                    }
                }

                @JavascriptInterface
                fun testFireReminderNow(id: String?) {
                    val clean = id?.trim().orEmpty()
                    if (clean.isEmpty()) return
                    runOnUiThread {
                        val svc = Intent(this@MainActivity, AlarmRingService::class.java).apply {
                            action = AlarmScheduler.ACTION_REMINDER_FIRE
                            putExtra(AlarmScheduler.EXTRA_ID, clean)
                            putExtra(AlarmScheduler.EXTRA_TEST_ONLY, true)
                        }
                        try { androidx.core.content.ContextCompat.startForegroundService(this@MainActivity, svc) } catch (_: Exception) {}
                    }
                }

                @JavascriptInterface
                fun getAlarmPermissionStatus(): String {
                    val exact = AlarmScheduler.canScheduleExact(this@MainActivity)
                    val notif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        androidx.core.content.ContextCompat.checkSelfPermission(
                            this@MainActivity, Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                    } else true
                    val pm = getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
                    val batt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        pm.isIgnoringBatteryOptimizations(packageName)
                    } else true
                    return org.json.JSONObject().apply {
                        put("exactAlarm", exact)
                        put("notifications", notif)
                        put("batteryUnrestricted", batt)
                    }.toString()
                }

                @JavascriptInterface
                fun requestAlarmPermissions() {
                    runOnUiThread {
                        try {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                androidx.core.content.ContextCompat.checkSelfPermission(
                                    this@MainActivity, Manifest.permission.POST_NOTIFICATIONS
                                ) != PackageManager.PERMISSION_GRANTED
                            ) {
                                androidx.core.app.ActivityCompat.requestPermissions(
                                    this@MainActivity,
                                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                                    REQUEST_NOTIFICATIONS
                                )
                                return@runOnUiThread
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !AlarmScheduler.canScheduleExact(this@MainActivity)) {
                                val intent = Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                    data = Uri.parse("package:$packageName")
                                }
                                startActivity(intent)
                                return@runOnUiThread
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                val pm = getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
                                if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                                    val intent = Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                        data = Uri.parse("package:$packageName")
                                    }
                                    startActivity(intent)
                                    return@runOnUiThread
                                }
                            }
                            Toast.makeText(this@MainActivity, "All alarm permissions are already ON!", Toast.LENGTH_SHORT).show()
                        } catch (_: Exception) {}
                    }
                }

                @JavascriptInterface
                fun close() {
                    runOnUiThread { closeExploreHub() }
                }
            }, "OmniXNative")

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val reqUrl = request?.url?.toString().orEmpty()
                    if (reqUrl.startsWith("file:///android_asset/")) return false
                    if (reqUrl.startsWith("http://") || reqUrl.startsWith("https://")) {
                        runOnUiThread {
                            closeExploreHub()
                            navigateActiveTab(reqUrl)
                        }
                        return true
                    }
                    return false
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    explorePageReady = true
                    val pending = pendingExploreLaunchId
                    pendingExploreLaunchId = null
                    if (!pending.isNullOrBlank()) {
                        view?.evaluateJavascript(
                            "(function(){if(window.__omnixLaunchById) window.__omnixLaunchById('$pending', true);})()",
                            null
                        )
                    } else if (!exploreDirectLaunch) {
                        view?.evaluateJavascript(
                            "(function(){if(window.__omnixShowHub) window.__omnixShowHub();})()",
                            null
                        )
                    }
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onGeolocationPermissionsShowPrompt(
                    origin: String?,
                    callback: GeolocationPermissions.Callback?
                ) {
                    if (callback == null || origin == null) return
                    val hasFine = ContextCompat.checkSelfPermission(
                        this@MainActivity, Manifest.permission.ACCESS_FINE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
                    val hasCoarse = ContextCompat.checkSelfPermission(
                        this@MainActivity, Manifest.permission.ACCESS_COARSE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasFine || hasCoarse) {
                        callback.invoke(origin, true, false)
                    } else {
                        pendingGeoOrigin = origin
                        pendingGeoCallback = callback
                        ActivityCompat.requestPermissions(
                            this@MainActivity,
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            ),
                            REQUEST_LOCATION
                        )
                    }
                }

                override fun onPermissionRequest(request: PermissionRequest?) {
                    if (request == null) return
                    runOnUiThread {
                        val needsAudio = request.resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
                        val needsVideo = request.resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)
                        val missing = mutableListOf<String>()
                        if (needsAudio && ContextCompat.checkSelfPermission(
                                this@MainActivity, Manifest.permission.RECORD_AUDIO
                            ) != PackageManager.PERMISSION_GRANTED
                        ) missing.add(Manifest.permission.RECORD_AUDIO)
                        if (needsVideo && ContextCompat.checkSelfPermission(
                                this@MainActivity, Manifest.permission.CAMERA
                            ) != PackageManager.PERMISSION_GRANTED
                        ) missing.add(Manifest.permission.CAMERA)
                        if (missing.isEmpty()) {
                            request.grant(request.resources)
                        } else {
                            pendingWebPermissionRequest = request
                            webMediaPermissionLauncher.launch(missing.toTypedArray())
                        }
                    }
                }

                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    return handleWebFileChooser(filePathCallback, fileChooserParams)
                }
            }

            val startUrl = if (!pendingExploreLaunchId.isNullOrBlank()) {
                "file:///android_asset/nexora_hub.html?launch=${pendingExploreLaunchId}&direct=1"
            } else {
                "file:///android_asset/nexora_hub.html"
            }
            loadUrl(startUrl)
        }

        overlay.addView(
            wv,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        rootShellFrame.addView(overlay)
        exploreOverlay = overlay
        exploreWebView = wv
        return overlay
    }

    private fun openExploreHub(launchAppId: String? = null) {
        val safeId = launchAppId?.replace(Regex("[^a-zA-Z0-9_-]"), "")?.takeIf { it.isNotBlank() }
        val isFirstCreate = (exploreOverlay == null)
        exploreDirectLaunch = (safeId != null)
        if (isFirstCreate) {
            pendingExploreLaunchId = safeId
        }
        val overlay = ensureExploreOverlay()
        isExploreOpen = true
        urlInput.clearFocus()
        homeScreen.visibility = View.GONE
        bottomDockOuter.visibility = View.GONE
        btnPageMenu.visibility = View.GONE
        pageProgress.visibility = View.GONE
        webViewContainer.visibility = View.INVISIBLE
        overlay.alpha = 0f
        overlay.visibility = View.VISIBLE
        overlay.bringToFront()
        overlay.animate().alpha(1f).setDuration(140).start()
        exploreWebView?.onResume()
        if (safeId != null) {
            if (!isFirstCreate) {
                if (explorePageReady) {
                    exploreWebView?.evaluateJavascript(
                        "(function(){if(window.__omnixLaunchById) window.__omnixLaunchById('$safeId', true);})()",
                        null
                    )
                } else {
                    pendingExploreLaunchId = safeId
                }
            }
        } else if (!isFirstCreate) {
            pendingExploreLaunchId = null
            if (explorePageReady) {
                exploreWebView?.evaluateJavascript(
                    "(function(){if(window.__omnixShowHub) window.__omnixShowHub();})()",
                    null
                )
            }
        }
        syncUi()
    }

    private fun handleExploreBack() {
        val wv = exploreWebView
        if (wv == null || exploreDirectLaunch) {
            closeExploreHub()
            return
        }
        wv.evaluateJavascript(
            "(function(){var s=document.getElementById('appScreen');if(s&&!s.classList.contains('hidden')){var b=document.getElementById('btnBackHub');if(b){b.click();return 'back';}}return 'exit';})()"
        ) { result ->
            runOnUiThread {
                if (result?.contains("back") != true) {
                    closeExploreHub()
                }
            }
        }
    }

    private fun playAlarmPreviewFile(file: java.io.File, startMs: Int, durationMs: Int, volume: Float) {
        stopAlarmPreviewPlayback()
        try {
            val mp = android.media.MediaPlayer().apply {
                setAudioAttributes(
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setVolume(volume.coerceIn(0.05f, 1f), volume.coerceIn(0.05f, 1f))
                setDataSource(file.absolutePath)
                isLooping = false
                prepare()
                val safeStart = startMs.coerceIn(0, (duration - 1000).coerceAtLeast(0))
                if (safeStart > 0) seekTo(safeStart)
                start()
            }
            alarmPreviewPlayer = mp
            val stopR = Runnable { stopAlarmPreviewPlayback() }
            alarmPreviewStopRunnable = stopR
            alarmPreviewHandler.postDelayed(stopR, durationMs.coerceIn(2000, 15_000).toLong())
        } catch (_: Exception) {
            stopAlarmPreviewPlayback()
        }
    }

    private fun stopAlarmPreviewPlayback() {
        alarmPreviewStopRunnable?.let { alarmPreviewHandler.removeCallbacks(it) }
        alarmPreviewStopRunnable = null
        try { alarmPreviewPlayer?.stop() } catch (_: Exception) {}
        try { alarmPreviewPlayer?.release() } catch (_: Exception) {}
        alarmPreviewPlayer = null
    }

    private fun applyYouTubeFocusMode(view: WebView?, force: Boolean = false) {
        if (view == null) return
        val shouldHide = FocusStore.isYtShortsHiddenNow(this)
        if (!force && !shouldHide && !lastYtFocusApplied) return
        lastYtFocusApplied = shouldHide
        val js = if (shouldHide) {
            FocusStore.YT_FOCUS_CSS_JS
        } else {
            FocusStore.YT_FOCUS_REMOVE_JS
        }
        try { view.evaluateJavascript(js, null) } catch (_: Exception) {}
    }

    private fun checkAndShowFocusShieldIfBlocked(url: String?) {
        val blocked = FocusStore.getBlockedAppInfo(this, url) ?: return
        runOnUiThread {
            if (isExploreOpen) return@runOnUiThread
            FocusShieldUi.show(
                activity = this,
                blockedAppName = blocked.second,
                onBackToStudy = {
                    val active = tabManager.activeTab
                    if (active != null) active.showingHome = true
                    syncUi()
                    openExploreHub("focus")
                },
                onEmergencyExit = {
                    // Focus session cleared inside FocusShieldUi
                    syncUi()
                }
            )
        }
    }

    private fun openOrResumeHubWebApp(rawUrl: String) {
        val target = resolveInputToUrl(rawUrl)
        val existingIdx = tabManager.tabs.indexOfLast {
            !it.isIncognito && FocusStore.isSameHubApp(it.url.ifBlank { it.pendingUrl }, target)
        }
        if (existingIdx >= 0) {
            tabManager.switchTo(existingIdx)
            tabManager.tabs[existingIdx].showingHome = false
            persistOpenTabs()
            urlInput.clearFocus()
            syncUi()
            return
        }
        // Dedicated persistent tab per web app so cookies/logins & scroll position survive forever
        val appId = FocusStore.findHubAppId(target)
        val title = appId?.let { FocusStore.WEB_APP_LABELS[it] } ?: FaviconLoader.hostOf(target)
        val newTab = tabManager.createTab(
            initialUrl = target,
            isIncognito = false,
            switchToTab = true
        )
        newTab.title = title
        newTab.showingHome = false
        persistOpenTabs()
        urlInput.clearFocus()
        syncUi()
    }

    private fun closeExploreHub() {
        if (!isExploreOpen) return
        stopAlarmPreviewPlayback()
        try { kidsTts?.stop() } catch (_: Exception) {}
        val overlay = exploreOverlay ?: run {
            isExploreOpen = false
            syncUi()
            return
        }
        exploreWebView?.evaluateJavascript(
            "(function(){var s=document.getElementById('appScreen');if(s&&!s.classList.contains('hidden')){var b=document.getElementById('btnBackHub');if(b)b.click();}})()",
            null
        )
        overlay.animate().alpha(0f).setDuration(120).withEndAction {
            overlay.visibility = View.GONE
            exploreWebView?.onPause()
            isExploreOpen = false
            renderQuickSites()
            syncUi()
        }.start()
    }

    private fun destroyExploreWebView() {
        try {
            val origin = pendingGeoOrigin
            if (origin != null) {
                pendingGeoCallback?.invoke(origin, false, false)
            }
        } catch (_: Exception) {}
        pendingGeoCallback = null
        pendingGeoOrigin = null
        exploreWebView?.let { wv ->
            try {
                (wv.parent as? ViewGroup)?.removeView(wv)
                wv.stopLoading()
                wv.destroy()
            } catch (_: Exception) {}
        }
        exploreWebView = null
        exploreOverlay = null
    }

    private fun closeAppsHubOverlay() {
        if (!isAppsHubOpen) return
        appsHubOverlay.animate().alpha(0f).setDuration(130).withEndAction {
            appsHubOverlay.visibility = View.GONE
            isAppsHubOpen = false
            syncUi()
        }.start()
    }

    private fun renderAppsHubItems() {
        if (!::appsHubItemsContainer.isInitialized) return
        appsHubItemsContainer.removeAllViews()

        val allSites = store.getQuickSites()
        val allGroups = store.getAccountGroups()

        TurboAppCatalog.allApps.forEach { app ->
            val accent = parseGroupColor(app.accentHex)
            val addedGroups = allSites
                .filter { it.url.equals(app.appUri, ignoreCase = true) }
                .mapNotNull { s -> allGroups.find { it.id == s.groupId }?.name }
                .distinct()

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(15), dp(16), dp(15))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(20).toFloat()
                    setColor(uiCardFill(strong = true))
                    setStroke(dp(1), uiCardStroke())
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(12) }
            }

            val topRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val iconBox = ImageView(this).apply {
                setImageResource(app.iconRes)
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = LinearLayout.LayoutParams(dp(52), dp(52)).apply { marginEnd = dp(14) }
            }

            val infoCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val titleRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            titleRow.addView(TextView(this).apply {
                text = app.name
                textSize = 16.5f
                setTextColor(uiTextPrimary())
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
            titleRow.addView(TextView(this).apply {
                text = app.badgeText
                textSize = 9.5f
                setTextColor(Color.WHITE)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setPadding(dp(7), dp(2), dp(7), dp(2))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(999).toFloat()
                    setColor(withAlpha(accent, 190))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dp(8) }
            })

            infoCol.addView(titleRow)
            infoCol.addView(TextView(this).apply {
                text = app.subtitle
                textSize = 12f
                setTextColor(uiTextSecondary())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(3) }
            })
            if (addedGroups.isNotEmpty()) {
                infoCol.addView(TextView(this).apply {
                    text = "Added in: ${addedGroups.joinToString(", ")}"
                    textSize = 11f
                    setTextColor(Color.parseColor(if (isLightUi()) "#059669" else "#34D399"))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(4) }
                })
            }

            topRow.addView(iconBox)
            topRow.addView(infoCol)
            card.addView(topRow)

            // Action Buttons Row: + Add to Account | Open
            val btnRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(14) }
            }

            val addToAcctBtn = TextView(this).apply {
                text = "+ Add to Account"
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(uiTextPrimary())
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(12).toFloat()
                    setColor(if (isLightUi()) Color.parseColor("#180F172A") else Color.parseColor("#38FFFFFF"))
                    setStroke(dp(1), if (isLightUi()) Color.parseColor("#280F172A") else Color.parseColor("#4DFFFFFF"))
                }
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(8)
                }
                setOnClickListener { showAddBuiltInAppToAccountDialog(app) }
            }

            val openBtn = TextView(this).apply {
                text = "Open App"
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setPadding(dp(14), dp(10), dp(14), dp(10))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(12).toFloat()
                    setColor(accent)
                }
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    closeAppsHubOverlay()
                    openBuiltInApp(app.appUri)
                }
            }

            btnRow.addView(addToAcctBtn)
            btnRow.addView(openBtn)
            card.addView(btnRow)
            appsHubItemsContainer.addView(card)
        }

        // Extensibility hint for future built-in apps
        appsHubItemsContainer.addView(TextView(this).apply {
            text = "More built-in ad-free apps coming soon"
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(uiTextMuted())
            setPadding(0, dp(14), 0, dp(8))
        })
    }

    private fun showAddBuiltInAppToAccountDialog(app: TurboBuiltInApp) {
        val groups = store.getAccountGroups()
        if (groups.isEmpty()) {
            Toast.makeText(this, "Create an Account row first from Settings", Toast.LENGTH_SHORT).show()
            return
        }
        val names = groups.map { it.name }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Add ${app.name} to Account")
            .setItems(names) { _, which ->
                val targetGroup = groups[which]
                val sites = store.getQuickSites()
                val alreadyExists = sites.any {
                    it.groupId == targetGroup.id && it.url.equals(app.appUri, ignoreCase = true)
                }
                if (alreadyExists) {
                    Toast.makeText(this, "${app.shortName} is already in ${targetGroup.name}", Toast.LENGTH_SHORT).show()
                    return@setItems
                }
                sites.add(
                    QuickSite(
                        id = "site-app-${app.id}-${targetGroup.id}-${System.currentTimeMillis()}",
                        name = app.shortName,
                        url = app.appUri,
                        profileId = targetGroup.profileId,
                        profileLabel = if (targetGroup.isOther) "" else targetGroup.name,
                        groupId = targetGroup.id
                    )
                )
                store.saveQuickSites(sites)
                renderQuickSites()
                renderAppsHubItems()
                Toast.makeText(this, "${app.shortName} added to ${targetGroup.name}", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun renderSettingsOverlayItems() {
        if (!::settingsItemsContainer.isInitialized) return
        settingsItemsContainer.removeAllViews()

        val accent = ContextCompat.getColor(this, R.color.tb_accent)
        val adStatus = if (store.adBlockEnabled) "ON · ${AdBlockEngine.blockedCount}" else "OFF"
        val popupStatus = if (store.popupBlockEnabled) "ON" else "OFF"
        val bgStatus = if (store.backgroundPlayEnabled) "ON" else "OFF"
        val desktopStatus = if (store.desktopMode) "ON" else "OFF"
        val lockStatus = if (store.appLockEnabled && store.hasAppLockPattern()) "ON" else "OFF"
        val lockedAppsCount = store.getLockedPackages().size
        val extLockStatus = when {
            store.externalAppLockEnabled && lockedAppsCount > 0 -> "$lockedAppsCount ON"
            lockedAppsCount > 0 -> "$lockedAppsCount paused"
            else -> "OFF"
        }

        val templateStatus = when (store.homeTemplate) {
            BrowserStore.TEMPLATE_CLEAN_GRID -> "Clean Grid"
            BrowserStore.TEMPLATE_ACCOUNTS -> "Accounts"
            else -> "Simple"
        }
        val themeStatus = if (store.darkMode) "Dark" else "Light"
        val cricketStatus = if (store.showLiveCricket) "ON" else "OFF"

        val items = listOf(
            Triple("Live Cricket Scores", "Show horizontal live match cards below apps on Home", cricketStatus) to {
                store.showLiveCricket = !store.showLiveCricket
                renderQuickSites()
                renderSettingsOverlayItems()
                Toast.makeText(
                    this,
                    if (store.showLiveCricket) "Live Cricket enabled on Home" else "Live Cricket hidden",
                    Toast.LENGTH_SHORT
                ).show()
            },
            Triple("Home Template", "Simple (no accounts) or Multi-Account groups", templateStatus) to {
                showHomeTemplatePickerDialog()
            },
            Triple("Theme Mode", "Switch between Dark and Light appearance", themeStatus) to {
                store.darkMode = !store.darkMode
                styleDockAndRecentsChrome()
                applyWallpaperUi()
                renderQuickSites()
                renderSettingsOverlayItems()
                syncUi()
                Toast.makeText(this, "${if (store.darkMode) "Dark" else "Light"} mode enabled", Toast.LENGTH_SHORT).show()
            },
            Triple("Background Wallpaper", "10 built-in HD themes or gallery photo", currentWallpaperLabel()) to {
                showWallpaperPickerDialog()
            },
            Triple("Manage Spaces & Apps", "Edit, rename, reorder & delete account rows", "") to {
                closeSettingsOverlay()
                showManageHomeDialog()
            },
            Triple("New Tab", "Open a fresh browser tab", "") to {
                closeSettingsOverlay()
                tabManager.createTab(initialUrl = "", isIncognito = false, switchToTab = true, initialDesktopMode = store.desktopMode)
                persistOpenTabs()
                syncUi()
            },
            Triple("New Separate Account Tab", "Isolated login & cookie container", "Multi") to {
                closeSettingsOverlay()
                val acctNum = store.nextAccountNumber()
                val label = "A$acctNum"
                val profileId = "acct_${System.currentTimeMillis()}"
                tabManager.createTab(
                    initialUrl = "",
                    isIncognito = false,
                    switchToTab = true,
                    profileId = profileId,
                    profileLabel = label,
                    initialDesktopMode = store.desktopMode
                )
                persistOpenTabs()
                syncUi()
                if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                    Toast.makeText(this, "Separate account tab ($label) ready", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Update Android System WebView to enable separate logins", Toast.LENGTH_LONG).show()
                }
            },
            Triple("New Private Tab", "Not saved in history or after closing", "Private") to {
                closeSettingsOverlay()
                tabManager.createTab(isIncognito = true, switchToTab = true, initialDesktopMode = store.desktopMode)
                syncUi()
            },
            Triple("Bookmarks", "${store.getBookmarks().size} saved websites", "") to {
                closeSettingsOverlay()
                showEntriesDialog("Bookmarks", store.getBookmarks(), isHistory = false)
            },
            Triple("History", "${store.getHistory().size} recent pages", "") to {
                closeSettingsOverlay()
                showEntriesDialog("History", store.getHistory(), isHistory = true)
            },
            Triple("Ad & Tracker Shield", "Enhanced YouTube + web ad blocking", adStatus) to {
                store.adBlockEnabled = !store.adBlockEnabled
                renderSettingsOverlayItems()
                Toast.makeText(this, "Ad Shield ${if (store.adBlockEnabled) "ON" else "OFF"} — reload page to apply", Toast.LENGTH_SHORT).show()
            },
            Triple("Pop-up Blocker", "Stop unwanted redirects & pop-up windows", popupStatus) to {
                store.popupBlockEnabled = !store.popupBlockEnabled
                renderSettingsOverlayItems()
                Toast.makeText(this, "Pop-up Blocker ${if (store.popupBlockEnabled) "ON" else "OFF"}", Toast.LENGTH_SHORT).show()
            },
            Triple("Background Play", "Keep videos & chats alive in background", bgStatus) to {
                store.backgroundPlayEnabled = !store.backgroundPlayEnabled
                if (store.backgroundPlayEnabled) requestNotificationPermissionIfNeeded() else stopBackgroundService()
                renderSettingsOverlayItems()
                Toast.makeText(this, "Background Play ${if (store.backgroundPlayEnabled) "ON" else "OFF"}", Toast.LENGTH_SHORT).show()
            },
            Triple("Default Desktop Mode", "Open new tabs in full desktop layout", desktopStatus) to {
                store.desktopMode = !store.desktopMode
                renderSettingsOverlayItems()
                Toast.makeText(this, "Default Desktop Mode ${if (store.desktopMode) "ON" else "OFF"}", Toast.LENGTH_SHORT).show()
            },
            Triple("App Lock (Pattern)", "Protect Nexora with 3×3 pattern", lockStatus) to {
                closeSettingsOverlay()
                handleAppLockMenuAction()
            },
            Triple("Lock Other Apps", "Smart lock timer for WhatsApp, Insta & more", extLockStatus) to {
                closeSettingsOverlay()
                openExternalAppLockManager()
            },
            Triple("Add Website Shortcut", "Pin any website to an Account row", "+") to {
                closeSettingsOverlay()
                showAddSiteDialog()
            }
        )

        items.forEach { (meta, onClick) ->
            val (title, subtitle, badge) = meta
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(14), dp(14), dp(14))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(16).toFloat()
                    setColor(uiCardFill())
                    setStroke(dp(1), uiCardStroke())
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(9) }
                isClickable = true
                isFocusable = true
                setOnClickListener { onClick() }
            }

            val textStack = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            textStack.addView(TextView(this).apply {
                text = title
                textSize = 14.5f
                setTextColor(uiTextPrimary())
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
            textStack.addView(TextView(this).apply {
                text = subtitle
                textSize = 11.5f
                setTextColor(uiTextSecondary())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(2) }
            })
            card.addView(textStack)

            if (badge.isNotBlank()) {
                val isOn = badge.startsWith("ON")
                val badgeColor = when {
                    badge == "Private" -> Color.parseColor(if (isLightUi()) "#7C3AED" else "#A78BFA")
                    badge == "OFF" -> uiTextMuted()
                    badge == "Light" -> Color.parseColor("#D97706")
                    isOn -> Color.parseColor(if (isLightUi()) "#059669" else "#34D399")
                    else -> accent
                }
                card.addView(TextView(this).apply {
                    text = badge
                    textSize = 11.5f
                    setTextColor(badgeColor)
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    setPadding(dp(10), dp(4), dp(10), dp(4))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(999).toFloat()
                        setColor(withAlpha(badgeColor, 34))
                        setStroke(dp(1), withAlpha(badgeColor, 110))
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { marginStart = dp(10) }
                })
            }

            settingsItemsContainer.addView(card)
        }
    }

    private fun showHomeTemplatePickerDialog() {
        val options = arrayOf(
            "Simple Home (Default)\nCard grid: Built-in apps + YouTube + Google",
            "Clean Grid (Minimal)\nFloating apps directly on wallpaper (no card)",
            "Accounts / Groups\nSeparate Account 1/2/3/Other login folders"
        )
        val checkedIdx = when (store.homeTemplate) {
            BrowserStore.TEMPLATE_CLEAN_GRID -> 1
            BrowserStore.TEMPLATE_ACCOUNTS -> 2
            else -> 0
        }
        AlertDialog.Builder(this)
            .setTitle("Home Screen Template")
            .setSingleChoiceItems(options, checkedIdx) { dialog, which ->
                val newTemplate = when (which) {
                    1 -> BrowserStore.TEMPLATE_CLEAN_GRID
                    2 -> BrowserStore.TEMPLATE_ACCOUNTS
                    else -> BrowserStore.TEMPLATE_SIMPLE
                }
                store.homeTemplate = newTemplate
                if (newTemplate != BrowserStore.TEMPLATE_ACCOUNTS) {
                    homeEditMode = false
                }
                renderQuickSites()
                renderSettingsOverlayItems()
                syncUi()
                dialog.dismiss()
                val label = when (which) {
                    1 -> "Clean Grid"
                    2 -> "Accounts"
                    else -> "Simple Home"
                }
                Toast.makeText(this, "$label template activated", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun currentWallpaperLabel(): String = when (store.wallpaperId) {
        BrowserStore.WALLPAPER_SUNSET -> "Sunset Lake"
        BrowserStore.WALLPAPER_AURORA -> "Aurora Peaks"
        BrowserStore.WALLPAPER_COSMIC -> "Cosmic Nebula"
        BrowserStore.WALLPAPER_NEON -> "Neon Rain"
        BrowserStore.WALLPAPER_SAKURA -> "Sakura Moon"
        BrowserStore.WALLPAPER_ALPINE -> "Alpine Emerald"
        BrowserStore.WALLPAPER_DESERT -> "Golden Desert"
        BrowserStore.WALLPAPER_OCEAN -> "Biolum Ocean"
        BrowserStore.WALLPAPER_CYBER -> "Cyber Tokyo"
        BrowserStore.WALLPAPER_ABSTRACT -> "Silk Abstract"
        BrowserStore.WALLPAPER_CUSTOM -> if (store.customWallpaperPath.isNotBlank() && File(store.customWallpaperPath).exists()) "Custom Photo" else if (isLightUi()) "Default Light" else "Default Dark"
        else -> if (isLightUi()) "Default Light" else "Default Dark"
    }

    private fun applyWallpaperUi() {
        val wpId = store.wallpaperId
        var loaded = false
        val presetRes = when (wpId) {
            BrowserStore.WALLPAPER_SUNSET -> R.drawable.wp_sunset_lake
            BrowserStore.WALLPAPER_AURORA -> R.drawable.wp_aurora_peaks
            BrowserStore.WALLPAPER_COSMIC -> R.drawable.wp_cosmic_nebula
            BrowserStore.WALLPAPER_NEON -> R.drawable.wp_neon_rain
            BrowserStore.WALLPAPER_SAKURA -> R.drawable.wp_sakura_moon
            BrowserStore.WALLPAPER_ALPINE -> R.drawable.wp_alpine_emerald
            BrowserStore.WALLPAPER_DESERT -> R.drawable.wp_golden_desert
            BrowserStore.WALLPAPER_OCEAN -> R.drawable.wp_ocean_biolum
            BrowserStore.WALLPAPER_CYBER -> R.drawable.wp_cyber_tokyo
            BrowserStore.WALLPAPER_ABSTRACT -> R.drawable.wp_minimal_abstract
            else -> 0
        }
        if (presetRes != 0) {
            appWallpaperBg.setImageResource(presetRes)
            loaded = true
        } else if (wpId == BrowserStore.WALLPAPER_CUSTOM) {
            val path = store.customWallpaperPath
            val file = if (path.isNotBlank()) File(path) else null
            if (file != null && file.exists()) {
                try {
                    val bmp = BitmapFactory.decodeFile(file.absolutePath)
                    if (bmp != null) {
                        appWallpaperBg.setImageBitmap(bmp)
                        loaded = true
                    }
                } catch (_: Exception) {
                    loaded = false
                }
            }
        }
        hasActiveWallpaper = loaded
        if (!loaded) {
            appWallpaperBg.setImageDrawable(null)
            appWallpaperBg.visibility = View.GONE
            appWallpaperScrim.visibility = View.GONE
        }
        applySystemThemeChrome()
        recentsDoneBtn.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(24).toFloat()
            setColor(if (loaded) Color.parseColor("#701E293B") else Color.parseColor("#1E293B"))
            setStroke(dp(1), Color.parseColor("#33FFFFFF"))
        }
        if (::settingsOverlay.isInitialized) {
            settingsOverlay.setBackgroundColor(uiOverlayBgColor())
        }
        if (::appsHubOverlay.isInitialized) {
            appsHubOverlay.setBackgroundColor(uiOverlayBgColor())
        }
        if (::ytMusicController.isInitialized) {
            ytMusicController.refreshTheme()
        }
        if (::turboSaverController.isInitialized) {
            turboSaverController.refreshTheme()
        }
        if (::examStudioController.isInitialized) {
            examStudioController.refreshTheme()
        }
        if (::instaStoryController.isInitialized) {
            instaStoryController.refreshTheme()
        }
        if (isSettingsOpen) {
            renderSettingsOverlayItems()
        }
        if (isAppsHubOpen) {
            renderAppsHubItems()
        }
    }

    private fun saveAndApplyCustomWallpaper(uri: Uri) {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                Toast.makeText(this, "Could not read selected photo", Toast.LENGTH_SHORT).show()
                return
            }
            var sampleSize = 1
            val maxDim = 1440
            while ((bounds.outWidth / sampleSize) > maxDim || (bounds.outHeight / sampleSize) > maxDim) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
            if (decoded == null) {
                Toast.makeText(this, "Could not load selected photo", Toast.LENGTH_SHORT).show()
                return
            }
            val outFile = File(filesDir, "custom_wallpaper.jpg")
            FileOutputStream(outFile).use { fos ->
                decoded.compress(Bitmap.CompressFormat.JPEG, 88, fos)
            }
            decoded.recycle()
            store.customWallpaperPath = outFile.absolutePath
            store.wallpaperId = BrowserStore.WALLPAPER_CUSTOM
            applyWallpaperUi()
            renderQuickSites()
            syncUi()
            Toast.makeText(this, "Custom wallpaper applied", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(this, "Failed to set wallpaper", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showWallpaperPickerDialog() {
        val current = store.wallpaperId
        val accentColor = ContextCompat.getColor(this, R.color.tb_accent)
        val presets = listOf(
            Triple(BrowserStore.WALLPAPER_SUNSET, "Sunset Lake", R.drawable.wp_sunset_lake),
            Triple(BrowserStore.WALLPAPER_AURORA, "Aurora Peaks", R.drawable.wp_aurora_peaks),
            Triple(BrowserStore.WALLPAPER_COSMIC, "Cosmic Nebula", R.drawable.wp_cosmic_nebula),
            Triple(BrowserStore.WALLPAPER_NEON, "Neon Rain", R.drawable.wp_neon_rain),
            Triple(BrowserStore.WALLPAPER_SAKURA, "Sakura Moon", R.drawable.wp_sakura_moon),
            Triple(BrowserStore.WALLPAPER_ALPINE, "Alpine Emerald", R.drawable.wp_alpine_emerald),
            Triple(BrowserStore.WALLPAPER_DESERT, "Golden Desert", R.drawable.wp_golden_desert),
            Triple(BrowserStore.WALLPAPER_OCEAN, "Biolum Ocean", R.drawable.wp_ocean_biolum),
            Triple(BrowserStore.WALLPAPER_CYBER, "Cyber Tokyo", R.drawable.wp_cyber_tokyo),
            Triple(BrowserStore.WALLPAPER_ABSTRACT, "Silk Abstract", R.drawable.wp_minimal_abstract)
        )

        var dialogRef: AlertDialog? = null

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(8))
        }

        val hint = TextView(this).apply {
            text = "10 built-in HD wallpapers · or upload your own photo from Gallery"
            textSize = 12f
            setTextColor(Color.parseColor("#64748B"))
            setPadding(0, 0, 0, dp(12))
        }
        root.addView(hint)

        // 2-column scrollable grid for all 10 built-in wallpapers
        for (rowStart in presets.indices step 2) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) }
            }
            for (i in rowStart until (rowStart + 2).coerceAtMost(presets.size)) {
                val (id, label, resId) = presets[i]
                val isSelected = current == id
                val card = FrameLayout(this).apply {
                    clipToOutline = true
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(14).toFloat()
                        setColor(Color.parseColor("#0F172A"))
                        setStroke(dp(if (isSelected) 2 else 1), if (isSelected) accentColor else Color.parseColor("#33FFFFFF"))
                    }
                    layoutParams = LinearLayout.LayoutParams(0, dp(140), 1f).apply {
                        if (i == rowStart) marginEnd = dp(6) else marginStart = dp(6)
                    }
                    setOnClickListener {
                        store.wallpaperId = id
                        applyWallpaperUi()
                        renderQuickSites()
                        syncUi()
                        dialogRef?.dismiss()
                        Toast.makeText(this@MainActivity, "$label wallpaper applied", Toast.LENGTH_SHORT).show()
                    }
                }
                val thumb = ImageView(this).apply {
                    setImageResource(resId)
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                }
                val caption = TextView(this).apply {
                    text = if (isSelected) "✓ $label" else label
                    textSize = 11.5f
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    setBackgroundColor(Color.parseColor("#8C070B14"))
                    setPadding(dp(6), dp(5), dp(6), dp(5))
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT
                    ).apply { gravity = Gravity.BOTTOM }
                }
                card.addView(thumb)
                card.addView(caption)
                row.addView(card)
            }
            root.addView(row)
        }

        val uploadBtn = Button(this).apply {
            text = "Upload Photo from Gallery"
            isAllCaps = false
            textSize = 13f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(accentColor)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(44)
            ).apply { topMargin = dp(4) }
            setOnClickListener {
                dialogRef?.dismiss()
                wallpaperPickerLauncher.launch("image/*")
            }
        }
        root.addView(uploadBtn)

        val scroll = ScrollView(this).apply { addView(root) }

        dialogRef = AlertDialog.Builder(this)
            .setTitle("Background Wallpaper (10)")
            .setView(scroll)
            .setNeutralButton("Default Solid") { _, _ ->
                store.wallpaperId = BrowserStore.WALLPAPER_NONE
                applyWallpaperUi()
                renderQuickSites()
                syncUi()
                Toast.makeText(this, "Default background restored", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Close", null)
            .create()
        dialogRef.show()
    }

    private fun showEntriesDialog(title: String, entries: List<SavedEntry>, isHistory: Boolean) {
        if (entries.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage("No items saved yet.")
                .setPositiveButton("OK", null)
                .show()
            return
        }
        val labels = entries.map { "${it.title}\n${it.url}" }.toTypedArray()
        val builder = AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(labels) { _, which -> navigateActiveTab(entries[which].url) }
            .setPositiveButton("Close", null)
        if (isHistory) {
            builder.setNeutralButton("Clear All") { _, _ ->
                store.clearHistory()
                Toast.makeText(this, "History cleared", Toast.LENGTH_SHORT).show()
            }
        }
        builder.show()
    }

    // Android Recent-Apps Style Horizontal Card Adapter with REAL Favicons & Snapshots
    private inner class RecentsCarouselAdapter(
        private val cardWidth: Int,
        private val onSelectTab: (Int) -> Unit,
        private val onCloseTab: (Int) -> Unit
    ) : RecyclerView.Adapter<RecentsCarouselAdapter.CardHolder>() {

        inner class CardHolder(
            val root: LinearLayout,
            val iconFrame: FrameLayout,
            val iconBadgeText: TextView,
            val iconBadgeImg: ImageView,
            val titleView: TextView,
            val closeBtn: ImageButton,
            val previewFrame: FrameLayout,
            val previewImage: ImageView,
            val liveWebHost: FrameLayout,
            val fallbackIcon: ImageView,
            val fallbackText: TextView,
            val hostLabel: TextView,
            var mountedTabId: String? = null
        ) : RecyclerView.ViewHolder(root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CardHolder {
            val root = LinearLayout(parent.context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = RecyclerView.LayoutParams(
                    cardWidth,
                    ViewGroup.LayoutParams.MATCH_PARENT
                ).apply {
                    marginStart = dp(8)
                    marginEnd = dp(8)
                    topMargin = dp(8)
                    bottomMargin = dp(8)
                }
            }

            val header = LinearLayout(parent.context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(44)
                )
            }

            val iconFrame = FrameLayout(parent.context).apply {
                clipToOutline = true
                layoutParams = LinearLayout.LayoutParams(dp(28), dp(28))
            }

            val iconBadgeText = TextView(parent.context).apply {
                gravity = Gravity.CENTER
                textSize = 13f
                setTextColor(Color.WHITE)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            val iconBadgeImg = ImageView(parent.context).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(dp(3), dp(3), dp(3), dp(3))
                visibility = View.GONE
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            iconFrame.addView(iconBadgeText)
            iconFrame.addView(iconBadgeImg)

            val titleView = TextView(parent.context).apply {
                textSize = 14f
                setTextColor(Color.parseColor("#F1F5F9"))
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(10)
                    marginEnd = dp(6)
                }
            }

            val closeBtn = ImageButton(parent.context).apply {
                setImageResource(R.drawable.ic_nav_close)
                setColorFilter(Color.parseColor("#CBD5E1"))
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(dp(9), dp(9), dp(9), dp(9))
                background = null
                layoutParams = LinearLayout.LayoutParams(dp(36), dp(36))
                contentDescription = "Close tab"
            }

            header.addView(iconFrame)
            header.addView(titleView)
            header.addView(closeBtn)

            val previewFrame = FrameLayout(parent.context).apply {
                clipToOutline = true
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    0,
                    1f
                )
            }

            val previewImage = ImageView(parent.context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            // Custom host that lets live WebViews scroll/tap/type freely without the horizontal carousel stealing touches
            val liveWebHost = object : FrameLayout(parent.context) {
                override fun onInterceptTouchEvent(ev: MotionEvent?): Boolean {
                    if (ev?.actionMasked == MotionEvent.ACTION_DOWN || ev?.actionMasked == MotionEvent.ACTION_MOVE) {
                        parent?.requestDisallowInterceptTouchEvent(true)
                    }
                    return false
                }
            }.apply {
                visibility = View.GONE
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            val fallbackStack = LinearLayout(parent.context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(24), dp(24), dp(24), dp(24))
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            val fallbackIcon = ImageView(parent.context).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = LinearLayout.LayoutParams(dp(56), dp(56)).apply {
                    bottomMargin = dp(14)
                }
            }

            val fallbackText = TextView(parent.context).apply {
                textSize = 18f
                setTextColor(Color.parseColor("#F1F5F9"))
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                gravity = Gravity.CENTER
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            }

            val hostLabel = TextView(parent.context).apply {
                textSize = 12f
                setTextColor(Color.parseColor("#94A3B8"))
                gravity = Gravity.CENTER
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(6) }
            }

            fallbackStack.addView(fallbackIcon)
            fallbackStack.addView(fallbackText)
            fallbackStack.addView(hostLabel)
            previewFrame.addView(fallbackStack)
            previewFrame.addView(previewImage)
            previewFrame.addView(liveWebHost)

            root.addView(header)
            root.addView(previewFrame)

            return CardHolder(
                root, iconFrame, iconBadgeText, iconBadgeImg, titleView,
                closeBtn, previewFrame, previewImage, liveWebHost, fallbackIcon, fallbackText, hostLabel
            )
        }

        override fun onViewRecycled(holder: CardHolder) {
            val prevId = holder.mountedTabId
            if (prevId != null) {
                tabManager.tabs.find { it.id == prevId }?.let { tabManager.restoreWebViewToContainer(it) }
                holder.mountedTabId = null
            }
            super.onViewRecycled(holder)
        }

        override fun getItemCount(): Int = recentsTabIndices.size

        override fun onBindViewHolder(holder: CardHolder, position: Int) {
            val realIdx = recentsTabIndices.getOrNull(position) ?: return
            val tab = tabManager.tabs.getOrNull(realIdx) ?: return
            val isActive = realIdx == tabManager.activeIndex
            val isYtMusicTab = BrowserStore.isYtMusicUrl(tab.url)
            val isSaverTab = BrowserStore.isTurboSaverUrl(tab.url)
            val isExamTab = BrowserStore.isExamStudioUrl(tab.url)
            val isStoryTab = BrowserStore.isInstaStoryUrl(tab.url)
            val isP2pChatTab = BrowserStore.isP2pChatUrl(tab.url)
            val isBuiltInTab = isYtMusicTab || isSaverTab || isExamTab || isStoryTab || isP2pChatTab
            val hasSite = tab.url.isNotBlank() && tab.url != "about:blank"
            val host = when {
                isYtMusicTab -> "Built-in Ad-Free Audio"
                isSaverTab -> "HD Video · Reel · Audio Saver"
                isExamTab -> "Govt Exam Photo & Signature"
                isStoryTab -> "9:16 Drag & Drop Story Maker"
                isP2pChatTab -> "Private Real-Time Chat"
                hasSite -> FaviconLoader.hostOf(tab.url).ifBlank { tab.url }
                else -> "Speed Dial Home"
            }
            val isSeparateProfile = !tab.isIncognito && !isBuiltInTab && safeProfileName(tab.profileId) != "default"
            val badgeColor = when {
                isYtMusicTab -> Color.parseColor("#FF0033")
                isSaverTab -> Color.parseColor("#0EA5E9")
                isExamTab -> Color.parseColor("#10B981")
                isStoryTab -> Color.parseColor("#FF4D2A")
                isP2pChatTab -> Color.parseColor("#6366F1")
                tab.isIncognito -> ContextCompat.getColor(this@MainActivity, R.color.tb_incognito)
                isSeparateProfile -> profileColorFor(tab.profileId)
                hasSite -> FaviconLoader.brandColorFor(tab.url)
                else -> ContextCompat.getColor(this@MainActivity, R.color.tb_accent)
            }

            val currentMusicTrack = if (isYtMusicTab && ::ytMusicController.isInitialized) ytMusicController.currentTrack else null
            val currentMusicPlaying = isYtMusicTab && ::ytMusicController.isInitialized && ytMusicController.isPlaying

            val safeTitle = when {
                isYtMusicTab -> currentMusicTrack?.title ?: "YouTube Music"
                isSaverTab -> "Media Saver"
                isExamTab -> "Exam Studio"
                isStoryTab -> "InstaStory"
                isP2pChatTab -> "P2P Chat"
                tab.title == "about:blank" || tab.title.isBlank() -> if (hasSite) host else if (tab.isIncognito) "Private Tab" else "Home"
                else -> tab.title
            }

            holder.iconFrame.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(8).toFloat()
                setColor(badgeColor)
            }
            holder.iconBadgeText.text = when {
                isYtMusicTab -> "♫"
                isSaverTab -> "↓"
                isExamTab -> "E"
                isStoryTab -> "S"
                isP2pChatTab -> "C"
                tab.isIncognito -> "P"
                isSeparateProfile && tab.profileLabel.isNotBlank() -> tab.profileLabel.take(2).uppercase()
                else -> safeTitle.trim().firstOrNull()?.uppercase() ?: "R"
            }
            holder.iconBadgeText.visibility = View.VISIBLE
            holder.iconBadgeImg.setImageDrawable(null)
            holder.iconBadgeImg.visibility = View.GONE

            if (isBuiltInTab) {
                holder.fallbackIcon.tag = null
                val appIcon = when {
                    isYtMusicTab -> R.drawable.ic_youtube_music
                    isSaverTab -> R.drawable.ic_turbo_saver
                    isStoryTab -> R.drawable.ic_instastory
                    isP2pChatTab -> R.drawable.ic_p2p_chat
                    else -> R.drawable.ic_exam_studio
                }
                holder.iconBadgeImg.setImageResource(appIcon)
                holder.iconBadgeImg.visibility = View.VISIBLE
                holder.iconBadgeText.visibility = View.GONE
                if (isYtMusicTab && currentMusicTrack != null && currentMusicTrack.thumbnailUrl.isNotBlank()) {
                    YouTubeMusicEngine.loadThumbnail(currentMusicTrack.thumbnailUrl, holder.fallbackIcon, R.drawable.ic_youtube_music)
                } else {
                    holder.fallbackIcon.setImageResource(appIcon)
                }
            } else {
                holder.fallbackIcon.tag = null
                val knownIcon = tab.faviconBitmap ?: FaviconLoader.getCached(tab.url)
                if (knownIcon != null && !knownIcon.isRecycled) {
                    holder.iconFrame.background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(8).toFloat()
                        setColor(Color.WHITE)
                    }
                    holder.iconBadgeImg.setImageBitmap(knownIcon)
                    holder.iconBadgeImg.visibility = View.VISIBLE
                    holder.iconBadgeText.visibility = View.GONE
                    holder.fallbackIcon.setImageBitmap(knownIcon)
                } else if (hasSite) {
                    holder.fallbackIcon.setImageResource(R.drawable.ic_launcher_turbo)
                    FaviconLoader.loadInto(tab.url, holder.iconBadgeImg) { bmp ->
                        tab.faviconBitmap = bmp
                        holder.iconFrame.background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = dp(8).toFloat()
                            setColor(Color.WHITE)
                        }
                        holder.iconBadgeImg.visibility = View.VISIBLE
                        holder.iconBadgeText.visibility = View.GONE
                        holder.fallbackIcon.setImageBitmap(bmp)
                    }
                } else {
                    holder.fallbackIcon.setImageResource(R.drawable.ic_launcher_turbo)
                }
            }

            holder.titleView.text = when {
                isYtMusicTab -> if (currentMusicPlaying) "♫ YouTube Music · Playing" else "YouTube Music"
                isSaverTab -> "Media Saver"
                isExamTab -> "Exam Studio"
                isStoryTab -> "InstaStory"
                tab.isIncognito -> "Private · $safeTitle"
                isSeparateProfile && tab.profileLabel.isNotBlank() -> "${tab.profileLabel} · $safeTitle"
                else -> safeTitle
            }

            val bmp = tab.previewBitmap
            val isGlassCard = hasActiveWallpaper && (bmp == null || bmp.isRecycled || !hasSite || isBuiltInTab)
            val cardStroke = when {
                isYtMusicTab -> Color.parseColor("#FF2E5B")
                isSaverTab -> Color.parseColor("#38BDF8")
                isExamTab -> Color.parseColor("#34D399")
                isStoryTab -> Color.parseColor("#FF4D2A")
                isActive && isSeparateProfile -> profileColorFor(tab.profileId)
                isActive -> ContextCompat.getColor(this@MainActivity, R.color.tb_accent)
                isSeparateProfile -> profileColorFor(tab.profileId)
                isGlassCard -> Color.parseColor("#66FFFFFF")
                else -> Color.parseColor("#2BFFFFFF")
            }

            holder.previewFrame.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24).toFloat()
                setColor(
                    when {
                        isYtMusicTab -> Color.parseColor("#992A0812")
                        isSaverTab -> Color.parseColor("#99082032")
                        isExamTab -> Color.parseColor("#9906241B")
                        isStoryTab -> Color.parseColor("#992B0F0A")
                        isGlassCard -> Color.parseColor("#44090B10")
                        else -> ContextCompat.getColor(this@MainActivity, R.color.tb_surface)
                    }
                )
                setStroke(
                    dp(if (isActive || isBuiltInTab) 2 else 1),
                    cardStroke
                )
            }

            val showLiveWeb = recentsLiveMode && hasSite && !isBuiltInTab
            val prevMountedId = holder.mountedTabId
            if (prevMountedId != null && (!showLiveWeb || prevMountedId != tab.id)) {
                tabManager.tabs.find { it.id == prevMountedId }?.let { tabManager.restoreWebViewToContainer(it) }
                holder.mountedTabId = null
            }
            if (bmp != null && !bmp.isRecycled && hasSite && !isBuiltInTab) {
                holder.previewImage.setImageBitmap(bmp)
                holder.previewImage.visibility = View.VISIBLE
            } else {
                holder.previewImage.setImageDrawable(null)
                holder.previewImage.visibility = View.GONE
            }

            if (showLiveWeb) {
                holder.liveWebHost.visibility = View.VISIBLE
                tabManager.mountWebViewInto(tab, holder.liveWebHost)
                holder.mountedTabId = tab.id
            } else {
                holder.liveWebHost.visibility = View.GONE
            }

            holder.fallbackText.text = safeTitle
            holder.hostLabel.text = when {
                isYtMusicTab && currentMusicTrack != null && currentMusicPlaying -> "${currentMusicTrack.artist} · Playing in background"
                isYtMusicTab && currentMusicTrack != null -> "${currentMusicTrack.artist} · Paused · Tap to resume"
                isYtMusicTab -> "Spotify-Style Ad-Free Music · Tap to open"
                isSaverTab -> "Save Reels, YouTube, X, Audio & Images · Tap to open"
                isExamTab -> "SSC · UPSC · RRB · IBPS Photo & Signature · Tap to open"
                isStoryTab -> "Drag & Drop Story Layouts · Save 1080×1920 HD"
                tab.showingHome && hasSite -> "$host · Tap to resume"
                else -> host
            }

            // Always reset card transforms so recycled holders never appear shifted or faded
            holder.root.animate().cancel()
            holder.root.translationY = 0f
            holder.root.alpha = 1f
            holder.root.scaleX = 1f
            holder.root.scaleY = 1f

            val selectListener = View.OnClickListener {
                val pos = holder.bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION) onSelectTab(pos)
            }
            if (showLiveWeb) {
                // In Live Mode, tapping inside the card interacts with the real website instead of opening full-screen!
                holder.previewFrame.setOnClickListener(null)
                holder.previewFrame.setOnTouchListener(null)
            } else {
                holder.previewFrame.setOnClickListener(selectListener)
            }
            holder.titleView.setOnClickListener(selectListener)
            holder.closeBtn.setOnClickListener {
                val pos = holder.bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION) onCloseTab(pos)
            }

            // Android Recent-Apps Style Swipe-Up to Close/Delete Tab Card (header-only when Live Mode is ON)
            attachSwipeUpToClose(holder, headerOnly = showLiveWeb)
        }

        @SuppressLint("ClickableViewAccessibility")
        private fun attachSwipeUpToClose(holder: CardHolder, headerOnly: Boolean) {
            var downRawX = 0f
            var downRawY = 0f
            var draggingUp = false
            var draggingSideways = false
            var velocityTracker: VelocityTracker? = null
            val touchSlop = dp(10).toFloat()
            val closeThreshold = dp(105).toFloat()

            val swipeTouchListener = View.OnTouchListener { view, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downRawX = event.rawX
                        downRawY = event.rawY
                        draggingUp = false
                        draggingSideways = false
                        velocityTracker?.recycle()
                        velocityTracker = VelocityTracker.obtain().apply { addMovement(event) }
                        false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        velocityTracker?.addMovement(event)
                        val dx = event.rawX - downRawX
                        val dy = event.rawY - downRawY

                        if (!draggingUp && !draggingSideways) {
                            if (abs(dy) > touchSlop && abs(dy) > abs(dx) * 1.15f && dy < 0f) {
                                draggingUp = true
                                view.parent?.requestDisallowInterceptTouchEvent(true)
                                recentsRecyclerView.requestDisallowInterceptTouchEvent(true)
                            } else if (abs(dx) > touchSlop && abs(dx) >= abs(dy)) {
                                draggingSideways = true
                            }
                        }

                        if (draggingUp) {
                            val clampedY = dy.coerceAtMost(dp(18).toFloat())
                            val progress = (-clampedY / dp(260).toFloat()).coerceIn(0f, 1f)
                            holder.root.translationY = clampedY
                            holder.root.alpha = 1f - progress * 0.72f
                            holder.root.scaleX = 1f - progress * 0.06f
                            holder.root.scaleY = 1f - progress * 0.06f
                            true
                        } else {
                            false
                        }
                    }
                    MotionEvent.ACTION_UP -> {
                        velocityTracker?.addMovement(event)
                        velocityTracker?.computeCurrentVelocity(1000)
                        val yVelocity = velocityTracker?.yVelocity ?: 0f
                        velocityTracker?.recycle()
                        velocityTracker = null

                        if (draggingUp) {
                            val shouldClose = holder.root.translationY < -closeThreshold || yVelocity < -850f
                            draggingUp = false
                            if (shouldClose) {
                                holder.root.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                val flyDistance = -(recentsRecyclerView.height.coerceAtLeast(dp(500))).toFloat()
                                holder.root.animate()
                                    .translationY(flyDistance)
                                    .alpha(0f)
                                    .scaleX(0.90f)
                                    .scaleY(0.90f)
                                    .setDuration(190L)
                                    .withEndAction {
                                        val pos = holder.bindingAdapterPosition
                                        holder.root.translationY = 0f
                                        holder.root.alpha = 1f
                                        holder.root.scaleX = 1f
                                        holder.root.scaleY = 1f
                                        if (pos != RecyclerView.NO_POSITION) {
                                            onCloseTab(pos)
                                        }
                                    }
                                    .start()
                            } else {
                                holder.root.animate()
                                    .translationY(0f)
                                    .alpha(1f)
                                    .scaleX(1f)
                                    .scaleY(1f)
                                    .setDuration(180L)
                                    .start()
                            }
                            true
                        } else {
                            false
                        }
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        velocityTracker?.recycle()
                        velocityTracker = null
                        if (draggingUp) {
                            draggingUp = false
                            holder.root.animate()
                                .translationY(0f)
                                .alpha(1f)
                                .scaleX(1f)
                                .scaleY(1f)
                                .setDuration(160L)
                                .start()
                        }
                        false
                    }
                    else -> false
                }
            }

            if (headerOnly) {
                holder.previewFrame.setOnTouchListener(null)
            } else {
                holder.previewFrame.setOnTouchListener(swipeTouchListener)
            }
            holder.titleView.setOnTouchListener(swipeTouchListener)
        }
    }

    // Compact Mini-Thumbnail Filmstrip Adapter below the Big Tab Carousel
    private inner class RecentsMiniStripAdapter(
        private val onMiniTap: (Int) -> Unit
    ) : RecyclerView.Adapter<RecentsMiniStripAdapter.MiniHolder>() {

        inner class MiniHolder(
            val card: FrameLayout,
            val previewImg: ImageView,
            val iconBg: FrameLayout,
            val iconImg: ImageView,
            val iconText: TextView,
            val badgeDot: View
        ) : RecyclerView.ViewHolder(card)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MiniHolder {
            val card = FrameLayout(parent.context).apply {
                clipToOutline = true
                isClickable = true
                isFocusable = true
                layoutParams = RecyclerView.LayoutParams(dp(MINI_CARD_W_DP), dp(MINI_CARD_H_DP)).apply {
                    marginStart = dp(MINI_CARD_SIDE_MARGIN_DP)
                    marginEnd = dp(MINI_CARD_SIDE_MARGIN_DP)
                    topMargin = dp(5)
                    bottomMargin = dp(5)
                }
            }

            val iconBg = FrameLayout(parent.context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            val iconText = TextView(parent.context).apply {
                gravity = Gravity.CENTER
                textSize = 12f
                setTextColor(Color.WHITE)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            val iconImg = ImageView(parent.context).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(dp(8), dp(14), dp(8), dp(14))
                visibility = View.GONE
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            iconBg.addView(iconText)
            iconBg.addView(iconImg)

            val previewImg = ImageView(parent.context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                visibility = View.GONE
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            val badgeDot = View(parent.context).apply {
                layoutParams = FrameLayout.LayoutParams(dp(6), dp(6)).apply {
                    gravity = Gravity.TOP or Gravity.END
                    topMargin = dp(3)
                    marginEnd = dp(3)
                }
                visibility = View.GONE
            }

            card.addView(iconBg)
            card.addView(previewImg)
            card.addView(badgeDot)
            return MiniHolder(card, previewImg, iconBg, iconImg, iconText, badgeDot)
        }

        override fun getItemCount(): Int = recentsTabIndices.size

        override fun onBindViewHolder(holder: MiniHolder, position: Int) {
            val realIdx = recentsTabIndices.getOrNull(position) ?: return
            val tab = tabManager.tabs.getOrNull(realIdx) ?: return
            val isFocused = position == focusedRecentsIndex
            val isYtMusicTab = BrowserStore.isYtMusicUrl(tab.url)
            val isSaverTab = BrowserStore.isTurboSaverUrl(tab.url)
            val isExamTab = BrowserStore.isExamStudioUrl(tab.url)
            val isStoryTab = BrowserStore.isInstaStoryUrl(tab.url)
            val isP2pChatTab = BrowserStore.isP2pChatUrl(tab.url)
            val isBuiltInTab = isYtMusicTab || isSaverTab || isExamTab || isStoryTab || isP2pChatTab
            val hasSite = tab.url.isNotBlank() && tab.url != "about:blank"
            val isSeparateProfile = !tab.isIncognito && !isBuiltInTab && safeProfileName(tab.profileId) != "default"
            val accentColor = when {
                isYtMusicTab -> Color.parseColor("#FF2E5B")
                isSaverTab -> Color.parseColor("#38BDF8")
                isExamTab -> Color.parseColor("#34D399")
                isStoryTab -> Color.parseColor("#FF4D2A")
                isP2pChatTab -> Color.parseColor("#818CF8")
                tab.isIncognito -> ContextCompat.getColor(this@MainActivity, R.color.tb_incognito)
                isSeparateProfile -> profileColorFor(tab.profileId)
                else -> ContextCompat.getColor(this@MainActivity, R.color.tb_accent)
            }
            val brandColor = when {
                isYtMusicTab -> Color.parseColor("#FF0033")
                isSaverTab -> Color.parseColor("#0EA5E9")
                isExamTab -> Color.parseColor("#10B981")
                isStoryTab -> Color.parseColor("#FF4D2A")
                isP2pChatTab -> Color.parseColor("#6366F1")
                tab.isIncognito -> ContextCompat.getColor(this@MainActivity, R.color.tb_incognito)
                hasSite -> FaviconLoader.brandColorFor(tab.url)
                else -> Color.parseColor("#181B24")
            }

            holder.card.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(8).toFloat()
                setColor(brandColor)
                setStroke(
                    dp(if (isFocused) 2 else 1),
                    if (isFocused) accentColor else Color.parseColor("#475569")
                )
            }
            holder.card.alpha = if (isFocused) 1f else 0.58f
            holder.card.scaleX = if (isFocused) 1.12f else 0.92f
            holder.card.scaleY = if (isFocused) 1.12f else 0.92f

            val bmp = tab.previewBitmap
            if (isBuiltInTab) {
                val appIcon = when {
                    isYtMusicTab -> R.drawable.ic_youtube_music
                    isSaverTab -> R.drawable.ic_turbo_saver
                    else -> R.drawable.ic_exam_studio
                }
                holder.previewImg.setImageDrawable(null)
                holder.previewImg.visibility = View.GONE
                holder.iconBg.visibility = View.VISIBLE
                holder.iconBg.setBackgroundColor(brandColor)
                holder.iconImg.setImageResource(appIcon)
                holder.iconImg.visibility = View.VISIBLE
                holder.iconText.visibility = View.GONE
            } else if (bmp != null && !bmp.isRecycled && hasSite) {
                holder.previewImg.setImageBitmap(bmp)
                holder.previewImg.visibility = View.VISIBLE
                holder.iconBg.visibility = View.GONE
            } else {
                holder.previewImg.setImageDrawable(null)
                holder.previewImg.visibility = View.GONE
                holder.iconBg.visibility = View.VISIBLE
                val safeTitle = if (tab.title == "about:blank" || tab.title.isBlank()) {
                    if (hasSite) FaviconLoader.hostOf(tab.url) else if (tab.isIncognito) "P" else "H"
                } else tab.title
                holder.iconText.text = when {
                    tab.isIncognito -> "P"
                    else -> safeTitle.trim().firstOrNull()?.uppercase() ?: "T"
                }
                val knownIcon = tab.faviconBitmap ?: FaviconLoader.getCached(tab.url)
                if (knownIcon != null && !knownIcon.isRecycled && hasSite) {
                    holder.iconBg.setBackgroundColor(Color.parseColor("#0F172A"))
                    holder.iconImg.setImageBitmap(knownIcon)
                    holder.iconImg.visibility = View.VISIBLE
                    holder.iconText.visibility = View.GONE
                } else {
                    holder.iconBg.setBackgroundColor(brandColor)
                    holder.iconImg.setImageDrawable(null)
                    holder.iconImg.visibility = View.GONE
                    holder.iconText.visibility = View.VISIBLE
                }
            }

            if (tab.isIncognito || isSeparateProfile) {
                holder.badgeDot.visibility = View.VISIBLE
                holder.badgeDot.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(accentColor)
                    setStroke(dp(1), Color.parseColor("#0F172A"))
                }
            } else {
                holder.badgeDot.visibility = View.GONE
            }

            holder.card.setOnClickListener {
                val pos = holder.bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION) onMiniTap(pos)
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_READ_AUDIO && ::instaStoryController.isInitialized) {
            val granted = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
            instaStoryController.onAudioPermissionResult(granted)
        }
        if (requestCode == REQUEST_LOCATION) {
            val granted = grantResults.any { it == PackageManager.PERMISSION_GRANTED }
            val origin = pendingGeoOrigin
            val cb = pendingGeoCallback
            pendingGeoOrigin = null
            pendingGeoCallback = null
            try {
                if (origin != null && cb != null) {
                    cb.invoke(origin, granted, false)
                }
            } catch (_: Exception) {}
        }
    }

    companion object {
        private const val REQUEST_NOTIFICATIONS = 2001
        const val REQUEST_READ_AUDIO = 2002
        private const val REQUEST_LOCATION = 2003
        private const val HOLD_OPEN_TABS_MS = 250L
        private const val YT_BOTTOM_HOLD_HOME_MS = 250L
        private const val HOLD_VISUAL_DELAY_MS = 60L
        private const val APP_DRAG_HOLD_MS = 250L
        private const val RECENTS_LIVE_REFRESH_MS = 900L
        private const val MINI_CARD_W_DP = 38
        private const val MINI_CARD_H_DP = 54
        private const val MINI_CARD_SIDE_MARGIN_DP = 3
        private const val MINI_ITEM_STRIDE_DP = MINI_CARD_W_DP + MINI_CARD_SIDE_MARGIN_DP * 2
        private const val KEY_SESSION_UNLOCKED = "session_unlocked"
        private const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
        private const val DESKTOP_VIEWPORT_JS =
            "(function(){try{var d=document,h=d.head||d.getElementsByTagName('head')[0];if(!h)return;var m=d.querySelector('meta[name=\"viewport\"]');if(!m){m=d.createElement('meta');m.name='viewport';h.appendChild(m);}var w=Math.max(window.screen&&window.screen.width?window.screen.width:360,320);var s=(w/1280).toFixed(3);m.setAttribute('content','width=1280, initial-scale='+s+', minimum-scale=0.1, maximum-scale=5.0, user-scalable=yes');}catch(e){}})();"
    }
}
