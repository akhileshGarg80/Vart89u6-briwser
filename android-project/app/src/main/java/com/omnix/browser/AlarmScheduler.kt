package com.omnix.browser

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar

/**
 * Schedules exact wake-from-off alarms & repeating voice reminders using AlarmManager.setAlarmClock().
 */
object AlarmScheduler {
    const val ACTION_ALARM_FIRE = "com.omnix.browser.ACTION_ALARM_FIRE"
    const val ACTION_REMINDER_FIRE = "com.omnix.browser.ACTION_REMINDER_FIRE"
    const val ACTION_REMINDER_REPEAT = "com.omnix.browser.ACTION_REMINDER_REPEAT"
    const val ACTION_ALARM_SNOOZE = "com.omnix.browser.ACTION_ALARM_SNOOZE"
    const val ACTION_DISMISS = "com.omnix.browser.ACTION_ALARM_DISMISS"
    const val EXTRA_ID = "extra_id"
    const val EXTRA_TEST_ONLY = "extra_test_only"

    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return am.canScheduleExactAlarms()
    }

    private fun alarmPending(context: Context, id: String, action: String): PendingIntent {
        val intent = Intent(context, AlarmRingService::class.java).apply {
            this.action = action
            putExtra(EXTRA_ID, id)
        }
        val reqCode = ("$action:$id").hashCode()
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(context, reqCode, intent, flags)
        } else {
            PendingIntent.getService(context, reqCode, intent, flags)
        }
    }

    fun nextTriggerForAlarm(item: AlarmItem, nowMs: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, item.hour)
            set(Calendar.MINUTE, item.minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= nowMs + 1000L) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        if (item.days.isNotEmpty()) {
            for (i in 0..7) {
                val dow = cal.get(Calendar.DAY_OF_WEEK) // Sun=1..Sat=7
                val iso = if (dow == Calendar.SUNDAY) 7 else dow - 1 // Mon=1..Sun=7
                if (item.days.contains(iso) && cal.timeInMillis > nowMs + 1000L) break
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return cal.timeInMillis
    }

    private fun scheduleExactAt(context: Context, triggerMs: Long, pi: PendingIntent) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        try {
            val showPi = PendingIntent.getActivity(
                context,
                9911,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerMs, showPi), pi)
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
        } catch (_: Exception) {}
    }

    fun scheduleAlarm(context: Context, item: AlarmItem) {
        cancelAlarm(context, item.id)
        if (!item.enabled) return
        val triggerMs = nextTriggerForAlarm(item)
        scheduleExactAt(context, triggerMs, alarmPending(context, item.id, ACTION_ALARM_FIRE))
    }

    fun cancelAlarm(context: Context, id: String) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        try { am.cancel(alarmPending(context, id, ACTION_ALARM_FIRE)) } catch (_: Exception) {}
    }

    fun scheduleSnooze(context: Context, id: String, minutes: Int = 5) {
        val triggerMs = System.currentTimeMillis() + minutes * 60_000L
        scheduleExactAt(context, triggerMs, alarmPending(context, id, ACTION_ALARM_FIRE))
    }

    fun scheduleReminder(context: Context, item: ReminderItem) {
        cancelReminder(context, item.id)
        if (!item.enabled) return
        if (item.triggerAtMs <= System.currentTimeMillis() + 500L) return
        scheduleExactAt(context, item.triggerAtMs, alarmPending(context, item.id, ACTION_REMINDER_FIRE))
    }

    fun scheduleReminderRepeat(context: Context, id: String, minutes: Int = 1) {
        val triggerMs = System.currentTimeMillis() + minutes.coerceAtLeast(1) * 60_000L
        scheduleExactAt(context, triggerMs, alarmPending(context, id, ACTION_REMINDER_REPEAT))
    }

    fun cancelReminder(context: Context, id: String) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        try { am.cancel(alarmPending(context, id, ACTION_REMINDER_FIRE)) } catch (_: Exception) {}
        try { am.cancel(alarmPending(context, id, ACTION_REMINDER_REPEAT)) } catch (_: Exception) {}
    }

    fun rescheduleAll(context: Context) {
        AlarmReminderStore.getAlarms(context).filter { it.enabled }.forEach { scheduleAlarm(context, it) }
        AlarmReminderStore.getReminders(context).filter { it.enabled && it.triggerAtMs > System.currentTimeMillis() }
            .forEach { scheduleReminder(context, it) }
    }
}
