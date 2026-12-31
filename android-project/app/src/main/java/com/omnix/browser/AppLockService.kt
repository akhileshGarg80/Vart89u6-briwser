package com.omnix.browser

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

/**
 * Monitors user-selected external apps (e.g. Instagram, WhatsApp) in foreground
 * and displays OmniX's 3x3 Pattern Lock overlay when opened.
 */
class AppLockService : Service() {

    private lateinit var store: BrowserStore
    private lateinit var windowManager: WindowManager
    private lateinit var audioManager: AudioManager
    private val handler = Handler(Looper.getMainLooper())

    private data class PackageSession(
        var unlockedAtMs: Long = 0L,
        var lastLeftForegroundMs: Long = 0L,
        var lastContentClass: String? = null,
        var destroyedWhileAway: Boolean = false,
        val aliveActivities: MutableSet<String> = mutableSetOf()
    )

    private var overlayView: FrameLayout? = null
    private var overlayPackage: String? = null
    private var overlayIsFocusMode: Boolean = false
    private var focusOverlayAnim: AnimatorSet? = null
    private val focusOverlayHandler = Handler(Looper.getMainLooper())
    private var lastObservedPackage: String? = null
    private var lastProcessedEventTime: Long = 0L
    private val unlockedPackages = mutableSetOf<String>()
    private val sessions = mutableMapOf<String, PackageSession>()
    private val launchActivityByPkg = mutableMapOf<String, String>()
    private var cachedLauncherPackages: Set<String> = emptySet()
    private var audioFocusRequest: AudioFocusRequest? = null

    private val legacyAudioFocusListener = AudioManager.OnAudioFocusChangeListener { }

    private val rePauseMediaRunnable = Runnable {
        if (overlayView != null) {
            dispatchMediaPause()
        }
    }

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                // Record leave timestamp on screen off so background idle timeout counts accurately.
                val now = System.currentTimeMillis()
                lastObservedPackage?.let { pkg ->
                    sessions.getOrPut(pkg) { PackageSession() }.lastLeftForegroundMs = now
                }
                if (overlayView != null) {
                    hideOverlay()
                }
            }
        }
    }

    private val pollRunnable = object : Runnable {
        override fun run() {
            checkForegroundApp()
            handler.postDelayed(this, POLL_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        store = BrowserStore(this)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
        cachedLauncherPackages = loadLauncherPackages()
        createChannel()
        try {
            ContextCompat.registerReceiver(
                this,
                screenOffReceiver,
                IntentFilter(Intent.ACTION_SCREEN_OFF),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        } catch (_: Exception) {
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_LOCK_NOW -> {
                unlockedPackages.clear()
                sessions.clear()
                lastObservedPackage = null
                lastProcessedEventTime = 0L
                return START_STICKY
            }
        }

        val notification = buildNotification()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }

        handler.removeCallbacks(pollRunnable)
        handler.post(pollRunnable)
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep protecting selected external apps even if OmniX is swiped from Recents.
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        hideOverlay()
        try {
            unregisterReceiver(screenOffReceiver)
        } catch (_: Exception) {
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun checkForegroundApp() {
        val patternEnabled = store.externalAppLockEnabled && store.hasAppLockPattern()
        val patternLocked = if (patternEnabled) store.getLockedPackages() else emptySet()
        val focusLocked = FocusStore.getLockedPackages(this)
        val locked = patternLocked + focusLocked

        if (locked.isEmpty()) {
            hideOverlay()
            stopSelf()
            return
        }
        if (!AppLockPermissions.hasUsageAccess(this) || !AppLockPermissions.hasOverlayPermission(this)) {
            hideOverlay()
            return
        }

        // Prune session data for apps that were unlocked/removed from lock list
        unlockedPackages.retainAll(locked)
        sessions.keys.retainAll(locked)

        processUsageEvents(locked)

        val fgPkg = lastObservedPackage ?: return
        if (focusLocked.contains(fgPkg)) {
            // During active Study Focus, always show the Focus Timer Lock screen (no pattern prompt!)
            if (overlayPackage != fgPkg || !overlayIsFocusMode) {
                showFocusOverlayFor(fgPkg)
            }
        } else if (patternLocked.contains(fgPkg)) {
            if (!unlockedPackages.contains(fgPkg)) {
                if (overlayPackage != fgPkg || overlayIsFocusMode) {
                    showOverlayFor(fgPkg)
                }
            }
        } else if (overlayView != null) {
            hideOverlay()
        }
    }

    private fun processUsageEvents(locked: Set<String>) {
        try {
            val usm = getSystemService(USAGE_STATS_SERVICE) as UsageStatsManager
            val now = System.currentTimeMillis()
            val begin = if (lastProcessedEventTime > 0L) {
                (lastProcessedEventTime + 1L).coerceAtLeast(now - 60_000L)
            } else {
                now - 5_000L
            }
            if (begin >= now) return

            val events = usm.queryEvents(begin, now)
            val event = UsageEvents.Event()
            var maxSeenTime = lastProcessedEventTime
            val relockMode = store.externalAppLockRelockMode

            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val ts = event.timeStamp
                if (ts <= lastProcessedEventTime) continue
                if (ts > maxSeenTime) maxSeenTime = ts

                val pkg = event.packageName
                if (pkg.isNullOrBlank()) continue
                val cls = event.className

                when (event.eventType) {
                    EVENT_ACTIVITY_RESUMED -> {
                        if (pkg == packageName || isTransientSystemPackage(pkg)) continue

                        val prevPkg = lastObservedPackage
                        val switchedApp = prevPkg != pkg

                        if (switchedApp && prevPkg != null && locked.contains(prevPkg)) {
                            val prevSession = sessions.getOrPut(prevPkg) { PackageSession() }
                            prevSession.lastLeftForegroundMs = ts
                        }

                        if (locked.contains(pkg)) {
                            val session = sessions.getOrPut(pkg) { PackageSession() }
                            val isColdEntry = isColdStartClass(pkg, cls)

                            if (switchedApp && unlockedPackages.contains(pkg)) {
                                val justUnlocked = !session.destroyedWhileAway &&
                                    (ts - session.unlockedAtMs) < JUST_UNLOCKED_GRACE_MS
                                if (!justUnlocked) {
                                    val elapsedAway = if (session.lastLeftForegroundMs > 0L) {
                                        (ts - session.lastLeftForegroundMs).coerceAtLeast(0L)
                                    } else {
                                        0L
                                    }
                                    val trampolineColdStart = isColdEntry &&
                                        !session.lastContentClass.isNullOrBlank() &&
                                        session.lastContentClass != cls
                                    val launcherRelaunch = isColdEntry && isLauncherPackage(prevPkg)

                                    val shouldRelock = when {
                                        session.destroyedWhileAway -> true
                                        trampolineColdStart -> true
                                        relockMode == BrowserStore.RELOCK_EVERY_SWITCH -> true
                                        relockMode == BrowserStore.RELOCK_SMART_2S && elapsedAway >= RELOCK_2S_MS -> true
                                        relockMode == BrowserStore.RELOCK_SMART_30S && elapsedAway >= RELOCK_30S_MS -> true
                                        relockMode == BrowserStore.RELOCK_SMART_2M && elapsedAway >= RELOCK_2M_MS -> true
                                        relockMode == BrowserStore.RELOCK_EXIT_ONLY && launcherRelaunch -> true
                                        else -> false
                                    }

                                    if (shouldRelock) {
                                        unlockedPackages.remove(pkg)
                                        session.destroyedWhileAway = false
                                        session.aliveActivities.clear()
                                    }
                                }
                            }

                            if (!cls.isNullOrBlank()) {
                                session.aliveActivities.add(cls)
                                if (!isColdEntry || session.lastContentClass.isNullOrBlank()) {
                                    session.lastContentClass = cls
                                }
                            }
                            session.destroyedWhileAway = false
                        }

                        lastObservedPackage = pkg
                    }

                    EVENT_ACTIVITY_PAUSED,
                    EVENT_ACTIVITY_STOPPED -> {
                        if (locked.contains(pkg) && pkg == lastObservedPackage) {
                            sessions.getOrPut(pkg) { PackageSession() }.lastLeftForegroundMs = ts
                        }
                    }

                    EVENT_ACTIVITY_DESTROYED -> {
                        if (locked.contains(pkg)) {
                            val session = sessions.getOrPut(pkg) { PackageSession() }
                            if (!cls.isNullOrBlank()) {
                                session.aliveActivities.remove(cls)
                            }
                            // Only treat destruction as closing the app when it is NOT in foreground
                            // (prevents internal Splash -> Home or Back-from-subscreen transitions from re-locking).
                            val isAway = lastObservedPackage != pkg
                            if (isAway) {
                                val launchCls = getLaunchActivityClass(pkg)
                                val killedMain = (!cls.isNullOrBlank() && (cls == session.lastContentClass || cls == launchCls))
                                if (session.aliveActivities.isEmpty() || killedMain) {
                                    session.destroyedWhileAway = true
                                    unlockedPackages.remove(pkg)
                                }
                            }
                        }
                    }
                }
            }

            if (maxSeenTime > lastProcessedEventTime) {
                lastProcessedEventTime = maxSeenTime
            }
        } catch (_: Exception) {
        }
    }

    private fun getLaunchActivityClass(pkg: String): String {
        return launchActivityByPkg.getOrPut(pkg) {
            try {
                packageManager.getLaunchIntentForPackage(pkg)?.component?.className.orEmpty()
            } catch (_: Exception) {
                ""
            }
        }
    }

    private fun isColdStartClass(pkg: String, cls: String?): Boolean {
        if (cls.isNullOrBlank()) return false
        val launchCls = getLaunchActivityClass(pkg)
        if (launchCls.isNotEmpty() && cls == launchCls) return true
        val lower = cls.lowercase()
        return lower.contains("splash") ||
            lower.contains("trampoline") ||
            lower.contains("coldstart") ||
            lower.contains("bootstrap")
    }

    private fun loadLauncherPackages(): Set<String> {
        return try {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            packageManager.queryIntentActivities(intent, 0)
                .mapNotNull { it.activityInfo?.packageName }
                .toSet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun isLauncherPackage(pkg: String?): Boolean {
        if (pkg.isNullOrBlank()) return false
        if (cachedLauncherPackages.contains(pkg)) return true
        val lower = pkg.lowercase()
        return lower.contains("launcher") ||
            lower.contains("homescreen") ||
            lower.contains("miui.home") ||
            lower.contains("trebuchet") ||
            lower.contains("quickstep") ||
            lower.contains("upslide")
    }

    private fun isTransientSystemPackage(pkg: String): Boolean {
        val lower = pkg.lowercase()
        return lower == "android" ||
            lower == "com.android.systemui" ||
            lower.contains("permissioncontroller") ||
            lower.contains("packageinstaller") ||
            lower.contains("inputmethod") ||
            lower.contains("keyboard") ||
            lower.contains("latin") ||
            lower.contains("honeyboard") ||
            lower.contains("swiftkey") ||
            lower.contains(".ime")
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun showOverlayFor(targetPkg: String) {
        hideOverlay()
        if (!AppLockPermissions.hasOverlayPermission(this)) return

        val pm = packageManager
        val appLabel = try {
            val info = pm.getApplicationInfo(targetPkg, 0)
            pm.getApplicationLabel(info).toString()
        } catch (_: Exception) {
            targetPkg
        }
        val appIcon = try {
            pm.getApplicationIcon(targetPkg)
        } catch (_: Exception) {
            null
        }

        val root = object : FrameLayout(this) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                    sendUserHome()
                    hideOverlay()
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }.apply {
            setBackgroundColor(Color.parseColor("#0B0F17"))
            isClickable = true
            isFocusable = true
            isFocusableInTouchMode = true
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(28), dp(72), dp(28), dp(42))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val iconView = ImageView(this).apply {
            if (appIcon != null) setImageDrawable(appIcon) else setImageResource(R.drawable.ic_launcher_turbo)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(64), dp(64))
        }

        val titleView = TextView(this).apply {
            text = "$appLabel Locked"
            textSize = 22f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#F1F5F9"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(16) }
        }

        val subtitleView = TextView(this).apply {
            text = "Draw your ${getString(R.string.app_name)} 3×3 pattern"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#94A3B8"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }

        val patternView = PatternLockView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(292), dp(292))
        }

        patternView.onPatternComplete = { pattern ->
            if (store.verifyAppLockPattern(pattern)) {
                unlockedPackages.add(targetPkg)
                val session = sessions.getOrPut(targetPkg) { PackageSession() }
                session.unlockedAtMs = System.currentTimeMillis()
                session.lastLeftForegroundMs = 0L
                session.destroyedWhileAway = false
                patternView.showSuccess(160L)
                handler.postDelayed({ hideOverlay() }, 160L)
            } else {
                subtitleView.text = "Wrong pattern — try again"
                subtitleView.setTextColor(Color.parseColor("#F87171"))
                patternView.showError()
            }
        }

        val homeBtn = Button(this).apply {
            text = "Go Home"
            isAllCaps = false
            textSize = 13.5f
            setTextColor(Color.parseColor("#CBD5E1"))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(20).toFloat()
                setColor(Color.parseColor("#1E293B"))
            }
            setPadding(dp(24), dp(0), dp(24), dp(0))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(42)
            )
            setOnClickListener {
                sendUserHome()
                hideOverlay()
            }
        }

        content.addView(iconView)
        content.addView(titleView)
        content.addView(subtitleView)
        content.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 0, 1f) })
        content.addView(patternView)
        content.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 0, 1f) })
        content.addView(homeBtn)
        root.addView(content)

        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            windowType,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE
        ).apply {
            gravity = Gravity.CENTER
        }

        try {
            windowManager.addView(root, params)
            root.requestFocus()
            overlayView = root
            overlayPackage = targetPkg
            // Immediately pause background Reels / videos / music while locked
            pauseBackgroundMedia()
            handler.removeCallbacks(rePauseMediaRunnable)
            handler.postDelayed(rePauseMediaRunnable, 180L)
            handler.postDelayed(rePauseMediaRunnable, 600L)
        } catch (_: Exception) {
            overlayView = null
            overlayPackage = null
        }
    }

    private fun pauseBackgroundMedia() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                    .setAudioAttributes(attrs)
                    .setAcceptsDelayedFocusGain(false)
                    .setOnAudioFocusChangeListener(legacyAudioFocusListener)
                    .build()
                audioFocusRequest = req
                audioManager.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    legacyAudioFocusListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE
                )
            }
        } catch (_: Exception) {
        }
        dispatchMediaPause()
    }

    private fun dispatchMediaPause() {
        try {
            val eventTime = SystemClock.uptimeMillis()
            val downEvent = KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE, 0)
            val upEvent = KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE, 0)
            audioManager.dispatchMediaKeyEvent(downEvent)
            audioManager.dispatchMediaKeyEvent(upEvent)
        } catch (_: Exception) {
        }
    }

    private fun releaseBackgroundMediaHold() {
        handler.removeCallbacks(rePauseMediaRunnable)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(legacyAudioFocusListener)
            }
        } catch (_: Exception) {
        }
    }

    private fun showFocusOverlayFor(targetPkg: String) {
        hideOverlay()
        if (!AppLockPermissions.hasOverlayPermission(this)) return
        val state = FocusStore.getActiveState(this) ?: return
        val endAtMs = state.optLong("endAtMs", 0L)
        val totalMin = state.optInt("totalMinutes", 25).coerceAtLeast(1)
        val subject = state.optString("subject", "Study Session").ifBlank { "Study Session" }
        val quotes = listOf(
            "Abhi focus kar lo — sapne kal intezaar nahi karte.",
            "Sirf kuch minute aur… aapki streak tootni nahi chahiye!",
            "Toppers distraction ko baad ke liye chhod dete hain.",
            "Scroll karne se marks nahi badhte — 1 chapter aur complete karo!",
            "Chhota sa break? Nahi, session khatam karke full chill karna!"
        )
        val quote = quotes[(System.currentTimeMillis() / 10_000L).toInt().mod(quotes.size)]

        val pm = packageManager
        val appLabel = try {
            val info = pm.getApplicationInfo(targetPkg, 0)
            pm.getApplicationLabel(info).toString()
        } catch (_: Exception) {
            targetPkg
        }

        val root = FrameLayout(this).apply {
            isFocusableInTouchMode = true
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    Color.parseColor("#042322"),
                    Color.parseColor("#050F1E"),
                    Color.parseColor("#070812")
                )
            )
            setOnKeyListener { _, keyCode, event ->
                if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                    hideOverlay()
                    sendUserHome()
                    true
                } else {
                    false
                }
            }
        }

        val halo = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(2), Color.parseColor("#10B981"))
                setColor(Color.parseColor("#1810B981"))
            }
            layoutParams = FrameLayout.LayoutParams(dp(240), dp(240), Gravity.CENTER).apply {
                bottomMargin = dp(86)
            }
        }
        val halo2 = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(1), Color.parseColor("#06B6D4"))
                setColor(Color.TRANSPARENT)
            }
            layoutParams = FrameLayout.LayoutParams(dp(196), dp(196), Gravity.CENTER).apply {
                bottomMargin = dp(86)
            }
        }
        root.addView(halo)
        root.addView(halo2)

        focusOverlayAnim = AnimatorSet().apply {
            playTogether(
                ObjectAnimator.ofFloat(halo, "scaleX", 0.92f, 1.18f).apply {
                    duration = 1700; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE
                },
                ObjectAnimator.ofFloat(halo, "scaleY", 0.92f, 1.18f).apply {
                    duration = 1700; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE
                },
                ObjectAnimator.ofFloat(halo, "alpha", 0.85f, 0.28f).apply {
                    duration = 1700; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE
                },
                ObjectAnimator.ofFloat(halo2, "scaleX", 1.0f, 1.24f).apply {
                    duration = 1700; startDelay = 300; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE
                },
                ObjectAnimator.ofFloat(halo2, "scaleY", 1.0f, 1.24f).apply {
                    duration = 1700; startDelay = 300; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE
                }
            )
            start()
        }

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(68), dp(24), dp(42))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val badge = TextView(this).apply {
            text = "STUDY FOCUS LOCKED"
            textSize = 11.5f
            letterSpacing = 0.14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#6EE7B7"))
            setPadding(dp(16), dp(7), dp(16), dp(7))
            background = GradientDrawable().apply {
                cornerRadius = dp(99).toFloat()
                setColor(Color.parseColor("#1D10B981"))
                setStroke(dp(1), Color.parseColor("#6634D399"))
            }
        }
        col.addView(badge)

        col.addView(TextView(this).apply {
            text = "$appLabel is paused"
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, dp(22), 0, dp(6))
        })

        col.addView(TextView(this).apply {
            text = "Goal: $subject"
            textSize = 14f
            setTextColor(Color.parseColor("#67E8F9"))
            gravity = Gravity.CENTER
        })

        val timerTv = TextView(this).apply {
            text = "00:00"
            textSize = 62f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, dp(34), 0, dp(4))
        }
        col.addView(timerTv)

        col.addView(TextView(this).apply {
            text = "remaining in this study session"
            textSize = 13f
            setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(22))
        })

        val prog = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(8)
            ).apply {
                leftMargin = dp(16)
                rightMargin = dp(16)
                bottomMargin = dp(24)
            }
        }
        col.addView(prog)

        col.addView(TextView(this).apply {
            text = "“$quote”"
            textSize = 15f
            setLineSpacing(6f, 1f)
            typeface = Typeface.create("sans-serif-medium", Typeface.ITALIC)
            setTextColor(Color.parseColor("#E2E8F0"))
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(16), dp(18), dp(16))
            background = GradientDrawable().apply {
                cornerRadius = dp(20).toFloat()
                setColor(Color.parseColor("#14FFFFFF"))
                setStroke(dp(1), Color.parseColor("#2867E8F9"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        })

        col.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(1, 0, 1f) })

        val studyBtn = TextView(this).apply {
            text = "Go Home · Keep Studying"
            textSize = 15.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#041417"))
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(16), dp(20), dp(16))
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.parseColor("#10B981"), Color.parseColor("#06B6D4"))
            ).apply { cornerRadius = dp(99).toFloat() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                hideOverlay()
                sendUserHome()
            }
        }
        col.addView(studyBtn)

        val holdHint = TextView(this).apply {
            text = "Hold 5 sec to Emergency Unlock"
            textSize = 12.5f
            setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(14), dp(16), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4) }
        }
        col.addView(holdHint)

        val holdProg = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            layoutParams = LinearLayout.LayoutParams(dp(180), dp(4))
        }
        col.addView(holdProg)

        var holdStart = 0L
        var holding = false
        val holdTick = object : Runnable {
            override fun run() {
                if (!holding || overlayView !== root) return
                val elapsed = SystemClock.uptimeMillis() - holdStart
                holdProg.progress = ((elapsed / 5000f) * 100f).toInt().coerceIn(0, 100)
                holdHint.text = "Keep holding… ${((5000 - elapsed).coerceAtLeast(0) / 1000) + 1}s"
                if (elapsed >= 5000L) {
                    holding = false
                    FocusStore.clearActiveSession(this@AppLockService)
                    hideOverlay()
                } else {
                    focusOverlayHandler.postDelayed(this, 60L)
                }
            }
        }
        holdHint.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    holding = true
                    holdStart = SystemClock.uptimeMillis()
                    focusOverlayHandler.post(holdTick)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    holding = false
                    holdProg.progress = 0
                    holdHint.text = "Hold 5 sec to Emergency Unlock"
                    focusOverlayHandler.removeCallbacks(holdTick)
                    true
                }
                else -> false
            }
        }

        val tick = object : Runnable {
            override fun run() {
                if (overlayView !== root) return
                val remMs = endAtMs - System.currentTimeMillis()
                if (remMs <= 0L) {
                    FocusStore.clearActiveSession(this@AppLockService)
                    hideOverlay()
                    return
                }
                val sec = remMs / 1000L
                timerTv.text = "${(sec / 60L).toString().padStart(2, '0')}:${(sec % 60L).toString().padStart(2, '0')}"
                val totalMs = totalMin * 60_000L
                prog.progress = (((totalMs - remMs).coerceAtLeast(0L) * 100L) / totalMs).toInt().coerceIn(0, 100)
                focusOverlayHandler.postDelayed(this, 500L)
            }
        }

        root.addView(col)

        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            windowType,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE
        ).apply {
            gravity = Gravity.CENTER
        }

        try {
            windowManager.addView(root, params)
            root.requestFocus()
            overlayView = root
            overlayPackage = targetPkg
            overlayIsFocusMode = true
            pauseBackgroundMedia()
            handler.removeCallbacks(rePauseMediaRunnable)
            handler.postDelayed(rePauseMediaRunnable, 180L)
            handler.postDelayed(rePauseMediaRunnable, 600L)
            focusOverlayHandler.post(tick)
        } catch (_: Exception) {
            focusOverlayAnim?.cancel()
            focusOverlayAnim = null
            overlayView = null
            overlayPackage = null
            overlayIsFocusMode = false
        }
    }

    private fun hideOverlay() {
        releaseBackgroundMediaHold()
        focusOverlayHandler.removeCallbacksAndMessages(null)
        focusOverlayAnim?.cancel()
        focusOverlayAnim = null
        val view = overlayView ?: return
        try {
            windowManager.removeView(view)
        } catch (_: Exception) {
        }
        overlayView = null
        overlayPackage = null
        overlayIsFocusMode = false
    }

    private fun sendUserHome() {
        try {
            val home = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(home)
        } catch (_: Exception) {
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "App Lock Protection",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps pattern lock active on selected apps"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE
        )

        val lockNowIntent = Intent(this, AppLockService::class.java).apply {
            action = ACTION_LOCK_NOW
        }
        val lockNowPending = PendingIntent.getService(
            this,
            2,
            lockNowIntent,
            PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, AppLockService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE
        )

        val focusActive = FocusStore.hasActivePhoneLocks(this)
        val notifTitle = if (focusActive) "${getString(R.string.app_name)} Study Focus Active" else "${getString(R.string.app_name)} App Lock"
        val notifText = if (focusActive) "Distracting apps paused until study timer ends" else "Auto re-locks closed apps · Tap Lock Now anytime"
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_turbo)
            .setContentTitle(notifTitle)
            .setContentText(notifText)
            .setContentIntent(openPending)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(android.R.drawable.ic_lock_lock, "Lock Now", lockNowPending)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Pause", stopPending)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "nexora_applock"
        private const val NOTIFICATION_ID = 2042
        private const val POLL_INTERVAL_MS = 250L
        private const val JUST_UNLOCKED_GRACE_MS = 1_000L
        private const val RELOCK_2S_MS = 2_000L
        private const val RELOCK_30S_MS = 30_000L
        private const val RELOCK_2M_MS = 120_000L
        private const val EVENT_ACTIVITY_RESUMED = 1
        private const val EVENT_ACTIVITY_PAUSED = 2
        private const val EVENT_ACTIVITY_STOPPED = 23
        private const val EVENT_ACTIVITY_DESTROYED = 24
        private const val ACTION_STOP = "com.omnix.browser.ACTION_STOP_APPLOCK"
        private const val ACTION_LOCK_NOW = "com.omnix.browser.ACTION_LOCK_NOW"

        fun lockAllNow(context: Context) {
            try {
                val intent = Intent(context, AppLockService::class.java).apply {
                    action = ACTION_LOCK_NOW
                }
                context.startService(intent)
            } catch (_: Exception) {
            }
        }

        fun start(context: Context) {
            try {
                val intent = Intent(context, AppLockService::class.java)
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, AppLockService::class.java))
            } catch (_: Exception) {
            }
        }

        fun syncState(context: Context, store: BrowserStore) {
            val patternActive = store.externalAppLockEnabled &&
                store.hasAppLockPattern() &&
                store.getLockedPackages().isNotEmpty()
            val focusActive = FocusStore.hasActivePhoneLocks(context)
            val shouldRun = (patternActive || focusActive) &&
                AppLockPermissions.allRequiredGranted(context)
            if (shouldRun) {
                start(context)
            } else {
                stop(context)
            }
        }
    }
}
