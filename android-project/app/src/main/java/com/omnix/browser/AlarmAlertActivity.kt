package com.omnix.browser

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AlarmAlertActivity : AppCompatActivity() {

    private val handler = Handler(Looper.getMainLooper())
    private var mode = "alarm"
    private var itemId = ""
    private var isTest = false
    private lateinit var clockTv: TextView
    private lateinit var statusTv: TextView
    private lateinit var titleTv: TextView
    private lateinit var noteTv: TextView
    private var pulseAnim: AnimatorSet? = null

    private val clockTick = object : Runnable {
        override fun run() {
            if (::clockTv.isInitialized) {
                clockTv.text = SimpleDateFormat("hh:mm", Locale.getDefault()).format(Date())
            }
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        wakeUpOverLockScreen()
        readExtras(intent)
        buildUi()
        bindServiceCallbacks()
        handler.post(clockTick)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (intent != null) {
            setIntent(intent)
            readExtras(intent)
            buildUi()
        }
    }

    private fun wakeUpOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            try {
                val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
                km.requestDismissKeyguard(this, null)
            } catch (_: Exception) {}
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = Color.parseColor("#070914")
        window.navigationBarColor = Color.parseColor("#070914")
    }

    private fun readExtras(intent: Intent?) {
        mode = intent?.getStringExtra(AlarmRingService.EXTRA_MODE)
            ?: AlarmRingService.activeMode
            ?: "alarm"
        itemId = intent?.getStringExtra(AlarmScheduler.EXTRA_ID)
            ?: AlarmRingService.activeId.orEmpty()
        isTest = intent?.getBooleanExtra(AlarmScheduler.EXTRA_TEST_ONLY, false)
            ?: AlarmRingService.activeIsTest
    }

    private fun dp(v: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics
    ).toInt()

    private fun buildUi() {
        pulseAnim?.cancel()
        val isReminder = mode == "reminder"
        val accentHex = if (isReminder) "#06D6A0" else "#8B5CF6"
        val accent2Hex = if (isReminder) "#0EA5E9" else "#EC4899"

        val root = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                if (isReminder) {
                    intArrayOf(Color.parseColor("#051923"), Color.parseColor("#070914"), Color.parseColor("#04060D"))
                } else {
                    intArrayOf(Color.parseColor("#180B2E"), Color.parseColor("#070914"), Color.parseColor("#04060D"))
                }
            )
        }

        // Pulsing ambient ring behind clock / note
        val ring1 = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(2), Color.parseColor(accentHex))
                setColor(Color.parseColor(if (isReminder) "#1406D6A0" else "#188B5CF6"))
            }
            layoutParams = FrameLayout.LayoutParams(dp(260), dp(260), Gravity.CENTER).apply {
                bottomMargin = dp(70)
            }
        }
        val ring2 = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(1), Color.parseColor(accent2Hex))
                setColor(Color.TRANSPARENT)
            }
            layoutParams = FrameLayout.LayoutParams(dp(220), dp(220), Gravity.CENTER).apply {
                bottomMargin = dp(70)
            }
        }
        root.addView(ring1)
        root.addView(ring2)

        pulseAnim = AnimatorSet().apply {
            playTogether(
                ObjectAnimator.ofFloat(ring1, "scaleX", 0.92f, 1.18f).apply {
                    duration = 1400; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE
                },
                ObjectAnimator.ofFloat(ring1, "scaleY", 0.92f, 1.18f).apply {
                    duration = 1400; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE
                },
                ObjectAnimator.ofFloat(ring1, "alpha", 0.85f, 0.22f).apply {
                    duration = 1400; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE
                },
                ObjectAnimator.ofFloat(ring2, "scaleX", 1.0f, 1.28f).apply {
                    duration = 1400; startDelay = 250; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE
                },
                ObjectAnimator.ofFloat(ring2, "scaleY", 1.0f, 1.28f).apply {
                    duration = 1400; startDelay = 250; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE
                }
            )
            start()
        }

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(54), dp(24), dp(40))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val badge = TextView(this).apply {
            text = if (isReminder) "VOICE REMINDER" else "OMNIX SMART ALARM"
            textSize = 12f
            letterSpacing = 0.14f
            setTextColor(Color.parseColor(accentHex))
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(16), dp(7), dp(16), dp(7))
            background = GradientDrawable().apply {
                cornerRadius = dp(99).toFloat()
                setColor(Color.parseColor("#1FFFFFFF"))
                setStroke(dp(1), Color.parseColor(accentHex))
            }
        }
        col.addView(badge)

        val dateTv = TextView(this).apply {
            text = SimpleDateFormat("EEE, dd MMM", Locale.getDefault()).format(Date())
            textSize = 14f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, dp(22), 0, dp(2))
        }
        col.addView(dateTv)

        clockTv = TextView(this).apply {
            text = SimpleDateFormat("hh:mm", Locale.getDefault()).format(Date())
            textSize = if (isReminder) 56f else 78f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        col.addView(clockTv)

        val ampmTv = TextView(this).apply {
            text = SimpleDateFormat("a", Locale.getDefault()).format(Date()).uppercase()
            textSize = 16f
            letterSpacing = 0.18f
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(0, 0, 0, dp(24))
        }
        col.addView(ampmTv)

        titleTv = TextView(this).apply {
            text = AlarmRingService.activeTitle.ifBlank { if (isReminder) "Reminder" else "Alarm" }
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        if (!isReminder) {
            col.addView(titleTv)
        }

        val subTv = TextView(this).apply {
            text = AlarmRingService.activeSubtitle
            textSize = 14f
            setTextColor(Color.parseColor("#A5B4FC"))
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(8))
        }
        if (!isReminder && subTv.text.isNotBlank()) {
            col.addView(subTv)
        }

        noteTv = TextView(this).apply {
            text = AlarmRingService.activeNote.ifBlank { "Reminder" }
            textSize = 26f
            setLineSpacing(6f, 1f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(18), dp(20), dp(18))
            background = GradientDrawable().apply {
                cornerRadius = dp(22).toFloat()
                setColor(Color.parseColor("#1AFFFFFF"))
                setStroke(dp(1), Color.parseColor("#4006D6A0"))
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        if (isReminder) {
            col.addView(noteTv)
        }

        statusTv = TextView(this).apply {
            text = AlarmRingService.activeStatusText
            textSize = 13f
            setTextColor(Color.parseColor(if (isReminder) "#6EE7B7" else "#94A3B8"))
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, 0)
        }
        col.addView(statusTv)

        val spacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(1, 0, 1f)
        }
        col.addView(spacer)

        if (isReminder) {
            val cutBtn = makeActionButton(
                label = "CUT · Band Karo",
                colors = intArrayOf(Color.parseColor("#EF4444"), Color.parseColor("#DC2626"))
            ) {
                sendServiceAction(AlarmScheduler.ACTION_REMINDER_CUT)
                finish()
            }
            col.addView(cutBtn)

            val repeatBtn = TextView(this).apply {
                text = "Repeat Note Now"
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor("#E2E8F0"))
                gravity = Gravity.CENTER
                setPadding(dp(24), dp(14), dp(24), dp(14))
                background = GradientDrawable().apply {
                    cornerRadius = dp(99).toFloat()
                    setColor(Color.parseColor("#1EFFFFFF"))
                    setStroke(dp(1), Color.parseColor("#33FFFFFF"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(12) }
                setOnClickListener {
                    val i = Intent(this@AlarmAlertActivity, AlarmRingService::class.java).apply {
                        action = AlarmScheduler.ACTION_REMINDER_FIRE
                        putExtra(AlarmScheduler.EXTRA_ID, itemId)
                        putExtra(AlarmScheduler.EXTRA_IS_REPEAT, true)
                        putExtra(AlarmScheduler.EXTRA_TEST_ONLY, isTest)
                    }
                    ContextCompat.startForegroundService(this@AlarmAlertActivity, i)
                }
            }
            col.addView(repeatBtn)
        } else {
            val snoozeMin = AlarmRingService.activeSnoozeMin.coerceIn(1, 30)
            val snoozeBtn = TextView(this).apply {
                text = "Snooze $snoozeMin min"
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                setPadding(dp(24), dp(16), dp(24), dp(16))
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
                    sendServiceAction(AlarmScheduler.ACTION_ALARM_SNOOZE)
                    finish()
                }
            }
            col.addView(snoozeBtn)

            val stopBtn = makeActionButton(
                label = "STOP ALARM",
                colors = intArrayOf(Color.parseColor("#8B5CF6"), Color.parseColor("#EC4899"))
            ) {
                sendServiceAction(AlarmScheduler.ACTION_ALARM_DISMISS)
                finish()
            }
            col.addView(stopBtn)
        }

        root.addView(col)
        setContentView(root)
    }

    private fun makeActionButton(label: String, colors: IntArray, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 17f
            letterSpacing = 0.04f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(19), dp(24), dp(19))
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, colors).apply {
                cornerRadius = dp(99).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener { onClick() }
        }

    private fun sendServiceAction(action: String) {
        try {
            val i = Intent(this, AlarmRingService::class.java).apply {
                this.action = action
                putExtra(AlarmScheduler.EXTRA_ID, itemId)
            }
            startService(i)
        } catch (_: Exception) {}
    }

    private fun bindServiceCallbacks() {
        AlarmRingService.onStateChanged = {
            runOnUiThread {
                if (!isFinishing && ::statusTv.isInitialized) {
                    statusTv.text = AlarmRingService.activeStatusText
                    if (::noteTv.isInitialized && AlarmRingService.activeNote.isNotBlank()) {
                        noteTv.text = AlarmRingService.activeNote
                    }
                }
            }
        }
        AlarmRingService.onDismissed = {
            runOnUiThread {
                if (!isFinishing) finish()
            }
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(clockTick)
        pulseAnim?.cancel()
        AlarmRingService.onStateChanged = null
        AlarmRingService.onDismissed = null
        super.onDestroy()
    }
}
