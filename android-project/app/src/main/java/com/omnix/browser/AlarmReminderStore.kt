package com.omnix.browser

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.UUID

data class AlarmItem(
    val id: String = "alm_${UUID.randomUUID().toString().take(8)}",
    val hour: Int = 7,            // 0..23
    val minute: Int = 0,          // 0..59
    val label: String = "Alarm",
    val days: List<Int> = emptyList(), // 1=Mon .. 7=Sun (empty = one-time)
    val enabled: Boolean = true,
    val volume: Int = 85,         // 10..100
    val vibrate: Boolean = true,
    val snoozeMinutes: Int = 5,
    val toneType: String = "builtin", // "builtin" | "music"
    val builtinTone: String = "sunrise", // sunrise | pulse | bell | siren | zen
    val musicTitle: String = "",
    val musicArtist: String = "",
    val musicThumbUrl: String = "",
    val musicFilePath: String = "",
    val musicStartMs: Int = 0,
    val musicLengthMs: Int = 30_000, // 0 = full song
    val musicDurationMs: Int = 0
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("hour", hour)
        put("minute", minute)
        put("label", label)
        put("days", JSONArray(days))
        put("enabled", enabled)
        put("volume", volume.coerceIn(1, 100))
        put("vibrate", vibrate)
        put("snoozeMinutes", snoozeMinutes.coerceIn(1, 30))
        put("toneType", toneType)
        put("builtinTone", builtinTone)
        put("musicTitle", musicTitle)
        put("musicArtist", musicArtist)
        put("musicThumbUrl", musicThumbUrl)
        put("musicFilePath", musicFilePath)
        put("musicStartMs", musicStartMs.coerceAtLeast(0))
        put("musicLengthMs", musicLengthMs.coerceAtLeast(0))
        put("musicDurationMs", musicDurationMs.coerceAtLeast(0))
    }

    companion object {
        fun fromJson(obj: JSONObject): AlarmItem {
            val daysArr = obj.optJSONArray("days")
            val daysList = mutableListOf<Int>()
            if (daysArr != null) {
                for (i in 0 until daysArr.length()) {
                    val d = daysArr.optInt(i, -1)
                    if (d in 1..7) daysList.add(d)
                }
            }
            return AlarmItem(
                id = obj.optString("id").ifBlank { "alm_${UUID.randomUUID().toString().take(8)}" },
                hour = obj.optInt("hour", 7).coerceIn(0, 23),
                minute = obj.optInt("minute", 0).coerceIn(0, 59),
                label = obj.optString("label", "Alarm").ifBlank { "Alarm" },
                days = daysList.distinct().sorted(),
                enabled = obj.optBoolean("enabled", true),
                volume = obj.optInt("volume", 85).coerceIn(1, 100),
                vibrate = obj.optBoolean("vibrate", true),
                snoozeMinutes = obj.optInt("snoozeMinutes", 5).coerceIn(1, 30),
                toneType = obj.optString("toneType", "builtin").ifBlank { "builtin" },
                builtinTone = obj.optString("builtinTone", "sunrise").ifBlank { "sunrise" },
                musicTitle = obj.optString("musicTitle", ""),
                musicArtist = obj.optString("musicArtist", ""),
                musicThumbUrl = obj.optString("musicThumbUrl", ""),
                musicFilePath = obj.optString("musicFilePath", ""),
                musicStartMs = obj.optInt("musicStartMs", 0).coerceAtLeast(0),
                musicLengthMs = obj.optInt("musicLengthMs", 30_000).coerceAtLeast(0),
                musicDurationMs = obj.optInt("musicDurationMs", 0).coerceAtLeast(0)
            )
        }
    }
}

data class ReminderItem(
    val id: String = "rem_${UUID.randomUUID().toString().take(8)}",
    val hour: Int = 9,            // 0..23
    val minute: Int = 0,          // 0..59
    val note: String = "",
    val repeat: String = "once",  // "once" | "daily"
    val enabled: Boolean = true,
    val volume: Int = 85,         // 10..100
    val chimeStyle: String = "soft", // soft | bell | flute
    val speakLang: String = "hi-IN", // hi-IN | en-IN
    val dateMillis: Long = 0L     // 0 = auto next occurrence
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("hour", hour)
        put("minute", minute)
        put("note", note)
        put("repeat", repeat)
        put("enabled", enabled)
        put("volume", volume.coerceIn(1, 100))
        put("chimeStyle", chimeStyle)
        put("speakLang", speakLang)
        put("dateMillis", dateMillis)
    }

    companion object {
        fun fromJson(obj: JSONObject): ReminderItem = ReminderItem(
            id = obj.optString("id").ifBlank { "rem_${UUID.randomUUID().toString().take(8)}" },
            hour = obj.optInt("hour", 9).coerceIn(0, 23),
            minute = obj.optInt("minute", 0).coerceAtLeast(0).coerceAtMost(59),
            note = obj.optString("note", "").trim(),
            repeat = if (obj.optString("repeat") == "daily") "daily" else "once",
            enabled = obj.optBoolean("enabled", true),
            volume = obj.optInt("volume", 85).coerceIn(1, 100),
            chimeStyle = obj.optString("chimeStyle", "soft").ifBlank { "soft" },
            speakLang = obj.optString("speakLang", "hi-IN").ifBlank { "hi-IN" },
            dateMillis = obj.optLong("dateMillis", 0L)
        )
    }
}

object AlarmReminderStore {
    private const val PREFS = "omnix_alarm_reminder_v1"
    private const val KEY_ALARMS = "alarms_json"
    private const val KEY_REMINDERS = "reminders_json"
    private const val KEY_SAVED_VOL = "saved_alarm_vol"

    fun alarmAudioDir(context: Context): File =
        File(context.filesDir, "omnix_alarms").apply { if (!exists()) mkdirs() }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // -------------------- Alarms --------------------

    fun getAlarms(context: Context): List<AlarmItem> {
        val raw = prefs(context).getString(KEY_ALARMS, "[]").orEmpty()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<AlarmItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                list.add(AlarmItem.fromJson(obj))
            }
            list.sortedWith(compareBy({ it.hour }, { it.minute }))
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getAlarmsJson(context: Context): String {
        val arr = JSONArray()
        getAlarms(context).forEach { arr.put(it.toJson()) }
        return arr.toString()
    }

    fun getAlarm(context: Context, id: String): AlarmItem? =
        getAlarms(context).firstOrNull { it.id == id }

    fun saveAlarm(context: Context, item: AlarmItem) {
        val list = getAlarms(context).toMutableList()
        val idx = list.indexOfFirst { it.id == item.id }
        if (idx >= 0) list[idx] = item else list.add(item)
        persistAlarms(context, list)
    }

    fun deleteAlarm(context: Context, id: String): AlarmItem? {
        val list = getAlarms(context).toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        val removed = if (idx >= 0) list.removeAt(idx) else null
        persistAlarms(context, list)
        // Clean up saved music file only if no other alarm references it
        val path = removed?.musicFilePath.orEmpty()
        if (path.isNotBlank() && list.none { it.musicFilePath == path }) {
            try {
                val f = File(path)
                if (f.absolutePath.startsWith(alarmAudioDir(context).absolutePath)) {
                    f.delete()
                }
            } catch (_: Exception) {}
        }
        return removed
    }

    private fun persistAlarms(context: Context, list: List<AlarmItem>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs(context).edit().putString(KEY_ALARMS, arr.toString()).commit()
    }

    // -------------------- Reminders --------------------

    fun getReminders(context: Context): List<ReminderItem> {
        val raw = prefs(context).getString(KEY_REMINDERS, "[]").orEmpty()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<ReminderItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                list.add(ReminderItem.fromJson(obj))
            }
            list.sortedWith(compareBy({ it.hour }, { it.minute }))
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getRemindersJson(context: Context): String {
        val arr = JSONArray()
        getReminders(context).forEach { arr.put(it.toJson()) }
        return arr.toString()
    }

    fun getReminder(context: Context, id: String): ReminderItem? =
        getReminders(context).firstOrNull { it.id == id }

    fun saveReminder(context: Context, item: ReminderItem) {
        val list = getReminders(context).toMutableList()
        val idx = list.indexOfFirst { it.id == item.id }
        if (idx >= 0) list[idx] = item else list.add(item)
        persistReminders(context, list)
    }

    fun deleteReminder(context: Context, id: String): ReminderItem? {
        val list = getReminders(context).toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        val removed = if (idx >= 0) list.removeAt(idx) else null
        persistReminders(context, list)
        return removed
    }

    private fun persistReminders(context: Context, list: List<ReminderItem>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs(context).edit().putString(KEY_REMINDERS, arr.toString()).commit()
    }

    // -------------------- Volume restore helper --------------------

    fun savePreviousAlarmVolume(context: Context, vol: Int) {
        if (prefs(context).getInt(KEY_SAVED_VOL, -1) < 0) {
            prefs(context).edit().putInt(KEY_SAVED_VOL, vol).apply()
        }
    }

    fun popPreviousAlarmVolume(context: Context): Int {
        val p = prefs(context)
        val v = p.getInt(KEY_SAVED_VOL, -1)
        if (v >= 0) p.edit().remove(KEY_SAVED_VOL).apply()
        return v
    }

    // -------------------- Next Trigger Time --------------------

    fun nextTriggerMillis(alarm: AlarmItem, nowMs: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, alarm.hour)
            set(Calendar.MINUTE, alarm.minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (alarm.days.isEmpty()) {
            if (cal.timeInMillis <= nowMs + 1000L) {
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
            return cal.timeInMillis
        }
        // Check today..today+7 for the next matching weekday (1=Mon..7=Sun)
        for (offset in 0..7) {
            val candidate = (cal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, offset)
            }
            val isoDay = when (candidate.get(Calendar.DAY_OF_WEEK)) {
                Calendar.MONDAY -> 1
                Calendar.TUESDAY -> 2
                Calendar.WEDNESDAY -> 3
                Calendar.THURSDAY -> 4
                Calendar.FRIDAY -> 5
                Calendar.SATURDAY -> 6
                else -> 7
            }
            if (isoDay in alarm.days && candidate.timeInMillis > nowMs + 1000L) {
                return candidate.timeInMillis
            }
        }
        cal.add(Calendar.DAY_OF_YEAR, 1)
        return cal.timeInMillis
    }

    fun nextTriggerMillis(reminder: ReminderItem, nowMs: Long = System.currentTimeMillis()): Long {
        if (reminder.dateMillis > nowMs + 1000L && reminder.repeat == "once") {
            return reminder.dateMillis
        }
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, reminder.hour)
            set(Calendar.MINUTE, reminder.minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= nowMs + 1000L) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }
}
