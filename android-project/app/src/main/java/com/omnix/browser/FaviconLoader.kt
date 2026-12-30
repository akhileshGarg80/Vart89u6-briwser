package com.omnix.browser

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

object FaviconLoader {

    private val cache = object : LruCache<String, Bitmap>(64) {}
    private val customBrandCache = object : LruCache<String, Bitmap>(24) {}
    private val executor = Executors.newFixedThreadPool(4)
    private val mainHandler = Handler(Looper.getMainLooper())

    fun hostOf(url: String): String {
        if (url.isBlank() || url == "about:blank") return ""
        return try {
            Uri.parse(url).host?.lowercase()?.removePrefix("www.") ?: ""
        } catch (_: Exception) {
            ""
        }
    }

    /**
     * Returns a sharp, unmistakable brand icon for services whose web favicons are
     * missing or collapse into the generic Google "G" (Gmail, Drive, Docs, Calendar,
     * Maps, AI Studio, WhatsApp). Returns null for all other sites.
     */
    fun getCustomBrandIcon(name: String, url: String): Pair<Bitmap, Int>? {
        val key = "${name.lowercase()} ${url.lowercase()}"
        val kind = when {
            key.contains("gmail") || key.contains("mail.google") -> "gmail" to Color.WHITE
            key.contains("drive.google") || Regex("\\bdrive\\b").containsMatchIn(key) -> "drive" to Color.WHITE
            key.contains("docs.google") || Regex("\\bdocs\\b").containsMatchIn(key) -> "docs" to Color.parseColor("#4285F4")
            key.contains("calendar.google") || key.contains("calendar") -> "calendar" to Color.WHITE
            key.contains("maps.google") || Regex("\\bmaps\\b").containsMatchIn(key) -> "maps" to Color.WHITE
            key.contains("aistudio") || key.contains("ai studio") -> "aistudio" to Color.parseColor("#0F172A")
            key.contains("whatsapp") -> "whatsapp" to Color.parseColor("#25D366")
            else -> return null
        }
        val cached = customBrandCache.get(kind.first)
        if (cached != null && !cached.isRecycled) return cached to kind.second
        val bmp = drawCustomBrandBitmap(kind.first) ?: return null
        customBrandCache.put(kind.first, bmp)
        return bmp to kind.second
    }

    private fun drawCustomBrandBitmap(kind: String): Bitmap? {
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        when (kind) {
            "gmail" -> {
                // Iconic multi-color M envelope on crisp white canvas
                p.color = Color.parseColor("#4285F4")
                c.drawRoundRect(RectF(14f, 28f, 34f, 100f), 8f, 8f, p)
                p.color = Color.parseColor("#34A853")
                c.drawRoundRect(RectF(94f, 28f, 114f, 100f), 8f, 8f, p)
                p.color = Color.parseColor("#EA4335")
                val mPath = Path().apply {
                    moveTo(16f, 38f)
                    lineTo(64f, 74f)
                    lineTo(112f, 38f)
                    lineTo(112f, 58f)
                    lineTo(64f, 92f)
                    lineTo(16f, 58f)
                    close()
                }
                c.drawPath(mPath, p)
                p.color = Color.parseColor("#FBBC05")
                val rightFlap = Path().apply {
                    moveTo(94f, 30f)
                    lineTo(112f, 38f)
                    lineTo(94f, 52f)
                    close()
                }
                c.drawPath(rightFlap, p)
                p.color = Color.parseColor("#C5221F")
                val leftFlap = Path().apply {
                    moveTo(34f, 30f)
                    lineTo(16f, 38f)
                    lineTo(34f, 52f)
                    close()
                }
                c.drawPath(leftFlap, p)
            }
            "drive" -> {
                val green = Path().apply {
                    moveTo(46f, 22f)
                    lineTo(16f, 76f)
                    lineTo(34f, 104f)
                    lineTo(64f, 50f)
                    close()
                }
                p.color = Color.parseColor("#0F9D58")
                c.drawPath(green, p)

                val yellow = Path().apply {
                    moveTo(46f, 22f)
                    lineTo(82f, 22f)
                    lineTo(112f, 76f)
                    lineTo(76f, 76f)
                    close()
                }
                p.color = Color.parseColor("#FBBC05")
                c.drawPath(yellow, p)

                val blue = Path().apply {
                    moveTo(46f, 76f)
                    lineTo(112f, 76f)
                    lineTo(94f, 104f)
                    lineTo(34f, 104f)
                    close()
                }
                p.color = Color.parseColor("#4285F4")
                c.drawPath(blue, p)
            }
            "docs" -> {
                p.color = Color.WHITE
                val sheet = Path().apply {
                    moveTo(32f, 18f)
                    lineTo(78f, 18f)
                    lineTo(98f, 38f)
                    lineTo(98f, 110f)
                    lineTo(32f, 110f)
                    close()
                }
                c.drawPath(sheet, p)
                p.color = Color.parseColor("#93C5FD")
                val fold = Path().apply {
                    moveTo(78f, 18f)
                    lineTo(78f, 38f)
                    lineTo(98f, 38f)
                    close()
                }
                c.drawPath(fold, p)
                p.color = Color.parseColor("#4285F4")
                c.drawRoundRect(RectF(44f, 54f, 84f, 62f), 4f, 4f, p)
                c.drawRoundRect(RectF(44f, 70f, 84f, 78f), 4f, 4f, p)
                c.drawRoundRect(RectF(44f, 86f, 70f, 94f), 4f, 4f, p)
            }
            "calendar" -> {
                p.color = Color.parseColor("#1A73E8")
                c.drawRoundRect(RectF(20f, 20f, 108f, 108f), 18f, 18f, p)
                p.color = Color.WHITE
                c.drawRoundRect(RectF(28f, 44f, 100f, 100f), 10f, 10f, p)
                p.color = Color.parseColor("#1A73E8")
                p.textSize = 44f
                p.textAlign = Paint.Align.CENTER
                p.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                val fm = p.fontMetrics
                val cy = 73f - (fm.ascent + fm.descent) / 2f
                c.drawText("31", 64f, cy, p)
            }
            "maps" -> {
                val pin = Path().apply {
                    moveTo(64f, 112f)
                    cubicTo(64f, 112f, 26f, 76f, 26f, 50f)
                    cubicTo(26f, 28f, 43f, 16f, 64f, 16f)
                    cubicTo(85f, 16f, 102f, 28f, 102f, 50f)
                    cubicTo(102f, 76f, 64f, 112f, 64f, 112f)
                    close()
                }
                p.color = Color.parseColor("#EA4335")
                c.drawPath(pin, p)
                p.color = Color.parseColor("#34A853")
                c.drawArc(RectF(26f, 16f, 102f, 84f), 160f, 95f, true, p)
                p.color = Color.parseColor("#FBBC05")
                c.drawArc(RectF(26f, 16f, 102f, 84f), 20f, 75f, true, p)
                p.color = Color.parseColor("#4285F4")
                c.drawArc(RectF(26f, 16f, 102f, 84f), -55f, 75f, true, p)
                p.color = Color.WHITE
                c.drawCircle(64f, 50f, 16f, p)
            }
            "aistudio" -> {
                p.shader = LinearGradient(
                    20f, 20f, 108f, 108f,
                    intArrayOf(
                        Color.parseColor("#38BDF8"),
                        Color.parseColor("#6366F1"),
                        Color.parseColor("#F97316")
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )
                val star = Path().apply {
                    moveTo(64f, 14f)
                    cubicTo(68f, 40f, 80f, 54f, 110f, 64f)
                    cubicTo(80f, 74f, 68f, 88f, 64f, 114f)
                    cubicTo(60f, 88f, 48f, 74f, 18f, 64f)
                    cubicTo(48f, 54f, 60f, 40f, 64f, 14f)
                    close()
                }
                c.drawPath(star, p)
                p.shader = null
                p.color = Color.parseColor("#FDE047")
                c.drawCircle(95f, 31f, 8f, p)
            }
            "whatsapp" -> {
                p.color = Color.WHITE
                p.style = Paint.Style.STROKE
                p.strokeWidth = 9f
                p.strokeJoin = Paint.Join.ROUND
                c.drawCircle(64f, 62f, 36f, p)
                p.style = Paint.Style.FILL
                val tail = Path().apply {
                    moveTo(36f, 82f)
                    lineTo(24f, 104f)
                    lineTo(48f, 94f)
                    close()
                }
                c.drawPath(tail, p)
                // Clean handset arc inside the bubble
                p.color = Color.WHITE
                p.style = Paint.Style.STROKE
                p.strokeWidth = 10f
                p.strokeCap = Paint.Cap.ROUND
                val phone = Path().apply {
                    moveTo(50f, 48f)
                    cubicTo(49f, 66f, 62f, 79f, 80f, 78f)
                }
                c.drawPath(phone, p)
            }
            else -> return null
        }
        return bmp
    }

    fun brandColorFor(urlOrName: String): Int {
        val key = urlOrName.lowercase()
        return when {
            key.contains("youtube") || key.contains("youtu.be") -> Color.parseColor("#FF0000")
            key.contains("gmail") || key.contains("mail.google") -> Color.parseColor("#EA4335")
            key.contains("drive.google") -> Color.parseColor("#34A853")
            key.contains("docs.google") -> Color.parseColor("#4285F4")
            key.contains("calendar.google") || key.contains("calendar") -> Color.parseColor("#1A73E8")
            key.contains("maps.google") -> Color.parseColor("#34A853")
            key.contains("google") -> Color.parseColor("#4285F4")
            key.contains("github") -> Color.parseColor("#24292F")
            key.contains("wikipedia") -> Color.parseColor("#334155")
            key.contains("duckduckgo") -> Color.parseColor("#DE5833")
            key.contains("reddit") -> Color.parseColor("#FF4500")
            key.contains("instagram") -> Color.parseColor("#E1306C")
            key.contains("facebook") -> Color.parseColor("#1877F2")
            key.contains("whatsapp") -> Color.parseColor("#25D366")
            key.contains("cricbuzz") -> Color.parseColor("#009270")
            key.contains("amazon") -> Color.parseColor("#FF9900")
            key.contains("flipkart") -> Color.parseColor("#2874F0")
            key.contains("twitter") || key.contains("x.com") -> Color.parseColor("#0F172A")
            key.contains("telegram") -> Color.parseColor("#26A5E4")
            key.contains("discord") -> Color.parseColor("#5865F2")
            key.contains("vercel") -> Color.parseColor("#111827")
            key.contains("render") -> Color.parseColor("#0F172A")
            key.contains("netlify") -> Color.parseColor("#00A89B")
            key.contains("aistudio") -> Color.parseColor("#4285F4")
            key.contains("spotify") -> Color.parseColor("#1DB954")
            key.contains("netflix") -> Color.parseColor("#E50914")
            else -> {
                val palette = listOf(
                    "#3B82F6", "#6366F1", "#10B981", "#F59E0B",
                    "#EF4444", "#0EA5E9", "#8B5CF6", "#EC4899"
                )
                val idx = kotlin.math.abs(key.hashCode()) % palette.size
                Color.parseColor(palette[idx])
            }
        }
    }

    fun putCached(url: String, bitmap: Bitmap?) {
        val host = hostOf(url)
        if (host.isBlank() || bitmap == null || bitmap.isRecycled) return
        cache.put(host, bitmap)
    }

    fun getCached(url: String): Bitmap? {
        val host = hostOf(url)
        if (host.isBlank()) return null
        return cache.get(host)
    }

    fun loadInto(url: String, imageView: ImageView, onLoaded: ((Bitmap) -> Unit)? = null) {
        val host = hostOf(url)
        if (host.isBlank()) return

        imageView.tag = host
        val cached = cache.get(host)
        if (cached != null && !cached.isRecycled) {
            imageView.setImageBitmap(cached)
            onLoaded?.invoke(cached)
            return
        }

        executor.execute {
            val faviconUrl = "https://www.google.com/s2/favicons?sz=128&domain=$host"
            var bitmap: Bitmap? = null
            try {
                val conn = URL(faviconUrl).openConnection() as HttpURLConnection
                conn.connectTimeout = 4500
                conn.readTimeout = 4500
                conn.instanceFollowRedirects = true
                conn.connect()
                if (conn.responseCode in 200..299) {
                    conn.inputStream.use { input ->
                        bitmap = BitmapFactory.decodeStream(input)
                    }
                }
                conn.disconnect()
            } catch (_: Exception) {
                bitmap = null
            }

            val finalBmp = bitmap
            if (finalBmp != null && !finalBmp.isRecycled) {
                cache.put(host, finalBmp)
                mainHandler.post {
                    if (imageView.tag == host) {
                        imageView.setImageBitmap(finalBmp)
                        onLoaded?.invoke(finalBmp)
                    }
                }
            }
        }
    }
}
