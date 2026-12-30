package com.omnix.browser

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * Lightweight live cricket scores strip shown below Home apps when enabled in Settings.
 * Fetches ESPNcricinfo public live scores RSS (no API key required) and renders
 * horizontally scrollable match cards that open live scorecards directly in OmniX.
 */
object LiveCricketWidget {

    data class MatchScore(
        val title: String,
        val team1: String,
        val team2: String,
        val isLive: Boolean,
        val url: String
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var cachedMatches: List<MatchScore> = emptyList()
    @Volatile private var lastFetchMs: Long = 0L
    @Volatile private var isFetching: Boolean = false
    private const val CACHE_TTL_MS = 45_000L

    fun buildCarousel(
        activity: Activity,
        lightUi: Boolean,
        onOpenUrl: (String) -> Unit
    ): View {
        fun dp(v: Int): Int = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), activity.resources.displayMetrics
        ).toInt()

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(14)
                bottomMargin = dp(2)
            }
        }

        // Header Row
        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), 0, dp(4), dp(8))
        }

        val liveDot = View(activity).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#FF4D2A"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(7), dp(7)).apply {
                marginEnd = dp(6)
            }
        }
        val titleTv = TextView(activity).apply {
            text = "Live Cricket"
            setTextColor(if (lightUi) Color.parseColor("#111827") else Color.parseColor("#F5F5F7"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val refreshTv = TextView(activity).apply {
            text = "↻ Refresh"
            setTextColor(Color.parseColor("#FF6B4D"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(8), dp(4), dp(8), dp(4))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
                setColor(if (lightUi) Color.parseColor("#14FF4D2A") else Color.parseColor("#24FF4D2A"))
            }
        }
        header.addView(liveDot)
        header.addView(titleTv)
        header.addView(refreshTv)
        root.addView(header)

        // Horizontal scroll row
        val hScroll = HorizontalScrollView(activity).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(2), dp(2), dp(6), dp(4))
        }
        hScroll.addView(row)
        root.addView(hScroll)

        fun renderMessage(msg: String) {
            row.removeAllViews()
            row.addView(TextView(activity).apply {
                text = msg
                setTextColor(if (lightUi) Color.parseColor("#4B5563") else Color.parseColor("#A1A1AA"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setPadding(dp(16), dp(14), dp(16), dp(14))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(16).toFloat()
                    setColor(if (lightUi) Color.parseColor("#E6FFFFFF") else Color.parseColor("#CC11131A"))
                    setStroke(dp(1), if (lightUi) Color.parseColor("#1A000000") else Color.parseColor("#22FFFFFF"))
                }
                setOnClickListener {
                    onOpenUrl("https://www.google.com/search?q=live+cricket+score")
                }
            })
        }

        fun renderMatches(matches: List<MatchScore>) {
            row.removeAllViews()
            if (matches.isEmpty()) {
                renderMessage("No live matches right now · Tap to check Google Scores")
                return
            }
            matches.forEach { m ->
                val card = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(13), dp(11), dp(13), dp(11))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(16).toFloat()
                        setColor(if (lightUi) Color.parseColor("#EEFFFFFF") else Color.parseColor("#D911141C"))
                        setStroke(
                            dp(1),
                            if (m.isLive) Color.parseColor("#55FF4D2A")
                            else if (lightUi) Color.parseColor("#1F000000")
                            else Color.parseColor("#22FFFFFF")
                        )
                    }
                    layoutParams = LinearLayout.LayoutParams(dp(236), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        marginEnd = dp(9)
                    }
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        val target = m.url.takeIf { it.startsWith("http") }
                            ?: "https://www.google.com/search?q=live+cricket+score"
                        onOpenUrl(target)
                    }
                }

                val badgeRow = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(7) }
                }
                badgeRow.addView(TextView(activity).apply {
                    text = if (m.isLive) "● LIVE" else "CRICKET"
                    setTextColor(if (m.isLive) Color.parseColor("#FF6B4D") else if (lightUi) Color.parseColor("#4B5563") else Color.parseColor("#9CA3AF"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                    setTypeface(typeface, Typeface.BOLD)
                    setPadding(dp(7), dp(2), dp(7), dp(2))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(999).toFloat()
                        setColor(
                            if (m.isLive) Color.parseColor("#24FF4D2A")
                            else if (lightUi) Color.parseColor("#14000000")
                            else Color.parseColor("#18FFFFFF")
                        )
                    }
                })
                badgeRow.addView(View(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
                })
                badgeRow.addView(TextView(activity).apply {
                    text = "Scorecard ›"
                    setTextColor(if (lightUi) Color.parseColor("#6B7280") else Color.parseColor("#71717A"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                })
                card.addView(badgeRow)

                card.addView(TextView(activity).apply {
                    text = m.team1
                    setTextColor(if (lightUi) Color.parseColor("#111827") else Color.parseColor("#F5F5F7"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setTypeface(typeface, Typeface.BOLD)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })

                if (m.team2.isNotBlank()) {
                    card.addView(TextView(activity).apply {
                        text = m.team2
                        setTextColor(if (lightUi) Color.parseColor("#374151") else Color.parseColor("#D4D4D8"))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        setPadding(0, dp(3), 0, 0)
                    })
                }
                row.addView(card)
            }
        }

        fun load(force: Boolean) {
            val now = System.currentTimeMillis()
            if (!force && cachedMatches.isNotEmpty() && now - lastFetchMs < CACHE_TTL_MS) {
                renderMatches(cachedMatches)
                return
            }
            if (cachedMatches.isEmpty()) {
                renderMessage("Loading live cricket scores…")
            } else {
                renderMatches(cachedMatches)
            }
            if (isFetching) return
            isFetching = true
            refreshTv.text = "…"
            Thread {
                val fetched = fetchMatchesFromFeed()
                lastFetchMs = System.currentTimeMillis()
                isFetching = false
                if (fetched.isNotEmpty()) {
                    cachedMatches = fetched
                }
                mainHandler.post {
                    refreshTv.text = "↻ Refresh"
                    renderMatches(if (fetched.isNotEmpty()) fetched else cachedMatches)
                }
            }.start()
        }

        refreshTv.setOnClickListener { load(force = true) }
        load(force = false)
        return root
    }

    private fun fetchMatchesFromFeed(): List<MatchScore> {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("https://static.cricinfo.com/rss/livescores.xml")
            conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) RyftBrowser/4.7")
                requestMethod = "GET"
            }
            if (conn.responseCode !in 200..299) return emptyList()
            val xml = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseRss(xml)
        } catch (_: Exception) {
            emptyList()
        } finally {
            try { conn?.disconnect() } catch (_: Exception) {}
        }
    }

    private fun parseRss(xml: String): List<MatchScore> {
        val out = mutableListOf<MatchScore>()
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))

        var inItem = false
        var currentTag = ""
        var title = ""
        var link = ""
        var event = parser.eventType

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name ?: ""
                    if (currentTag.equals("item", ignoreCase = true)) {
                        inItem = true
                        title = ""
                        link = ""
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inItem) {
                        val txt = parser.text ?: ""
                        when {
                            currentTag.equals("title", ignoreCase = true) -> title += txt
                            currentTag.equals("link", ignoreCase = true) -> link += txt
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name.equals("item", ignoreCase = true) && inItem) {
                        val cleanTitle = title.trim().replace(Regex("\\s+"), " ")
                        if (cleanTitle.isNotEmpty() && !cleanTitle.equals("Cricinfo Live Scores", ignoreCase = true)) {
                            val parts = cleanTitle.split(Regex("\\s+v\\s+", RegexOption.IGNORE_CASE), limit = 2)
                            val t1 = parts.getOrNull(0)?.trim() ?: cleanTitle
                            val t2 = parts.getOrNull(1)?.trim() ?: ""
                            val isLive = cleanTitle.contains("*") || Regex("\\d+/\\d+").containsMatchIn(cleanTitle)
                            out.add(
                                MatchScore(
                                    title = cleanTitle,
                                    team1 = t1,
                                    team2 = t2,
                                    isLive = isLive,
                                    url = link.trim()
                                )
                            )
                        }
                        inItem = false
                    }
                    currentTag = ""
                }
            }
            event = parser.next()
        }
        // Prioritize live matches first, cap at 12 cards
        return out.sortedByDescending { it.isLive }.take(12)
    }
}
