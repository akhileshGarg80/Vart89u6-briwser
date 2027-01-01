package com.omnix.browser

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Full-screen over-lockscreen UI for both Smart Alarm and Voice Reminder.
 */
class AlarmAlertActivity : Activity() {

    private fun dp(v: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics
    ).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }

        val kind = intent?.getStringExtra("extra_kind").orEmpty().ifBlank { "alarm" }
        val id = intent?.getStringExtra(AlarmScheduler.EXTRA_ID).orEmpty()
        val isReminder = kind == "reminder"
        val title = intent?.getStringExtra("extra_title").orEmpty().ifBlank { if (isReminder) "Voice Reminder" else "Alarm" }
        val body = intent?.getStringExtra("extra_body").orEmpty()
        val timeNow = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(26), dp(72), dp(26), dp(48))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                if (isReminder) {
                    intArrayOf(Color.parseColor("#0B1B3A"), Color.parseColor("#081020"), Color.parseColor("#05070D"))
                } else {
                    intArrayOf(Color.parseColor("#3B120C"), Color.parseColor("#180A12"), Color.parseColor("#06060A"))
                }
            )
        }

        root.addView(TextView(this).apply {
            text = if (isReminder) "VOICE REMINDER" else "OMNIX ALARM"
            textSize = 12f
            letterSpacing = 0.16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (isReminder) Color.parseColor("#7DD3FC") else Color.parseColor("#FDBA74"))
        })

        root.addView(TextView(this).apply {
            text = timeNow
            textSize = 72f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, dp(20), 0, dp(10))
        })

        root.addView(TextView(this).apply {
            text = title
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        })

        if (body.isNotBlank()) {
            root.addView(TextView(this).apply {
                text = body
                textSize = 18f
                setLineSpacing(6f, 1f)
                setTextColor(Color.parseColor("#E2E8F0"))
                gravity = Gravity.CENTER
                setPadding(dp(18), dp(18), dp(18), dp(18))
                background = GradientDrawable().apply {
                    cornerRadius = dp(20).toFloat()
                    setColor(Color.parseColor("#18FFFFFF"))
                    setStroke(dp(1), Color.parseColor("#33FFFFFF"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(22) }
            })
        }

        if (isReminder) {
            root.addView(TextView(this).apply {
                text = "Repeats every 1 minute until you tap CUT"
                textSize = 12.5f
                setTextColor(Color.parseColor("#94A3B8"))
                gravity = Gravity.CENTER
                setPadding(0, dp(16), 0, 0)
            })
        }

        root.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(1, 0, 1f) })

        if (!isReminder) {
            root.addView(TextView(this).apply {
                text = "Snooze 5 min"
                textSize = 15.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                setPadding(dp(20), dp(16), dp(20), dp(16))
                background = GradientDrawable().apply {
                    cornerRadius = dp(99).toFloat()
                    setColor(Color.parseColor("#24FFFFFF"))
                    setStroke(dp(1), Color.parseColor("#44FFFFFF"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(12) }
                setOnClickListener {
                    startService(Intent(this@AlarmAlertActivity, AlarmRingService::class.java).apply {
                        action = AlarmScheduler.ACTION_ALARM_SNOOZE
                        putExtra(AlarmScheduler.EXTRA_ID, id)
                    })
                    finish()
                }
            })
        }

        root.addView(TextView(this).apply {
            text = if (isReminder) "CUT REMINDER" else "STOP ALARM"
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(18), dp(20), dp(18))
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                if (isReminder) intArrayOf(Color.parseColor("#0284C7"), Color.parseColor("#06B6D4"))
                else intArrayOf(Color.parseColor("#EF4444"), Color.parseColor("#F97316"))
            ).apply { cornerRadius = dp(99).toFloat() }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                startService(Intent(this@AlarmAlertActivity, AlarmRingService::class.java).apply {
                    action = AlarmScheduler.ACTION_DISMISS
                    putExtra(AlarmScheduler.EXTRA_ID, id)
                    putExtra("extra_kind", kind)
                })
                finish()
            }
        })

        setContentView(root)
    }
}
