package com.omnix.browser

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class AlarmItem(
    val id: String = UUID.randomUUID().toString(),
    val hour: Int = 6,
    val minute: Int = 30,
    val label: String = "Alarm",
    val enabled: Boolean = true,
    val days: List<Int> = emptyList(), // 1=Mon..7=Sun, empty=once
    val toneType: String = "builtin", // builtin | music
    val builtinTone: String = "sunrise",
    val musicFilePath: String = "",
    val musicTitle: String = "",
    val musicArtist: String = "",
    val musicThumbUrl: String = "",
    val musicStartMs: Int = 0,
    val musicLengthMs: Int = 30_000,
    val volume: Int = 85,
    val vibrate: Boolean = true
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("hour", hour)
        put("minute", minute)
        put("label", label)
        put("enabled", enabled)
        put("days", JSONArray(days))
        put("toneType", toneType)
        put("builtinTone", builtinTone)
        put("musicFilePath", musicFilePath)
        put("musicTitle", musicTitle)
        put("musicArtist", musicArtist)
        put("musicThumbUrl", musicThumbUrl)
        put("musicStartMs", musicStartMs)
        put("musicLengthMs", musicLengthMs)
        put("volume", volume)
        put("vibrate", vibrate)
    }

    companion object {
        fun fromJson(obj: JSONObject): AlarmItem {
            val daysArr = obj.optJSONArray("days")
            val daysList = mutableListOf<Int>()
            if (daysArr != null) {
                for (i in 0 until daysArr.length()) {
                    daysList.add(daysArr.optInt(i))
                }
            }
            return AlarmItem(
                id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                hour = obj.optInt("hour", 6).coerceIn(0, 23),
                minute = obj.optInt("minute", 30).coerceIn(0, 59),
                label = obj.optString("label", "Alarm").ifBlank { "Alarm" },
                enabled = obj.optBoolean("enabled", true),
                days = daysList,
                toneType = obj.optString("toneType", "builtin"),
                builtinTone = obj.optString("builtinTone", "sunrise"),
                musicFilePath = obj.optString("musicFilePath", ""),
                musicTitle = obj.optString("musicTitle", ""),
                musicArtist = obj.optString("musicArtist", ""),
                musicThumbUrl = obj.optString("musicThumbUrl", ""),
                musicStartMs = obj.optInt("musicStartMs", 0).coerceAtLeast(0),
                musicLengthMs = obj.optInt("musicLengthMs", 30_000).coerceAtLeast(0),
                volume = obj.optInt("volume", 85).coerceIn(5, 100),
                vibrate = obj.optBoolean("vibrate", true)
            )
        }
    }
}

data class ReminderItem(
    val id: String = UUID.randomUUID().toString(),
    val note: String = "",
    val triggerAtMs: Long = System.currentTimeMillis() + 3600_000L,
    val enabled: Boolean = true,
    val repeatEveryMin: Int = 1,
    val chimeStyle: String = "soft",
    val speakLang: String = "hi-IN",
    val volume: Int = 85
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("note", note)
        put("triggerAtMs", triggerAtMs)
        put("enabled", enabled)
        put("repeatEveryMin", repeatEveryMin)
        put("chimeStyle", chimeStyle)
        put("speakLang", speakLang)
        put("volume", volume)
    }

    companion object {
        fun fromJson(obj: JSONObject): ReminderItem = ReminderItem(
            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
            note = obj.optString("note", "").trim(),
            triggerAtMs = obj.optLong("triggerAtMs", System.currentTimeMillis() + 3600_000L),
            enabled = obj.optBoolean("enabled", true),
            repeatEveryMin = obj.optInt("repeatEveryMin", 1).coerceIn(1, 30),
            chimeStyle = obj.optString("chimeStyle", "soft"),
            speakLang = obj.optString("speakLang", "hi-IN").ifBlank { "hi-IN" },
            volume = obj.optInt("volume", 85).coerceIn(5, 100)
        )
    }
}

object AlarmReminderStore {
    private const val PREFS = "omnix_alarm_reminder_v1"
    private const val KEY_ALARMS = "alarms_json"
    private const val KEY_REMINDERS = "reminders_json"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun getAlarmsJson(context: Context): String =
        prefs(context).getString(KEY_ALARMS, "[]").orEmpty().ifBlank { "[]" }

    fun getAlarms(context: Context): List<AlarmItem> {
        return try {
            val arr = JSONArray(getAlarmsJson(context))
            val out = mutableListOf<AlarmItem>()
            for (i in 0 until arr.length()) {
                out.add(AlarmItem.fromJson(arr.getJSONObject(i)))
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getAlarm(context: Context, id: String): AlarmItem? = getAlarms(context).find { it.id == id }

    fun saveAlarm(context: Context, item: AlarmItem) {
        val list = getAlarms(context).toMutableList()
        val idx = list.indexOfFirst { it.id == item.id }
        if (idx >= 0) list[idx] = item else list.add(item)
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs(context).edit().putString(KEY_ALARMS, arr.toString()).commit()
    }

    fun deleteAlarm(context: Context, id: String) {
        val list = getAlarms(context).filter { it.id != id }
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs(context).edit().putString(KEY_ALARMS, arr.toString()).commit()
    }

    fun getRemindersJson(context: Context): String =
        prefs(context).getString(KEY_REMINDERS, "[]").orEmpty().ifBlank { "[]" }

    fun getReminders(context: Context): List<ReminderItem> {
        return try {
            val arr = JSONArray(getRemindersJson(context))
            val out = mutableListOf<ReminderItem>()
            for (i in 0 until arr.length()) {
                out.add(ReminderItem.fromJson(arr.getJSONObject(i)))
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getReminder(context: Context, id: String): ReminderItem? = getReminders(context).find { it.id == id }

    fun saveReminder(context: Context, item: ReminderItem) {
        val list = getReminders(context).toMutableList()
        val idx = list.indexOfFirst { it.id == item.id }
        if (idx >= 0) list[idx] = item else list.add(item)
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs(context).edit().putString(KEY_REMINDERS, arr.toString()).commit()
    }

    fun deleteReminder(context: Context, id: String) {
        val list = getReminders(context).filter { it.id != id }
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs(context).edit().putString(KEY_REMINDERS, arr.toString()).commit()
    }
}
