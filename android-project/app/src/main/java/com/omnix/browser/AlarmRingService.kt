package com.omnix.browser

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import java.io.File
import java.util.Locale

/**
 * Foreground service that wakes the screen, plays offline Alarm music/tone at selected volume,
 * OR plays a 5-second gentle chime followed by TextToSpeech voice reminder note (repeating every
 * 1 minute until the user taps CUT).
 */
class AlarmRingService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var mediaPlayer: MediaPlayer? = null
    private var tts: TextToSpeech? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var activeId: String = ""
    private var activeKind: String = "alarm"
    private var activeTestOnly: Boolean = false
    private var loopRunnable: Runnable? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action.orEmpty()
        if (action == AlarmScheduler.ACTION_DISMISS) {
            val id = intent?.getStringExtra(AlarmScheduler.EXTRA_ID).orEmpty().ifBlank { activeId }
            val kind = intent?.getStringExtra("extra_kind").orEmpty().ifBlank { activeKind }
            if (kind == "reminder" && id.isNotBlank()) {
                AlarmScheduler.cancelReminder(this, id)
                val existing = AlarmReminderStore.getReminder(this, id)
                if (existing != null && !activeTestOnly) {
                    AlarmReminderStore.saveReminder(this, existing.copy(enabled = false))
                }
            }
            stopAlertAndSelf()
            return START_NOT_STICKY
        }

        if (action == AlarmScheduler.ACTION_ALARM_SNOOZE) {
            val id = intent?.getStringExtra(AlarmScheduler.EXTRA_ID).orEmpty().ifBlank { activeId }
            if (id.isNotBlank()) {
                AlarmScheduler.scheduleSnooze(this, id, 5)
            }
            stopAlertAndSelf()
            return START_NOT_STICKY
        }

        val id = intent?.getStringExtra(AlarmScheduler.EXTRA_ID).orEmpty()
        val testOnly = intent?.getBooleanExtra(AlarmScheduler.EXTRA_TEST_ONLY, false) == true
        activeId = id
        activeTestOnly = testOnly

        val isReminder = action == AlarmScheduler.ACTION_REMINDER_FIRE || action == AlarmScheduler.ACTION_REMINDER_REPEAT
        activeKind = if (isReminder) "reminder" else "alarm"

        acquireWakeLock()

        val title: String
        val body: String
        if (isReminder) {
            val item = AlarmReminderStore.getReminder(this, id)
            title = "Voice Reminder"
            body = item?.note?.ifBlank { "Aapka reminder hai" } ?: "Aapka reminder hai"
        } else {
            val item = AlarmReminderStore.getAlarm(this, id)
            title = item?.label?.ifBlank { "Alarm" } ?: "Alarm"
            body = if (item?.toneType == "music" && item.musicTitle.isNotBlank()) item.musicTitle else "Tap Dismiss to stop"
        }

        val notif = buildNotification(title, body, isReminder, id)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(NOTIF_ID, notif)
            }
        } catch (_: Exception) {}

        // Launch full-screen over-lockscreen Activity
        val uiIntent = Intent(this, AlarmAlertActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("extra_kind", activeKind)
            putExtra(AlarmScheduler.EXTRA_ID, id)
            putExtra("extra_title", title)
            putExtra("extra_body", body)
        }
        try { startActivity(uiIntent) } catch (_: Exception) {}

        stopPlaybackOnly()
        if (isReminder) {
            val item = AlarmReminderStore.getReminder(this, id)
            startReminderSequence(item)
        } else {
            val item = AlarmReminderStore.getAlarm(this, id)
            if (item != null && item.days.isNotEmpty() && !testOnly) {
                AlarmScheduler.scheduleAlarm(this, item)
            } else if (item != null && !testOnly) {
                AlarmReminderStore.saveAlarm(this, item.copy(enabled = false))
            }
            startAlarmPlayback(item)
        }

        return START_NOT_STICKY
    }

    private fun startAlarmPlayback(item: AlarmItem?) {
        val vol = ((item?.volume ?: 85).coerceIn(5, 100)) / 100f
        val startMs = item?.musicStartMs?.coerceAtLeast(0) ?: 0
        val lenMs = item?.musicLengthMs?.coerceAtLeast(0) ?: 0
        val musicFile = if (item?.toneType == "music" && item.musicFilePath.isNotBlank()) {
            File(item.musicFilePath).takeIf { it.exists() && it.length() > 1024L }
        } else null
        val src = musicFile ?: ToneSynth.getOrCreateAlarmTone(this, item?.builtinTone ?: "sunrise")
        val useTrim = musicFile != null && lenMs > 1000

        try {
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setVolume(vol, vol)
                setDataSource(src.absolutePath)
                isLooping = !useTrim
                prepare()
                if (useTrim && startMs < duration) seekTo(startMs)
                start()
            }
            if (useTrim) {
                val r = object : Runnable {
                    override fun run() {
                        val mp = mediaPlayer ?: return
                        try {
                            if (mp.currentPosition >= startMs + lenMs) {
                                mp.seekTo(startMs)
                            }
                        } catch (_: Exception) {}
                        handler.postDelayed(this, 350L)
                    }
                }
                loopRunnable = r
                handler.postDelayed(r, 350L)
            }
        } catch (_: Exception) {}
    }

    private fun startReminderSequence(item: ReminderItem?) {
        val vol = ((item?.volume ?: 85).coerceIn(5, 100)) / 100f
        val note = item?.note?.ifBlank { "Aapka reminder hai" } ?: "Aapka reminder hai"
        val lang = item?.speakLang?.ifBlank { "hi-IN" } ?: "hi-IN"
        val chime = ToneSynth.getOrCreateReminderChime(this, item?.chimeStyle ?: "soft")
        val repeatMin = item?.repeatEveryMin?.coerceIn(1, 30) ?: 1

        if (!activeTestOnly && item != null) {
            AlarmScheduler.scheduleReminderRepeat(this, item.id, repeatMin)
        }

        var spoken = false
        fun speakNow() {
            if (spoken) return
            spoken = true
            try {
                tts?.shutdown()
            } catch (_: Exception) {}
            tts = TextToSpeech(this) { status ->
                if (status != TextToSpeech.SUCCESS) return@TextToSpeech
                val engine = tts ?: return@TextToSpeech
                val loc = try {
                    val parts = lang.split("-", "_")
                    if (parts.size >= 2) Locale(parts[0], parts[1]) else Locale(lang)
                } catch (_: Exception) {
                    Locale("hi", "IN")
                }
                try {
                    engine.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    engine.language = loc
                    engine.setSpeechRate(0.95f)
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {}
                        override fun onDone(utteranceId: String?) {}
                        override fun onError(utteranceId: String?) {}
                    })
                    engine.speak(note, TextToSpeech.QUEUE_FLUSH, null, "omnix_rem_${System.currentTimeMillis()}")
                } catch (_: Exception) {}
            }
        }

        try {
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setVolume(vol, vol)
                setDataSource(chime.absolutePath)
                setOnCompletionListener {
                    stopPlaybackOnly()
                    speakNow()
                }
                setOnErrorListener { _, _, _ ->
                    stopPlaybackOnly()
                    speakNow()
                    true
                }
                prepare()
                start()
            }
            handler.postDelayed({
                stopPlaybackOnly()
                speakNow()
            }, 5400L)
        } catch (_: Exception) {
            speakNow()
        }
    }

    private fun buildNotification(title: String, body: String, isReminder: Boolean, id: String): Notification {
        val openPi = PendingIntent.getActivity(
            this, 441,
            Intent(this, AlarmAlertActivity::class.java).apply {
                putExtra("extra_kind", if (isReminder) "reminder" else "alarm")
                putExtra(AlarmScheduler.EXTRA_ID, id)
                putExtra("extra_title", title)
                putExtra("extra_body", body)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val dismissPi = PendingIntent.getService(
            this, 442,
            Intent(this, AlarmRingService::class.java).apply {
                action = AlarmScheduler.ACTION_DISMISS
                putExtra(AlarmScheduler.EXTRA_ID, id)
                putExtra("extra_kind", if (isReminder) "reminder" else "alarm")
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_turbo)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setFullScreenIntent(openPi, true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, if (isReminder) "CUT" else "Dismiss", dismissPi)

        if (!isReminder) {
            val snoozePi = PendingIntent.getService(
                this, 443,
                Intent(this, AlarmRingService::class.java).apply {
                    action = AlarmScheduler.ACTION_ALARM_SNOOZE
                    putExtra(AlarmScheduler.EXTRA_ID, id)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(android.R.drawable.ic_lock_idle_alarm, "Snooze 5m", snoozePi)
        }
        return builder.build()
    }

    private fun acquireWakeLock() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "omnix:alarm_wake").apply {
                acquire(120_000L)
            }
        } catch (_: Exception) {}
    }

    private fun stopPlaybackOnly() {
        loopRunnable?.let { handler.removeCallbacks(it) }
        loopRunnable = null
        try { mediaPlayer?.stop() } catch (_: Exception) {}
        try { mediaPlayer?.release() } catch (_: Exception) {}
        mediaPlayer = null
    }

    private fun stopAlertAndSelf() {
        handler.removeCallbacksAndMessages(null)
        stopPlaybackOnly()
        try { tts?.stop(); tts?.shutdown() } catch (_: Exception) {}
        tts = null
        try { wakeLock?.release() } catch (_: Exception) {}
        wakeLock = null
        try { stopForeground(STOP_FOREGROUND_REMOVE) } catch (_: Exception) {}
        stopSelf()
    }

    override fun onDestroy() {
        stopPlaybackOnly()
        try { tts?.stop(); tts?.shutdown() } catch (_: Exception) {}
        try { wakeLock?.release() } catch (_: Exception) {}
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "omnix_alarm_channel"
        private const val NOTIF_ID = 4099

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Alarms & Voice Reminders",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Wakes phone for offline alarms and speaking reminders"
                    setSound(null, null)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }
}
