package com.omnix.browser

import android.app.Activity
import android.app.ProgressDialog
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.widget.Toast
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * Reuses InstaStoryMusicUi's picker & part-trimmer for Alarms, saving chosen
 * YT Music / iTunes / local tracks 100% offline inside filesDir/omnix_alarms/.
 */
object AlarmMusicPickerHelper {

    fun openPicker(
        activity: Activity,
        initialTab: String = "yt",
        onPauseBackgroundAudio: () -> Unit = {},
        onPicked: (JSONObject) -> Unit
    ) {
        InstaStoryMusicUi.openPickerSheet(
            activity = activity,
            initialTab = initialTab,
            onPauseBackgroundAudio = onPauseBackgroundAudio,
            onSelectSong = { song ->
                prepareOfflineAndTrim(activity, song, onPicked)
            },
            onBrowseFileFallback = {
                Toast.makeText(activity, "Choose any song from YT Music or Local tab!", Toast.LENGTH_SHORT).show()
            }
        )
    }

    private fun prepareOfflineAndTrim(
        activity: Activity,
        song: InstaStoryMusicUi.StorySongItem,
        onPicked: (JSONObject) -> Unit
    ) {
        val dir = File(activity.filesDir, "omnix_alarms").apply { if (!exists()) mkdirs() }
        @Suppress("DEPRECATION")
        val prog = ProgressDialog(activity).apply {
            setMessage("Saving alarm sound offline…")
            setCancelable(false)
            try { show() } catch (_: Exception) {}
        }

        Thread {
            var savedFile: File? = null
            try {
                val safeId = song.id.replace(Regex("[^a-zA-Z0-9_-]"), "").take(24).ifBlank { System.currentTimeMillis().toString() }
                savedFile = when {
                    song.source == "local" && song.localUri != null -> {
                        val dest = File(dir, "local_${safeId}.m4a")
                        activity.contentResolver.openInputStream(song.localUri)?.use { inp ->
                            FileOutputStream(dest).use { out -> inp.copyTo(out) }
                        }
                        dest.takeIf { it.exists() && it.length() > 1024L }
                    }
                    song.streamUrl.isNotBlank() -> {
                        val dl = InstaStoryMusicUi.downloadDirectAudioToCache(dir, song.streamUrl, "alm_${safeId}")
                        dl?.takeIf { it.exists() && it.length() > 1024L }
                    }
                    song.ytVideoId.isNotBlank() -> {
                        val dest = File(dir, "yt_${safeId}.m4a")
                        if (dest.exists() && dest.length() > 4096L) {
                            dest
                        } else {
                            val req = YoutubeDLRequest("https://www.youtube.com/watch?v=${song.ytVideoId}")
                            req.addOption("-f", "bestaudio[ext=m4a]/bestaudio")
                            req.addOption("-o", dest.absolutePath)
                            req.addOption("--no-playlist")
                            YoutubeDL.getInstance().execute(req)
                            dest.takeIf { it.exists() && it.length() > 1024L }
                        }
                    }
                    else -> null
                }
            } catch (_: Exception) {
                savedFile = null
            }

            activity.runOnUiThread {
                try { prog.dismiss() } catch (_: Exception) {}
                val file = savedFile
                if (file == null) {
                    Toast.makeText(activity, "Could not save song offline. Try another track.", Toast.LENGTH_SHORT).show()
                    return@runOnUiThread
                }
                openTrimmerForExistingFile(
                    activity = activity,
                    filePath = file.absolutePath,
                    title = song.title,
                    artist = song.artist,
                    thumbUrl = song.thumbUrl,
                    initialStartMs = 0,
                    initialLengthMs = 30_000,
                    onPicked = onPicked
                )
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
        if (!file.exists() || file.length() <= 1024L) {
            Toast.makeText(activity, "Offline song file not found.", Toast.LENGTH_SHORT).show()
            return
        }

        var mp: MediaPlayer? = null
        var durMs = 30_000
        try {
            mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(file.absolutePath)
                prepare()
                durMs = duration.coerceAtLeast(15_000)
            }
        } catch (_: Exception) {
            try { mp?.release() } catch (_: Exception) {}
            mp = null
        }

        fun releasePlayer() {
            try { mp?.stop() } catch (_: Exception) {}
            try { mp?.release() } catch (_: Exception) {}
            mp = null
        }

        InstaStoryMusicUi.openTrimmerSheet(
            activity = activity,
            songTitle = title.ifBlank { "Alarm Song" },
            thumbUrl = thumbUrl,
            musicPlayer = mp,
            totalDurationMs = durMs,
            initialStartMs = initialStartMs,
            initialLengthMs = initialLengthMs,
            onApply = { startMs, lengthMs ->
                releasePlayer()
                val res = JSONObject().apply {
                    put("filePath", file.absolutePath)
                    put("title", title)
                    put("artist", artist)
                    put("thumbUrl", thumbUrl)
                    put("startMs", startMs)
                    put("lengthMs", lengthMs)
                    put("durationMs", durMs)
                }
                onPicked(res)
            },
            onDelete = {
                releasePlayer()
                onPicked(JSONObject().apply { put("deleted", true) })
            },
            onDismiss = {
                releasePlayer()
            }
        )
    }
}
