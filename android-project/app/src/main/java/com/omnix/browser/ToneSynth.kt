package com.omnix.browser

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Generates clean offline WAV tones & gentle 5-second voice-reminder chimes locally.
 */
object ToneSynth {
    private const val SAMPLE_RATE = 22050

    fun getOrCreateAlarmTone(context: Context, toneId: String): File {
        val dir = File(context.filesDir, "omnix_tones").apply { if (!exists()) mkdirs() }
        val clean = toneId.replace(Regex("[^a-zA-Z0-9_-]"), "").ifBlank { "sunrise" }
        val file = File(dir, "alarm_${clean}.wav")
        if (file.exists() && file.length() > 1024L) return file

        val durationSec = 5.0
        val totalSamples = (SAMPLE_RATE * durationSec).toInt()
        val samples = ShortArray(totalSamples)
        for (i in 0 until totalSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            val cycle = t % 1.0
            val env = sin(cycle * PI).coerceAtLeast(0.0)
            val wave = when (clean) {
                "classic" -> (sin(2 * PI * 880 * t) + 0.35 * sin(2 * PI * 1760 * t)) * if ((t * 4).toInt() % 2 == 0) 0.8 else 0.05
                "zen" -> (sin(2 * PI * 396 * t) + 0.5 * sin(2 * PI * 528 * t)) * exp(-((t % 2.5) * 1.4)) * 0.85
                "pulse" -> (sin(2 * PI * 587.33 * t) + 0.4 * sin(2 * PI * 880 * t)) * (if (cycle < 0.45) 0.85 else 0.1)
                else -> (sin(2 * PI * 523.25 * t) * 0.55 + sin(2 * PI * 659.25 * t) * 0.45 + sin(2 * PI * 783.99 * t) * 0.3) * env
            }
            samples[i] = (wave * 21000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        writeWav(file, samples)
        return file
    }

    fun getOrCreateReminderChime(context: Context, style: String): File {
        val dir = File(context.filesDir, "omnix_tones").apply { if (!exists()) mkdirs() }
        val clean = style.replace(Regex("[^a-zA-Z0-9_-]"), "").ifBlank { "soft" }
        val file = File(dir, "chime_${clean}.wav")
        if (file.exists() && file.length() > 1024L) return file

        // Gentle 5-second chime before TTS speaks the reminder note
        val durationSec = 5.0
        val totalSamples = (SAMPLE_RATE * durationSec).toInt()
        val samples = ShortArray(totalSamples)
        val notes = when (clean) {
            "bell" -> doubleArrayOf(659.25, 880.0, 1046.5, 880.0, 1318.5)
            "bright" -> doubleArrayOf(523.25, 659.25, 783.99, 1046.5, 1318.5)
            else -> doubleArrayOf(440.0, 554.37, 659.25, 554.37, 659.25)
        }
        for (i in 0 until totalSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            val noteIdx = t.toInt().coerceIn(0, notes.size - 1)
            val nt = t - noteIdx
            val freq = notes[noteIdx]
            val env = (1.0 - exp(-nt * 28.0)) * exp(-nt * 2.6)
            val wave = (sin(2 * PI * freq * nt) * 0.65 + sin(2 * PI * (freq * 2.0) * nt) * 0.18) * env
            samples[i] = (wave * 19000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        writeWav(file, samples)
        return file
    }

    private fun writeWav(file: File, pcm: ShortArray) {
        val dataSize = pcm.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray())
        header.putInt(36 + dataSize)
        header.put("WAVE".toByteArray())
        header.put("fmt ".toByteArray())
        header.putInt(16)
        header.putShort(1) // PCM
        header.putShort(1) // Mono
        header.putInt(SAMPLE_RATE)
        header.putInt(SAMPLE_RATE * 2)
        header.putShort(2)
        header.putShort(16)
        header.put("data".toByteArray())
        header.putInt(dataSize)

        val pcmBytes = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        pcm.forEach { pcmBytes.putShort(it) }

        FileOutputStream(file).use { out ->
            out.write(header.array())
            out.write(pcmBytes.array())
        }
    }
}
