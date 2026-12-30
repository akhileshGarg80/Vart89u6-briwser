package com.omnix.browser

import android.app.Activity
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.widget.Toast
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * Reuses the EXACT InstaStoryMusicUi picker & trimmer so users can pick any
 * YT Music song, local song, or preview and trim the exact part for an Alarm.
 * Audio is stored permanently in filesDir/omnix_alarms/ so alarms ring 100% offline.
 */
object AlarmMusicPickerHelper {

    fun openPicker(
        activity: Activity,
        initialTab: String = "yt",
        onPauseBackgroundAudio: () -> Unit = {},
        onPicked: (JSONObject) -> Unit
    ) {
        onPauseBackgroundAudio()
        InstaStoryMusicUi.openPickerSheet(
            activity = activity,
            initialTab = initialTab,
            onPauseBackgroundAudio = onPauseBackgroundAudio,
            onSelectSong = { song -> handleSongSelected(activity, song, onPicked) },
            onBrowseFileFallback = {
                Toast.makeText(activity, "Choose any song from YT Music or Local tab", Toast.LENGTH_SHORT).show()
            }
        )
    }

    private fun handleSongSelected(
        activity: Activity,
        song: InstaStoryMusicUi.StorySongItem,
        onPicked: (JSONObject) -> Unit
    ) {
        val outDir = AlarmReminderStore.alarmAudioDir(activity)
        when (song.source) {
            "local" -> {
                val uri = song.localUri ?: return
                Toast.makeText(activity, "Preparing \"${song.title}\"…", Toast.LENGTH_SHORT).show()
                Thread {
                    val copied = copyUriToPermanentFile(activity, uri, outDir)
                    activity.runOnUiThread {
                        if (copied == null) {
                            Toast.makeText(activity, "Could not load local audio", Toast.LENGTH_SHORT).show()
                            return@runOnUiThread
                        }
                        openTrimmerForSavedFile(activity, copied, song.title, song.artist, song.thumbUrl, onPicked)
                    }
                }.start()
            }
            "itunes" -> {
                if (song.streamUrl.isBlank()) return
                Toast.makeText(activity, "Saving \"${song.title}\" offline…", Toast.LENGTH_SHORT).show()
                Thread {
                    val temp = InstaStoryMusicUi.downloadDirectAudioToCache(activity.cacheDir, song.streamUrl, "alarm_prev")
                    val saved = if (temp != null && temp.exists()) {
                        val dest = File(outDir, "alarm_${System.currentTimeMillis()}.m4a")
                        try {
                            temp.copyTo(dest, overwrite = true)
                            temp.delete()
                            dest
                        } catch (_: Exception) { null }
                    } else null
                    activity.runOnUiThread {
                        if (saved == null) {
                            Toast.makeText(activity, "Could not download preview", Toast.LENGTH_SHORT).show()
                            return@runOnUiThread
                        }
                        openTrimmerForSavedFile(activity, saved, song.title, song.artist, song.thumbUrl, onPicked)
                    }
                }.start()
            }
            "yt" -> {
                downloadYtMusicForAlarm(activity, song, outDir, onPicked)
            }
        }
    }

    private fun downloadYtMusicForAlarm(
        activity: Activity,
        song: InstaStoryMusicUi.StorySongItem,
        outDir: File,
        onPicked: (JSONObject) -> Unit
    ) {
        Toast.makeText(activity, "Downloading \"${song.title}\" for offline alarm…", Toast.LENGTH_SHORT).show()
        Thread {
            var downloaded: File? = null
            try {
                if (!TurboSaverEngine.ensureYtDlpReady(activity.applicationContext)) {
                    throw IllegalStateException("YT Music engine not ready yet")
                }
                val stamp = "alarm_${System.currentTimeMillis()}"
                val outTemplate = File(outDir, "$stamp.%(ext)s").absolutePath
                val watchUrl = "https://www.youtube.com/watch?v=${song.ytVideoId}"
                val request = YoutubeDLRequest(watchUrl).apply {
                    addOption("--no-playlist")
                    addOption("-f", "bestaudio[ext=m4a]/bestaudio/b")
                    addOption("-x")
                    addOption("--audio-format", "m4a")
                    addOption("--audio-quality", "0")
                    addOption("-o", outTemplate)
                }
                YoutubeDL.getInstance().execute(request, "alarm_music_$stamp") { _, _, _ -> }
                downloaded = outDir.listFiles()
                    ?.firstOrNull { it.isFile && it.name.startsWith(stamp) && it.length() > 1024L }
                    ?: throw IllegalStateException("Audio download failed")
                val finalFile = downloaded
                activity.runOnUiThread {
                    openTrimmerForSavedFile(activity, finalFile, song.title, song.artist, song.thumbUrl, onPicked)
                }
            } catch (e: Exception) {
                try { downloaded?.delete() } catch (_: Exception) {}
                val errMsg = e.message.orEmpty()
                activity.runOnUiThread {
                    if (InstaStoryMusicUi.isYtUpdateRequiredError(errMsg)) {
                        InstaStoryMusicUi.showYtUpdateDialog(activity) {
                            downloadYtMusicForAlarm(activity, song, outDir, onPicked)
                        }
                    } else {
                        Toast.makeText(activity, "Download failed: ${errMsg.ifBlank { "Try again" }}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }.start()
    }

    fun openTrimmerForExistingFile(
        activity: Activity,
        filePath: String,
        title: String,
        artist: String,
        thumbUrl: String,
        initialStartMs: Int,
        initialLengthMs: Int,
        onPicked: (JSONObject) -> Unit
    ) {
        val file = File(filePath)
        if (!file.exists()) {
            Toast.makeText(activity, "Saved song not found — pick again", Toast.LENGTH_SHORT).show()
            return
        }
        openTrimmerForSavedFile(activity, file, title, artist, thumbUrl, onPicked, initialStartMs, initialLengthMs)
    }

    private fun openTrimmerForSavedFile(
        activity: Activity,
        file: File,
        title: String,
        artist: String,
        thumbUrl: String,
        onPicked: (JSONObject) -> Unit,
        initialStartMs: Int = 0,
        initialLengthMs: Int = 30_000
    ) {
        val mp = MediaPlayer()
        try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            mp.setDataSource(file.absolutePath)
            mp.prepare()
            val durationMs = mp.duration.coerceAtLeast(15_000)
            mp.isLooping = false
            try { mp.seekTo(initialStartMs.coerceIn(0, (durationMs - 1000).coerceAtLeast(0))) } catch (_: Exception) {}
            mp.start()

            InstaStoryMusicUi.openTrimmerSheet(
                activity = activity,
                songTitle = title.ifBlank { "Alarm Music" },
                thumbUrl = thumbUrl,
                musicPlayer = mp,
                totalDurationMs = durationMs,
                initialStartMs = initialStartMs,
                initialLengthMs = initialLengthMs,
                onApply = { startMs, lengthMs ->
                    try { mp.stop() } catch (_: Exception) {}
                    try { mp.release() } catch (_: Exception) {}
                    val res = JSONObject().apply {
                        put("title", title.take(60))
                        put("artist", artist.take(40))
                        put("thumbUrl", thumbUrl)
                        put("filePath", file.absolutePath)
                        put("startMs", startMs)
                        put("lengthMs", lengthMs)
                        put("durationMs", durationMs)
                    }
                    onPicked(res)
                },
                onDelete = {
                    try { mp.stop() } catch (_: Exception) {}
                    try { mp.release() } catch (_: Exception) {}
                    // Signal removal without crashing
                    onPicked(JSONObject().apply { put("removed", true) })
                },
                onDismiss = {
                    try { mp.stop() } catch (_: Exception) {}
                    try { mp.release() } catch (_: Exception) {}
                }
            )
        } catch (e: Exception) {
            try { mp.release() } catch (_: Exception) {}
            Toast.makeText(activity, "Could not open trimmer: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun copyUriToPermanentFile(activity: Activity, uri: Uri, outDir: File): File? {
        return try {
            val dest = File(outDir, "alarm_local_${System.currentTimeMillis()}.m4a")
            activity.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            } ?: return null
            if (dest.length() > 1024L) dest else null
        } catch (_: Exception) {
            null
        }
    }
}
