package com.omnix.browser

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * Exact offline AlarmManager scheduler using setAlarmClock() so alarms and
 * voice reminders reliably wake the phone even in Doze mode or screen off.
 */
object AlarmScheduler {
    const val ACTION_ALARM_FIRE = "com.omnix.browser.ACTION_ALARM_FIRE"
    const val ACTION_REMINDER_FIRE = "com.omnix.browser.ACTION_REMINDER_FIRE"
    const val ACTION_ALARM_DISMISS = "com.omnix.browser.ACTION_ALARM_DISMISS"
    const val ACTION_ALARM_SNOOZE = "com.omnix.browser.ACTION_ALARM_SNOOZE"
    const val ACTION_REMINDER_CUT = "com.omnix.browser.ACTION_REMINDER_CUT"

    const val EXTRA_ID = "extra_id"
    const val EXTRA_IS_REPEAT = "extra_is_repeat"
    const val EXTRA_TEST_ONLY = "extra_test_only"

    private fun alarmManager(context: Context): AlarmManager =
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    private fun requestCodeFor(prefix: String, id: String): Int =
        (prefix + id).hashCode() and 0x7FFFFFFF

    fun canScheduleExact(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager(context).canScheduleExactAlarms()
        } else {
            true
        }
    }

    private fun showIntentFor(context: Context, launchApp: String): PendingIntent {
        val i = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("omnix_launch_hub_app", launchApp)
        }
        return PendingIntent.getActivity(
            context,
            ("show_$launchApp").hashCode() and 0x7FFFFFFF,
            i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun scheduleExactAlarmClock(
        context: Context,
        triggerAtMs: Long,
        pendingIntent: PendingIntent,
        launchApp: String
    ) {
        val am = alarmManager(context)
        try {
            val info = AlarmManager.AlarmClockInfo(triggerAtMs, showIntentFor(context, launchApp))
            am.setAlarmClock(info, pendingIntent)
        } catch (_: SecurityException) {
            // Safe fallback if exact alarm permission is revoked by user
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
                } else {
                    am.set(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
                }
            } catch (_: Exception) {}
        }
    }

    // -------------------- Alarms --------------------

    fun scheduleAlarm(context: Context, alarm: AlarmItem) {
        cancelAlarm(context, alarm.id)
        if (!alarm.enabled) return
        val triggerAt = AlarmReminderStore.nextTriggerMillis(alarm)
        val intent = Intent(context, AlarmBootReceiver::class.java).apply {
            action = ACTION_ALARM_FIRE
            putExtra(EXTRA_ID, alarm.id)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCodeFor("alm_", alarm.id),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactAlarmClock(context, triggerAt, pi, "alarm")
    }

    fun scheduleAlarmSnooze(context: Context, alarmId: String, minutes: Int) {
        val triggerAt = System.currentTimeMillis() + minutes.coerceIn(1, 30) * 60_000L
        val intent = Intent(context, AlarmBootReceiver::class.java).apply {
            action = ACTION_ALARM_FIRE
            putExtra(EXTRA_ID, alarmId)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCodeFor("alm_snz_", alarmId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactAlarmClock(context, triggerAt, pi, "alarm")
    }

    fun cancelAlarm(context: Context, id: String) {
        val am = alarmManager(context)
        listOf("alm_", "alm_snz_").forEach { prefix ->
            val intent = Intent(context, AlarmBootReceiver::class.java).apply {
                action = ACTION_ALARM_FIRE
                putExtra(EXTRA_ID, id)
            }
            val pi = PendingIntent.getBroadcast(
                context,
                requestCodeFor(prefix, id),
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                am.cancel(pi)
                pi.cancel()
            }
        }
    }

    // -------------------- Reminders --------------------

    fun scheduleReminder(context: Context, reminder: ReminderItem) {
        cancelReminder(context, reminder.id)
        if (!reminder.enabled) return
        val triggerAt = AlarmReminderStore.nextTriggerMillis(reminder)
        val intent = Intent(context, AlarmBootReceiver::class.java).apply {
            action = ACTION_REMINDER_FIRE
            putExtra(EXTRA_ID, reminder.id)
            putExtra(EXTRA_IS_REPEAT, false)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCodeFor("rem_", reminder.id),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactAlarmClock(context, triggerAt, pi, "reminder")
    }

    fun scheduleReminderRepeat(context: Context, reminderId: String, delayMs: Long = 60_000L) {
        val triggerAt = System.currentTimeMillis() + delayMs
        val intent = Intent(context, AlarmBootReceiver::class.java).apply {
            action = ACTION_REMINDER_FIRE
            putExtra(EXTRA_ID, reminderId)
            putExtra(EXTRA_IS_REPEAT, true)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCodeFor("rem_rep_", reminderId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactAlarmClock(context, triggerAt, pi, "reminder")
    }

    fun cancelReminderRepeat(context: Context, reminderId: String) {
        val am = alarmManager(context)
        val intent = Intent(context, AlarmBootReceiver::class.java).apply {
            action = ACTION_REMINDER_FIRE
            putExtra(EXTRA_ID, reminderId)
            putExtra(EXTRA_IS_REPEAT, true)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCodeFor("rem_rep_", reminderId),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            am.cancel(pi)
            pi.cancel()
        }
    }

    fun cancelReminder(context: Context, id: String) {
        val am = alarmManager(context)
        cancelReminderRepeat(context, id)
        val intent = Intent(context, AlarmBootReceiver::class.java).apply {
            action = ACTION_REMINDER_FIRE
            putExtra(EXTRA_ID, id)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCodeFor("rem_", id),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            am.cancel(pi)
            pi.cancel()
        }
    }

    fun rescheduleAll(context: Context) {
        AlarmReminderStore.getAlarms(context).forEach { if (it.enabled) scheduleAlarm(context, it) }
        AlarmReminderStore.getReminders(context).forEach { if (it.enabled) scheduleReminder(context, it) }
    }
}
