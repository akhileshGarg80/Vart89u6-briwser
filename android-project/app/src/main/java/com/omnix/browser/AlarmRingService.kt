package com.omnix.browser

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

class AlarmRingService : Service() {

    companion object {
        const val CHANNEL_ID = "omnix_alarm_alerts_v1"
        const val NOTIF_ID_ALARM = 9101
        const val NOTIF_ID_REMINDER = 9102

        const val EXTRA_MODE = "extra_mode" // "alarm" | "reminder"
        const val EXTRA_STATUS_CB = "extra_status"

        @Volatile var activeMode: String? = null
        @Volatile var activeId: String? = null
        @Volatile var activeTitle: String = ""
        @Volatile var activeSubtitle: String = ""
        @Volatile var activeNote: String = ""
        @Volatile var activeThumbUrl: String = ""
        @Volatile var activeVolume: Int = 85
        @Volatile var activeSnoozeMin: Int = 5
        @Volatile var activeIsTest: Boolean = false
        @Volatile var activeStatusText: String = ""

        @Volatile var onStateChanged: (() -> Unit)? = null
        @Volatile var onDismissed: (() -> Unit)? = null

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (nm.getNotificationChannel(CHANNEL_ID) != null) return
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Alarms & Voice Reminders",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Full-screen offline alarms and speaking reminders"
                    setSound(null, null) // Service plays audio via USAGE_ALARM itself
                    enableVibration(false)
                    setBypassDnd(true)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var mediaPlayer: MediaPlayer? = null
    private var tts: TextToSpeech? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var clipLoopRunnable: Runnable? = null
    private var safetyStopRunnable: Runnable? = null
    private var ttsFallbackRunnable: Runnable? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
        acquireWakeLock()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action.orEmpty()
        when (action) {
            AlarmScheduler.ACTION_ALARM_DISMISS -> {
                handleAlarmDismiss(intent?.getStringExtra(AlarmScheduler.EXTRA_ID))
                return START_NOT_STICKY
            }
            AlarmScheduler.ACTION_ALARM_SNOOZE -> {
                handleAlarmSnooze(intent?.getStringExtra(AlarmScheduler.EXTRA_ID))
                return START_NOT_STICKY
            }
            AlarmScheduler.ACTION_REMINDER_CUT -> {
                handleReminderCut(intent?.getStringExtra(AlarmScheduler.EXTRA_ID))
                return START_NOT_STICKY
            }
            AlarmScheduler.ACTION_ALARM_FIRE -> {
                val id = intent?.getStringExtra(AlarmScheduler.EXTRA_ID).orEmpty()
                val isTest = intent?.getBooleanExtra(AlarmScheduler.EXTRA_TEST_ONLY, false) ?: false
                startAlarm(id, isTest)
                return START_STICKY
            }
            AlarmScheduler.ACTION_REMINDER_FIRE -> {
                val id = intent?.getStringExtra(AlarmScheduler.EXTRA_ID).orEmpty()
                val isRepeat = intent?.getBooleanExtra(AlarmScheduler.EXTRA_IS_REPEAT, false) ?: false
                val isTest = intent?.getBooleanExtra(AlarmScheduler.EXTRA_TEST_ONLY, false) ?: false
                startReminder(id, isRepeat, isTest)
                return START_STICKY
            }
            else -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
    }

    // -------------------- Wake Lock & Volume --------------------

    private fun acquireWakeLock() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            if (wakeLock == null) {
                wakeLock = pm.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "OmniX:AlarmRingWakeLock"
                ).apply { setReferenceCounted(false) }
            }
            wakeLock?.acquire(10 * 60_000L) // max 10 min safety
        } catch (_: Exception) {}
    }

    private fun applyAlarmVolume(percent: Int) {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val current = am.getStreamVolume(AudioManager.STREAM_ALARM)
            val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_ALARM).coerceAtLeast(1)
            AlarmReminderStore.savePreviousAlarmVolume(this, current)
            val target = ((percent.coerceIn(5, 100) / 100f) * maxVol).roundToInt().coerceIn(1, maxVol)
            am.setStreamVolume(AudioManager.STREAM_ALARM, target, 0)
        } catch (_: Exception) {}
    }

    private fun restoreAlarmVolume() {
        try {
            val prev = AlarmReminderStore.popPreviousAlarmVolume(this)
            if (prev >= 0) {
                val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                am.setStreamVolume(AudioManager.STREAM_ALARM, prev, 0)
            }
        } catch (_: Exception) {}
    }

    private fun startVibration() {
        try {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            val pattern = longArrayOf(0, 600, 400, 600, 700)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0), attrs)
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, 0)
            }
        } catch (_: Exception) {}
    }

    private fun stopAudioAndVibration() {
        clipLoopRunnable?.let { handler.removeCallbacks(it) }
        clipLoopRunnable = null
        safetyStopRunnable?.let { handler.removeCallbacks(it) }
        safetyStopRunnable = null
        ttsFallbackRunnable?.let { handler.removeCallbacks(it) }
        ttsFallbackRunnable = null

        try { mediaPlayer?.stop() } catch (_: Exception) {}
        try { mediaPlayer?.release() } catch (_: Exception) {}
        mediaPlayer = null

        try { tts?.stop() } catch (_: Exception) {}
        try { tts?.shutdown() } catch (_: Exception) {}
        tts = null

        try { vibrator?.cancel() } catch (_: Exception) {}
    }

    // -------------------- ALARM MODE --------------------

    private fun startAlarm(id: String, isTest: Boolean) {
        stopAudioAndVibration()
        val alarm = AlarmReminderStore.getAlarm(this, id) ?: run {
            stopSelf()
            return
        }

        // Schedule next repeating day right away (or disable one-time after firing unless test)
        if (!isTest) {
            if (alarm.days.isEmpty()) {
                AlarmReminderStore.saveAlarm(this, alarm.copy(enabled = false))
            } else {
                AlarmScheduler.scheduleAlarm(this, alarm)
            }
        }

        activeMode = "alarm"
        activeId = alarm.id
        activeTitle = alarm.label.ifBlank { "Alarm" }
        activeSubtitle = if (alarm.toneType == "music" && alarm.musicTitle.isNotBlank()) {
            alarm.musicTitle
        } else {
            "Tone · ${alarm.builtinTone.replaceFirstChar { it.uppercase() }}"
        }
        activeNote = ""
        activeThumbUrl = if (alarm.toneType == "music") alarm.musicThumbUrl else ""
        activeVolume = alarm.volume
        activeSnoozeMin = alarm.snoozeMinutes
        activeIsTest = isTest
        activeStatusText = "Volume ${alarm.volume}%"

        startForeground(NOTIF_ID_ALARM, buildAlarmNotification(alarm, isTest))
        applyAlarmVolume(alarm.volume)
        if (alarm.vibrate) startVibration()

        // Launch full-screen alert over lock screen immediately
        launchAlertActivity("alarm", alarm.id, isTest)
        onStateChanged?.invoke()

        // Pick offline audio file (YT Music / local saved clip or synthesized built-in tone)
        val musicFile = if (alarm.toneType == "music" && alarm.musicFilePath.isNotBlank()) {
            File(alarm.musicFilePath).takeIf { it.exists() && it.length() > 1024L }
        } else null

        val targetFile = musicFile ?: ToneSynth.getOrCreateAlarmTone(this, alarm.builtinTone)
        val clipStart = if (musicFile != null) alarm.musicStartMs.coerceAtLeast(0) else 0
        val clipLen = if (musicFile != null) alarm.musicLengthMs.coerceAtLeast(0) else 0

        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(targetFile.absolutePath)
                isLooping = (clipLen <= 0)
                setOnPreparedListener { player ->
                    val dur = player.duration.coerceAtLeast(0)
                    val safeStart = if (dur > 1000) clipStart.coerceIn(0, dur - 1000) else 0
                    if (safeStart > 0) {
                        try { player.seekTo(safeStart) } catch (_: Exception) {}
                    }
                    player.start()
                    if (clipLen > 0 && dur > safeStart + 1000) {
                        val endPos = (safeStart + clipLen).coerceAtMost(dur)
                        startClipLooper(player, safeStart, endPos)
                    }
                }
                setOnCompletionListener { player ->
                    try {
                        player.seekTo(clipStart.coerceAtLeast(0))
                        player.start()
                    } catch (_: Exception) {}
                }
                setOnErrorListener { _, _, _ ->
                    playFallbackBuiltinTone(alarm.builtinTone)
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
        } catch (_: Exception) {
            playFallbackBuiltinTone(alarm.builtinTone)
        }

        // Auto-stop after 10 minutes so battery is never drained forever
        val stopR = Runnable { handleAlarmDismiss(alarm.id) }
        safetyStopRunnable = stopR
        handler.postDelayed(stopR, 10 * 60_000L)
    }

    private fun startClipLooper(player: MediaPlayer, startMs: Int, endMs: Int) {
        clipLoopRunnable?.let { handler.removeCallbacks(it) }
        val r = object : Runnable {
            override fun run() {
                try {
                    if (mediaPlayer === player && player.isPlaying) {
                        if (player.currentPosition >= endMs - 150) {
                            player.seekTo(startMs)
                        }
                    }
                } catch (_: Exception) {}
                handler.postDelayed(this, 200L)
            }
        }
        clipLoopRunnable = r
        handler.postDelayed(r, 200L)
    }

    private fun playFallbackBuiltinTone(style: String) {
        try {
            val f = ToneSynth.getOrCreateAlarmTone(this, style)
            mediaPlayer?.release()
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(f.absolutePath)
                isLooping = true
                prepare()
                start()
            }
        } catch (_: Exception) {}
    }

    private fun handleAlarmDismiss(id: String?) {
        val targetId = id ?: activeId
        if (!targetId.isNullOrBlank()) {
            AlarmScheduler.cancelAlarm(this, targetId.replace("_snz", ""))
            // Keep repeating days scheduled
            val alarm = AlarmReminderStore.getAlarm(this, targetId)
            if (alarm != null && alarm.enabled && alarm.days.isNotEmpty()) {
                AlarmScheduler.scheduleAlarm(this, alarm)
            }
        }
        finishAndCleanup()
    }

    private fun handleAlarmSnooze(id: String?) {
        val targetId = id ?: activeId
        val isTest = activeIsTest
        val snoozeMin = activeSnoozeMin
        if (!targetId.isNullOrBlank() && !isTest) {
            AlarmScheduler.scheduleAlarmSnooze(this, targetId, snoozeMin)
        }
        finishAndCleanup()
    }

    // -------------------- REMINDER MODE --------------------

    private fun startReminder(id: String, isRepeat: Boolean, isTest: Boolean) {
        stopAudioAndVibration()
        val reminder = AlarmReminderStore.getReminder(this, id) ?: run {
            stopSelf()
            return
        }

        // First trigger schedules the 1-minute repeat automatically so even if the phone
        // sleeps right after TTS finishes, it repeats every 1 min until user taps CUT!
        if (!isTest) {
            if (!isRepeat && reminder.repeat == "daily") {
                AlarmScheduler.scheduleReminder(this, reminder)
            }
            AlarmScheduler.scheduleReminderRepeat(this, reminder.id, 60_000L)
        }

        val speakText = reminder.note.ifBlank { "Aapka reminder hai" }
        activeMode = "reminder"
        activeId = reminder.id
        activeTitle = "Voice Reminder"
        activeSubtitle = if (isRepeat) "Repeating every 1 min · Cut to stop" else "Gentle 5s tune + Voice"
        activeNote = speakText
        activeThumbUrl = ""
        activeVolume = reminder.volume
        activeSnoozeMin = 1
        activeIsTest = isTest
        activeStatusText = "Playing gentle 5s tune…"

        startForeground(NOTIF_ID_REMINDER, buildReminderNotification(reminder, isTest))
        applyAlarmVolume(reminder.volume)
        launchAlertActivity("reminder", reminder.id, isTest)
        onStateChanged?.invoke()

        // Step 1: Gentle ~5 second offline tune
        val chimeFile = ToneSynth.getOrCreateReminderChime(this, reminder.chimeStyle)
        var spoke = false
        fun proceedToSpeak() {
            if (spoke || activeMode != "reminder" || activeId != reminder.id) return
            spoke = true
            ttsFallbackRunnable?.let { handler.removeCallbacks(it) }
            speakReminderNote(reminder, speakText)
        }

        try {
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(chimeFile.absolutePath)
                setOnCompletionListener {
                    try { it.release() } catch (_: Exception) {}
                    mediaPlayer = null
                    proceedToSpeak()
                }
                setOnErrorListener { _, _, _ ->
                    proceedToSpeak()
                    true
                }
                prepare()
                start()
            }
        } catch (_: Exception) {
            proceedToSpeak()
        }

        // Fallback in case MediaPlayer never calls onCompletion
        val fb = Runnable { proceedToSpeak() }
        ttsFallbackRunnable = fb
        handler.postDelayed(fb, 5800L)

        // Short gentle vibration cue
        try {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(320, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(320)
            }
        } catch (_: Exception) {}
    }

    private fun speakReminderNote(reminder: ReminderItem, text: String) {
        activeStatusText = "Speaking your note…"
        onStateChanged?.invoke()

        try { tts?.shutdown() } catch (_: Exception) {}
        tts = TextToSpeech(this) { status ->
            if (status != TextToSpeech.SUCCESS) {
                activeStatusText = if (activeIsTest) "Voice preview unavailable" else "Will repeat in 1 min · Tap Cut to stop"
                onStateChanged?.invoke()
                return@TextToSpeech
            }
            val engine = tts ?: return@TextToSpeech
            try {
                engine.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
            } catch (_: Exception) {}

            val preferred = if (reminder.speakLang == "en-IN") Locale("en", "IN") else Locale("hi", "IN")
            val r1 = engine.setLanguage(preferred)
            if (r1 == TextToSpeech.LANG_MISSING_DATA || r1 == TextToSpeech.LANG_NOT_SUPPORTED) {
                val r2 = engine.setLanguage(Locale("en", "IN"))
                if (r2 == TextToSpeech.LANG_MISSING_DATA || r2 == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine.setLanguage(Locale.getDefault())
                }
            }
            engine.setSpeechRate(0.95f)
            engine.setPitch(1.0f)
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    handler.post {
                        if (activeMode == "reminder" && activeId == reminder.id) {
                            activeStatusText = if (activeIsTest) {
                                "Preview done · Tap Cut to close"
                            } else {
                                "Repeats in 1 min unless you tap Cut"
                            }
                            onStateChanged?.invoke()
                        }
                    }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {}
            })
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "omnix_rem_${reminder.id}")
        }
    }

    private fun handleReminderCut(id: String?) {
        val targetId = id ?: activeId
        if (!targetId.isNullOrBlank()) {
            AlarmScheduler.cancelReminderRepeat(this, targetId)
            val rem = AlarmReminderStore.getReminder(this, targetId)
            if (rem != null && !activeIsTest) {
                if (rem.repeat == "once") {
                    AlarmReminderStore.saveReminder(this, rem.copy(enabled = false))
                } else {
                    AlarmScheduler.scheduleReminder(this, rem)
                }
            }
        }
        finishAndCleanup()
    }

    private fun finishAndCleanup() {
        stopAudioAndVibration()
        restoreAlarmVolume()
        activeMode = null
        activeId = null
        activeStatusText = ""
        onDismissed?.invoke()
        try { wakeLock?.release() } catch (_: Exception) {}
        try { stopForeground(STOP_FOREGROUND_REMOVE) } catch (_: Exception) {}
        stopSelf()
    }

    // -------------------- Lock-Screen Activity & Notifications --------------------

    private fun launchAlertActivity(mode: String, id: String, isTest: Boolean) {
        try {
            val i = Intent(this, AlarmAlertActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_MODE, mode)
                putExtra(AlarmScheduler.EXTRA_ID, id)
                putExtra(AlarmScheduler.EXTRA_TEST_ONLY, isTest)
            }
            startActivity(i)
        } catch (_: Exception) {}
    }

    private fun buildAlarmNotification(alarm: AlarmItem, isTest: Boolean): Notification {
        val fullScreenIntent = Intent(this, AlarmAlertActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_MODE, "alarm")
            putExtra(AlarmScheduler.EXTRA_ID, alarm.id)
            putExtra(AlarmScheduler.EXTRA_TEST_ONLY, isTest)
        }
        val fullPi = PendingIntent.getActivity(
            this, 9110, fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val dismissPi = PendingIntent.getService(
            this, 9111,
            Intent(this, AlarmRingService::class.java).apply {
                action = AlarmScheduler.ACTION_ALARM_DISMISS
                putExtra(AlarmScheduler.EXTRA_ID, alarm.id)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val snoozePi = PendingIntent.getService(
            this, 9112,
            Intent(this, AlarmRingService::class.java).apply {
                action = AlarmScheduler.ACTION_ALARM_SNOOZE
                putExtra(AlarmScheduler.EXTRA_ID, alarm.id)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val timeText = format12h(alarm.hour, alarm.minute)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_turbo)
            .setContentTitle("$timeText · ${alarm.label}")
            .setContentText(
                if (alarm.toneType == "music" && alarm.musicTitle.isNotBlank()) alarm.musicTitle
                else "OmniX Smart Alarm ringing"
            )
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullPi, true)
            .setContentIntent(fullPi)
            .addAction(0, "Snooze ${alarm.snoozeMinutes}m", snoozePi)
            .addAction(0, "Stop Alarm", dismissPi)
            .build()
    }

    private fun buildReminderNotification(reminder: ReminderItem, isTest: Boolean): Notification {
        val fullScreenIntent = Intent(this, AlarmAlertActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_MODE, "reminder")
            putExtra(AlarmScheduler.EXTRA_ID, reminder.id)
            putExtra(AlarmScheduler.EXTRA_TEST_ONLY, isTest)
        }
        val fullPi = PendingIntent.getActivity(
            this, 9120, fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val cutPi = PendingIntent.getService(
            this, 9121,
            Intent(this, AlarmRingService::class.java).apply {
                action = AlarmScheduler.ACTION_REMINDER_CUT
                putExtra(AlarmScheduler.EXTRA_ID, reminder.id)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_turbo)
            .setContentTitle("Reminder · ${format12h(reminder.hour, reminder.minute)}")
            .setContentText(reminder.note.ifBlank { "Tap Cut to stop repeating" })
            .setStyle(NotificationCompat.BigTextStyle().bigText(reminder.note.ifBlank { "Voice Reminder" }))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullPi, true)
            .setContentIntent(fullPi)
            .addAction(0, "CUT · Band Karo", cutPi)
            .build()
    }

    private fun format12h(h24: Int, min: Int): String {
        val ampm = if (h24 >= 12) "PM" else "AM"
        val h12 = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        return "$h12:${min.toString().padStart(2, '0')} $ampm"
    }

    override fun onDestroy() {
        stopAudioAndVibration()
        restoreAlarmVolume()
        try { wakeLock?.release() } catch (_: Exception) {}
        super.onDestroy()
    }
}
