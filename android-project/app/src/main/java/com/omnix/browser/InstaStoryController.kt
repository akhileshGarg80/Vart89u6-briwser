package com.omnix.browser

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SurfaceTexture
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.text.TextUtils
import android.util.TypedValue
import android.view.DragEvent
import android.view.Gravity
import android.view.MotionEvent
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewOutlineProvider
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

class InstaStoryController(
    private val activity: Activity,
    private val store: BrowserStore,
    private val overlayRoot: FrameLayout,
    private val onPickMedia: () -> Unit,
    private val onPickAudio: () -> Unit,
    private val onPauseBackgroundAudio: () -> Unit = {},
    private val onVisibilityChanged: () -> Unit
) {

    enum class LayerShape(val label: String) {
        NORMAL("Sharp"),
        ROUNDED("Round"),
        CIRCLE("Circle"),
        POLAROID("Polaroid")
    }

    enum class TextStyleMode {
        PILL_DARK, PILL_LIGHT, CLEAN, VERMILION
    }

    enum class LayerKind {
        PHOTO, VIDEO, TEXT, MUSIC_STICKER
    }

    private data class BgTheme(
        val id: String,
        val name: String,
        val startColor: Int,
        val endColor: Int,
        val lightText: Boolean
    )

    private data class MediaAsset(
        val id: String = UUID.randomUUID().toString(),
        val uri: Uri,
        val isVideo: Boolean,
        val aspect: Float,
        val durationMs: Long = 0L
    )

    private data class LayerSnapshot(
        val id: String,
        val kind: LayerKind,
        val uri: Uri?,
        val aspect: Float,
        val durationMs: Long,
        val trimStartMs: Long,
        val trimLengthMs: Long, // 0 = full
        val text: String,
        val textStyle: TextStyleMode,
        val cx: Float,
        val cy: Float,
        val widthFrac: Float,
        val scale: Float,
        val rotationDeg: Float,
        val flipX: Boolean,
        val shape: LayerShape
    )

    private inner class StoryLayer(
        val id: String = UUID.randomUUID().toString(),
        val kind: LayerKind,
        val uri: Uri? = null,
        var aspect: Float = 1f,
        var durationMs: Long = 0L,
        var trimStartMs: Long = 0L,
        var trimLengthMs: Long = 30_000L, // default 30s (0 = full)
        var text: String = "",
        var textStyle: TextStyleMode = TextStyleMode.PILL_DARK,
        var cx: Float = 0.5f,
        var cy: Float = 0.5f,
        var widthFrac: Float = 0.58f,
        var scale: Float = 1f,
        var rotationDeg: Float = 0f,
        var flipX: Boolean = false,
        var shape: LayerShape = LayerShape.NORMAL,
        var view: FrameLayout? = null,
        var mediaContent: View? = null,
        var textureView: TextureView? = null,
        var player: MediaPlayer? = null
    ) {
        fun snapshot() = LayerSnapshot(
            id, kind, uri, aspect, durationMs, trimStartMs, trimLengthMs,
            text, textStyle, cx, cy, widthFrac, scale, rotationDeg, flipX, shape
        )
    }

    private val bgThemes = listOf(
        BgTheme("obsidian", "Obsidian", Color.parseColor("#050507"), Color.parseColor("#181B26"), true),
        BgTheme("vermilion", "Vermilion", Color.parseColor("#FF4D2A"), Color.parseColor("#5F0F1B"), true),
        BgTheme("aurora", "Aurora", Color.parseColor("#0F172A"), Color.parseColor("#0D9488"), true),
        BgTheme("sunset", "Sunset", Color.parseColor("#F97316"), Color.parseColor("#6D28D9"), true),
        BgTheme("emerald", "Emerald", Color.parseColor("#065F46"), Color.parseColor("#022C22"), true),
        BgTheme("midnight", "Midnight", Color.parseColor("#1E1B4B"), Color.parseColor("#09090B"), true),
        BgTheme("blush", "Blush", Color.parseColor("#FB7185"), Color.parseColor("#4C0519"), true),
        BgTheme("pearl", "Pearl", Color.parseColor("#F8FAFC"), Color.parseColor("#CBD5E1"), false)
    )

    private val durationPresetsSec = listOf(15, 30, 60, 90, 0) // 0 = Full
    private val mainHandler = Handler(Looper.getMainLooper())
    private val trimLoopRunnable = object : Runnable {
        override fun run() {
            if (!isOpen) return
            // Loop local music strictly inside [musicStartMs, musicStartMs + musicLengthMs]
            val mp = musicPlayer
            if (mp != null && musicPrepared && musicPlaying && musicLengthMs > 0) {
                try {
                    val pos = mp.currentPosition
                    if (pos < musicStartMs - 200 || pos >= musicStartMs + musicLengthMs) {
                        mp.seekTo(musicStartMs)
                    }
                } catch (_: Exception) {
                }
            }
            // Loop every video layer strictly inside its own [trimStartMs, trimStartMs + trimLengthMs]
            layers.forEach { l ->
                if (l.kind == LayerKind.VIDEO) {
                    val p = l.player
                    if (p != null) {
                        try {
                            if (p.isPlaying) {
                                val pos = p.currentPosition.toLong()
                                val start = l.trimStartMs
                                val len = l.trimLengthMs
                                if (pos < start - 200 || (len > 0 && pos >= start + len)) {
                                    p.seekTo(start.toInt())
                                }
                            }
                        } catch (_: Exception) {
                        }
                    }
                }
            }
            mainHandler.postDelayed(this, 220L)
        }
    }

    var isOpen: Boolean = false
        private set

    private var currentBgIndex: Int = 0
    private var drawerMode: String = "media" // "media" | "music" | "trim" | "bg" | "layouts"
    private var isPreviewMode: Boolean = false
    private var isExporting: Boolean = false

    // Strict Audio Priority Rule:
    // - If musicUri != null -> ALL videos auto-muted (0f), ALL keep playing visually, ONLY Music plays!
    // - Else if no music -> ALL videos play visually, ONLY activeAudioVideoId plays sound (or null = mute all)!
    private var activeAudioVideoId: String? = null

    // Local Music State (Instagram-style start + duration)
    private var musicUri: Uri? = null
    private var musicTitle: String = ""
    private var musicThumbUrl: String = ""
    private var musicPlayer: MediaPlayer? = null
    private var musicPrepared: Boolean = false
    private var musicPlaying: Boolean = false
    private var musicDurationMs: Int = 0
    private var musicStartMs: Int = 0
    private var musicLengthMs: Int = 30_000 // default 30s (0 = full)
    private var showMusicSticker: Boolean = false // hidden by default: music plays cleanly without blocking canvas
    private var onlineMusicFile: File? = null
    private var isFetchingOnlineMusic: Boolean = false

    private val pickedAssets = mutableListOf<MediaAsset>()
    private val thumbCache = mutableMapOf<String, Bitmap>()
    private val previewCache = mutableMapOf<String, Bitmap>()
    private val layers = mutableListOf<StoryLayer>()
    private val undoStack = ArrayDeque<List<LayerSnapshot>>()
    private var selectedLayerId: String? = null

    private var built = false
    private lateinit var rootLayout: LinearLayout
    private lateinit var topBar: LinearLayout
    private lateinit var btnBack: ImageButton
    private lateinit var btnUndo: TextView
    private lateinit var btnText: TextView
    private lateinit var btnMusic: TextView
    private lateinit var btnBg: TextView
    private lateinit var btnLayouts: TextView
    private lateinit var btnAuto: TextView
    private lateinit var btnPreview: TextView
    private lateinit var btnNext: TextView
    private lateinit var btnDownload: TextView
    private var autoStudioBackHandler: (() -> Boolean)? = null
    private lateinit var stageContainer: FrameLayout
    private lateinit var stageFrame: FrameLayout
    private lateinit var emptyHintView: LinearLayout
    private lateinit var snapLineX: View
    private lateinit var snapLineY: View
    private lateinit var trashPill: TextView
    private lateinit var selectionBox: FrameLayout
    private lateinit var cornerKnob: View
    private lateinit var layerToolbar: LinearLayout
    private lateinit var btnShape: TextView
    private lateinit var btnTrim: TextView
    private lateinit var btnSound: TextView
    private lateinit var btnEditText: TextView
    private lateinit var trayPanel: LinearLayout
    private lateinit var drawerHeader: TextView
    private lateinit var drawerAction: TextView
    private lateinit var drawerBody: LinearLayout

    // Gesture state
    private var activeLayer: StoryLayer? = null
    private var gestureMode: Int = 0
    private var lastX: Float = 0f
    private var lastY: Float = 0f
    private var startDist: Float = 1f
    private var startAngle: Float = 0f
    private var origScale: Float = 1f
    private var origRot: Float = 0f
    private var lastMidX: Float = 0f
    private var lastMidY: Float = 0f
    private var overTrash: Boolean = false

    private fun dp(value: Int): Int =
        (value * activity.resources.displayMetrics.density).toInt()

    private fun dpF(value: Float): Float =
        value * activity.resources.displayMetrics.density

    private fun isLight(): Boolean = !store.darkMode

    private fun selectedLayer(): StoryLayer? = layers.find { it.id == selectedLayerId }
    private fun hasMusic(): Boolean = musicUri != null
    private fun hasVideo(): Boolean = layers.any { it.kind == LayerKind.VIDEO }
    private fun willExportVideo(): Boolean = hasVideo() || hasMusic()

    private fun stageW(): Int = if (::stageFrame.isInitialized && stageFrame.width > 0) stageFrame.width else dp(260)
    private fun stageH(): Int = if (::stageFrame.isInitialized && stageFrame.height > 0) stageFrame.height else dp(462)

    private fun computeExportDurationMs(): Long {
        if (hasMusic()) {
            val total = max(1000, musicDurationMs).toLong()
            val avail = max(1000L, total - musicStartMs.toLong())
            return if (musicLengthMs > 0) min(musicLengthMs.toLong(), avail) else min(300_000L, avail)
        }
        val vids = layers.filter { it.kind == LayerKind.VIDEO }
        if (vids.isNotEmpty()) {
            val owner = vids.find { it.id == activeAudioVideoId } ?: vids.first()
            val avail = max(1000L, max(1000L, owner.durationMs) - owner.trimStartMs)
            val len = if (owner.trimLengthMs > 0L) owner.trimLengthMs else min(300_000L, avail)
            return min(len, avail)
        }
        return 0L
    }

    /**
     * Enforces exact audio rule on every video player:
     * - If Music is added -> ALL videos muted (0f), ALL keep playing visually
     * - If NO Music -> ONLY activeAudioVideoId plays sound (1f), rest muted (0f)
     */
    private fun syncVideoAudioVolumes() {
        val musicOn = hasMusic()
        layers.forEach { l ->
            if (l.kind == LayerKind.VIDEO) {
                val vol = if (!musicOn && l.id == activeAudioVideoId) 1f else 0f
                try {
                    l.player?.setVolume(vol, vol)
                } catch (_: Exception) {
                }
            }
        }
        updateSaveButtonLabel()
        updateDrawerStatusHint()
    }

    private fun updateDrawerStatusHint() {
        if (!built || drawerMode != "media") return
        drawerAction.text = when {
            hasMusic() -> "♫ Music ON · Videos muted"
            hasVideo() -> "Saves ${max(1L, computeExportDurationMs() / 1000L)}s MP4"
            else -> "Drag to place · Photo & Video"
        }
    }

    private fun updateSaveButtonLabel() {
        if (!built || isExporting) return
        btnDownload.text = if (willExportVideo()) "Video" else "Photo"
    }

    fun openOverlay() {
        if (!built) buildUi()
        isOpen = true
        activity.volumeControlStream = AudioManager.STREAM_MUSIC
        overlayRoot.visibility = View.VISIBLE
        overlayRoot.bringToFront()
        refreshTheme()
        resumeAllPlayback()
        syncVideoAudioVolumes()
        renderDrawer()
        updateEmptyState()
        updateSelectionUi()
        updateLayerToolbar()
        mainHandler.removeCallbacks(trimLoopRunnable)
        mainHandler.post(trimLoopRunnable)
        onVisibilityChanged()
    }

    fun handleBack(): Boolean {
        if (!isOpen) return false
        val autoBack = autoStudioBackHandler
        if (autoBack != null && autoBack()) {
            return true
        }
        if (isPreviewMode) {
            togglePreviewMode(false)
            return true
        }
        mainHandler.removeCallbacks(trimLoopRunnable)
        pauseAllPlayback()
        isOpen = false
        overlayRoot.visibility = View.GONE
        onVisibilityChanged()
        return true
    }

    private fun pauseAllPlayback() {
        layers.forEach { l ->
            try {
                if (l.player?.isPlaying == true) l.player?.pause()
            } catch (_: Exception) {
            }
        }
        try {
            if (musicPlayer?.isPlaying == true) {
                musicPlayer?.pause()
                musicPlaying = false
            }
        } catch (_: Exception) {
        }
    }

    private fun resumeAllPlayback() {
        layers.forEach { l ->
            try {
                if (l.kind == LayerKind.VIDEO && l.player != null && l.player?.isPlaying == false) {
                    l.player?.start()
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun pushUndo() {
        undoStack.addLast(layers.map { it.snapshot() })
        if (undoStack.size > 18) undoStack.removeFirst()
    }

    private fun performUndo() {
        if (undoStack.isEmpty()) {
            Toast.makeText(activity, "Nothing to undo", Toast.LENGTH_SHORT).show()
            return
        }
        val prev = undoStack.removeLast()
        releaseAllVideoPlayers()
        layers.clear()
        stageFrame.removeAllViews()
        reAddChromeLayers()
        prev.forEach { snap ->
            val l = StoryLayer(
                id = snap.id, kind = snap.kind, uri = snap.uri, aspect = snap.aspect,
                durationMs = snap.durationMs, trimStartMs = snap.trimStartMs, trimLengthMs = snap.trimLengthMs,
                text = snap.text, textStyle = snap.textStyle, cx = snap.cx, cy = snap.cy,
                widthFrac = snap.widthFrac, scale = snap.scale, rotationDeg = snap.rotationDeg,
                flipX = snap.flipX, shape = snap.shape
            )
            layers.add(l)
            attachLayerView(l)
        }
        val firstVid = layers.firstOrNull { it.kind == LayerKind.VIDEO }
        activeAudioVideoId = firstVid?.id
        selectedLayerId = null
        syncVideoAudioVolumes()
        bringChromeAboveLayers()
        updateEmptyState()
        updateSelectionUi()
        updateLayerToolbar()
    }

    private fun releaseAllVideoPlayers() {
        layers.forEach { l ->
            try {
                l.player?.stop()
                l.player?.release()
            } catch (_: Exception) {
            }
            l.player = null
        }
    }

    /**
     * Adds picked photos & videos ONLY to the bottom "All Media" tray!
     */
    fun onMediaPicked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        Thread {
            var addedCount = 0
            uris.forEach { uri ->
                try {
                    activity.contentResolver.takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: Exception) {
                }
                val key = uri.toString()
                if (pickedAssets.any { it.uri.toString() == key }) return@forEach

                val mime = activity.contentResolver.getType(uri) ?: ""
                val isVideo = mime.startsWith("video/")
                val asset = if (isVideo) {
                    val info = readVideoInfo(uri)
                    if (info.thumb != null) thumbCache[key] = info.thumb
                    MediaAsset(uri = uri, isVideo = true, aspect = info.aspect, durationMs = info.durationMs)
                } else {
                    val aspect = readImageAspect(uri)
                    val thumb = decodeSampledBitmap(uri, 220)
                    val prev = decodeSampledBitmap(uri, 860)
                    if (thumb != null) thumbCache[key] = thumb
                    if (prev != null) previewCache[key] = prev
                    MediaAsset(uri = uri, isVideo = false, aspect = aspect)
                }
                synchronized(this) { pickedAssets.add(asset) }
                addedCount++
            }
            activity.runOnUiThread {
                drawerMode = "media"
                if (built && isOpen) renderDrawer()
                Toast.makeText(activity, "$addedCount added to bottom tray · Drag onto story!", Toast.LENGTH_SHORT).show()
            }
        }.start()
    }

    fun onAudioPicked(uri: Uri) {
        cleanupOnlineMusicFile()
        val name = queryDisplayName(uri) ?: "Local Song"
        musicUri = uri
        musicTitle = name.replace(Regex("\\.(mp3|m4a|wav|aac|ogg|flac)$", RegexOption.IGNORE_CASE), "")
        musicStartMs = 0
        musicLengthMs = 30_000
        prepareLocalMusic(uri, autoPlay = true)
        drawerMode = "music"
        syncVideoAudioVolumes()
        if (built) {
            renderDrawer()
            ensureMusicStickerState()
        }
        Toast.makeText(activity, "Music ON · All videos auto-muted", Toast.LENGTH_SHORT).show()
    }

    private fun cleanupOnlineMusicFile() {
        try {
            onlineMusicFile?.let { if (it.exists()) it.delete() }
        } catch (_: Exception) {
        }
        onlineMusicFile = null
    }

    fun onAudioPermissionResult(granted: Boolean) {
        InstaStoryMusicUi.notifyAudioPermissionResult(granted)
    }

    private fun prepareLocalMusic(uri: Uri, autoPlay: Boolean, onPreparedOnce: (() -> Unit)? = null) {
        try {
            musicPlayer?.release()
        } catch (_: Exception) {
        }
        musicPrepared = false
        musicPlaying = false
        try {
            musicPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(activity, uri)
                isLooping = true
                setVolume(1f, 1f)
                setOnPreparedListener { mp ->
                    musicPrepared = true
                    musicDurationMs = max(1000, mp.duration)
                    if (musicStartMs in 1 until musicDurationMs) mp.seekTo(musicStartMs)
                    mp.setVolume(1f, 1f)
                    if (autoPlay && isOpen) {
                        mp.start()
                        musicPlaying = true
                    }
                    activity.runOnUiThread {
                        if (built && drawerMode == "music") renderDrawer()
                        onPreparedOnce?.invoke()
                    }
                }
                setOnErrorListener { _, _, _ ->
                    activity.runOnUiThread {
                        Toast.makeText(activity, "Could not play audio file", Toast.LENGTH_SHORT).show()
                    }
                    true
                }
                prepareAsync()
            }
        } catch (e: Exception) {
            Toast.makeText(activity, "Audio load failed: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun ensureMusicStickerState() {
        val existing = layers.find { it.kind == LayerKind.MUSIC_STICKER }
        if (musicUri != null && showMusicSticker) {
            if (existing == null) {
                val l = StoryLayer(kind = LayerKind.MUSIC_STICKER, text = musicTitle.ifBlank { "Local Music" }, cx = 0.5f, cy = 0.16f, widthFrac = 0.68f)
                layers.add(l)
                attachLayerView(l)
                l.view?.bringToFront()
                bringChromeAboveLayers()
            } else {
                existing.text = musicTitle.ifBlank { "Local Music" }
                updateTextLayerVisual(existing)
                layers.remove(existing)
                layers.add(existing)
                existing.view?.bringToFront()
                bringChromeAboveLayers()
            }
        } else if (existing != null) {
            removeLayer(existing, saveUndo = false)
        }
        updateEmptyState()
        updateSaveButtonLabel()
    }

    private data class VideoInfo(val aspect: Float, val durationMs: Long, val thumb: Bitmap?)

    private fun readVideoInfo(uri: Uri): VideoInfo {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(activity, uri)
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toFloatOrNull() ?: 9f
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toFloatOrNull() ?: 16f
            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val aspect = if (rot == 90 || rot == 270) (h / max(1f, w)) else (w / max(1f, h))
            val frame = retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            val scaledThumb = if (frame != null) {
                val r = min(220f / frame.width, 220f / frame.height)
                if (r < 1f) Bitmap.createScaledBitmap(frame, max(1, (frame.width * r).toInt()), max(1, (frame.height * r).toInt()), true).also {
                    if (it != frame) frame.recycle()
                } else frame
            } else null
            VideoInfo(aspect.coerceIn(0.4f, 2.5f), dur, scaledThumb)
        } catch (_: Exception) {
            VideoInfo(9f / 16f, 0L, null)
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun readImageAspect(uri: Uri): Float {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            activity.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth > 0 && bounds.outHeight > 0) (bounds.outWidth.toFloat() / bounds.outHeight.toFloat()).coerceIn(0.35f, 3f) else 1f
        } catch (_: Exception) { 1f }
    }

    private fun decodeSampledBitmap(uri: Uri, maxDim: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            activity.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) sample *= 2
            activity.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
        } catch (_: Exception) { null }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            activity.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) { null }
    }

    private fun formatDuration(ms: Long): String {
        val totalSec = max(0L, ms / 1000L)
        return String.format("%d:%02d", totalSec / 60L, totalSec % 60L)
    }

    private fun buildUi() {
        built = true
        overlayRoot.removeAllViews()

        rootLayout = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }

        // Top Bar
        topBar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(11), dp(10), dp(7))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        btnBack = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_nav_close)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(9), dp(9), dp(9), dp(9))
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
            setOnClickListener { handleBack() }
        }

        val midTools = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        btnUndo = makeTopPill("↺") { performUndo() }
        btnText = makeTopPill("Aa") { promptTextDialog(null) }
        btnMusic = makeTopPill("♫") {
            openStoryMusicPicker()
        }
        btnBg = makeTopPill("BG") {
            drawerMode = if (drawerMode == "bg") "media" else "bg"
            renderDrawer()
        }
        btnLayouts = makeTopPill("Grid") {
            drawerMode = if (drawerMode == "layouts") "media" else "layouts"
            renderDrawer()
        }
        btnAuto = TextView(activity).apply {
            text = "✦ Auto"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(9), dp(6), dp(9), dp(6))
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.parseColor("#F97316"), Color.parseColor("#EC4899"))
            ).apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(3)
                marginEnd = dp(3)
            }
            isClickable = true
            isFocusable = true
            setOnClickListener { openAutoDesignStudio() }
        }
        btnPreview = makeTopPill("▶") { togglePreviewMode(!isPreviewMode) }
        midTools.addView(btnUndo)
        midTools.addView(btnText)
        midTools.addView(btnMusic)
        midTools.addView(btnBg)
        midTools.addView(btnLayouts)
        midTools.addView(btnAuto)
        midTools.addView(btnPreview)

        btnDownload = TextView(activity).apply {
            text = "Photo"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(7), dp(12), dp(7))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
                setColor(Color.parseColor("#FF4D2A"))
            }
            isClickable = true
            isFocusable = true
            setOnClickListener { handleSmartExport() }
        }

        btnNext = TextView(activity).apply {
            text = "Next"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(7), dp(10), dp(7))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
                setColor(Color.parseColor("#24FFFFFF"))
                setStroke(dp(1), Color.parseColor("#33FFFFFF"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(6) }
            isClickable = true
            isFocusable = true
            setOnClickListener { confirmResetForNextStory() }
        }

        val midToolsScroll = HorizontalScrollView(activity).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(4)
                marginEnd = dp(4)
            }
        }
        midTools.layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        )
        midToolsScroll.addView(midTools)

        topBar.addView(btnBack)
        topBar.addView(midToolsScroll)
        topBar.addView(btnNext)
        topBar.addView(btnDownload)
        rootLayout.addView(topBar)

        // Stage
        stageContainer = FrameLayout(activity).apply {
            setPadding(dp(12), dp(2), dp(12), dp(4))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }

        stageFrame = FrameLayout(activity).apply {
            clipToOutline = true
            clipChildren = true
            elevation = dp(8).toFloat()
            layoutParams = FrameLayout.LayoutParams(dp(260), dp(462), Gravity.CENTER)
        }

        initChromeViews()
        reAddChromeLayers()
        setupStageInteractions()

        stageContainer.addView(stageFrame)
        stageContainer.addOnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
            val availW = right - left - dp(20)
            val availH = bottom - top - dp(6)
            if (availW > 80 && availH > 120) {
                var cardH = availH
                var cardW = (cardH * 9f / 16f).toInt()
                if (cardW > availW) {
                    cardW = availW
                    cardH = (cardW * 16f / 9f).toInt()
                }
                val lp = stageFrame.layoutParams as FrameLayout.LayoutParams
                if (lp.width != cardW || lp.height != cardH) {
                    lp.width = cardW
                    lp.height = cardH
                    lp.gravity = Gravity.CENTER
                    stageFrame.layoutParams = lp
                    stageFrame.post {
                        layers.forEach { applyLayerTransform(it) }
                        updateSelectionUi()
                    }
                }
            }
        }
        rootLayout.addView(stageContainer)

        // Contextual Layer Toolbar
        layerToolbar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(5), dp(8), dp(5))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        btnShape = makeActionChip("Round") {
            val l = selectedLayer() ?: return@makeActionChip
            pushUndo()
            l.shape = LayerShape.values()[(l.shape.ordinal + 1) % LayerShape.values().size]
            applyLayerShapeAndSize(l)
            applyLayerTransform(l)
            updateSelectionUi()
            updateLayerToolbar()
        }
        btnTrim = makeActionChip("30s") {
            drawerMode = if (drawerMode == "trim") "media" else "trim"
            renderDrawer()
        }
        btnSound = makeActionChip("Sound") {
            val l = selectedLayer() ?: return@makeActionChip
            if (l.kind != LayerKind.VIDEO) return@makeActionChip
            if (hasMusic()) {
                Toast.makeText(activity, "Music is ON · All videos auto-muted", Toast.LENGTH_SHORT).show()
                return@makeActionChip
            }
            activeAudioVideoId = if (activeAudioVideoId == l.id) null else l.id
            syncVideoAudioVolumes()
            updateLayerToolbar()
        }
        btnEditText = makeActionChip("Edit") {
            val l = selectedLayer() ?: return@makeActionChip
            if (l.kind == LayerKind.TEXT) promptTextDialog(l)
        }
        val btnFlip = makeActionChip("Flip") {
            val l = selectedLayer() ?: return@makeActionChip
            l.flipX = !l.flipX
            l.mediaContent?.scaleX = if (l.flipX) -1f else 1f
        }
        val btnTop = makeActionChip("Top") {
            val l = selectedLayer() ?: return@makeActionChip
            layers.remove(l)
            layers.add(l)
            l.view?.bringToFront()
            bringChromeAboveLayers()
        }
        val btnCopy = makeActionChip("Copy") {
            val l = selectedLayer() ?: return@makeActionChip
            pushUndo()
            val dup = StoryLayer(
                kind = l.kind, uri = l.uri, aspect = l.aspect,
                durationMs = l.durationMs, trimStartMs = l.trimStartMs, trimLengthMs = l.trimLengthMs,
                text = l.text, textStyle = l.textStyle,
                cx = (l.cx + 0.06f).coerceAtMost(0.88f), cy = (l.cy + 0.05f).coerceAtMost(0.88f),
                widthFrac = l.widthFrac, scale = l.scale, rotationDeg = l.rotationDeg + 4f,
                flipX = l.flipX, shape = l.shape
            )
            layers.add(dup)
            attachLayerView(dup)
            selectedLayerId = dup.id
            bringChromeAboveLayers()
            updateSelectionUi()
            updateLayerToolbar()
        }
        val btnDel = makeActionChip("Del", Color.parseColor("#38E11D48"), Color.parseColor("#FB7185")) {
            val l = selectedLayer() ?: return@makeActionChip
            removeLayer(l, saveUndo = true)
        }

        layerToolbar.addView(btnShape)
        layerToolbar.addView(btnTrim)
        layerToolbar.addView(btnSound)
        layerToolbar.addView(btnEditText)
        layerToolbar.addView(btnFlip)
        layerToolbar.addView(btnTop)
        layerToolbar.addView(btnCopy)
        layerToolbar.addView(btnDel)
        rootLayout.addView(layerToolbar)

        // Bottom Drawer
        trayPanel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(9), dp(12), dp(14))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        val headerRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(7) }
        }
        drawerHeader = TextView(activity).apply {
            text = "All Media (0)"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        drawerAction = TextView(activity).apply {
            text = "Drag onto story · Pinch & twist"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            setTextColor(Color.parseColor("#8A8F9D"))
            setOnClickListener {
                if (drawerMode != "media") {
                    drawerMode = "media"
                    renderDrawer()
                }
            }
        }
        headerRow.addView(drawerHeader)
        headerRow.addView(drawerAction)
        trayPanel.addView(headerRow)

        drawerBody = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        trayPanel.addView(drawerBody)

        rootLayout.addView(trayPanel)
        overlayRoot.addView(rootLayout)
        refreshTheme()
    }

    private fun initChromeViews() {
        emptyHintView = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            addView(TextView(activity).apply {
                text = "Add photos or videos below"
                setTextColor(Color.parseColor("#CCFFFFFF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTypeface(typeface, Typeface.BOLD)
                gravity = Gravity.CENTER
            })
            addView(TextView(activity).apply {
                text = "Photos → JPG · Video/Music → MP4"
                setTextColor(Color.parseColor("#80FFFFFF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                gravity = Gravity.CENTER
                setPadding(0, dp(4), 0, 0)
            })
        }

        snapLineX = View(activity).apply {
            setBackgroundColor(Color.parseColor("#E6FF4D2A"))
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(dp(2), FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER_HORIZONTAL)
        }
        snapLineY = View(activity).apply {
            setBackgroundColor(Color.parseColor("#E6FF4D2A"))
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dp(2), Gravity.CENTER_VERTICAL)
        }

        trashPill = TextView(activity).apply {
            text = "Drop to delete"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(8), dp(16), dp(8))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
                setColor(Color.parseColor("#CC000000"))
            }
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(14) }
        }

        selectionBox = FrameLayout(activity).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10).toFloat()
                setColor(Color.TRANSPARENT)
                setStroke(dp(2), Color.WHITE, dp(6).toFloat(), dp(4).toFloat())
            }
            visibility = View.GONE
        }

        cornerKnob = View(activity).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#FF4D2A"))
                setStroke(dp(2), Color.WHITE)
            }
            elevation = dp(4).toFloat()
            visibility = View.GONE
        }
    }

    private fun reAddChromeLayers() {
        stageFrame.addView(emptyHintView)
        stageFrame.addView(snapLineX)
        stageFrame.addView(snapLineY)
        stageFrame.addView(selectionBox)
        stageFrame.addView(cornerKnob)
        stageFrame.addView(trashPill)
    }

    private fun bringChromeAboveLayers() {
        snapLineX.bringToFront()
        snapLineY.bringToFront()
        selectionBox.bringToFront()
        cornerKnob.bringToFront()
        trashPill.bringToFront()
    }

    private fun updateEmptyState() {
        if (!built) return
        emptyHintView.visibility = if (layers.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun togglePreviewMode(preview: Boolean) {
        isPreviewMode = preview
        if (preview) {
            selectedLayerId = null
            updateSelectionUi()
            layerToolbar.visibility = View.GONE
            trayPanel.visibility = View.GONE
            btnPreview.text = "■"
        } else {
            trayPanel.visibility = View.VISIBLE
            btnPreview.text = "▶"
        }
    }

    private fun makeTopPill(label: String, onClick: () -> Unit): TextView = TextView(activity).apply {
        text = label
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER
        setPadding(dp(8), dp(6), dp(8), dp(6))
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(2)
            marginEnd = dp(2)
        }
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
    }

    private fun makeActionChip(label: String, bgColor: Int = Color.parseColor("#1A1E28"), fgColor: Int = Color.WHITE, onClick: () -> Unit): TextView = TextView(activity).apply {
        text = label
        setTextColor(fgColor)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
        setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER
        setPadding(dp(5), dp(6), dp(5), dp(6))
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(8).toFloat()
            setColor(bgColor)
        }
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(2)
            marginEnd = dp(2)
        }
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
    }

    private fun updateLayerToolbar() {
        if (!built) return
        val sel = selectedLayer()
        if (sel == null || isPreviewMode) {
            layerToolbar.visibility = View.GONE
        } else {
            layerToolbar.visibility = View.VISIBLE
            val isMedia = sel.kind == LayerKind.PHOTO || sel.kind == LayerKind.VIDEO
            val isVid = sel.kind == LayerKind.VIDEO
            btnShape.visibility = if (isMedia) View.VISIBLE else View.GONE
            btnShape.text = sel.shape.label
            btnTrim.visibility = if (isVid) View.VISIBLE else View.GONE
            btnTrim.text = if (sel.trimLengthMs <= 0L) "Full" else "${sel.trimLengthMs / 1000L}s"
            btnSound.visibility = if (isVid) View.VISIBLE else View.GONE
            val ownsSound = !hasMusic() && activeAudioVideoId == sel.id
            btnSound.text = if (ownsSound) "Sound" else "Muted"
            btnSound.setTextColor(if (ownsSound) Color.parseColor("#FF6B4D") else Color.parseColor("#A1A1AA"))
            btnEditText.visibility = if (sel.kind == LayerKind.TEXT) View.VISIBLE else View.GONE
        }
    }

    private fun attachLayerView(layer: StoryLayer) {
        val wrapper = FrameLayout(activity).apply {
            clipToOutline = true
            clipChildren = true
            pivotX = 0f
            pivotY = 0f
        }

        when (layer.kind) {
            LayerKind.PHOTO -> {
                val iv = ImageView(activity).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    layer.uri?.let { u ->
                        val bmp = previewCache[u.toString()] ?: thumbCache[u.toString()]
                        if (bmp != null) setImageBitmap(bmp)
                    }
                    layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
                }
                layer.mediaContent = iv
                wrapper.addView(iv)
            }
            LayerKind.VIDEO -> {
                val tv = TextureView(activity).apply {
                    layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
                }
                layer.textureView = tv
                layer.mediaContent = tv
                wrapper.addView(tv)
                tv.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                        val u = layer.uri ?: return
                        try {
                            layer.player?.release()
                        } catch (_: Exception) {
                        }
                        layer.player = null
                        try {
                            val mp = MediaPlayer().apply {
                                setAudioAttributes(
                                    AudioAttributes.Builder()
                                        .setUsage(AudioAttributes.USAGE_MEDIA)
                                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                                        .build()
                                )
                                setSurface(Surface(st))
                                setDataSource(activity, u)
                                isLooping = true
                                val initVol = if (!hasMusic() && layer.id == activeAudioVideoId) 1f else 0f
                                setVolume(initVol, initVol)
                                setOnPreparedListener { p ->
                                    if (layer.trimStartMs > 0L) p.seekTo(layer.trimStartMs.toInt())
                                    val liveVol = if (!hasMusic() && layer.id == activeAudioVideoId) 1f else 0f
                                    p.setVolume(liveVol, liveVol)
                                    if (isOpen) p.start()
                                    activity.runOnUiThread {
                                        syncVideoAudioVolumes()
                                        updateLayerToolbar()
                                    }
                                }
                                setOnErrorListener { _, _, _ -> true }
                                prepareAsync()
                            }
                            layer.player = mp
                        } catch (_: Exception) {
                        }
                    }
                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                        try {
                            layer.player?.stop()
                            layer.player?.release()
                        } catch (_: Exception) {
                        }
                        layer.player = null
                        return true
                    }
                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                }
            }
            LayerKind.TEXT, LayerKind.MUSIC_STICKER -> {
                val tv = TextView(activity).apply {
                    setTypeface(typeface, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                    layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
                }
                layer.mediaContent = tv
                wrapper.addView(tv)
            }
        }

        layer.view = wrapper
        stageFrame.addView(wrapper)
        applyLayerShapeAndSize(layer)
        applyLayerTransform(layer)
        wrapper.post {
            if (layer.view === wrapper) {
                applyLayerTransform(layer)
                if (selectedLayerId == layer.id) updateSelectionUi()
            }
        }
        bringChromeAboveLayers()
    }

    private fun updateTextLayerVisual(layer: StoryLayer) {
        val tv = layer.mediaContent as? TextView ?: return
        if (layer.kind == LayerKind.MUSIC_STICKER) {
            tv.text = "♫  ${layer.text}"
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            tv.setTextColor(Color.WHITE)
            tv.setPadding(dp(13), dp(8), dp(13), dp(8))
            tv.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
                setColor(Color.parseColor("#D90A0C12"))
                setStroke(dp(1), Color.parseColor("#55FF4D2A"))
            }
        } else {
            tv.text = layer.text
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            tv.setPadding(dp(13), dp(7), dp(13), dp(7))
            when (layer.textStyle) {
                TextStyleMode.PILL_LIGHT -> {
                    tv.setTextColor(Color.parseColor("#09090B"))
                    tv.background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(12).toFloat()
                        setColor(Color.parseColor("#EBFFFFFF"))
                    }
                }
                TextStyleMode.VERMILION -> {
                    tv.setTextColor(Color.WHITE)
                    tv.background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(12).toFloat()
                        setColor(Color.parseColor("#FF4D2A"))
                    }
                }
                TextStyleMode.CLEAN -> {
                    tv.setTextColor(Color.WHITE)
                    tv.background = null
                    tv.setShadowLayer(dpF(6f), 0f, dpF(2f), Color.BLACK)
                }
                TextStyleMode.PILL_DARK -> {
                    tv.setTextColor(Color.WHITE)
                    tv.background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(12).toFloat()
                        setColor(Color.parseColor("#CC0A0C12"))
                    }
                }
            }
        }
    }

    private fun applyLayerShapeAndSize(layer: StoryLayer) {
        val wrapper = layer.view ?: return
        val sw = stageW().toFloat()
        if (layer.kind == LayerKind.TEXT || layer.kind == LayerKind.MUSIC_STICKER) {
            updateTextLayerVisual(layer)
            wrapper.layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT)
            wrapper.setPadding(0, 0, 0, 0)
            wrapper.background = null
            wrapper.outlineProvider = ViewOutlineProvider.BACKGROUND
            return
        }

        val aspect = if (layer.shape == LayerShape.CIRCLE) 1f else layer.aspect
        val w = max(dp(44), (layer.widthFrac * sw).toInt())
        val h = max(dp(44), (w / aspect).toInt())
        val content = layer.mediaContent

        when (layer.shape) {
            LayerShape.POLAROID -> {
                val pad = max(dp(5), (w * 0.055f).toInt())
                val bot = max(dp(18), (w * 0.19f).toInt())
                wrapper.layoutParams = FrameLayout.LayoutParams(w + pad * 2, h + pad + bot)
                wrapper.setPadding(pad, pad, pad, bot)
                wrapper.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 0f
                    setColor(Color.WHITE)
                }
                wrapper.elevation = dp(6).toFloat()
                wrapper.clipToOutline = false
                content?.outlineProvider = ViewOutlineProvider.BACKGROUND
            }
            LayerShape.CIRCLE -> {
                wrapper.layoutParams = FrameLayout.LayoutParams(w, w)
                wrapper.setPadding(dp(2), dp(2), dp(2), dp(2))
                wrapper.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.WHITE)
                }
                wrapper.elevation = dp(5).toFloat()
                wrapper.clipToOutline = true
                wrapper.outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: Outline) {
                        outline.setOval(0, 0, view.width, view.height)
                    }
                }
            }
            else -> {
                val rad = if (layer.shape == LayerShape.ROUNDED) min(w, h) * 0.11f else 0f
                wrapper.layoutParams = FrameLayout.LayoutParams(w, h)
                wrapper.setPadding(0, 0, 0, 0)
                wrapper.background = null
                wrapper.elevation = dp(5).toFloat()
                if (rad > 0f) {
                    wrapper.clipToOutline = true
                    wrapper.outlineProvider = object : ViewOutlineProvider() {
                        override fun getOutline(view: View, outline: Outline) {
                            outline.setRoundRect(0, 0, view.width, view.height, rad)
                        }
                    }
                } else {
                    wrapper.clipToOutline = true
                    wrapper.outlineProvider = ViewOutlineProvider.BOUNDS
                }
            }
        }
        content?.scaleX = if (layer.flipX) -1f else 1f
    }

    private fun applyLayerTransform(layer: StoryLayer) {
        val v = layer.view ?: return
        val sw = stageW().toFloat()
        val sh = stageH().toFloat()
        val lw = if (v.width > 0) v.width.toFloat() else (v.layoutParams.width.takeIf { it > 0 }?.toFloat() ?: sw * layer.widthFrac)
        val lh = if (v.height > 0) v.height.toFloat() else (v.layoutParams.height.takeIf { it > 0 }?.toFloat() ?: lw / layer.aspect)
        v.pivotX = lw / 2f
        v.pivotY = lh / 2f
        v.translationX = layer.cx * sw - lw / 2f
        v.translationY = layer.cy * sh - lh / 2f
        v.scaleX = layer.scale
        v.scaleY = layer.scale
        v.rotation = layer.rotationDeg
    }

    private fun updateSelectionUi() {
        val sel = selectedLayer()
        val v = sel?.view
        if (sel == null || v == null || isPreviewMode) {
            selectionBox.visibility = View.GONE
            cornerKnob.visibility = View.GONE
            return
        }
        val sw = stageW().toFloat()
        val sh = stageH().toFloat()
        val lw = if (v.width > 0) v.width.toFloat() else (v.layoutParams.width.takeIf { it > 0 }?.toFloat() ?: dp(140).toFloat())
        val lh = if (v.height > 0) v.height.toFloat() else (v.layoutParams.height.takeIf { it > 0 }?.toFloat() ?: dp(80).toFloat())
        val boxW = (lw * sel.scale + dp(10)).toInt()
        val boxH = (lh * sel.scale + dp(10)).toInt()
        val curLp = selectionBox.layoutParams as? FrameLayout.LayoutParams
        if (curLp == null || curLp.width != boxW || curLp.height != boxH) {
            selectionBox.layoutParams = FrameLayout.LayoutParams(boxW, boxH)
        }
        selectionBox.pivotX = boxW / 2f
        selectionBox.pivotY = boxH / 2f
        selectionBox.translationX = sel.cx * sw - boxW / 2f
        selectionBox.translationY = sel.cy * sh - boxH / 2f
        selectionBox.rotation = sel.rotationDeg
        selectionBox.visibility = View.VISIBLE

        val knobSize = dp(24)
        val knobLp = cornerKnob.layoutParams as? FrameLayout.LayoutParams
        if (knobLp == null || knobLp.width != knobSize || knobLp.height != knobSize) {
            cornerKnob.layoutParams = FrameLayout.LayoutParams(knobSize, knobSize)
        }
        val rx = boxW / 2f
        val ry = boxH / 2f
        val rad = sel.rotationDeg * PI / 180.0
        cornerKnob.translationX = sel.cx * sw + (rx * cos(rad) - ry * sin(rad)).toFloat() - knobSize / 2f
        cornerKnob.translationY = sel.cy * sh + (rx * sin(rad) + ry * cos(rad)).toFloat() - knobSize / 2f
        cornerKnob.visibility = View.VISIBLE
        bringChromeAboveLayers()
    }

    private fun setupStageInteractions() {
        stageFrame.setOnDragListener { _, event ->
            when (event.action) {
                DragEvent.ACTION_DRAG_STARTED -> true
                DragEvent.ACTION_DRAG_ENTERED -> {
                    stageFrame.background = makeStageGradient(highlight = true)
                    true
                }
                DragEvent.ACTION_DRAG_EXITED, DragEvent.ACTION_DRAG_ENDED -> {
                    stageFrame.background = makeStageGradient(highlight = false)
                    true
                }
                DragEvent.ACTION_DROP -> {
                    stageFrame.background = makeStageGradient(highlight = false)
                    val assetId = event.clipData?.getItemAt(0)?.text?.toString()
                    val asset = pickedAssets.find { it.id == assetId }
                    if (asset != null) {
                        val dropCx = (event.x / max(1, stageFrame.width)).coerceIn(0.1f, 0.9f)
                        val dropCy = (event.y / max(1, stageFrame.height)).coerceIn(0.1f, 0.9f)
                        dropAssetOnCanvas(asset, dropCx, dropCy)
                    }
                    true
                }
                else -> false
            }
        }

        stageFrame.setOnTouchListener { _, event ->
            if (isPreviewMode) return@setOnTouchListener true
            val sw = max(1, stageFrame.width).toFloat()
            val sh = max(1, stageFrame.height).toFloat()

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    val x = event.x
                    val y = event.y
                    val sel = selectedLayer()
                    if (sel != null && isOnKnob(x, y)) {
                        pushUndo()
                        activeLayer = sel
                        gestureMode = 2
                        val cxPx = sel.cx * sw
                        val cyPx = sel.cy * sh
                        startDist = max(16f, hypot(x - cxPx, y - cyPx))
                        startAngle = atan2(y - cyPx, x - cxPx)
                        origScale = sel.scale
                        origRot = sel.rotationDeg
                        return@setOnTouchListener true
                    }
                    val hit = hitTestLayer(x, y)
                    if (hit != null) {
                        pushUndo()
                        selectedLayerId = hit.id
                        activeLayer = hit
                        layers.remove(hit)
                        layers.add(hit)
                        hit.view?.bringToFront()
                        gestureMode = 1
                        lastX = x
                        lastY = y
                        trashPill.visibility = View.VISIBLE
                        updateSelectionUi()
                        updateLayerToolbar()
                        if (drawerMode == "trim" && hit.kind == LayerKind.VIDEO) renderDrawer()
                    } else {
                        selectedLayerId = null
                        activeLayer = null
                        gestureMode = 0
                        if (drawerMode == "trim") {
                            drawerMode = "media"
                            renderDrawer()
                        }
                        updateSelectionUi()
                        updateLayerToolbar()
                    }
                    true
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    val target = activeLayer ?: selectedLayer()
                    if (target != null && event.pointerCount >= 2) {
                        activeLayer = target
                        gestureMode = 3
                        trashPill.visibility = View.GONE
                        val dx = event.getX(1) - event.getX(0)
                        val dy = event.getY(1) - event.getY(0)
                        startDist = max(16f, hypot(dx, dy))
                        startAngle = atan2(dy, dx)
                        origScale = target.scale
                        origRot = target.rotationDeg
                        lastMidX = (event.getX(0) + event.getX(1)) / 2f
                        lastMidY = (event.getY(0) + event.getY(1)) / 2f
                    }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val target = activeLayer ?: return@setOnTouchListener true
                    when (gestureMode) {
                        1 -> {
                            target.cx += (event.x - lastX) / sw
                            target.cy += (event.y - lastY) / sh
                            lastX = event.x
                            lastY = event.y
                            val sx = abs(target.cx - 0.5f) < 0.028f
                            val sy = abs(target.cy - 0.5f) < 0.024f
                            if (sx) target.cx = 0.5f
                            if (sy) target.cy = 0.5f
                            snapLineX.visibility = if (sx) View.VISIBLE else View.GONE
                            snapLineY.visibility = if (sy) View.VISIBLE else View.GONE
                            overTrash = event.y > sh - dpF(42f)
                            (trashPill.background as? GradientDrawable)?.setColor(
                                if (overTrash) Color.parseColor("#E11D48") else Color.parseColor("#CC000000")
                            )
                            trashPill.text = if (overTrash) "Release to delete" else "Drop to delete"
                            applyLayerTransform(target)
                            updateSelectionUi()
                        }
                        2 -> {
                            val cxPx = target.cx * sw
                            val cyPx = target.cy * sh
                            val dist = max(16f, hypot(event.x - cxPx, event.y - cyPx))
                            val angle = atan2(event.y - cyPx, event.x - cxPx)
                            target.scale = (origScale * (dist / startDist)).coerceIn(0.2f, 5.5f)
                            var deg = origRot + ((angle - startAngle) * 180f / PI.toFloat())
                            for (snap in floatArrayOf(-180f, -90f, 0f, 90f, 180f)) {
                                if (abs(deg - snap) < 4f) deg = snap
                            }
                            target.rotationDeg = deg
                            applyLayerTransform(target)
                            updateSelectionUi()
                        }
                        3 -> if (event.pointerCount >= 2) {
                            val dx = event.getX(1) - event.getX(0)
                            val dy = event.getY(1) - event.getY(0)
                            val dist = max(16f, hypot(dx, dy))
                            val angle = atan2(dy, dx)
                            val midX = (event.getX(0) + event.getX(1)) / 2f
                            val midY = (event.getY(0) + event.getY(1)) / 2f
                            target.scale = (origScale * (dist / startDist)).coerceIn(0.2f, 5.5f)
                            var deg = origRot + ((angle - startAngle) * 180f / PI.toFloat())
                            for (snap in floatArrayOf(-180f, -90f, 0f, 90f, 180f)) {
                                if (abs(deg - snap) < 4f) deg = snap
                            }
                            target.rotationDeg = deg
                            target.cx += (midX - lastMidX) / sw
                            target.cy += (midY - lastMidY) / sh
                            lastMidX = midX
                            lastMidY = midY
                            applyLayerTransform(target)
                            updateSelectionUi()
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (gestureMode == 1 && overTrash && activeLayer != null) {
                        removeLayer(activeLayer!!, saveUndo = false)
                        Toast.makeText(activity, "Removed from story", Toast.LENGTH_SHORT).show()
                    }
                    trashPill.visibility = View.GONE
                    snapLineX.visibility = View.GONE
                    snapLineY.visibility = View.GONE
                    overTrash = false
                    gestureMode = 0
                    true
                }
                else -> false
            }
        }
    }

    private fun isOnKnob(x: Float, y: Float): Boolean {
        if (cornerKnob.visibility != View.VISIBLE) return false
        val cx = cornerKnob.translationX + cornerKnob.width / 2f
        val cy = cornerKnob.translationY + cornerKnob.height / 2f
        return hypot(x - cx, y - cy) <= dpF(28f)
    }

    private fun hitTestLayer(px: Float, py: Float): StoryLayer? {
        val sw = stageW().toFloat()
        val sh = stageH().toFloat()
        for (i in layers.indices.reversed()) {
            val l = layers[i]
            val v = l.view ?: continue
            val lw = if (v.width > 0) v.width.toFloat() else dp(120).toFloat()
            val lh = if (v.height > 0) v.height.toFloat() else dp(80).toFloat()
            val dx = px - l.cx * sw
            val dy = py - l.cy * sh
            val rad = -l.rotationDeg * PI / 180.0
            val lx = (dx * cos(rad) - dy * sin(rad)).toFloat() / l.scale
            val ly = (dx * sin(rad) + dy * cos(rad)).toFloat() / l.scale
            if (abs(lx) <= lw / 2f + dpF(12f) && abs(ly) <= lh / 2f + dpF(12f)) return l
        }
        return null
    }

    private fun dropAssetOnCanvas(asset: MediaAsset, cx: Float, cy: Float) {
        pushUndo()
        val defaultTrimLen = if (asset.isVideo) min(30_000L, max(1000L, asset.durationMs)) else 0L
        val layer = StoryLayer(
            kind = if (asset.isVideo) LayerKind.VIDEO else LayerKind.PHOTO,
            uri = asset.uri,
            aspect = asset.aspect,
            durationMs = asset.durationMs,
            trimStartMs = 0L,
            trimLengthMs = defaultTrimLen,
            cx = cx,
            cy = cy,
            widthFrac = if (asset.aspect > 1.25f) 0.72f else 0.56f,
            rotationDeg = 0f,
            shape = LayerShape.NORMAL
        )
        layers.add(layer)
        if (asset.isVideo && activeAudioVideoId == null) {
            activeAudioVideoId = layer.id
        }
        attachLayerView(layer)
        selectedLayerId = layer.id
        syncVideoAudioVolumes()
        updateEmptyState()
        updateSelectionUi()
        updateLayerToolbar()
        if (asset.isVideo && asset.durationMs > 30_000L) {
            Toast.makeText(activity, "Video trimmed to 30s · Tap Trim chip to customize", Toast.LENGTH_SHORT).show()
        }
    }

    private fun removeLayer(layer: StoryLayer, saveUndo: Boolean) {
        if (saveUndo) pushUndo()
        try {
            layer.player?.stop()
            layer.player?.release()
        } catch (_: Exception) {
        }
        layer.player = null
        layer.view?.let { stageFrame.removeView(it) }
        layers.remove(layer)
        if (selectedLayerId == layer.id) {
            selectedLayerId = null
            if (drawerMode == "trim") {
                drawerMode = "media"
                renderDrawer()
            }
        }
        if (activeAudioVideoId == layer.id) {
            activeAudioVideoId = layers.firstOrNull { it.kind == LayerKind.VIDEO }?.id
        }
        syncVideoAudioVolumes()
        updateEmptyState()
        updateSelectionUi()
        updateLayerToolbar()
    }

    private fun makeStageGradient(highlight: Boolean): GradientDrawable {
        val theme = bgThemes[currentBgIndex]
        return GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(theme.startColor, theme.endColor)).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(20f)
            setStroke(dp(if (highlight) 3 else 1), if (highlight) Color.parseColor("#FF4D2A") else Color.parseColor("#2EFFFFFF"))
        }
    }

    fun refreshTheme() {
        if (!built) return
        val light = isLight()
        val bg = if (light) Color.parseColor("#F5F5F7") else Color.parseColor("#050507")
        val panelBg = if (light) Color.parseColor("#FFFFFF") else Color.parseColor("#0D0F15")
        val stroke = if (light) Color.parseColor("#18000000") else Color.parseColor("#1FFFFFFF")
        val fg = if (light) Color.parseColor("#0B0C10") else Color.parseColor("#FAFAFA")
        val chipBg = if (light) Color.parseColor("#E6E8EE") else Color.parseColor("#161922")

        overlayRoot.setBackgroundColor(bg)
        rootLayout.setBackgroundColor(bg)
        drawerHeader.setTextColor(fg)
        layerToolbar.setBackgroundColor(if (light) Color.parseColor("#ECEDF2") else Color.parseColor("#0A0C11"))
        stageFrame.background = makeStageGradient(false)

        btnBack.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(chipBg)
            setStroke(dp(1), stroke)
        }
        btnBack.setColorFilter(fg)

        listOf(btnUndo, btnText, btnMusic, btnBg, btnLayouts, btnPreview).forEach { pill ->
            pill.setTextColor(fg)
            pill.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
                setColor(chipBg)
                setStroke(dp(1), stroke)
            }
        }

        trayPanel.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadii = floatArrayOf(dpF(20f), dpF(20f), dpF(20f), dpF(20f), 0f, 0f, 0f, 0f)
            setColor(panelBg)
            setStroke(dp(1), stroke)
        }
        updateSaveButtonLabel()
    }

    private fun renderDrawer() {
        if (!built) return
        drawerBody.removeAllViews()
        val light = isLight()

        when (drawerMode) {
            "trim" -> {
                val vid = selectedLayer()
                if (vid == null || vid.kind != LayerKind.VIDEO) {
                    drawerMode = "media"
                    renderDrawer()
                    return
                }
                drawerHeader.text = "Trim ${formatDuration(vid.trimStartMs)} → ${formatDuration(vid.trimStartMs + (if (vid.trimLengthMs > 0) vid.trimLengthMs else vid.durationMs))}"
                drawerAction.text = "Media ›"
                drawerAction.setTextColor(Color.parseColor("#FF4D2A"))

                val chipsRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                durationPresetsSec.forEach { sec ->
                    val targetMs = sec * 1000L
                    val active = vid.trimLengthMs == targetMs
                    chipsRow.addView(TextView(activity).apply {
                        text = if (sec == 0) "Full" else "${sec}s"
                        setTextColor(if (active) Color.WHITE else Color.parseColor("#D4D4D8"))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                        setTypeface(typeface, Typeface.BOLD)
                        setPadding(dp(11), dp(6), dp(11), dp(6))
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = dp(999).toFloat()
                            setColor(if (active) Color.parseColor("#FF4D2A") else Color.parseColor("#1B1E28"))
                        }
                        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) }
                        setOnClickListener {
                            vid.trimLengthMs = targetMs
                            updateLayerToolbar()
                            renderDrawer()
                        }
                    })
                }
                drawerBody.addView(chipsRow)

                val maxStart = max(1, (vid.durationMs - 1000L).toInt())
                drawerBody.addView(SeekBar(activity).apply {
                    max = maxStart
                    progress = vid.trimStartMs.toInt().coerceIn(0, maxStart)
                    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                            if (fromUser) {
                                vid.trimStartMs = p.toLong()
                                drawerHeader.text = "Trim ${formatDuration(vid.trimStartMs)} → ${formatDuration(vid.trimStartMs + (if (vid.trimLengthMs > 0) vid.trimLengthMs else vid.durationMs))}"
                            }
                        }
                        override fun onStartTrackingTouch(sb: SeekBar?) {}
                        override fun onStopTrackingTouch(sb: SeekBar?) {
                            try { vid.player?.seekTo(vid.trimStartMs.toInt()) } catch (_: Exception) {}
                        }
                    })
                })
            }
            "music" -> {
                drawerHeader.text = when {
                    isFetchingOnlineMusic -> "Downloading song audio…"
                    hasMusic() -> "Story Music · Videos muted"
                    else -> "Story Music"
                }
                drawerAction.text = "Media ›"
                drawerAction.setTextColor(Color.parseColor("#FF4D2A"))

                val row = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                row.addView(TextView(activity).apply {
                    text = if (isFetchingOnlineMusic) "Loading…" else if (musicUri == null) "♫ Pick Music" else "♫ Change"
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    setTypeface(typeface, Typeface.BOLD)
                    setPadding(dp(12), dp(8), dp(12), dp(8))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(999).toFloat()
                        setColor(Color.parseColor("#FF4D2A"))
                    }
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        marginEnd = dp(5)
                    }
                    setOnClickListener {
                        if (!isFetchingOnlineMusic) openStoryMusicPicker()
                    }
                })

                if (musicUri != null) {
                    row.addView(makeDrawerBtn("Trim") {
                        openCurrentMusicTrimmer()
                    })
                    row.addView(makeDrawerBtn(if (musicPlaying) "Pause" else "Play") {
                        val mp = musicPlayer ?: return@makeDrawerBtn
                        if (musicPlaying) {
                            mp.pause()
                            musicPlaying = false
                        } else if (musicPrepared) {
                            if (mp.currentPosition < musicStartMs) mp.seekTo(musicStartMs)
                            mp.start()
                            musicPlaying = true
                        }
                        renderDrawer()
                    })
                    row.addView(makeDrawerBtn(if (showMusicSticker) "Sticker ON" else "Hidden") {
                        showMusicSticker = !showMusicSticker
                        ensureMusicStickerState()
                        renderDrawer()
                    })
                    row.addView(makeDrawerBtn("🗑") {
                        clearCurrentMusic()
                    })
                }
                drawerBody.addView(row)

                if (musicUri != null) {
                    val chips = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        setPadding(0, dp(7), 0, dp(2))
                    }
                    durationPresetsSec.forEach { sec ->
                        val active = musicLengthMs == sec * 1000
                        chips.addView(TextView(activity).apply {
                            text = if (sec == 0) "Full" else "${sec}s"
                            setTextColor(if (active) Color.WHITE else Color.parseColor("#D4D4D8"))
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                            setTypeface(typeface, Typeface.BOLD)
                            setPadding(dp(9), dp(5), dp(9), dp(5))
                            background = GradientDrawable().apply {
                                shape = GradientDrawable.RECTANGLE
                                cornerRadius = dp(999).toFloat()
                                setColor(if (active) Color.parseColor("#FF4D2A") else Color.parseColor("#1B1E28"))
                            }
                            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(5) }
                            setOnClickListener {
                                musicLengthMs = sec * 1000
                                renderDrawer()
                            }
                        })
                    }
                    drawerBody.addView(chips)

                    val titleTv = TextView(activity).apply {
                        text = "♫ $musicTitle · Start ${formatDuration(musicStartMs.toLong())}"
                        setTextColor(if (light) Color.parseColor("#18181B") else Color.parseColor("#E4E4E7"))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    }
                    val seek = SeekBar(activity).apply {
                        max = max(1, musicDurationMs)
                        progress = musicStartMs
                        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                                if (fromUser) {
                                    musicStartMs = p
                                    titleTv.text = "♫ $musicTitle · Start ${formatDuration(p.toLong())}"
                                }
                            }
                            override fun onStartTrackingTouch(sb: SeekBar?) {}
                            override fun onStopTrackingTouch(sb: SeekBar?) {
                                try { musicPlayer?.seekTo(musicStartMs) } catch (_: Exception) {}
                            }
                        })
                    }
                    drawerBody.addView(titleTv)
                    drawerBody.addView(seek)
                }
            }
            "bg" -> {
                drawerHeader.text = "Backdrop"
                drawerAction.text = "Media ›"
                drawerAction.setTextColor(Color.parseColor("#FF4D2A"))
                val scroll = HorizontalScrollView(activity).apply { isHorizontalScrollBarEnabled = false }
                val strip = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                bgThemes.forEachIndexed { idx, theme ->
                    val active = idx == currentBgIndex
                    strip.addView(View(activity).apply {
                        background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(theme.startColor, theme.endColor)).apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = dp(12).toFloat()
                            setStroke(dp(if (active) 3 else 1), if (active) Color.parseColor("#FF4D2A") else Color.parseColor("#44FFFFFF"))
                        }
                        layoutParams = LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginEnd = dp(9) }
                        setOnClickListener {
                            currentBgIndex = idx
                            stageFrame.background = makeStageGradient(false)
                            renderDrawer()
                        }
                    })
                }
                scroll.addView(strip)
                drawerBody.addView(scroll)
            }
            "layouts" -> {
                drawerHeader.text = "Quick Arrange"
                drawerAction.text = "Media ›"
                drawerAction.setTextColor(Color.parseColor("#FF4D2A"))
                val scroll = HorizontalScrollView(activity).apply { isHorizontalScrollBarEnabled = false }
                val strip = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                listOf("scatter" to "Scatter", "polaroid" to "Polaroid Stack", "split" to "Split 2", "triple" to "Triple 3", "quad" to "Grid 2×2").forEach { (k, label) ->
                    strip.addView(TextView(activity).apply {
                        text = label
                        setTextColor(if (light) Color.parseColor("#18181B") else Color.WHITE)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                        setTypeface(typeface, Typeface.BOLD)
                        setPadding(dp(14), dp(9), dp(14), dp(9))
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = dp(999).toFloat()
                            setColor(if (light) Color.parseColor("#E6E8EE") else Color.parseColor("#1B1E28"))
                            setStroke(dp(1), Color.parseColor("#2EFFFFFF"))
                        }
                        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) }
                        setOnClickListener { applyQuickArrange(k) }
                    })
                }
                scroll.addView(strip)
                drawerBody.addView(scroll)
            }
            else -> {
                drawerHeader.text = "All Media (${pickedAssets.size})"
                drawerAction.text = when {
                    hasMusic() -> "♫ Music ON · Videos muted"
                    hasVideo() -> "Saves ${computeExportDurationMs() / 1000L}s MP4"
                    else -> "Drag to place · Photo & Video"
                }
                drawerAction.setTextColor(Color.parseColor("#8A8F9D"))

                val scroll = HorizontalScrollView(activity).apply { isHorizontalScrollBarEnabled = false }
                val strip = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }

                val addBtn = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(13).toFloat()
                        setColor(if (light) Color.parseColor("#FFF1EE") else Color.parseColor("#2A1310"))
                        setStroke(dp(1), Color.parseColor("#FF4D2A"))
                    }
                    layoutParams = LinearLayout.LayoutParams(dp(56), dp(56)).apply { marginEnd = dp(9) }
                    setOnClickListener { onPickMedia() }
                }
                addBtn.addView(TextView(activity).apply {
                    text = "+"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                    setTextColor(Color.parseColor("#FF4D2A"))
                    setTypeface(typeface, Typeface.BOLD)
                    gravity = Gravity.CENTER
                })
                addBtn.addView(TextView(activity).apply {
                    text = "Add"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
                    setTextColor(Color.parseColor("#FF4D2A"))
                    setTypeface(typeface, Typeface.BOLD)
                    gravity = Gravity.CENTER
                })
                strip.addView(addBtn)

                pickedAssets.forEach { asset ->
                    val frame = FrameLayout(activity).apply {
                        clipToOutline = true
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = dp(13).toFloat()
                            setColor(Color.parseColor("#181B24"))
                            setStroke(dp(1), Color.parseColor("#33FFFFFF"))
                        }
                        layoutParams = LinearLayout.LayoutParams(dp(56), dp(56)).apply { marginEnd = dp(8) }
                    }
                    frame.addView(ImageView(activity).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        thumbCache[asset.uri.toString()]?.let { setImageBitmap(it) }
                        layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
                    })
                    if (asset.isVideo) {
                        frame.addView(TextView(activity).apply {
                            text = formatDuration(asset.durationMs)
                            setTextColor(Color.WHITE)
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f)
                            setTypeface(typeface, Typeface.BOLD)
                            setPadding(dp(4), dp(1), dp(4), dp(1))
                            background = GradientDrawable().apply {
                                shape = GradientDrawable.RECTANGLE
                                cornerRadius = dp(6).toFloat()
                                setColor(Color.parseColor("#BB000000"))
                            }
                            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.END).apply {
                                bottomMargin = dp(3)
                                rightMargin = dp(3)
                            }
                        })
                    }
                    var dX = 0f
                    var dY = 0f
                    var dragging = false
                    frame.setOnTouchListener { v, ev ->
                        when (ev.action) {
                            MotionEvent.ACTION_DOWN -> { dX = ev.x; dY = ev.y; dragging = false; false }
                            MotionEvent.ACTION_MOVE -> {
                                if (!dragging && abs(ev.y - dY) > dp(10) && abs(ev.y - dY) > abs(ev.x - dX)) {
                                    dragging = true
                                    startAssetDrag(v, asset.id)
                                    true
                                } else false
                            }
                            else -> false
                        }
                    }
                    frame.setOnLongClickListener { v -> startAssetDrag(v, asset.id); true }
                    frame.setOnClickListener {
                        dropAssetOnCanvas(asset, 0.5f + ((Math.random() - 0.5) * 0.16).toFloat(), 0.48f + ((Math.random() - 0.5) * 0.16).toFloat())
                    }
                    strip.addView(frame)
                }
                scroll.addView(strip)
                drawerBody.addView(scroll)
            }
        }
    }

    private fun makeDrawerBtn(label: String, onClick: () -> Unit): TextView = TextView(activity).apply {
        text = label
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        setTypeface(typeface, Typeface.BOLD)
        setPadding(dp(9), dp(8), dp(9), dp(8))
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(999).toFloat()
            setColor(Color.parseColor("#1D212E"))
        }
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(5) }
        setOnClickListener { onClick() }
    }

    private fun startAssetDrag(view: View, assetId: String) {
        val clip = ClipData.newPlainText("ryft_media", assetId)
        val shadow = View.DragShadowBuilder(view)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) view.startDragAndDrop(clip, shadow, assetId, 0)
        else @Suppress("DEPRECATION") view.startDrag(clip, shadow, assetId, 0)
    }

    private fun applyQuickArrange(mode: String) {
        val existingMedia = layers.filter { it.kind == LayerKind.PHOTO || it.kind == LayerKind.VIDEO }
        val pool = if (existingMedia.isNotEmpty()) {
            existingMedia.mapNotNull { l -> l.uri?.let { MediaAsset(uri = it, isVideo = l.kind == LayerKind.VIDEO, aspect = l.aspect, durationMs = l.durationMs) } }
        } else pickedAssets.toList()
        if (pool.isEmpty()) {
            Toast.makeText(activity, "Add photos or videos first!", Toast.LENGTH_SHORT).show()
            return
        }
        pushUndo()
        val keepOverlays = layers.filter { it.kind == LayerKind.TEXT || it.kind == LayerKind.MUSIC_STICKER }
        releaseAllVideoPlayers()
        layers.clear()
        stageFrame.removeAllViews()
        reAddChromeLayers()

        fun mk(a: MediaAsset, cx: Float, cy: Float, wf: Float, rot: Float, shape: LayerShape) = StoryLayer(
            kind = if (a.isVideo) LayerKind.VIDEO else LayerKind.PHOTO,
            uri = a.uri, aspect = a.aspect, durationMs = a.durationMs,
            trimStartMs = 0L, trimLengthMs = if (a.isVideo) min(30_000L, max(1000L, a.durationMs)) else 0L,
            cx = cx, cy = cy, widthFrac = wf, rotationDeg = rot, shape = shape
        )
        fun pick(i: Int) = pool[i % pool.size]

        val arranged = when (mode) {
            "split" -> listOf(mk(pick(0), 0.5f, 0.27f, 0.88f, 0f, LayerShape.NORMAL), mk(pick(1), 0.5f, 0.72f, 0.88f, 0f, LayerShape.NORMAL))
            "triple" -> listOf(mk(pick(0), 0.5f, 0.28f, 0.88f, 0f, LayerShape.NORMAL), mk(pick(1), 0.28f, 0.68f, 0.44f, 0f, LayerShape.POLAROID), mk(pick(2), 0.72f, 0.70f, 0.44f, 0f, LayerShape.POLAROID))
            "quad" -> listOf(0.27f to 0.30f, 0.73f to 0.30f, 0.27f to 0.68f, 0.73f to 0.68f).mapIndexed { i, (cx, cy) -> mk(pick(i), cx, cy, 0.44f, 0f, LayerShape.NORMAL) }
            "polaroid" -> (0 until min(3, pool.size)).map { i -> mk(pick(i), 0.5f + (i - 1) * 0.08f, 0.32f + i * 0.16f, 0.72f, if (i % 2 == 0) -4f else 4f, LayerShape.POLAROID) }
            else -> (0 until min(max(4, pool.size), 12)).map { i ->
                mk(pick(i), 0.26f + ((i * 37) % 48) / 100f, 0.22f + ((i * 29) % 56) / 100f, 0.52f, ((i * 19) % 24 - 12).toFloat(), if (i % 2 == 0) LayerShape.POLAROID else LayerShape.NORMAL)
            }
        }
        arranged.forEach { layers.add(it); attachLayerView(it) }
        keepOverlays.forEach { layers.add(it); attachLayerView(it) }
        activeAudioVideoId = arranged.firstOrNull { it.kind == LayerKind.VIDEO }?.id
        selectedLayerId = null
        syncVideoAudioVolumes()
        updateEmptyState()
        updateSelectionUi()
        updateLayerToolbar()
    }

    private fun openAutoDesignStudio() {
        // Combine all picked photos + videos + any media layers already on canvas (no duplicates!)
        val seen = mutableSetOf<String>()
        val allMedia = mutableListOf<InstaStoryAutoStudio.AutoAsset>()
        pickedAssets.forEach { a ->
            if (seen.add(a.uri.toString())) {
                allMedia.add(InstaStoryAutoStudio.AutoAsset(a.id, a.uri, a.aspect, a.isVideo, a.durationMs))
            }
        }
        layers.forEach { l ->
            val u = l.uri
            if ((l.kind == LayerKind.PHOTO || l.kind == LayerKind.VIDEO) && u != null && seen.add(u.toString())) {
                allMedia.add(
                    InstaStoryAutoStudio.AutoAsset(
                        id = l.id,
                        uri = u,
                        aspect = l.aspect,
                        isVideo = l.kind == LayerKind.VIDEO,
                        durationMs = l.durationMs
                    )
                )
            }
        }
        if (allMedia.isEmpty()) {
            Toast.makeText(activity, "Pehle neeche '+' se photo ya video add karo!", Toast.LENGTH_SHORT).show()
            return
        }

        val videoUris = allMedia.filter { it.isVideo }.map { it.uri.toString() }.toSet()

        fun applySpecToCanvas(spec: InstaStoryAutoStudio.DesignSpec, chosenAssets: List<InstaStoryAutoStudio.AutoAsset>) {
            pushUndo()
            val keepOverlays = layers.filter { it.kind == LayerKind.TEXT || it.kind == LayerKind.MUSIC_STICKER }
            releaseAllVideoPlayers()
            layers.clear()
            stageFrame.removeAllViews()
            reAddChromeLayers()

            // Match studio canvas background theme to the chosen design palette
            stageFrame.background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(spec.bgStart, spec.bgEnd)
            )

            for (slot in spec.slots) {
                val asset = chosenAssets[slot.assetIdx % chosenAssets.size]
                val trimLen = if (asset.isVideo) {
                    if (asset.durationMs > 0L) min(30_000L, asset.durationMs) else 30_000L
                } else 0L
                val layer = StoryLayer(
                    kind = if (asset.isVideo) LayerKind.VIDEO else LayerKind.PHOTO,
                    uri = asset.uri,
                    aspect = asset.aspect,
                    durationMs = asset.durationMs,
                    trimStartMs = 0L,
                    trimLengthMs = trimLen,
                    cx = slot.cx,
                    cy = slot.cy,
                    widthFrac = slot.wFrac.coerceIn(0.22f, 0.96f),
                    rotationDeg = slot.rotDeg,
                    shape = if (slot.bottomPadFrac > 0.02f) LayerShape.POLAROID else LayerShape.NORMAL
                )
                layers.add(layer)
                attachLayerView(layer)
            }
            keepOverlays.forEach { layers.add(it); attachLayerView(it) }
            activeAudioVideoId = layers.firstOrNull { it.kind == LayerKind.VIDEO }?.id
            selectedLayerId = null
            updateEmptyState()
            updateSelectionUi()
            updateLayerToolbar()
        }

        autoStudioBackHandler = InstaStoryAutoStudio.show(
            activity = activity,
            hostRoot = overlayRoot,
            assets = allMedia,
            decodeBitmap = { uri, maxDim ->
                if (videoUris.contains(uri.toString())) {
                    val ret = MediaMetadataRetriever()
                    try {
                        ret.setDataSource(activity, uri)
                        val frame = ret.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        if (frame != null) {
                            val sc = min(1f, maxDim.toFloat() / max(frame.width, frame.height).coerceAtLeast(1))
                            if (sc < 0.99f) Bitmap.createScaledBitmap(frame, max(2, (frame.width * sc).toInt()), max(2, (frame.height * sc).toInt()), true) else frame
                        } else null
                    } catch (_: Exception) {
                        null
                    } finally {
                        try { ret.release() } catch (_: Exception) {}
                    }
                } else {
                    decodeSampledBitmap(uri, maxDim)
                }
            },
            saveToGallery = { bmp -> saveBitmapToGallery(bmp) },
            onApplyToEditor = { spec, chosenAssets ->
                applySpecToCanvas(spec, chosenAssets)
                Toast.makeText(activity, "Applied '${spec.name}' · Customize or Export!", Toast.LENGTH_SHORT).show()
            },
            onDownloadVideo = { spec, chosenAssets ->
                applySpecToCanvas(spec, chosenAssets)
                mainHandler.postDelayed({ handleSmartExport() }, 250L)
            },
            onClose = { autoStudioBackHandler = null }
        )
    }

    private fun promptTextDialog(existing: StoryLayer?) {
        val input = EditText(activity).apply {
            setText(existing?.text ?: "")
            hint = "Write story text…"
            setPadding(dp(16), dp(12), dp(16), dp(12))
            maxLines = 2
        }
        AlertDialog.Builder(activity)
            .setTitle(if (existing == null) "Add Text Sticker" else "Edit Text")
            .setView(input)
            .setPositiveButton("Done") { _, _ ->
                val txt = input.text.toString().trim()
                if (txt.isEmpty()) return@setPositiveButton
                pushUndo()
                if (existing != null) {
                    existing.text = txt
                    updateTextLayerVisual(existing)
                    selectedLayerId = existing.id
                } else {
                    val l = StoryLayer(kind = LayerKind.TEXT, text = txt, textStyle = TextStyleMode.PILL_DARK, cx = 0.5f, cy = 0.5f)
                    layers.add(l)
                    attachLayerView(l)
                    selectedLayerId = l.id
                }
                updateEmptyState()
                updateSelectionUi()
                updateLayerToolbar()
            }
            .setNeutralButton("Style") { _, _ ->
                val t = existing ?: return@setNeutralButton
                t.textStyle = TextStyleMode.values()[(t.textStyle.ordinal + 1) % TextStyleMode.values().size]
                updateTextLayerVisual(t)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun openStoryMusicPicker() {
        pauseAllPlayback()
        onPauseBackgroundAudio()
        InstaStoryMusicUi.openPickerSheet(
            activity = activity,
            initialTab = "local",
            onPauseBackgroundAudio = {
                pauseAllPlayback()
                onPauseBackgroundAudio()
            },
            onSelectSong = { song -> handlePickedStorySong(song) },
            onBrowseFileFallback = { onPickAudio() }
        )
    }

    private fun handlePickedStorySong(song: InstaStoryMusicUi.StorySongItem) {
        when (song.source) {
            "local" -> {
                val uri = song.localUri ?: return
                cleanupOnlineMusicFile()
                musicUri = uri
                musicTitle = song.title.take(40)
                musicThumbUrl = song.thumbUrl
                musicStartMs = 0
                musicLengthMs = if (song.durationMs in 1..30_000) 0 else 30_000
                drawerMode = "music"
                syncVideoAudioVolumes()
                prepareLocalMusic(uri, autoPlay = true) {
                    ensureMusicStickerState()
                    if (built) renderDrawer()
                    openCurrentMusicTrimmer()
                }
            }
            "itunes" -> {
                if (isFetchingOnlineMusic || song.streamUrl.isBlank()) return
                isFetchingOnlineMusic = true
                drawerMode = "music"
                if (built) renderDrawer()
                Toast.makeText(activity, "Adding \"${song.title}\"…", Toast.LENGTH_SHORT).show()
                Thread {
                    val file = InstaStoryMusicUi.downloadDirectAudioToCache(activity.cacheDir, song.streamUrl, "apple")
                    activity.runOnUiThread {
                        isFetchingOnlineMusic = false
                        if (file == null) {
                            if (built) renderDrawer()
                            Toast.makeText(activity, "Could not fetch free preview", Toast.LENGTH_SHORT).show()
                            return@runOnUiThread
                        }
                        cleanupOnlineMusicFile()
                        onlineMusicFile = file
                        val uri = Uri.fromFile(file)
                        musicUri = uri
                        musicTitle = song.title.take(40)
                        musicThumbUrl = song.thumbUrl
                        musicStartMs = 0
                        musicLengthMs = 0 // full 30s Apple preview
                        syncVideoAudioVolumes()
                        prepareLocalMusic(uri, autoPlay = true) {
                            ensureMusicStickerState()
                            if (built) renderDrawer()
                            openCurrentMusicTrimmer()
                        }
                    }
                }.start()
            }
            "yt" -> {
                downloadAndAttachOnlineTrack(
                    MusicTrack(
                        videoId = song.ytVideoId,
                        title = song.title,
                        artist = song.artist,
                        duration = song.formattedDuration(),
                        thumbnailUrl = song.thumbUrl
                    )
                )
            }
        }
    }

    private fun openCurrentMusicTrimmer() {
        val mp = musicPlayer
        if (musicUri == null || mp == null || !musicPrepared) {
            Toast.makeText(activity, "Loading song… please wait", Toast.LENGTH_SHORT).show()
            return
        }
        InstaStoryMusicUi.openTrimmerSheet(
            activity = activity,
            songTitle = musicTitle.ifBlank { "Story Music" },
            thumbUrl = musicThumbUrl,
            musicPlayer = mp,
            totalDurationMs = max(15_000, musicDurationMs),
            initialStartMs = musicStartMs,
            initialLengthMs = musicLengthMs,
            onApply = { startMs, lengthMs ->
                musicStartMs = startMs
                musicLengthMs = lengthMs
                musicPlaying = true
                if (built) renderDrawer()
                Toast.makeText(activity, "Music set · Sticker hidden", Toast.LENGTH_SHORT).show()
            },
            onDelete = {
                clearCurrentMusic()
            }
        )
    }

    private fun clearCurrentMusic() {
        try { musicPlayer?.stop() } catch (_: Exception) {}
        try { musicPlayer?.release() } catch (_: Exception) {}
        musicPlayer = null
        musicPrepared = false
        musicPlaying = false
        musicUri = null
        musicTitle = ""
        musicThumbUrl = ""
        musicDurationMs = 0
        musicStartMs = 0
        musicLengthMs = 30_000
        cleanupOnlineMusicFile()
        ensureMusicStickerState()
        syncVideoAudioVolumes()
        if (built) renderDrawer()
        Toast.makeText(activity, "Music deleted · Video sound restored", Toast.LENGTH_SHORT).show()
    }

    private fun confirmResetForNextStory() {
        if (isExporting) return
        if (layers.isEmpty() && pickedAssets.isEmpty() && musicUri == null) {
            Toast.makeText(activity, "Canvas is already fresh — add photos or videos!", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(activity)
            .setTitle("Next Story?")
            .setMessage("Clear this story & temp song to start a new one? Already saved Gallery videos stay safe.")
            .setPositiveButton("New Story") { _, _ -> resetForNextStory() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun resetForNextStory() {
        // Release & remove all canvas layers
        layers.toList().forEach { layer ->
            try { layer.player?.stop(); layer.player?.release() } catch (_: Exception) {}
            layer.player = null
            layer.view?.let { stageFrame.removeView(it) }
        }
        layers.clear()
        undoStack.clear()
        pickedAssets.clear()
        selectedLayerId = null
        activeAudioVideoId = null
        isPreviewMode = false
        drawerMode = "media"

        // Clear music & delete cached online audio file
        try { musicPlayer?.stop() } catch (_: Exception) {}
        try { musicPlayer?.release() } catch (_: Exception) {}
        musicPlayer = null
        musicPrepared = false
        musicPlaying = false
        musicUri = null
        musicTitle = ""
        musicThumbUrl = ""
        musicDurationMs = 0
        musicStartMs = 0
        musicLengthMs = 30_000
        showMusicSticker = false
        cleanupOnlineMusicFile()

        // Recycle cached preview/thumb bitmaps safely
        thumbCache.values.forEach { if (!it.isRecycled) it.recycle() }
        previewCache.values.forEach { if (!it.isRecycled) it.recycle() }
        thumbCache.clear()
        previewCache.clear()

        updateEmptyState()
        updateSelectionUi()
        updateLayerToolbar()
        if (built) renderDrawer()
        Toast.makeText(activity, "Cleared! Ready for your next story", Toast.LENGTH_SHORT).show()
    }

    private fun downloadAndAttachOnlineTrack(track: MusicTrack) {
        if (isFetchingOnlineMusic) return
        isFetchingOnlineMusic = true
        drawerMode = "music"
        if (built) renderDrawer()
        Toast.makeText(activity, "Fetching \"${track.title}\" audio…", Toast.LENGTH_SHORT).show()

        Thread {
            var downloadedFile: File? = null
            try {
                if (!TurboSaverEngine.ensureYtDlpReady(activity.applicationContext)) {
                    throw IllegalStateException("Audio engine not ready yet")
                }
                val cacheFolder = File(activity.cacheDir, "ryft_story_music").apply {
                    if (!exists()) mkdirs()
                }
                val stamp = "story_${System.currentTimeMillis()}"
                val outTemplate = File(cacheFolder, "$stamp.%(ext)s").absolutePath
                val watchUrl = "https://www.youtube.com/watch?v=${track.videoId}"
                val request = YoutubeDLRequest(watchUrl).apply {
                    addOption("--no-playlist")
                    addOption("-f", "bestaudio[ext=m4a]/bestaudio/b")
                    addOption("-x")
                    addOption("--audio-format", "m4a")
                    addOption("--audio-quality", "0")
                    addOption("-o", outTemplate)
                }
                YoutubeDL.getInstance().execute(request, "story_music_$stamp") { _, _, _ -> }
                downloadedFile = cacheFolder.listFiles()
                    ?.firstOrNull { it.isFile && it.name.startsWith(stamp) && it.length() > 1024L }
                if (downloadedFile == null) {
                    throw IllegalStateException("Could not download audio stream")
                }
                val finalFile = downloadedFile
                activity.runOnUiThread {
                    isFetchingOnlineMusic = false
                    cleanupOnlineMusicFile()
                    onlineMusicFile = finalFile
                    val uri = Uri.fromFile(finalFile)
                    musicUri = uri
                    musicTitle = track.title.take(40)
                    musicThumbUrl = track.thumbnailUrl
                    musicStartMs = 0
                    musicLengthMs = 30_000
                    drawerMode = "music"
                    syncVideoAudioVolumes()
                    prepareLocalMusic(uri, autoPlay = true) {
                        ensureMusicStickerState()
                        if (built) renderDrawer()
                        openCurrentMusicTrimmer()
                    }
                }
            } catch (e: Exception) {
                try { downloadedFile?.delete() } catch (_: Exception) {}
                val errMsg = e.message.orEmpty()
                activity.runOnUiThread {
                    isFetchingOnlineMusic = false
                    if (built) renderDrawer()
                    if (InstaStoryMusicUi.isYtUpdateRequiredError(errMsg)) {
                        InstaStoryMusicUi.showYtUpdateDialog(activity) {
                            downloadAndAttachOnlineTrack(track)
                        }
                    } else {
                        Toast.makeText(activity, "Song fetch failed: ${errMsg.ifBlank { "Try again" }}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }.start()
    }

    /**
     * Smart Export Rule:
     * - ONLY images/text (NO video, NO music) -> 1080×1920 HD Photo (.jpg) in Pictures/RyftInstaStory
     * - ANY video OR local Music -> Real MP4 Video (.mp4) with exact trimmed audio priority in Movies/RyftInstaStory
     */
    private fun handleSmartExport() {
        if (isExporting) return
        if (layers.isEmpty()) {
            Toast.makeText(activity, "Drag photos or videos onto the story first!", Toast.LENGTH_SHORT).show()
            return
        }
        isExporting = true
        btnDownload.isEnabled = false
        val theme = bgThemes[currentBgIndex]
        val snapshot = layers.map { it.snapshot() }

        if (!willExportVideo()) {
            btnDownload.text = "Saving…"
            Thread {
                try {
                    val outBmp = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(outBmp)
                    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(0f, 0f, 1080f, 1920f, theme.startColor, theme.endColor, Shader.TileMode.CLAMP)
                    }
                    canvas.drawRect(0f, 0f, 1080f, 1920f, bgPaint)
                    snapshot.forEach { snap ->
                        val bmp = if (snap.kind == LayerKind.PHOTO) snap.uri?.let { decodeSampledBitmap(it, 2048) } else null
                        drawSnapshotOnCanvas(canvas, snap, bmp, 1080f, 1920f)
                        bmp?.recycle()
                    }
                    val savedName = saveBitmapToGallery(outBmp)
                    outBmp.recycle()
                    activity.runOnUiThread {
                        isExporting = false
                        btnDownload.isEnabled = true
                        updateSaveButtonLabel()
                        Toast.makeText(activity, "Saved HD Photo: $savedName", Toast.LENGTH_LONG).show()
                    }
                } catch (e: Exception) {
                    activity.runOnUiThread {
                        isExporting = false
                        btnDownload.isEnabled = true
                        updateSaveButtonLabel()
                        Toast.makeText(activity, "Save failed: ${e.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }.start()
            return
        }

        // Video Export (MP4 via built-in MediaCodec + MediaMuxer) — respects exact user duration up to 5 min
        val exportDurMs = computeExportDurationMs().coerceIn(1000L, 300_000L)
        val audioUri = if (hasMusic()) musicUri else snapshot.firstOrNull { it.kind == LayerKind.VIDEO && it.id == activeAudioVideoId }?.uri
        val audioStartMs = if (hasMusic()) musicStartMs.toLong() else (snapshot.firstOrNull { it.kind == LayerKind.VIDEO && it.id == activeAudioVideoId }?.trimStartMs ?: 0L)
        btnDownload.text = "0%"

        Thread {
            var tempFile: File? = null
            try {
                tempFile = File(activity.cacheDir, "ryft_story_${System.currentTimeMillis()}.mp4")
                val hasAudioTrack = exportStoryMp4(tempFile, snapshot, theme, exportDurMs, audioUri, audioStartMs) { pct ->
                    activity.runOnUiThread { btnDownload.text = "$pct%" }
                }
                val savedName = saveMp4ToGallery(tempFile, exportDurMs)
                activity.runOnUiThread {
                    isExporting = false
                    btnDownload.isEnabled = true
                    updateSaveButtonLabel()
                    val msg = if (hasAudioTrack) "Saved Story Video (with audio): $savedName" else "Saved Story Video: $savedName"
                    Toast.makeText(activity, msg, Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                activity.runOnUiThread {
                    isExporting = false
                    btnDownload.isEnabled = true
                    updateSaveButtonLabel()
                    Toast.makeText(activity, "Video export failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            } finally {
                tempFile?.delete()
            }
        }.start()
    }

    /**
     * Transcodes any non-AAC local audio (MP3, WAV, OGG, FLAC) into a trimmed AAC (.m4a) file
     * using pure Android MediaCodec so MediaMuxer can embed EVERY local song inside the MP4.
     */
    private fun transcodeAudioToAacFile(
        srcUri: Uri,
        startMs: Long,
        durationMs: Long,
        outFile: File
    ): Boolean {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxStarted = false
        try {
            extractor.setDataSource(activity, srcUri, null)
            var trackIdx = -1
            var srcFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    trackIdx = i
                    srcFormat = f
                    break
                }
            }
            if (trackIdx < 0 || srcFormat == null) return false
            val srcMime = srcFormat.getString(MediaFormat.KEY_MIME) ?: return false
            val sampleRate = if (srcFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) srcFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
            val channels = (if (srcFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) srcFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 2).coerceIn(1, 2)

            extractor.selectTrack(trackIdx)
            val startUs = max(0L, startMs * 1000L)
            val endUs = startUs + max(1000L, durationMs * 1000L)
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            val dec = MediaCodec.createDecoderByType(srcMime)
            dec.configure(srcFormat, null, null, 0)
            dec.start()
            decoder = dec

            val encFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16 * 1024)
            }
            val enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            enc.configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            enc.start()
            encoder = enc

            val mx = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = mx
            var muxAudioTrack = -1
            var lastMuxPts = -1L

            val decInfo = MediaCodec.BufferInfo()
            val encInfo = MediaCodec.BufferInfo()
            var totalPcmBytes = 0L
            val bytesPerSec = max(1L, sampleRate.toLong() * channels * 2L)
            var srcDone = false
            var decDone = false
            var encDone = false

            fun drainEncoder() {
                while (true) {
                    val outIdx = enc.dequeueOutputBuffer(encInfo, 0L)
                    if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) break
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (!muxStarted) {
                            muxAudioTrack = mx.addTrack(enc.outputFormat)
                            mx.start()
                            muxStarted = true
                        }
                    } else if (outIdx >= 0) {
                        val outBuf = enc.getOutputBuffer(outIdx)
                        if (outBuf != null && encInfo.size > 0 && muxStarted && (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            if (encInfo.presentationTimeUs > lastMuxPts) {
                                lastMuxPts = encInfo.presentationTimeUs
                                outBuf.position(encInfo.offset)
                                outBuf.limit(encInfo.offset + encInfo.size)
                                mx.writeSampleData(muxAudioTrack, outBuf, encInfo)
                            }
                        }
                        enc.releaseOutputBuffer(outIdx, false)
                        if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            encDone = true
                            break
                        }
                    }
                }
            }

            while (!encDone) {
                if (!srcDone) {
                    val inIdx = dec.dequeueInputBuffer(5_000L)
                    if (inIdx >= 0) {
                        val inBuf = dec.getInputBuffer(inIdx)!!
                        val size = extractor.readSampleData(inBuf, 0)
                        val pts = extractor.sampleTime
                        if (size < 0 || pts > endUs) {
                            dec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            srcDone = true
                        } else {
                            dec.queueInputBuffer(inIdx, 0, size, pts, 0)
                            extractor.advance()
                        }
                    }
                }

                if (!decDone) {
                    val outIdx = dec.dequeueOutputBuffer(decInfo, 5_000L)
                    if (outIdx >= 0) {
                        val pcmBuf = dec.getOutputBuffer(outIdx)
                        val isEos = (decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        if (pcmBuf != null && decInfo.size > 0 && decInfo.presentationTimeUs >= startUs) {
                            val bytes = ByteArray(decInfo.size)
                            pcmBuf.position(decInfo.offset)
                            pcmBuf.limit(decInfo.offset + decInfo.size)
                            pcmBuf.get(bytes)
                            var offset = 0
                            while (offset < bytes.size) {
                                val encInIdx = enc.dequeueInputBuffer(10_000L)
                                if (encInIdx >= 0) {
                                    val encInBuf = enc.getInputBuffer(encInIdx)!!
                                    encInBuf.clear()
                                    val chunk = min(encInBuf.remaining(), bytes.size - offset)
                                    encInBuf.put(bytes, offset, chunk)
                                    val relPts = (totalPcmBytes * 1_000_000L) / bytesPerSec
                                    totalPcmBytes += chunk
                                    enc.queueInputBuffer(encInIdx, 0, chunk, relPts, 0)
                                    offset += chunk
                                }
                                drainEncoder()
                            }
                        }
                        dec.releaseOutputBuffer(outIdx, false)
                        if (isEos) {
                            decDone = true
                            var eosQueued = false
                            var tries = 0
                            while (!eosQueued && tries < 200) {
                                val encInIdx = enc.dequeueInputBuffer(10_000L)
                                if (encInIdx >= 0) {
                                    enc.queueInputBuffer(encInIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    eosQueued = true
                                } else {
                                    drainEncoder()
                                    tries++
                                }
                            }
                            if (!eosQueued) break
                        }
                    }
                }
                drainEncoder()
            }
            return muxStarted && outFile.exists() && outFile.length() > 0L
        } catch (_: Exception) {
            return false
        } finally {
            try { extractor.release() } catch (_: Exception) {}
            try { decoder?.stop() } catch (_: Exception) {}
            try { decoder?.release() } catch (_: Exception) {}
            try { encoder?.stop() } catch (_: Exception) {}
            try { encoder?.release() } catch (_: Exception) {}
            if (muxStarted) try { muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
        }
    }

    private fun exportStoryMp4(
        outFile: File,
        snapshot: List<LayerSnapshot>,
        theme: BgTheme,
        durationMs: Long,
        audioSourceUri: Uri?,
        audioStartMs: Long,
        onProgress: (Int) -> Unit
    ): Boolean {
        val outW = 1080
        val outH = 1920

        // Pre-decode static photo layers once at crisp Full HD resolution
        val photoCache = mutableMapOf<String, Bitmap>()
        snapshot.filter { it.kind == LayerKind.PHOTO && it.uri != null }.forEach { s ->
            decodeSampledBitmap(s.uri!!, 1920)?.let { photoCache[s.id] = it }
        }
        // Open retrievers for video layers and detect real source bitrate & FPS (never crush quality!)
        val retrievers = mutableMapOf<String, MediaMetadataRetriever>()
        var maxSourceBitrate = 0
        var maxSourceFps = 0
        snapshot.filter { it.kind == LayerKind.VIDEO && it.uri != null }.forEach { s ->
            val videoUri = s.uri ?: return@forEach
            try {
                val ret = MediaMetadataRetriever().apply { setDataSource(activity, videoUri) }
                retrievers[s.id] = ret
                ret.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull()?.let { br ->
                    if (br > maxSourceBitrate) maxSourceBitrate = br
                }
                ret.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull()?.let { fr ->
                    val r = fr.toInt()
                    if (r > maxSourceFps) maxSourceFps = r
                }
            } catch (_: Exception) {
            }
            if (maxSourceFps < 30) {
                try {
                    val fex = MediaExtractor().apply { setDataSource(activity, videoUri, null) }
                    for (i in 0 until fex.trackCount) {
                        val fmt = fex.getTrackFormat(i)
                        val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                        if (mime.startsWith("video/") && fmt.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                            val fr = fmt.getInteger(MediaFormat.KEY_FRAME_RATE)
                            if (fr > maxSourceFps) maxSourceFps = fr
                            break
                        }
                    }
                    fex.release()
                } catch (_: Exception) {
                }
            }
        }

        val hasAnyVideo = snapshot.any { it.kind == LayerKind.VIDEO }
        val fps = if (hasAnyVideo && maxSourceFps > 0) maxSourceFps.coerceIn(30, 60) else 30
        val targetBitrate = if (hasAnyVideo) {
            // Preserve original video richness (e.g. 30-50 MB clips stay high-bitrate, zero compression stutter!)
            max(10_000_000, maxSourceBitrate).coerceAtMost(24_000_000)
        } else {
            6_000_000
        }
        val totalFrames = max(1, ((durationMs / 1000.0) * fps).toInt())

        // Audio extractor: direct copy for AAC/M4A, or transcode MP3/WAV/OGG/FLAC -> AAC temp file
        var audioExtractor: MediaExtractor? = null
        var audioTrackIndex = -1
        var audioFormat: MediaFormat? = null
        var tempAacFile: File? = null
        var audioStartForCopyMs = audioStartMs
        if (audioSourceUri != null) {
            try {
                val ex = MediaExtractor().apply { setDataSource(activity, audioSourceUri, null) }
                var foundMime = ""
                var foundAnyAudio = false
                for (i in 0 until ex.trackCount) {
                    val f = ex.getTrackFormat(i)
                    val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                    if (mime.startsWith("audio/mp4a")) {
                        ex.selectTrack(i)
                        audioExtractor = ex
                        audioTrackIndex = i
                        audioFormat = f
                        foundMime = mime
                        foundAnyAudio = true
                        break
                    } else if (mime.startsWith("audio/")) {
                        foundAnyAudio = true
                    }
                }
                if (audioTrackIndex < 0) {
                    ex.release()
                    if (foundAnyAudio && !foundMime.startsWith("audio/mp4a")) {
                        val tAac = File(activity.cacheDir, "ryft_audio_${System.currentTimeMillis()}.m4a")
                        if (transcodeAudioToAacFile(audioSourceUri, audioStartMs, durationMs, tAac)) {
                            tempAacFile = tAac
                            val ex2 = MediaExtractor().apply { setDataSource(tAac.absolutePath) }
                            for (i in 0 until ex2.trackCount) {
                                val f = ex2.getTrackFormat(i)
                                val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                                if (mime.startsWith("audio/mp4a")) {
                                    ex2.selectTrack(i)
                                    audioExtractor = ex2
                                    audioTrackIndex = i
                                    audioFormat = f
                                    audioStartForCopyMs = 0L
                                    break
                                }
                            }
                            if (audioTrackIndex < 0) ex2.release()
                        } else {
                            tAac.delete()
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        // FAST PATH: Try hardware GPU OpenGL ES 2.0 + sequential MediaCodec export (5x-15x faster!)
        try {
            val gpuLayers = snapshot.map { s ->
                InstaStoryGpuExporter.GpuLayer(
                    id = s.id,
                    isVideo = s.kind == LayerKind.VIDEO,
                    isPhoto = s.kind == LayerKind.PHOTO,
                    isMusicSticker = s.kind == LayerKind.MUSIC_STICKER,
                    uri = s.uri,
                    photoBitmap = photoCache[s.id],
                    text = s.text,
                    textStyle = s.textStyle,
                    aspect = s.aspect,
                    durationMs = s.durationMs,
                    trimStartMs = s.trimStartMs,
                    trimLengthMs = s.trimLengthMs,
                    cx = s.cx,
                    cy = s.cy,
                    widthFrac = s.widthFrac,
                    scale = s.scale,
                    rotationDeg = s.rotationDeg,
                    flipX = s.flipX,
                    shape = s.shape
                )
            }
            val gpuWroteAudio = InstaStoryGpuExporter.export(
                activity = activity,
                outFile = outFile,
                layers = gpuLayers,
                bgStartColor = theme.startColor,
                bgEndColor = theme.endColor,
                outW = outW,
                outH = outH,
                fps = fps,
                targetBitrate = targetBitrate,
                durationMs = durationMs,
                audioExtractor = audioExtractor,
                audioFormat = audioFormat,
                audioStartForCopyMs = audioStartForCopyMs,
                onProgress = onProgress
            )
            photoCache.values.forEach { try { it.recycle() } catch (_: Exception) {} }
            retrievers.values.forEach { try { it.release() } catch (_: Exception) {} }
            try { audioExtractor?.release() } catch (_: Exception) {}
            try { tempAacFile?.delete() } catch (_: Exception) {}
            return gpuWroteAudio
        } catch (_: Exception) {
            // Delete partial GPU output and fall back seamlessly to proven safe CPU path
            try { outFile.delete() } catch (_: Exception) {}
        }

        val vFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, outW, outH).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, targetBitrate)
            setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var inputSurface: Surface? = null
        var muxVideoTrack = -1
        var muxAudioTrack = -1
        var muxStarted = false
        val bufferInfo = MediaCodec.BufferInfo()
        var writtenVideoFrames = 0L
        var lastVideoPtsUs = -1L
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, outW.toFloat(), outH.toFloat(), theme.startColor, theme.endColor, Shader.TileMode.CLAMP)
        }

        try {
            codec.configure(vFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = codec.createInputSurface()
            codec.start()

            fun drain(endOfStream: Boolean) {
                if (endOfStream) codec.signalEndOfInputStream()
                while (true) {
                    val idx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                    if (idx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        if (!endOfStream) break
                    } else if (idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (!muxStarted) {
                            muxVideoTrack = muxer.addTrack(codec.outputFormat)
                            if (audioFormat != null) muxAudioTrack = muxer.addTrack(audioFormat)
                            muxer.start()
                            muxStarted = true
                        }
                    } else if (idx >= 0) {
                        val outBuf = codec.getOutputBuffer(idx)
                        if (outBuf != null && bufferInfo.size > 0 && muxStarted && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            // CRITICAL FIX: Override Surface's System.nanoTime() PTS with exact 0-based frame timeline!
                            // Exact integer math prevents cumulative rounding drift over 30-90s HD exports.
                            var fixedPtsUs = (writtenVideoFrames * 1_000_000L) / fps
                            if (fixedPtsUs <= lastVideoPtsUs) fixedPtsUs = lastVideoPtsUs + 1000L
                            lastVideoPtsUs = fixedPtsUs
                            writtenVideoFrames++
                            bufferInfo.presentationTimeUs = fixedPtsUs
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(muxVideoTrack, outBuf, bufferInfo)
                        }
                        codec.releaseOutputBuffer(idx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    }
                }
            }

            // Decode EVERY single frame smoothly using OPTION_CLOSEST at crisp full source-matched resolution
            val videoLayersSnap = snapshot.filter { it.kind == LayerKind.VIDEO }
            val videoReqDim = videoLayersSnap.associate { s ->
                val targetW = (s.widthFrac * outW * s.scale).toInt().coerceIn(720, 1920)
                val targetH = (targetW / max(0.35f, s.aspect)).toInt().coerceIn(720, 1920)
                s.id to max(targetW, targetH).coerceIn(720, 1920)
            }
            val cachedVidFrames = mutableMapOf<String, Bitmap?>()
            try {
                for (frameIdx in 0 until totalFrames) {
                    val timeMs = (frameIdx * 1000L) / fps
                    videoLayersSnap.forEach { s ->
                        val ret = retrievers[s.id]
                        if (ret != null) {
                            val clipLen = if (s.trimLengthMs > 0) s.trimLengthMs else max(1000L, s.durationMs)
                            val localMs = s.trimStartMs + (timeMs % max(1000L, clipLen))
                            val reqDim = videoReqDim[s.id] ?: 960
                            val prev = cachedVidFrames[s.id]
                            val next = try {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                                    ret.getScaledFrameAtTime(
                                        localMs * 1000L,
                                        MediaMetadataRetriever.OPTION_CLOSEST,
                                        reqDim,
                                        reqDim
                                    )
                                } else {
                                    ret.getFrameAtTime(localMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                                }
                            } catch (_: Exception) {
                                prev
                            }
                            if (next !== prev) {
                                cachedVidFrames[s.id] = next
                                if (prev != null && !prev.isRecycled) {
                                    try { prev.recycle() } catch (_: Exception) {}
                                }
                            }
                        }
                    }

                    val canvas = inputSurface.lockCanvas(null)
                    canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), bgPaint)
                    snapshot.forEach { s ->
                        val bmp = when (s.kind) {
                            LayerKind.PHOTO -> photoCache[s.id]
                            LayerKind.VIDEO -> cachedVidFrames[s.id]
                            else -> null
                        }
                        drawSnapshotOnCanvas(canvas, s, bmp, outW.toFloat(), outH.toFloat())
                    }
                    inputSurface.unlockCanvasAndPost(canvas)
                    drain(false)
                    onProgress(((frameIdx + 1) * 90) / totalFrames)
                }
                drain(true)

                // Copy trimmed AAC audio samples if available
                var wroteAudio = false
                if (muxStarted && muxAudioTrack >= 0 && audioExtractor != null) {
                    val startUs = audioStartForCopyMs * 1000L
                    val endUs = startUs + durationMs * 1000L
                    audioExtractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                    val aBuf = ByteBuffer.allocate(256 * 1024)
                    val aInfo = MediaCodec.BufferInfo()
                    var lastAudioPtsUs = -1L
                    while (true) {
                        val sampleSize = audioExtractor.readSampleData(aBuf, 0)
                        if (sampleSize < 0) break
                        val ptsUs = audioExtractor.sampleTime
                        if (ptsUs > endUs) break
                        if (ptsUs >= startUs) {
                            val relPts = max(0L, ptsUs - startUs)
                            if (relPts > lastAudioPtsUs) {
                                lastAudioPtsUs = relPts
                                aInfo.offset = 0
                                aInfo.size = sampleSize
                                aInfo.presentationTimeUs = relPts
                                aInfo.flags = audioExtractor.sampleFlags
                                muxer.writeSampleData(muxAudioTrack, aBuf, aInfo)
                                wroteAudio = true
                            }
                        }
                        audioExtractor.advance()
                    }
                }
                onProgress(100)
                return wroteAudio
            } finally {
                cachedVidFrames.values.forEach { b ->
                    if (b != null && !b.isRecycled) try { b.recycle() } catch (_: Exception) {}
                }
                cachedVidFrames.clear()
            }
        } finally {
            photoCache.values.forEach { try { it.recycle() } catch (_: Exception) {} }
            retrievers.values.forEach { try { it.release() } catch (_: Exception) {} }
            try { audioExtractor?.release() } catch (_: Exception) {}
            try { tempAacFile?.delete() } catch (_: Exception) {}
            try { codec.stop() } catch (_: Exception) {}
            try { codec.release() } catch (_: Exception) {}
            try { inputSurface?.release() } catch (_: Exception) {}
            if (muxStarted) try { muxer.stop() } catch (_: Exception) {}
            try { muxer.release() } catch (_: Exception) {}
        }
    }

    private fun drawSnapshotOnCanvas(canvas: Canvas, s: LayerSnapshot, bmp: Bitmap?, w: Float, h: Float) {
        canvas.save()
        canvas.translate(s.cx * w, s.cy * h)
        canvas.rotate(s.rotationDeg)
        canvas.scale(if (s.flipX) -s.scale else s.scale, s.scale)

        if ((s.kind == LayerKind.PHOTO || s.kind == LayerKind.VIDEO) && bmp != null && !bmp.isRecycled) {
            val aspect = if (s.shape == LayerShape.CIRCLE) 1f else (bmp.width.toFloat() / max(1, bmp.height))
            val lw = s.widthFrac * w
            val lh = lw / aspect
            val rect = RectF(-lw / 2f, -lh / 2f, lw / 2f, lh / 2f)

            when (s.shape) {
                LayerShape.POLAROID -> {
                    val pad = lw * 0.055f
                    val bot = lw * 0.19f
                    canvas.drawRect(RectF(rect.left - pad, rect.top - pad, rect.right + pad, rect.bottom + bot), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
                    canvas.save()
                    canvas.clipRect(rect)
                    canvas.drawBitmap(bmp, null, rect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                    canvas.restore()
                }
                LayerShape.CIRCLE -> {
                    val r = lw / 2f
                    canvas.drawCircle(0f, 0f, r + 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F5FFFFFF") })
                    canvas.save()
                    canvas.clipPath(Path().apply { addCircle(0f, 0f, r, Path.Direction.CW) })
                    val cover = max(lw / bmp.width, lw / bmp.height)
                    val dw = bmp.width * cover
                    val dh = bmp.height * cover
                    canvas.drawBitmap(bmp, null, RectF(-dw / 2f, -dh / 2f, dw / 2f, dh / 2f), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                    canvas.restore()
                }
                else -> {
                    val rad = if (s.shape == LayerShape.ROUNDED) min(lw, lh) * 0.11f else 0f
                    canvas.save()
                    if (rad > 0f) {
                        canvas.clipPath(Path().apply { addRoundRect(rect, rad, rad, Path.Direction.CW) })
                    } else {
                        canvas.clipRect(rect)
                    }
                    canvas.drawBitmap(bmp, null, rect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                    canvas.restore()
                }
            }
        } else if (s.text.isNotBlank()) {
            val isMusic = s.kind == LayerKind.MUSIC_STICKER
            val display = if (isMusic) "♫  ${s.text}" else s.text
            val fontSize = w * (if (isMusic) 0.044f else 0.056f)
            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = fontSize
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
                color = if (!isMusic && s.textStyle == TextStyleMode.PILL_LIGHT) Color.parseColor("#09090B") else Color.WHITE
            }
            val tw = tp.measureText(display)
            val px = if (isMusic) 32f else 30f
            val py = if (isMusic) 18f else 16f
            val pill = RectF(-tw / 2f - px, -fontSize / 2f - py, tw / 2f + px, fontSize / 2f + py)
            if (isMusic || s.textStyle != TextStyleMode.CLEAN) {
                canvas.drawRoundRect(pill, if (isMusic) 999f else 22f, if (isMusic) 999f else 22f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = when {
                        isMusic -> Color.parseColor("#D90A0C12")
                        s.textStyle == TextStyleMode.PILL_LIGHT -> Color.parseColor("#EBFFFFFF")
                        s.textStyle == TextStyleMode.VERMILION -> Color.parseColor("#FF4D2A")
                        else -> Color.parseColor("#CC0A0C12")
                    }
                })
            }
            val fm = tp.fontMetrics
            canvas.drawText(display, 0f, -(fm.ascent + fm.descent) / 2f, tp)
        }
        canvas.restore()
    }

    private fun saveBitmapToGallery(bitmap: Bitmap): String {
        val fileName = "Ryft_InstaStory_${System.currentTimeMillis()}.jpg"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/RyftInstaStory")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = activity.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: throw IllegalStateException("MediaStore failed")
            resolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "RyftInstaStory")
            if (!dir.exists()) dir.mkdirs()
            FileOutputStream(File(dir, fileName)).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        }
        return fileName
    }

    private fun saveMp4ToGallery(file: File, durationMs: Long): String {
        val fileName = "Ryft_InstaStory_${System.currentTimeMillis()}.mp4"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.DURATION, max(1000L, durationMs))
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/RyftInstaStory")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = activity.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: throw IllegalStateException("MediaStore video failed")
            resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "RyftInstaStory")
            if (!dir.exists()) dir.mkdirs()
            file.copyTo(File(dir, fileName), overwrite = true)
        }
        return fileName
    }
}
