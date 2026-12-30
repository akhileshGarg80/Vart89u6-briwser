package com.omnix.browser

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class AlarmBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action.orEmpty()
        when (action) {
            AlarmScheduler.ACTION_ALARM_FIRE -> {
                val id = intent?.getStringExtra(AlarmScheduler.EXTRA_ID).orEmpty()
                if (id.isNotBlank()) {
                    val svc = Intent(context, AlarmRingService::class.java).apply {
                        this.action = AlarmScheduler.ACTION_ALARM_FIRE
                        putExtra(AlarmScheduler.EXTRA_ID, id)
                    }
                    try { ContextCompat.startForegroundService(context, svc) } catch (_: Exception) {}
                }
            }
            AlarmScheduler.ACTION_REMINDER_FIRE -> {
                val id = intent?.getStringExtra(AlarmScheduler.EXTRA_ID).orEmpty()
                val isRepeat = intent?.getBooleanExtra(AlarmScheduler.EXTRA_IS_REPEAT, false) ?: false
                if (id.isNotBlank()) {
                    val svc = Intent(context, AlarmRingService::class.java).apply {
                        this.action = AlarmScheduler.ACTION_REMINDER_FIRE
                        putExtra(AlarmScheduler.EXTRA_ID, id)
                        putExtra(AlarmScheduler.EXTRA_IS_REPEAT, isRepeat)
                    }
                    try { ContextCompat.startForegroundService(context, svc) } catch (_: Exception) {}
                }
            }
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                try {
                    AlarmRingService.ensureChannel(context)
                    AlarmScheduler.rescheduleAll(context)
                } catch (_: Exception) {}
            }
        }
    }
}
