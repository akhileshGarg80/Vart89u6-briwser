package com.omnix.browser

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/**
 * Pure-Kotlin 100% offline WAV synthesizer for built-in Alarm tones
 * and gentle 5-second Reminder chimes. Zero bundled assets required.
 */
object ToneSynth {
    private const val SAMPLE_RATE = 22050

    fun getOrCreateAlarmTone(context: Context, style: String): File {
        val dir = File(context.filesDir, "omnix_tones").apply { if (!exists()) mkdirs() }
        val key = when (style.lowercase()) {
            "pulse", "bell", "siren", "zen" -> style.lowercase()
            else -> "sunrise"
        }
        val out = File(dir, "alarm_${key}_v1.wav")
        if (out.exists() && out.length() > 4096L) return out

        val samples = when (key) {
            "pulse" -> generatePulseAlarm()
            "bell" -> generateBellAlarm()
            "siren" -> generateSirenAlarm()
            "zen" -> generateZenAlarm()
            else -> generateSunriseAlarm()
        }
        writeWav(out, samples)
        return out
    }

    fun getOrCreateReminderChime(context: Context, style: String): File {
        val dir = File(context.filesDir, "omnix_tones").apply { if (!exists()) mkdirs() }
        val key = when (style.lowercase()) {
            "bell", "flute" -> style.lowercase()
            else -> "soft"
        }
        val out = File(dir, "reminder_${key}_5s_v1.wav")
        if (out.exists() && out.length() > 4096L) return out

        val samples = when (key) {
            "bell" -> generateGentleBell5s()
            "flute" -> generateGentleFlute5s()
            else -> generateGentleSoft5s()
        }
        writeWav(out, samples)
        return out
    }

    // ----------------- Alarm Tones (Loopable ~4s) -----------------

    private fun generateSunriseAlarm(): ShortArray {
        val dur = 4.0
        val n = (dur * SAMPLE_RATE).toInt()
        val buf = DoubleArray(n)
        // Warm rising major-9th marimba arpeggio
        val notes = listOf(
            0.00 to 523.25, 0.30 to 659.25, 0.60 to 783.99, 0.90 to 987.77,
            1.25 to 1174.66, 1.85 to 987.77, 2.15 to 783.99, 2.45 to 659.25,
            2.80 to 587.33, 3.15 to 783.99, 3.45 to 1046.50
        )
        for ((start, freq) in notes) {
            addPluck(buf, start, freq, 0.95, 0.36, 4.2)
            addPluck(buf, start, freq * 2.0, 0.45, 0.08, 7.0)
        }
        return toPcm16(buf)
    }

    private fun generatePulseAlarm(): ShortArray {
        val dur = 3.2
        val n = (dur * SAMPLE_RATE).toInt()
        val buf = DoubleArray(n)
        val beats = listOf(0.0, 0.22, 0.44, 0.95, 1.17, 1.39, 1.90, 2.12, 2.34)
        for (b in beats) {
            addToneBurst(buf, b, 880.0, 0.14, 0.42)
            addToneBurst(buf, b, 1760.0, 0.14, 0.10)
        }
        return toPcm16(buf)
    }

    private fun generateBellAlarm(): ShortArray {
        val dur = 3.0
        val n = (dur * SAMPLE_RATE).toInt()
        val buf = DoubleArray(n)
        // Classic crisp twin bell strikes
        for (cycle in listOf(0.0, 0.9, 1.8)) {
            for (k in 0..4) {
                val t = cycle + k * 0.09
                addPluck(buf, t, 1480.0, 0.28, 0.24, 9.0)
                addPluck(buf, t, 2220.0, 0.24, 0.16, 12.0)
                addPluck(buf, t, 2960.0, 0.18, 0.09, 16.0)
            }
        }
        return toPcm16(buf)
    }

    private fun generateSirenAlarm(): ShortArray {
        val dur = 2.4
        val n = (dur * SAMPLE_RATE).toInt()
        val buf = DoubleArray(n)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / SAMPLE_RATE
            val sweep = 0.5 - 0.5 * kotlin.math.cos(2.0 * PI * (t / dur))
            val freq = 620.0 + 780.0 * sweep
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val env = min(1.0, t / 0.04) * min(1.0, (dur - t) / 0.04)
            buf[i] = (0.55 * sin(phase) + 0.18 * sin(phase * 2.0)) * env
        }
        return toPcm16(buf)
    }

    private fun generateZenAlarm(): ShortArray {
        val dur = 4.6
        val n = (dur * SAMPLE_RATE).toInt()
        val buf = DoubleArray(n)
        // Soft Tibetan bowl harmonics
        for (t0 in listOf(0.0, 2.2)) {
            addPluck(buf, t0, 396.0, 2.4, 0.38, 1.4)
            addPluck(buf, t0, 792.0, 2.2, 0.14, 1.9)
            addPluck(buf, t0, 1188.0, 1.6, 0.06, 2.8)
        }
        return toPcm16(buf)
    }

    // ----------------- Gentle 5-Second Reminder Chimes -----------------

    private fun generateGentleSoft5s(): ShortArray {
        val dur = 5.0
        val n = (dur * SAMPLE_RATE).toInt()
        val buf = DoubleArray(n)
        // Dreamy calm Rhodes-like Cmaj7 -> G6 gentle wake melody (exactly 5s)
        val notes = listOf(
            0.05 to 523.25, // C5
            0.55 to 659.25, // E5
            1.05 to 783.99, // G5
            1.55 to 987.77, // B5
            2.35 to 880.00, // A5
            2.90 to 783.99, // G5
            3.45 to 659.25, // E5
            4.00 to 523.25  // C5
        )
        for ((start, freq) in notes) {
            addPluck(buf, start, freq, 1.4, 0.25, 2.6)
            addPluck(buf, start, freq * 2.0, 0.9, 0.05, 4.5)
        }
        applyFadeOut(buf, 0.55)
        return toPcm16(buf)
    }

    private fun generateGentleBell5s(): ShortArray {
        val dur = 5.0
        val n = (dur * SAMPLE_RATE).toInt()
        val buf = DoubleArray(n)
        val notes = listOf(
            0.05 to 1046.50,
            0.65 to 1318.51,
            1.25 to 1567.98,
            2.10 to 1174.66,
            2.80 to 1318.51,
            3.60 to 1046.50
        )
        for ((start, freq) in notes) {
            addPluck(buf, start, freq, 1.5, 0.20, 2.8)
            addPluck(buf, start, freq * 2.01, 1.1, 0.06, 4.2)
        }
        applyFadeOut(buf, 0.55)
        return toPcm16(buf)
    }

    private fun generateGentleFlute5s(): ShortArray {
        val dur = 5.0
        val n = (dur * SAMPLE_RATE).toInt()
        val buf = DoubleArray(n)
        val phrases = listOf(
            Triple(0.10, 587.33, 0.85), // D5
            Triple(1.00, 659.25, 0.75), // E5
            Triple(1.80, 783.99, 1.05), // G5
            Triple(2.95, 880.00, 0.85), // A5
            Triple(3.85, 783.99, 1.05)  // G5
        )
        for ((start, freq, len) in phrases) {
            val s0 = (start * SAMPLE_RATE).toInt()
            val s1 = min(n, ((start + len) * SAMPLE_RATE).toInt())
            var phase = 0.0
            for (i in s0 until s1) {
                val t = (i - s0).toDouble() / SAMPLE_RATE
                val p = t / len
                val attack = min(1.0, p / 0.16)
                val release = min(1.0, (1.0 - p) / 0.28)
                val vibrato = 1.0 + 0.006 * sin(2.0 * PI * 5.2 * t)
                phase += 2.0 * PI * (freq * vibrato) / SAMPLE_RATE
                buf[i] += (0.24 * sin(phase) + 0.06 * sin(phase * 2.0)) * attack * release
            }
        }
        applyFadeOut(buf, 0.45)
        return toPcm16(buf)
    }

    // ----------------- DSP Helpers -----------------

    private fun addPluck(buf: DoubleArray, startSec: Double, freq: Double, durSec: Double, amp: Double, decay: Double) {
        val s0 = (startSec * SAMPLE_RATE).toInt()
        val s1 = min(buf.size, ((startSec + durSec) * SAMPLE_RATE).toInt())
        for (i in s0 until s1) {
            val t = (i - s0).toDouble() / SAMPLE_RATE
            val attack = min(1.0, t / 0.012)
            val env = attack * exp(-decay * t)
            buf[i] += amp * env * sin(2.0 * PI * freq * t)
        }
    }

    private fun addToneBurst(buf: DoubleArray, startSec: Double, freq: Double, durSec: Double, amp: Double) {
        val s0 = (startSec * SAMPLE_RATE).toInt()
        val s1 = min(buf.size, ((startSec + durSec) * SAMPLE_RATE).toInt())
        for (i in s0 until s1) {
            val t = (i - s0).toDouble() / SAMPLE_RATE
            val attack = min(1.0, t / 0.008)
            val release = min(1.0, (durSec - t) / 0.018)
            buf[i] += amp * attack * release * sin(2.0 * PI * freq * t)
        }
    }

    private fun applyFadeOut(buf: DoubleArray, fadeSec: Double) {
        val fadeN = min(buf.size, (fadeSec * SAMPLE_RATE).toInt())
        for (i in 0 until fadeN) {
            val k = (fadeN - i).toDouble() / fadeN
            buf[buf.size - fadeN + i] *= k
        }
    }

    private fun toPcm16(buf: DoubleArray): ShortArray {
        val out = ShortArray(buf.size)
        for (i in buf.indices) {
            val v = buf[i].coerceIn(-0.98, 0.98)
            out[i] = (v * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun writeWav(file: File, pcm: ShortArray) {
        val dataSize = pcm.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + dataSize)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)             // PCM chunk size
            putShort(1)            // audio format PCM
            putShort(1)            // mono
            putInt(SAMPLE_RATE)
            putInt(SAMPLE_RATE * 2)
            putShort(2)            // block align
            putShort(16)           // bits per sample
            put("data".toByteArray())
            putInt(dataSize)
        }.array()

        val dataBytes = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN).apply {
            for (s in pcm) putShort(s)
        }.array()

        FileOutputStream(file).use {
            it.write(header)
            it.write(dataBytes)
        }
    }
}
