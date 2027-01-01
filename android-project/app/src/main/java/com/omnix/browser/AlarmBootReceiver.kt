package com.omnix.browser

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Re-registers all enabled offline Alarms & Voice Reminders after reboot, time change, or update.
 */
class AlarmBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null) return
        AlarmScheduler.rescheduleAll(context)
    }
}
