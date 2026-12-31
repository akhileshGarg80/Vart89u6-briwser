package com.omnix.browser

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

/**
 * Ultra-attractive full-screen Focus Shield shown whenever the user tries to
 * open a distracting app (Instagram, Facebook, X, etc.) during Study Focus Mode.
 */
object FocusShieldUi {
    private var activeDialog: Dialog? = null
    private val quotes = listOf(
        "Abhi focus kar lo — sapne kal intezaar nahi karte.",
        "Sirf kuch minute aur… aapki streak tootni nahi chahiye!",
        "Toppers distraction ko baad ke liye chhod dete hain.",
        "Scroll karne se marks nahi badhte — 1 chapter aur complete karo!",
        "Chhota sa break? Nahi, session khatam karke full chill karna!"
    )

    private fun dp(a: Activity, v: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), a.resources.displayMetrics
    ).toInt()

    fun dismiss() {
        try { activeDialog?.dismiss() } catch (_: Exception) {}
        activeDialog = null
    }

    fun show(
        activity: Activity,
        blockedAppName: String,
        onBackToStudy: () -> Unit,
        onEmergencyExit: () -> Unit
    ) {
        if (activity.isFinishing || activity.isDestroyed) return
        val state = FocusStore.getActiveState(activity) ?: return
        val endAtMs = state.optLong("endAtMs", 0L)
        val totalMin = state.optInt("totalMinutes", 25).coerceAtLeast(1)
        val subject = state.optString("subject", "Study Session").ifBlank { "Study Session" }
        val quote = quotes[(System.currentTimeMillis() / 10_000L).toInt().mod(quotes.size)]

        dismiss()
        val dialog = Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setCancelable(false)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
        }

        val handler = Handler(Looper.getMainLooper())
        var animSet: AnimatorSet? = null

        val root = FrameLayout(activity).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    Color.parseColor("#042322"),
                    Color.parseColor("#050F1E"),
                    Color.parseColor("#070812")
                )
            )
        }

        // Pulsing ambient halo
        val halo = View(activity).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(activity, 2), Color.parseColor("#10B981"))
                setColor(Color.parseColor("#1610B981"))
            }
            layoutParams = FrameLayout.LayoutParams(dp(activity, 240), dp(activity, 240), Gravity.CENTER).apply {
                bottomMargin = dp(activity, 90)
            }
        }
        val halo2 = View(activity).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(activity, 1), Color.parseColor("#06B6D4"))
                setColor(Color.TRANSPARENT)
            }
            layoutParams = FrameLayout.LayoutParams(dp(activity, 200), dp(activity, 200), Gravity.CENTER).apply {
                bottomMargin = dp(activity, 90)
            }
        }
        root.addView(halo)
        root.addView(halo2)

        animSet = AnimatorSet().apply {
            playTogether(
                ObjectAnimator.ofFloat(halo, "scaleX", 0.92f, 1.18f).apply {
                    duration = 1700; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE
                },
                ObjectAnimator.ofFloat(halo, "scaleY", 0.92f, 1.18f).apply {
                    duration = 1700; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE
                },
                ObjectAnimator.ofFloat(halo, "alpha", 0.85f, 0.25f).apply {
                    duration = 1700; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE
                },
                ObjectAnimator.ofFloat(halo2, "scaleX", 1.0f, 1.24f).apply {
                    duration = 1700; startDelay = 300; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE
                },
                ObjectAnimator.ofFloat(halo2, "scaleY", 1.0f, 1.24f).apply {
                    duration = 1700; startDelay = 300; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE
                }
            )
            start()
        }

        val col = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(activity, 24), dp(activity, 64), dp(activity, 24), dp(activity, 36))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val badge = TextView(activity).apply {
            text = "STUDY FOCUS LOCKED"
            textSize = 11.5f
            letterSpacing = 0.14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#6EE7B7"))
            setPadding(dp(activity, 16), dp(activity, 7), dp(activity, 16), dp(activity, 7))
            background = GradientDrawable().apply {
                cornerRadius = dp(activity, 99).toFloat()
                setColor(Color.parseColor("#1D10B981"))
                setStroke(dp(activity, 1), Color.parseColor("#6634D399"))
            }
        }
        col.addView(badge)

        val blockedTv = TextView(activity).apply {
            text = "$blockedAppName is paused"
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, dp(activity, 22), 0, dp(activity, 6))
        }
        col.addView(blockedTv)

        val subjTv = TextView(activity).apply {
            text = "Goal: $subject"
            textSize = 14f
            setTextColor(Color.parseColor("#67E8F9"))
            gravity = Gravity.CENTER
        }
        col.addView(subjTv)

        val timerTv = TextView(activity).apply {
            text = "00:00"
            textSize = 64f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, dp(activity, 36), 0, dp(activity, 4))
        }
        col.addView(timerTv)

        val remSub = TextView(activity).apply {
            text = "remaining in this session"
            textSize = 13f
            setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(activity, 24))
        }
        col.addView(remSub)

        val prog = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(activity, 8)
            ).apply {
                leftMargin = dp(activity, 16)
                rightMargin = dp(activity, 16)
                bottomMargin = dp(activity, 26)
            }
        }
        col.addView(prog)

        val quoteCard = TextView(activity).apply {
            text = "“$quote”"
            textSize = 15f
            setLineSpacing(6f, 1f)
            typeface = Typeface.create("sans-serif-medium", Typeface.ITALIC)
            setTextColor(Color.parseColor("#E2E8F0"))
            gravity = Gravity.CENTER
            setPadding(dp(activity, 18), dp(activity, 16), dp(activity, 18), dp(activity, 16))
            background = GradientDrawable().apply {
                cornerRadius = dp(activity, 20).toFloat()
                setColor(Color.parseColor("#14FFFFFF"))
                setStroke(dp(activity, 1), Color.parseColor("#2867E8F9"))
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        col.addView(quoteCard)

        col.addView(View(activity).apply { layoutParams = LinearLayout.LayoutParams(1, 0, 1f) })

        val studyBtn = TextView(activity).apply {
            text = "Back to Study Focus"
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#041417"))
            gravity = Gravity.CENTER
            setPadding(dp(activity, 20), dp(activity, 17), dp(activity, 20), dp(activity, 17))
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.parseColor("#10B981"), Color.parseColor("#06B6D4"))
            ).apply { cornerRadius = dp(activity, 99).toFloat() }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                dismiss()
                onBackToStudy()
            }
        }
        col.addView(studyBtn)

        val holdHint = TextView(activity).apply {
            text = "Hold 5 sec to Emergency Unlock"
            textSize = 12.5f
            setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER
            setPadding(dp(activity, 16), dp(activity, 14), dp(activity, 16), dp(activity, 10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(activity, 6) }
        }
        col.addView(holdHint)

        val holdProg = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            layoutParams = LinearLayout.LayoutParams(
                dp(activity, 180),
                dp(activity, 4)
            )
        }
        col.addView(holdProg)

        var holdStart = 0L
        var holding = false
        val holdTick = object : Runnable {
            override fun run() {
                if (!holding) return
                val elapsed = SystemClock.uptimeMillis() - holdStart
                val pct = ((elapsed / 5000f) * 100f).toInt().coerceIn(0, 100)
                holdProg.progress = pct
                holdHint.text = "Keep holding… ${((5000 - elapsed).coerceAtLeast(0) / 1000) + 1}s"
                if (elapsed >= 5000L) {
                    holding = false
                    dismiss()
                    FocusStore.clearActiveSession(activity)
                    onEmergencyExit()
                } else {
                    handler.postDelayed(this, 60L)
                }
            }
        }

        holdHint.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    holding = true
                    holdStart = SystemClock.uptimeMillis()
                    handler.post(holdTick)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    holding = false
                    holdProg.progress = 0
                    holdHint.text = "Hold 5 sec to Emergency Unlock"
                    handler.removeCallbacks(holdTick)
                    true
                }
                else -> false
            }
        }

        val tick = object : Runnable {
            override fun run() {
                val remMs = endAtMs - System.currentTimeMillis()
                if (remMs <= 0L) {
                    dismiss()
                    FocusStore.clearActiveSession(activity)
                    return
                }
                val sec = remMs / 1000L
                val m = sec / 60L
                val s = sec % 60L
                timerTv.text = "${m.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')}"
                val totalMs = totalMin * 60_000L
                val donePct = (((totalMs - remMs).coerceAtLeast(0L) * 100L) / totalMs).toInt().coerceIn(0, 100)
                prog.progress = donePct
                handler.postDelayed(this, 500L)
            }
        }

        dialog.setOnDismissListener {
            holding = false
            handler.removeCallbacksAndMessages(null)
            animSet?.cancel()
            activeDialog = null
        }

        root.addView(col)
        dialog.setContentView(root)
        activeDialog = dialog
        dialog.show()
        handler.post(tick)
    }
}
