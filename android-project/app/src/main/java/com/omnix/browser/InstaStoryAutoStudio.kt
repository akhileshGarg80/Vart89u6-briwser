package com.omnix.browser

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Full-screen clean Auto Design Studio for InstaStory.
 * Lets the user select any number of photos (even 20+) from a bottom strip,
 * instantly generates 16 varied, aesthetic, sharp-boxed (0px radius) 9:16
 * Instagram Story designs, preview any design large, download full 1080x1920 HD
 * straight to Gallery, or open it as editable sharp layers in the Studio canvas.
 */
object InstaStoryAutoStudio {

    data class AutoAsset(
        val id: String,
        val uri: Uri,
        val aspect: Float,
        val isVideo: Boolean = false,
        val durationMs: Long = 0L
    )

    data class PlacedSlot(
        val cx: Float,
        val cy: Float,
        val wFrac: Float,
        val hFrac: Float,
        val rotDeg: Float = 0f,
        val assetIdx: Int = 0,
        val borderPxFrac: Float = 0f,
        val borderColor: Int = Color.WHITE,
        val bottomPadFrac: Float = 0f,
        val shadowAlpha: Int = 0,
        val offsetPlateColor: Int = 0,
        val offsetPlateDx: Float = 0.03f,
        val offsetPlateDy: Float = 0.018f,
        val outerKeylineColor: Int = 0,
        val frameStyle: String = "none", // none | brackets | l_accent | stamp | double_hair | deco_corners | ticks
        val frameColor: Int = Color.WHITE,
        val tape: Boolean = false
    )

    data class DecorBlock(
        val x: Float,
        val y: Float,
        val w: Float,
        val h: Float,
        val color: Int,
        val alpha: Int = 255
    )

    data class DesignSpec(
        val id: String,
        val name: String,
        val tag: String,
        val bgStart: Int,
        val bgEnd: Int,
        val bgAngleDiag: Boolean = true,
        val lightCanvas: Boolean = false,
        val accentColor: Int = Color.WHITE,
        val styleKind: String = "clean", // clean | film | frame | double_frame | cinema | neon | hero | crosshair
        val bgPhotoMode: String = "none", // none | blur_dark | blur_light | blur_warm | mono_dark | mono_blur
        val bgAssetIdx: Int = 0,
        val decorBlocks: List<DecorBlock> = emptyList(),
        val slots: List<PlacedSlot>
    )

    private val ACCENT_CYCLES = listOf(
        Triple("#090A0E", "#171923", "#FFFFFF"),
        Triple("#F5F0E8", "#E5DDD0", "#1E1A16"),
        Triple("#1A1412", "#3B2821", "#E7CFAF"),
        Triple("#11181C", "#24363A", "#D6E8E5"),
        Triple("#1D1118", "#421C2C", "#F6D7DF"),
        Triple("#0A0F1F", "#1B1A3D", "#8CEBFF"),
        Triple("#EFECE6", "#DED7CA", "#8F3E28")
    )

    private fun dp(a: Activity, v: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), a.resources.displayMetrics
    ).toInt()

    private fun dpF(a: Activity, v: Float): Float = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v, a.resources.displayMetrics
    )

    private fun buildGridSlots(
        count: Int,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        gap: Float,
        borderFrac: Float = 0f,
        borderColor: Int = Color.WHITE,
        shadowAlpha: Int = 0
    ): List<PlacedSlot> {
        val n = max(1, count)
        val areaW = (right - left).coerceAtLeast(0.1f)
        val areaH = (bottom - top).coerceAtLeast(0.1f)
        val cols = when {
            n <= 2 -> 1
            n <= 6 -> 2
            n <= 12 -> 3
            else -> 4
        }
        val rows = ceil(n.toFloat() / cols).toInt()
        val cellW = (areaW - gap * (cols - 1)) / cols
        val cellH = (areaH - gap * (rows - 1)) / rows
        val out = ArrayList<PlacedSlot>(n)
        for (i in 0 until n) {
            val r = i / cols
            val c = i % cols
            val itemsInRow = if (r == rows - 1) n - r * cols else cols
            val rowW = itemsInRow * cellW + (itemsInRow - 1) * gap
            val rowStart = left + (areaW - rowW) / 2f
            out.add(
                PlacedSlot(
                    cx = rowStart + c * (cellW + gap) + cellW / 2f,
                    cy = top + r * (cellH + gap) + cellH / 2f,
                    wFrac = cellW,
                    hFrac = cellH,
                    rotDeg = 0f,
                    assetIdx = i,
                    borderPxFrac = borderFrac,
                    borderColor = borderColor,
                    shadowAlpha = shadowAlpha
                )
            )
        }
        return out
    }

    private fun buildColumnsSlots(
        count: Int,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        gap: Float,
        borderFrac: Float = 0f,
        borderColor: Int = Color.WHITE,
        shadowAlpha: Int = 0
    ): List<PlacedSlot> {
        val n = max(1, count)
        val areaW = (right - left).coerceAtLeast(0.1f)
        val areaH = (bottom - top).coerceAtLeast(0.1f)
        val colW = (areaW - gap * (n - 1)) / n
        return (0 until n).map { i ->
            PlacedSlot(
                cx = left + i * (colW + gap) + colW / 2f,
                cy = top + areaH / 2f,
                wFrac = colW,
                hFrac = areaH,
                rotDeg = 0f,
                assetIdx = i,
                borderPxFrac = borderFrac,
                borderColor = borderColor,
                shadowAlpha = shadowAlpha
            )
        }
    }

    /** Generates 24 next-level studio-grade sharp-box 9:16 designs with ZERO dates or filler text. */
    private fun generateDesigns(count: Int, seed: Int): List<DesignSpec> {
        val n = max(1, count)
        fun pal(idx: Int) = ACCENT_CYCLES[(idx + seed) % ACCENT_CYCLES.size]
        fun shift(i: Int) = (i + seed) % n
        fun c(hex: String) = Color.parseColor(hex)

        val list = mutableListOf<DesignSpec>()

        // 1. Blur Spotlight (borderless + crisp floating corner brackets)
        list.add(
            DesignSpec(
                id = "blur_spotlight", name = "Blur Spotlight", tag = "Signature",
                bgStart = c("#0B0C10"), bgEnd = c("#141722"), accentColor = Color.WHITE,
                bgPhotoMode = "blur_dark", bgAssetIdx = shift(0), styleKind = "double_frame",
                slots = if (n == 1) listOf(
                    PlacedSlot(0.5f, 0.5f, 0.78f, 0.62f, 0f, 0, shadowAlpha = 112, frameStyle = "brackets", frameColor = c("#E0FFFFFF"))
                ) else buildGridSlots(min(n, 6), 0.08f, 0.10f, 0.92f, 0.90f, 0.032f, 0f, Color.WHITE, 92).map {
                    it.copy(frameStyle = "brackets", frameColor = c("#BFFFFFFF"))
                }
            )
        )

        // 2. Mono Pop (pure borderless vivid foreground over dark B&W backdrop)
        list.add(
            DesignSpec(
                id = "mono_pop", name = "Mono Pop", tag = "Editorial",
                bgStart = c("#0A0A0D"), bgEnd = c("#0A0A0D"), accentColor = c("#F4F4F5"),
                bgPhotoMode = "mono_dark", bgAssetIdx = shift(0),
                slots = when (n) {
                    1 -> listOf(PlacedSlot(0.5f, 0.5f, 0.74f, 0.56f, 0f, 0, shadowAlpha = 128))
                    2 -> listOf(
                        PlacedSlot(0.37f, 0.33f, 0.62f, 0.39f, 0f, 0, shadowAlpha = 122),
                        PlacedSlot(0.63f, 0.67f, 0.62f, 0.39f, 0f, 1, shadowAlpha = 122)
                    )
                    else -> buildGridSlots(min(n, 4), 0.09f, 0.13f, 0.91f, 0.87f, 0.024f, 0f, Color.WHITE, 108)
                }
            )
        )

        // 3. Dual Split (borderless + gold opposing L-accent)
        list.add(
            DesignSpec(
                id = "dual_split", name = "Dual Split", tag = "Vogue",
                bgStart = c("#F4EFE6"), bgEnd = c("#EFE8DC"), lightCanvas = true, accentColor = c("#121316"),
                decorBlocks = listOf(
                    DecorBlock(0.5f, 0f, 0.5f, 1f, c("#0E0F14")),
                    DecorBlock(0.05f, 0.04f, 0.9f, 0.004f, c("#C8A97E"), 220),
                    DecorBlock(0.05f, 0.956f, 0.9f, 0.004f, c("#C8A97E"), 220)
                ),
                slots = when (n) {
                    1 -> listOf(PlacedSlot(0.5f, 0.5f, 0.76f, 0.64f, 0f, 0, shadowAlpha = 102, frameStyle = "l_accent", frameColor = c("#C8A97E")))
                    2 -> listOf(
                        PlacedSlot(0.36f, 0.31f, 0.60f, 0.38f, 0f, 0, shadowAlpha = 92, frameStyle = "l_accent", frameColor = c("#C8A97E")),
                        PlacedSlot(0.64f, 0.68f, 0.60f, 0.38f, 0f, 1, shadowAlpha = 102, frameStyle = "l_accent", frameColor = c("#C8A97E"))
                    )
                    else -> listOf(
                        PlacedSlot(0.5f, 0.31f, 0.80f, 0.42f, 0f, 0, shadowAlpha = 92, frameStyle = "l_accent", frameColor = c("#C8A97E"))
                    ) + buildGridSlots(min(n - 1, 4), 0.07f, 0.56f, 0.93f, 0.90f, 0.022f, 0f, Color.WHITE, 82)
                        .mapIndexed { i, s -> s.copy(assetIdx = i + 1) }
                }
            )
        )

        // 4. Champagne Atelier (borderless + Art-Deco stepped gold corners + offset plate)
        list.add(
            DesignSpec(
                id = "champagne_atelier", name = "Champagne", tag = "Luxury",
                bgStart = c("#18120F"), bgEnd = c("#2B1E18"), accentColor = c("#DEC298"),
                styleKind = "double_frame",
                slots = if (n == 1) listOf(
                    PlacedSlot(0.49f, 0.49f, 0.74f, 0.60f, 0f, 0, shadowAlpha = 108, offsetPlateColor = c("#2EDEC298"), offsetPlateDx = 0.036f, offsetPlateDy = 0.020f, frameStyle = "deco_corners", frameColor = c("#DEC298"))
                ) else buildGridSlots(min(n, 4), 0.09f, 0.12f, 0.90f, 0.88f, 0.040f, 0f, c("#DEC298"), 86).map {
                    it.copy(offsetPlateColor = c("#29DEC298"), offsetPlateDx = 0.022f, offsetPlateDy = 0.014f, frameStyle = "deco_corners", frameColor = c("#DEC298"))
                }
            )
        )

        // 5. Cinema Scope (borderless widescreen cuts + viewfinder ticks)
        list.add(
            DesignSpec(
                id = "cinema_scope", name = "Cinema Scope", tag = "Film",
                bgStart = c("#060709"), bgEnd = c("#0D0E13"), accentColor = c("#E5E7EB"),
                styleKind = "cinema",
                slots = when (n) {
                    1 -> listOf(PlacedSlot(0.5f, 0.5f, 0.92f, 0.36f, 0f, 0, frameStyle = "ticks", frameColor = c("#ADFFFFFF")))
                    2 -> listOf(
                        PlacedSlot(0.5f, 0.32f, 0.92f, 0.30f, 0f, 0, frameStyle = "ticks", frameColor = c("#8CFFFFFF")),
                        PlacedSlot(0.5f, 0.68f, 0.92f, 0.30f, 0f, 1, frameStyle = "ticks", frameColor = c("#8CFFFFFF"))
                    )
                    3 -> listOf(
                        PlacedSlot(0.5f, 0.23f, 0.96f, 0.235f, 0f, 0),
                        PlacedSlot(0.5f, 0.50f, 0.96f, 0.235f, 0f, 1),
                        PlacedSlot(0.5f, 0.77f, 0.96f, 0.235f, 0f, 2)
                    )
                    else -> buildGridSlots(min(n, 6), 0.03f, 0.11f, 0.97f, 0.89f, 0.014f, 0f, c("#404452"))
                }
            )
        )

        // 6. Frosted Glass (borderless + fine floating double hairline)
        list.add(
            DesignSpec(
                id = "frosted_glass", name = "Frosted Glass", tag = "Modern",
                bgStart = c("#ECEFF4"), bgEnd = c("#DDE3EC"), lightCanvas = true, accentColor = c("#1E293B"),
                bgPhotoMode = "blur_light", bgAssetIdx = shift(0), styleKind = "frame",
                slots = if (n == 1) listOf(
                    PlacedSlot(0.5f, 0.5f, 0.74f, 0.58f, 0f, 0, shadowAlpha = 62, frameStyle = "double_hair", frameColor = c("#8C1E293B"))
                ) else buildGridSlots(min(n, 6), 0.08f, 0.10f, 0.92f, 0.90f, 0.034f, 0f, Color.WHITE, 56).map {
                    it.copy(frameStyle = "double_hair", frameColor = c("#731E293B"))
                }
            )
        )

        // 7. Lookbook (borderless asymmetric editorial + bronze opposing L-accent)
        list.add(
            DesignSpec(
                id = "vogue_asym", name = "Lookbook", tag = "Fashion",
                bgStart = c("#F7F4EF"), bgEnd = c("#EAE3D8"), lightCanvas = true, accentColor = c("#1B1917"),
                decorBlocks = listOf(
                    DecorBlock(0f, 0f, 0.34f, 1f, c("#211D1A")),
                    DecorBlock(0.06f, 0.06f, 0.88f, 0.003f, c("#C4A484"), 230)
                ),
                slots = when (n) {
                    1 -> listOf(PlacedSlot(0.54f, 0.5f, 0.74f, 0.66f, 0f, 0, shadowAlpha = 86, frameStyle = "l_accent", frameColor = c("#C4A484")))
                    2 -> listOf(
                        PlacedSlot(0.58f, 0.43f, 0.68f, 0.56f, 0f, 0, shadowAlpha = 86, frameStyle = "l_accent", frameColor = c("#C4A484")),
                        PlacedSlot(0.28f, 0.75f, 0.42f, 0.28f, 0f, 1, shadowAlpha = 96)
                    )
                    else -> listOf(
                        PlacedSlot(0.61f, 0.39f, 0.68f, 0.56f, 0f, 0, shadowAlpha = 86, frameStyle = "l_accent", frameColor = c("#C4A484")),
                        PlacedSlot(0.26f, 0.72f, 0.40f, 0.28f, 0f, 1, shadowAlpha = 92),
                        PlacedSlot(0.72f, 0.79f, 0.44f, 0.22f, 0f, 2, shadowAlpha = 86)
                    )
                }
            )
        )

        // 8. Studio Plate (borderless + terracotta offset plate + white L-accent)
        list.add(
            DesignSpec(
                id = "obsidian_offset", name = "Studio Plate", tag = "Agency",
                bgStart = c("#0D0E12"), bgEnd = c("#191B24"), accentColor = c("#E07A5F"),
                decorBlocks = listOf(DecorBlock(0.08f, 0f, 0.012f, 1f, c("#E07A5F"), 180)),
                slots = if (n == 1) listOf(
                    PlacedSlot(0.5f, 0.49f, 0.76f, 0.62f, 0f, 0, shadowAlpha = 112, offsetPlateColor = c("#E07A5F"), offsetPlateDx = 0.040f, offsetPlateDy = 0.024f, frameStyle = "l_accent", frameColor = Color.WHITE)
                ) else buildGridSlots(min(n, 4), 0.12f, 0.10f, 0.88f, 0.88f, 0.042f, 0f, Color.WHITE, 96).map {
                    it.copy(offsetPlateColor = c("#E07A5F"), offsetPlateDx = 0.022f, offsetPlateDy = 0.014f, frameStyle = "l_accent", frameColor = c("#D9FFFFFF"))
                }
            )
        )

        // 9. Museum Stack (borderless + charcoal floating double hairline)
        list.add(
            DesignSpec(
                id = "gallery_triptych", name = "Museum Stack", tag = "Gallery",
                bgStart = c("#F8F5F0"), bgEnd = c("#EFEAE0"), lightCanvas = true, accentColor = c("#2B2622"),
                styleKind = "double_frame",
                slots = when (n) {
                    1 -> listOf(PlacedSlot(0.5f, 0.5f, 0.72f, 0.58f, 0f, 0, shadowAlpha = 40, frameStyle = "double_hair", frameColor = c("#A62B2622")))
                    2 -> listOf(
                        PlacedSlot(0.5f, 0.30f, 0.74f, 0.32f, 0f, 0, shadowAlpha = 36, frameStyle = "double_hair", frameColor = c("#942B2622")),
                        PlacedSlot(0.5f, 0.70f, 0.74f, 0.32f, 0f, 1, shadowAlpha = 36, frameStyle = "double_hair", frameColor = c("#942B2622"))
                    )
                    else -> buildGridSlots(min(n, 6), 0.09f, 0.09f, 0.91f, 0.91f, 0.030f, 0f, c("#4A433C"), 30).map {
                        it.copy(frameStyle = "double_hair", frameColor = c("#7A4A433C"))
                    }
                }
            )
        )

        // 10. Darkroom 35mm (borderless inside film gate + darkroom ticks)
        list.add(
            DesignSpec(
                id = "filmstrip_pro", name = "Darkroom 35mm", tag = "Analog",
                bgStart = c("#08090B"), bgEnd = c("#121318"), accentColor = c("#D6D3D1"),
                styleKind = "film",
                slots = buildGridSlots(min(n, 4), 0.15f, 0.07f, 0.85f, 0.93f, 0.032f, 0f, c("#3F3F46"), 76).map {
                    it.copy(frameStyle = "ticks", frameColor = c("#94D6D3D1"))
                }
            )
        )

        // 11. Cascade (pure borderless overlapping depth cards)
        list.add(
            DesignSpec(
                id = "cascade_stack", name = "Cascade", tag = "Dynamic",
                bgStart = c("#12131A"), bgEnd = c("#1F2130"), accentColor = Color.WHITE,
                bgPhotoMode = "blur_dark", bgAssetIdx = shift(min(n - 1, 1)),
                slots = when (n) {
                    1 -> listOf(PlacedSlot(0.5f, 0.5f, 0.80f, 0.64f, -2f, 0, shadowAlpha = 122))
                    2 -> listOf(
                        PlacedSlot(0.37f, 0.32f, 0.62f, 0.40f, 0f, 0, shadowAlpha = 118),
                        PlacedSlot(0.63f, 0.67f, 0.62f, 0.40f, 0f, 1, shadowAlpha = 128)
                    )
                    else -> listOf(
                        PlacedSlot(0.32f, 0.23f, 0.55f, 0.30f, 0f, 0, shadowAlpha = 108),
                        PlacedSlot(0.50f, 0.50f, 0.57f, 0.30f, 0f, 1, shadowAlpha = 122),
                        PlacedSlot(0.68f, 0.77f, 0.55f, 0.30f, 0f, 2, shadowAlpha = 132)
                    )
                }
            )
        )

        // 12. Terracotta (borderless + cream corner brackets)
        list.add(
            DesignSpec(
                id = "terracotta_split", name = "Terracotta", tag = "Warm",
                bgStart = c("#F2E7DC"), bgEnd = c("#E7D5C4"), lightCanvas = true, accentColor = c("#7C3220"),
                decorBlocks = listOf(
                    DecorBlock(0f, 0.62f, 1f, 0.38f, c("#7C3220")),
                    DecorBlock(0.06f, 0.05f, 0.88f, 0.003f, c("#7C3220"), 155)
                ),
                slots = if (n == 1) listOf(
                    PlacedSlot(0.5f, 0.52f, 0.76f, 0.62f, 0f, 0, shadowAlpha = 82, frameStyle = "brackets", frameColor = c("#FBF5EC"))
                ) else buildGridSlots(min(n, 4), 0.08f, 0.10f, 0.92f, 0.90f, 0.032f, 0f, Color.WHITE, 72).map {
                    it.copy(frameStyle = "brackets", frameColor = c("#FBF5EC"))
                }
            )
        )

        // 13. Vertical Slice (pure borderless vertical slices)
        list.add(
            DesignSpec(
                id = "vertical_slices", name = "Vertical Slice", tag = "Lookbook",
                bgStart = c("#0C0D11"), bgEnd = c("#191B22"), accentColor = Color.WHITE,
                slots = buildColumnsSlots(min(max(n, 2), 4), 0.03f, 0.06f, 0.97f, 0.94f, 0.014f, 0f, Color.WHITE, 72)
            )
        )

        // 14. Hero Inset (full-bleed hero + borderless floating inset strip with brackets)
        val heroSlots = mutableListOf(PlacedSlot(0.5f, 0.5f, 1.0f, 1.0f, 0f, 0))
        if (n > 1) {
            heroSlots.addAll(
                buildGridSlots(min(n - 1, 4), 0.06f, 0.71f, 0.94f, 0.93f, 0.024f, 0f, Color.WHITE, 115)
                    .mapIndexed { i, s -> s.copy(assetIdx = i + 1, frameStyle = "brackets", frameColor = c("#E0FFFFFF")) }
            )
        }
        list.add(
            DesignSpec(
                id = "hero_pro", name = "Hero Inset", tag = "Pro",
                bgStart = c("#09090B"), bgEnd = c("#09090B"), accentColor = Color.WHITE,
                styleKind = "hero", slots = heroSlots
            )
        )

        // 15. Silver Print (borderless + darkroom crop ticks)
        list.add(
            DesignSpec(
                id = "silver_gelatin", name = "Silver Print", tag = "B&W Tone",
                bgStart = c("#111214"), bgEnd = c("#202226"), accentColor = c("#E5E7EB"),
                bgPhotoMode = "mono_blur", bgAssetIdx = shift(0), styleKind = "crosshair",
                slots = if (n == 1) listOf(
                    PlacedSlot(0.5f, 0.5f, 0.74f, 0.60f, 0f, 0, shadowAlpha = 115, frameStyle = "ticks", frameColor = c("#D1F5F5F4"))
                ) else buildGridSlots(min(n, 4), 0.09f, 0.11f, 0.91f, 0.89f, 0.036f, 0f, c("#F5F5F4"), 96).map {
                    it.copy(frameStyle = "ticks", frameColor = c("#B8F5F5F4"))
                }
            )
        )

        // 16. Ribbon Spine (borderless + gold Art-Deco corners)
        list.add(
            DesignSpec(
                id = "ribbon_spine", name = "Ribbon Spine", tag = "Design",
                bgStart = c("#F5F2EB"), bgEnd = c("#E8E1D5"), lightCanvas = true, accentColor = c("#1E3A34"),
                decorBlocks = listOf(
                    DecorBlock(0.18f, 0f, 0.22f, 1f, c("#1E3A34")),
                    DecorBlock(0.41f, 0f, 0.008f, 1f, c("#C8A97E"), 230)
                ),
                slots = if (n == 1) listOf(
                    PlacedSlot(0.53f, 0.5f, 0.74f, 0.60f, 0f, 0, shadowAlpha = 82, frameStyle = "deco_corners", frameColor = c("#C8A97E"))
                ) else buildGridSlots(min(n, 4), 0.08f, 0.10f, 0.92f, 0.90f, 0.036f, 0f, Color.WHITE, 72).map {
                    it.copy(frameStyle = "deco_corners", frameColor = c("#C8A97E"))
                }
            )
        )

        // 17. Nordic Bento (pure borderless architectural bento grid)
        list.add(
            DesignSpec(
                id = "nordic_bento", name = "Nordic Bento", tag = "Minimal",
                bgStart = c("#FAFAFA"), bgEnd = c("#F4F4F5"), lightCanvas = true, accentColor = c("#18181B"),
                slots = buildGridSlots(n, 0.028f, 0.032f, 0.972f, 0.968f, 0.011f)
            )
        )

        // 18. Midnight Prism (borderless + glowing cyan corner brackets)
        list.add(
            DesignSpec(
                id = "midnight_prism", name = "Midnight Prism", tag = "Neon",
                bgStart = c("#070B18"), bgEnd = c("#141030"), accentColor = c("#67E8F9"),
                bgPhotoMode = "blur_dark", bgAssetIdx = shift(0), styleKind = "neon",
                slots = buildGridSlots(min(n, 6), 0.08f, 0.10f, 0.92f, 0.90f, 0.034f, 0f, c("#38BDF8"), 96).map {
                    it.copy(frameStyle = "brackets", frameColor = c("#67E8F9"))
                }
            )
        )

        // 19. Velvet Noir (borderless + ivory Art-Deco corners + velvet offset plate)
        list.add(
            DesignSpec(
                id = "velvet_noir", name = "Velvet Noir", tag = "Luxury",
                bgStart = c("#170B10"), bgEnd = c("#32121F"), accentColor = c("#F3E3D3"),
                styleKind = "double_frame",
                slots = if (n == 1) listOf(
                    PlacedSlot(0.5f, 0.5f, 0.74f, 0.60f, 0f, 0, shadowAlpha = 108, offsetPlateColor = c("#29F3E3D3"), offsetPlateDx = -0.034f, offsetPlateDy = 0.020f, frameStyle = "deco_corners", frameColor = c("#F3E3D3"))
                ) else buildGridSlots(min(n, 4), 0.09f, 0.11f, 0.91f, 0.89f, 0.036f, 0f, c("#F6EFE8"), 86).map {
                    it.copy(frameStyle = "deco_corners", frameColor = c("#F3E3D3"))
                }
            )
        )

        // 20. Amber Glow (borderless + warm cream-gold double hairline / brackets)
        val amberSlots = if (n >= 3) {
            mutableListOf(
                PlacedSlot(0.32f, 0.34f, 0.54f, 0.42f, 0f, 0, shadowAlpha = 96, frameStyle = "double_hair", frameColor = c("#B8FDE6C4")),
                PlacedSlot(0.76f, 0.25f, 0.32f, 0.24f, 0f, 1, shadowAlpha = 92, frameStyle = "brackets", frameColor = c("#ADFDE6C4")),
                PlacedSlot(0.76f, 0.50f, 0.32f, 0.21f, 0f, 2, shadowAlpha = 92, frameStyle = "brackets", frameColor = c("#ADFDE6C4"))
            ).apply {
                if (n > 3) addAll(
                    buildGridSlots(min(n - 3, 6), 0.05f, 0.65f, 0.95f, 0.90f, 0.020f, 0f, c("#FBF5EC"), 82)
                        .mapIndexed { i, s -> s.copy(assetIdx = i + 3) }
                )
            }
        } else buildGridSlots(n, 0.09f, 0.11f, 0.91f, 0.89f, 0.036f, 0f, c("#FBF5EC"), 86).map {
            it.copy(frameStyle = "double_hair", frameColor = c("#B3FDE6C4"))
        }
        list.add(
            DesignSpec(
                id = "warm_ambient", name = "Amber Glow", tag = "Warm",
                bgStart = c("#231710"), bgEnd = c("#3C261A"), accentColor = c("#FDE6C4"),
                bgPhotoMode = "blur_warm", bgAssetIdx = shift(0), styleKind = "frame", slots = amberSlots
            )
        )

        // 21. Stamp Archive (perforated postage-stamp designer cards!)
        val sc = min(n, 4)
        val stampSlots = when (sc) {
            1 -> listOf(PlacedSlot(0.5f, 0.49f, 0.70f, 0.56f, -1.6f, 0, shadowAlpha = 115, frameStyle = "stamp", frameColor = c("#FBF7F0")))
            2 -> listOf(
                PlacedSlot(0.41f, 0.31f, 0.58f, 0.35f, -4.0f, 0, shadowAlpha = 108, frameStyle = "stamp", frameColor = c("#FBF7F0")),
                PlacedSlot(0.59f, 0.67f, 0.58f, 0.35f, 3.6f, 1, shadowAlpha = 108, frameStyle = "stamp", frameColor = c("#FBF7F0"))
            )
            3 -> listOf(
                PlacedSlot(0.36f, 0.23f, 0.47f, 0.25f, -4.8f, 0, shadowAlpha = 102, frameStyle = "stamp", frameColor = c("#FBF7F0")),
                PlacedSlot(0.64f, 0.49f, 0.47f, 0.25f, 4.4f, 1, shadowAlpha = 102, frameStyle = "stamp", frameColor = c("#FBF7F0")),
                PlacedSlot(0.40f, 0.75f, 0.49f, 0.25f, -2.6f, 2, shadowAlpha = 102, frameStyle = "stamp", frameColor = c("#FBF7F0"))
            )
            else -> listOf(
                PlacedSlot(0.29f, 0.26f, 0.41f, 0.26f, -4.0f, 0, shadowAlpha = 96, frameStyle = "stamp", frameColor = c("#FBF7F0")),
                PlacedSlot(0.71f, 0.30f, 0.41f, 0.26f, 3.6f, 1, shadowAlpha = 96, frameStyle = "stamp", frameColor = c("#FBF7F0")),
                PlacedSlot(0.31f, 0.69f, 0.41f, 0.26f, 2.8f, 2, shadowAlpha = 96, frameStyle = "stamp", frameColor = c("#FBF7F0")),
                PlacedSlot(0.70f, 0.73f, 0.41f, 0.26f, -3.2f, 3, shadowAlpha = 96, frameStyle = "stamp", frameColor = c("#FBF7F0"))
            )
        }
        list.add(
            DesignSpec(
                id = "polaroid_studio", name = "Stamp Archive", tag = "Signature",
                bgStart = c("#1D1815"), bgEnd = c("#352A24"), accentColor = c("#F5ECE1"),
                bgPhotoMode = "blur_dark", bgAssetIdx = shift(0), slots = stampSlots
            )
        )

        // 22. Archival Tape (borderless + espresso corner brackets + subtle masking tape)
        val tc = min(n, 4)
        list.add(
            DesignSpec(
                id = "archival_tape", name = "Archival Tape", tag = "Editorial",
                bgStart = c("#EDE4D4"), bgEnd = c("#D8CBB4"), lightCanvas = true, accentColor = c("#3D3126"),
                slots = when (tc) {
                    1 -> listOf(PlacedSlot(0.5f, 0.5f, 0.76f, 0.60f, -1.4f, 0, shadowAlpha = 72, frameStyle = "brackets", frameColor = c("#3D3126"), tape = true))
                    2 -> listOf(
                        PlacedSlot(0.47f, 0.30f, 0.70f, 0.34f, -2.4f, 0, shadowAlpha = 72, frameStyle = "brackets", frameColor = c("#3D3126"), tape = true),
                        PlacedSlot(0.53f, 0.70f, 0.70f, 0.34f, 2.2f, 1, shadowAlpha = 72, frameStyle = "brackets", frameColor = c("#3D3126"), tape = true)
                    )
                    else -> buildGridSlots(tc, 0.08f, 0.10f, 0.92f, 0.90f, 0.040f, 0f, Color.WHITE, 66)
                        .mapIndexed { i, s -> s.copy(rotDeg = if (i % 2 == 0) -2.0f else 2.0f, frameStyle = "brackets", frameColor = c("#3D3126"), tape = true) }
                }
            )
        )

        // 23. Art Collage (borderless overlapping layers + opposing white L-accents)
        val colCount = min(n, 6)
        val p0 = pal(0)
        list.add(
            DesignSpec(
                id = "art_collage_pro", name = "Art Collage", tag = "Creative",
                bgStart = c(p0.first), bgEnd = c(p0.second), accentColor = c(p0.third),
                bgPhotoMode = "blur_dark", bgAssetIdx = shift(0),
                slots = (0 until colCount).map { i ->
                    val cx = if (colCount == 1) 0.5f else if (i % 2 == 0) 0.36f + ((i * 7 + seed * 3) % 8) / 100f else 0.64f - ((i * 5 + seed * 2) % 8) / 100f
                    val cy = if (colCount == 1) 0.5f else 0.19f + (i.toFloat() / max(1, colCount - 1)) * 0.62f
                    val rot = if (colCount == 1) 0f else ((i * 9 + seed * 5) % 11 - 5).toFloat()
                    PlacedSlot(cx, cy, if (colCount <= 2) 0.72f else if (colCount <= 4) 0.56f else 0.48f, if (colCount <= 2) 0.38f else 0.25f, rot, i, shadowAlpha = 112, frameStyle = if (i % 2 == 0) "l_accent" else "none", frameColor = c("#E0FFFFFF"))
                }
            )
        )

        // 24. Contact Wall (borderless precision mosaic)
        list.add(
            DesignSpec(
                id = "seamless_wall", name = "Contact Wall", tag = "All Media",
                bgStart = c("#08080A"), bgEnd = c("#08080A"), accentColor = Color.WHITE,
                slots = buildGridSlots(n, 0.018f, 0.02f, 0.982f, 0.98f, 0.008f, 0f, c("#08080A"), 0)
            )
        )

        if (seed > 0) {
            val s = seed % list.size
            return list.subList(s, list.size) + list.subList(0, s)
        }
        return list
    }

    private fun drawCoverBitmap(canvas: Canvas, bmp: Bitmap, dst: RectF, paint: Paint) {
        val srcW = bmp.width.toFloat()
        val srcH = bmp.height.toFloat()
        val srcAspect = srcW / max(1f, srcH)
        val dstAspect = dst.width() / max(1f, dst.height())
        val srcRect = if (srcAspect > dstAspect) {
            val cropW = srcH * dstAspect
            val dx = (srcW - cropW) / 2f
            Rect(dx.toInt(), 0, (dx + cropW).toInt(), bmp.height)
        } else {
            val cropH = srcW / dstAspect
            val dy = (srcH - cropH) / 2f
            Rect(0, dy.toInt(), bmp.width, (dy + cropH).toInt())
        }
        canvas.drawBitmap(bmp, srcRect, dst, paint)
    }

    private fun drawAmbientBackdrop(canvas: Canvas, bmp: Bitmap, mode: String, outW: Int, outH: Int) {
        val full = RectF(0f, 0f, outW.toFloat(), outH.toFloat())
        val isBlur = mode.startsWith("blur") || mode == "mono_blur"
        val srcBmp = if (isBlur) {
            try {
                // Fast smooth downscale+upscale ambient blur (zero lag, crisp studio glow!)
                val tiny = Bitmap.createScaledBitmap(bmp, 18, 32, true)
                Bitmap.createScaledBitmap(tiny, 72, 128, true).also {
                    if (tiny !== bmp && !tiny.isRecycled) tiny.recycle()
                }
            } catch (_: Exception) { bmp }
        } else bmp

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (mode.startsWith("mono")) {
            val cm = android.graphics.ColorMatrix().apply { setSaturation(0f) }
            paint.colorFilter = android.graphics.ColorMatrixColorFilter(cm)
        }
        drawCoverBitmap(canvas, srcBmp, full, paint)
        if (srcBmp !== bmp && !srcBmp.isRecycled) {
            try { srcBmp.recycle() } catch (_: Exception) {}
        }

        val veil = Paint()
        when (mode) {
            "blur_dark" -> {
                veil.shader = LinearGradient(
                    0f, 0f, 0f, outH.toFloat(),
                    intArrayOf(Color.parseColor("#7806080C"), Color.parseColor("#5506080C"), Color.parseColor("#9206080C")),
                    null, Shader.TileMode.CLAMP
                )
            }
            "blur_light" -> veil.color = Color.parseColor("#A8F8FAFC")
            "blur_warm" -> veil.color = Color.parseColor("#782A180E")
            "mono_dark" -> veil.color = Color.parseColor("#88000000")
            "mono_blur" -> veil.color = Color.parseColor("#880C0D10")
            else -> veil.color = Color.TRANSPARENT
        }
        canvas.drawRect(full, veil)
    }

    /** Renders any DesignSpec cleanly onto a sharp-boxed (0px radius!) Bitmap of size (outW x outH). */
    fun renderDesignBitmap(
        spec: DesignSpec,
        bitmaps: List<Bitmap>,
        outW: Int,
        outH: Int
    ): Bitmap {
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        // 1. Studio base gradient
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f,
                if (spec.bgAngleDiag) outW.toFloat() else 0f, outH.toFloat(),
                spec.bgStart, spec.bgEnd, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), bgPaint)

        // 2. Ambient blurred or grayscale photo backdrop
        if (spec.bgPhotoMode != "none" && bitmaps.isNotEmpty()) {
            val bgBmp = bitmaps[spec.bgAssetIdx % bitmaps.size]
            if (!bgBmp.isRecycled) {
                drawAmbientBackdrop(canvas, bgBmp, spec.bgPhotoMode, outW, outH)
            }
        }

        // 3. Architectural color-block plates
        val blockPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        for (b in spec.decorBlocks) {
            blockPaint.color = b.color
            blockPaint.alpha = b.alpha
            canvas.drawRect(b.x * outW, b.y * outH, (b.x + b.w) * outW, (b.y + b.h) * outH, blockPaint)
        }

        // 4. Studio framing hairlines / cinema / crosshairs / 35mm sprockets
        val accentLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = spec.accentColor
            alpha = if (spec.lightCanvas) 70 else 86
            style = Paint.Style.STROKE
            strokeWidth = max(1f, outW * 0.0022f)
        }
        when (spec.styleKind) {
            "frame", "double_frame" -> {
                val m = outW * 0.038f
                canvas.drawRect(m, m * 1.15f, outW - m, outH - m * 1.15f, accentLine)
                if (spec.styleKind == "double_frame") {
                    val m2 = outW * 0.052f
                    accentLine.alpha = if (spec.lightCanvas) 42 else 52
                    canvas.drawRect(m2, m2 * 1.15f, outW - m2, outH - m2 * 1.15f, accentLine)
                }
            }
            "cinema" -> {
                val bar = outH * 0.075f
                val bp = Paint().apply { color = Color.parseColor("#040507") }
                canvas.drawRect(0f, 0f, outW.toFloat(), bar, bp)
                canvas.drawRect(0f, outH - bar, outW.toFloat(), outH.toFloat(), bp)
                bp.color = Color.parseColor("#38FFFFFF")
                canvas.drawRect(outW * 0.05f, bar - 1f, outW * 0.95f, bar, bp)
                canvas.drawRect(outW * 0.05f, outH - bar, outW * 0.95f, outH - bar + 1f, bp)
            }
            "crosshair" -> {
                val cp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#59FFFFFF")
                    strokeWidth = max(1f, outW * 0.0022f)
                }
                val len = outW * 0.04f
                val ox = outW * 0.045f
                val oy = outH * 0.042f
                listOf(
                    floatArrayOf(ox, oy, 1f, 1f),
                    floatArrayOf(outW - ox, oy, -1f, 1f),
                    floatArrayOf(ox, outH - oy, 1f, -1f),
                    floatArrayOf(outW - ox, outH - oy, -1f, -1f)
                ).forEach { arr ->
                    canvas.drawLine(arr[0], arr[1], arr[0] + arr[2] * len, arr[1], cp)
                    canvas.drawLine(arr[0], arr[1], arr[0], arr[1] + arr[3] * len, cp)
                }
            }
            "film" -> {
                val holePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#252830") }
                val hw = outW * 0.046f
                val hh = outH * 0.021f
                val step = outH * 0.052f
                var y = outH * 0.028f
                while (y + hh < outH * 0.972f) {
                    canvas.drawRect(outW * 0.032f, y, outW * 0.032f + hw, y + hh, holePaint)
                    canvas.drawRect(outW - outW * 0.032f - hw, y, outW - outW * 0.032f, y + hh, holePaint)
                    y += step
                }
                accentLine.color = Color.parseColor("#20FFFFFF")
                canvas.drawRect(outW * 0.115f, outH * 0.03f, outW * 0.885f, outH * 0.97f, accentLine)
            }
        }

        // 5. Render every media slot inside a RAZOR-SHARP 0px box
        val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val tapePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#C7F1E9D8")
            style = Paint.Style.FILL
        }

        spec.slots.forEachIndexed { slotIdx, slot ->
            if (bitmaps.isEmpty()) return@forEachIndexed
            val bmp = bitmaps[slot.assetIdx % bitmaps.size]
            if (bmp.isRecycled) return@forEachIndexed

            val lw = slot.wFrac * outW
            val lh = slot.hFrac * outH
            val bp = slot.borderPxFrac * outW
            val botPad = slot.bottomPadFrac * outH

            canvas.save()
            canvas.translate(slot.cx * outW, slot.cy * outH)
            if (slot.rotDeg != 0f) canvas.rotate(slot.rotDeg)

            val cardRect = RectF(-lw / 2f - bp, -lh / 2f - bp, lw / 2f + bp, lh / 2f + bp + botPad)
            val imgRect = RectF(-lw / 2f, -lh / 2f, lw / 2f, lh / 2f)

            // Offset solid/gold architectural backing plate
            if (slot.offsetPlateColor != 0) {
                borderPaint.color = slot.offsetPlateColor
                val ox = slot.offsetPlateDx * outW
                val oy = slot.offsetPlateDy * outH
                canvas.drawRect(cardRect.left + ox, cardRect.top + oy, cardRect.right + ox, cardRect.bottom + oy, borderPaint)
            }

            // Designer perforated postage-stamp backing (true transparent notches via EVEN_ODD!)
            if (slot.frameStyle == "stamp") {
                val sp = max(7f, outW * 0.022f)
                val step = max(9f, outW * 0.028f)
                val r = max(2.4f, step * 0.27f)
                val sx = -lw / 2f - sp
                val sy = -lh / 2f - sp
                val sw = lw + sp * 2f
                val sh = lh + sp * 2f
                val stampPath = Path().apply {
                    fillType = Path.FillType.EVEN_ODD
                    addRect(sx, sy, sx + sw, sy + sh, Path.Direction.CW)
                    val xCount = max(2, ((sw - step * 0.6f) / step).toInt())
                    val xStep = sw / xCount
                    for (i in 1 until xCount) {
                        val cx = sx + i * xStep
                        addCircle(cx, sy, r, Path.Direction.CW)
                        addCircle(cx, sy + sh, r, Path.Direction.CW)
                    }
                    val yCount = max(2, ((sh - step * 0.6f) / step).toInt())
                    val yStep = sh / yCount
                    for (j in 1 until yCount) {
                        val cy = sy + j * yStep
                        addCircle(sx, cy, r, Path.Direction.CW)
                        addCircle(sx + sw, cy, r, Path.Direction.CW)
                    }
                }
                if (slot.shadowAlpha > 0) {
                    val o2 = max(4f, outW * 0.014f)
                    shadowPaint.color = Color.argb((slot.shadowAlpha * 0.4f).toInt(), 0, 0, 0)
                    canvas.save()
                    canvas.translate(0f, o2)
                    canvas.drawPath(stampPath, shadowPaint)
                    canvas.restore()
                }
                borderPaint.color = slot.frameColor
                canvas.drawPath(stampPath, borderPaint)
                val innerHair = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#3D282018")
                    style = Paint.Style.STROKE
                    strokeWidth = max(1f, outW * 0.0022f)
                }
                canvas.drawRect(-lw / 2f - sp * 0.34f, -lh / 2f - sp * 0.34f, lw / 2f + sp * 0.34f, lh / 2f + sp * 0.34f, innerHair)
            } else if (slot.shadowAlpha > 0) {
                // Soft 2-pass studio elevation shadow
                val o1 = max(2f, outW * 0.006f)
                val o2 = max(4f, outW * 0.015f)
                shadowPaint.color = Color.argb((slot.shadowAlpha * 0.35f).toInt(), 0, 0, 0)
                canvas.drawRect(cardRect.left - o1 * 0.3f, cardRect.top + o2, cardRect.right + o1 * 0.3f, cardRect.bottom + o2, shadowPaint)
                shadowPaint.color = Color.argb((slot.shadowAlpha * 0.55f).toInt(), 0, 0, 0)
                canvas.drawRect(cardRect.left + o1 * 0.35f, cardRect.top + o1, cardRect.right + o1 * 0.35f, cardRect.bottom + o1, shadowPaint)
            }

            // Sharp outer matte/border/polaroid card (only when explicitly requested)
            if (bp > 0f || botPad > 0f) {
                borderPaint.color = slot.borderColor
                canvas.drawRect(cardRect, borderPaint)
                if (spec.styleKind == "neon") {
                    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = slot.borderColor
                        alpha = 125
                        style = Paint.Style.STROKE
                        strokeWidth = max(2f, bp * 2.0f)
                    }
                    canvas.drawRect(cardRect, glowPaint)
                }
            }

            // Outer architectural keyline
            if (slot.outerKeylineColor != 0) {
                val gap = max(4f, outW * 0.012f)
                val kp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = slot.outerKeylineColor
                    style = Paint.Style.STROKE
                    strokeWidth = max(1f, outW * 0.002f)
                }
                canvas.drawRect(cardRect.left - gap, cardRect.top - gap, cardRect.right + gap, cardRect.bottom + gap, kp)
            }

            // Sharp 0px clipped centerCrop media
            canvas.save()
            canvas.clipRect(imgRect)
            drawCoverBitmap(canvas, bmp, imgRect, imgPaint)
            canvas.restore()

            // Designer ornamental frame accents (floating cleanly around borderless photo/video!)
            if (slot.frameStyle != "none" && slot.frameStyle != "stamp") {
                val minSide = min(lw, lh)
                val strokeW = max(1.4f, outW * 0.0038f)
                val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = slot.frameColor
                    style = Paint.Style.STROKE
                    strokeCap = Paint.Cap.SQUARE
                    strokeWidth = strokeW
                }
                val ff = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = slot.frameColor
                    style = Paint.Style.FILL
                }
                when (slot.frameStyle) {
                    "brackets" -> {
                        val g = max(4f, outW * 0.014f)
                        val len = max(10f, min(minSide * 0.22f, outW * 0.075f))
                        val x1 = -lw / 2f - g
                        val y1 = -lh / 2f - g
                        val x2 = lw / 2f + g
                        val y2 = lh / 2f + g
                        fp.strokeWidth = strokeW * 1.25f
                        canvas.drawLine(x1, y1 + len, x1, y1, fp); canvas.drawLine(x1, y1, x1 + len, y1, fp)
                        canvas.drawLine(x2 - len, y1, x2, y1, fp); canvas.drawLine(x2, y1, x2, y1 + len, fp)
                        canvas.drawLine(x1, y2 - len, x1, y2, fp); canvas.drawLine(x1, y2, x1 + len, y2, fp)
                        canvas.drawLine(x2 - len, y2, x2, y2, fp); canvas.drawLine(x2, y2, x2, y2 - len, fp)
                    }
                    "l_accent" -> {
                        val g = max(3f, outW * 0.011f)
                        val len = max(18f, min(minSide * 0.36f, outW * 0.13f))
                        val x1 = -lw / 2f - g
                        val y1 = -lh / 2f - g
                        val x2 = lw / 2f + g
                        val y2 = lh / 2f + g
                        fp.strokeWidth = max(2.6f, outW * 0.0085f)
                        canvas.drawLine(x1, y1 + len, x1, y1, fp); canvas.drawLine(x1, y1, x1 + len, y1, fp)
                        canvas.drawLine(x2 - len, y2, x2, y2, fp); canvas.drawLine(x2, y2, x2, y2 - len, fp)
                        val d = max(2.5f, outW * 0.007f)
                        canvas.drawRect(x2 - d * 0.5f, y1 - d * 0.5f, x2 + d * 0.5f, y1 + d * 0.5f, ff)
                        canvas.drawRect(x1 - d * 0.5f, y2 - d * 0.5f, x1 + d * 0.5f, y2 + d * 0.5f, ff)
                    }
                    "deco_corners" -> {
                        val g1 = max(3f, outW * 0.012f)
                        val g2 = g1 + max(4f, outW * 0.014f)
                        val l1 = max(14f, min(minSide * 0.28f, outW * 0.10f))
                        val l2 = l1 * 0.62f
                        val ds = max(2f, outW * 0.0055f)
                        val baseAlpha = Color.alpha(slot.frameColor)
                        listOf(Pair(-1f, -1f), Pair(1f, -1f), Pair(-1f, 1f), Pair(1f, 1f)).forEach { (sx, sy) ->
                            fp.alpha = baseAlpha
                            fp.strokeWidth = strokeW * 0.9f
                            val ix = (lw / 2f + g1) * sx
                            val iy = (lh / 2f + g1) * sy
                            canvas.drawLine(ix, iy - sy * l1, ix, iy, fp)
                            canvas.drawLine(ix, iy, ix - sx * l1, iy, fp)
                            val ox = (lw / 2f + g2) * sx
                            val oy = (lh / 2f + g2) * sy
                            fp.alpha = (baseAlpha * 0.7f).toInt()
                            canvas.drawLine(ox, oy - sy * l2, ox, oy, fp)
                            canvas.drawLine(ox, oy, ox - sx * l2, oy, fp)
                            canvas.drawRect(ox - ds / 2f, oy - ds / 2f, ox + ds / 2f, oy + ds / 2f, ff)
                        }
                    }
                    "double_hair" -> {
                        val g1 = max(4f, outW * 0.013f)
                        val g2 = g1 + max(3.5f, outW * 0.011f)
                        val baseAlpha = Color.alpha(slot.frameColor)
                        fp.strokeWidth = max(1f, outW * 0.0028f)
                        fp.alpha = baseAlpha
                        canvas.drawRect(-lw / 2f - g1, -lh / 2f - g1, lw / 2f + g1, lh / 2f + g1, fp)
                        fp.strokeWidth = max(0.8f, outW * 0.002f)
                        fp.alpha = (baseAlpha * 0.55f).toInt()
                        canvas.drawRect(-lw / 2f - g2, -lh / 2f - g2, lw / 2f + g2, lh / 2f + g2, fp)
                    }
                    "ticks" -> {
                        val g = max(4f, outW * 0.012f)
                        val tick = max(7f, min(minSide * 0.14f, outW * 0.042f))
                        fp.strokeWidth = max(1.2f, outW * 0.003f)
                        val x1 = -lw / 2f; val y1 = -lh / 2f; val x2 = lw / 2f; val y2 = lh / 2f
                        canvas.drawLine(x1 - g - tick, y1, x1 - g, y1, fp)
                        canvas.drawLine(x1, y1 - g - tick, x1, y1 - g, fp)
                        canvas.drawLine(x2 + g, y1, x2 + g + tick, y1, fp)
                        canvas.drawLine(x2, y1 - g - tick, x2, y1 - g, fp)
                        canvas.drawLine(x1 - g - tick, y2, x1 - g, y2, fp)
                        canvas.drawLine(x1, y2 + g, x1, y2 + g + tick, fp)
                        canvas.drawLine(x2 + g, y2, x2 + g + tick, y2, fp)
                        canvas.drawLine(x2, y2 + g, x2, y2 + g + tick, fp)
                        canvas.drawLine(0f, y1 - g - tick * 0.55f, 0f, y1 - g, fp)
                        canvas.drawLine(0f, y2 + g, 0f, y2 + g + tick * 0.55f, fp)
                    }
                }
            }

            if (slot.tape) {
                val tw = lw * 0.34f
                val th = max(6f, outH * 0.021f)
                canvas.save()
                canvas.translate(0f, -lh / 2f - bp)
                canvas.rotate(if (slot.rotDeg >= 0f) -3.5f else 3.5f)
                canvas.drawRect(-tw / 2f, -th / 2f, tw / 2f, th / 2f, tapePaint)
                canvas.restore()
            }

            canvas.restore()

            // Hero scrim sits cleanly behind floating inset cards
            if (spec.styleKind == "hero" && slotIdx == 0 && spec.slots.size > 1) {
                val scrim = Paint().apply {
                    shader = LinearGradient(0f, outH * 0.56f, 0f, outH.toFloat(), Color.TRANSPARENT, Color.parseColor("#B0000000"), Shader.TileMode.CLAMP)
                }
                canvas.drawRect(0f, outH * 0.56f, outW.toFloat(), outH.toFloat(), scrim)
            }
        }

        return out
    }

    /**
     * Opens the clean full-screen Auto Design Studio overlay inside `hostRoot`.
     */
    fun show(
        activity: Activity,
        hostRoot: FrameLayout,
        assets: List<AutoAsset>,
        decodeBitmap: (Uri, Int) -> Bitmap?,
        saveToGallery: (Bitmap) -> String,
        onApplyToEditor: (DesignSpec, List<AutoAsset>) -> Unit,
        onDownloadVideo: ((DesignSpec, List<AutoAsset>) -> Unit)? = null,
        onClose: () -> Unit = {}
    ): (() -> Boolean)? {
        if (assets.isEmpty()) {
            Toast.makeText(activity, "Pehle neeche se photo ya video add karo!", Toast.LENGTH_SHORT).show()
            return null
        }

        val handler = Handler(Looper.getMainLooper())
        val executor = Executors.newFixedThreadPool(2)
        val thumbBitmaps = mutableMapOf<String, Bitmap>()
        val selectedIds = linkedSetOf<String>()
        var activePreviewModal: View? = null
        // Auto-select up to first 6 images so user sees stunning designs INSTANTLY!
        assets.take(min(6, assets.size)).forEach { selectedIds.add(it.id) }

        var seed = 0
        var renderGeneration = 0
        var closed = false

        val overlay = FrameLayout(activity).apply {
            setBackgroundColor(Color.parseColor("#08090D"))
            isClickable = true
            isFocusable = true
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val mainCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        fun closeStudio() {
            if (closed) return
            closed = true
            try { executor.shutdownNow() } catch (_: Exception) {}
            try { hostRoot.removeView(overlay) } catch (_: Exception) {}
            thumbBitmaps.values.forEach { if (!it.isRecycled) try { it.recycle() } catch (_: Exception) {} }
            thumbBitmaps.clear()
            onClose()
        }

        // Top header bar
        val topBar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(activity, 12), dp(activity, 14), dp(activity, 12), dp(activity, 10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val closeBtn = TextView(activity).apply {
            text = "✕"
            textSize = 16f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#1EFFFFFF"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(activity, 36), dp(activity, 36))
            setOnClickListener { closeStudio() }
        }

        val titleCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(activity, 12), 0, dp(activity, 8), 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val titleTv = TextView(activity).apply {
            text = "Auto Story Designs"
            textSize = 16.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        }
        val subTv = TextView(activity).apply {
            text = "${selectedIds.size} of ${assets.size} selected · Tap any design"
            textSize = 11.5f
            setTextColor(Color.parseColor("#94A3B8"))
        }
        titleCol.addView(titleTv)
        titleCol.addView(subTv)

        val shuffleBtn = TextView(activity).apply {
            text = "↻ Remix"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#0A0C10"))
            gravity = Gravity.CENTER
            setPadding(dp(activity, 14), dp(activity, 8), dp(activity, 14), dp(activity, 8))
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.parseColor("#F97316"), Color.parseColor("#EC4899"))
            ).apply { cornerRadius = dp(activity, 999).toFloat() }
        }

        topBar.addView(closeBtn)
        topBar.addView(titleCol)
        topBar.addView(shuffleBtn)
        mainCol.addView(topBar)

        // Scrollable 2-column Design Gallery
        val galleryScroll = ScrollView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
            setPadding(dp(activity, 10), dp(activity, 2), dp(activity, 10), dp(activity, 8))
        }
        val gridRows = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        galleryScroll.addView(gridRows)
        mainCol.addView(galleryScroll)

        // Bottom clean selectable photo strip (supports 20+ photos!)
        val bottomPanel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#11131A"))
            setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val stripHdr = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(activity, 8))
        }
        val stripTitle = TextView(activity).apply {
            text = "SELECT PHOTOS (${assets.size})"
            textSize = 11f
            letterSpacing = 0.08f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#CBD5E1"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        fun makeMiniPill(label: String, onClick: () -> Unit): TextView = TextView(activity).apply {
            text = label
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(dp(activity, 10), dp(activity, 5), dp(activity, 10), dp(activity, 5))
            background = GradientDrawable().apply {
                cornerRadius = dp(activity, 999).toFloat()
                setColor(Color.parseColor("#22FFFFFF"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(activity, 5) }
            setOnClickListener { onClick() }
        }

        val stripScroll = HorizontalScrollView(activity).apply {
            isHorizontalScrollBarEnabled = false
        }
        val stripRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        stripScroll.addView(stripRow)

        lateinit var rebuildGallery: () -> Unit
        lateinit var rebuildStrip: () -> Unit

        fun openDesignPreview(spec: DesignSpec, chosenAssets: List<AutoAsset>) {
            val modal = FrameLayout(activity).apply {
                setBackgroundColor(Color.parseColor("#EE050609"))
                isClickable = true
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            val mCol = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(activity, 16), dp(activity, 18), dp(activity, 16), dp(activity, 20))
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            val mTop = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            val backBtn = TextView(activity).apply {
                text = "‹ Back"
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                setPadding(dp(activity, 12), dp(activity, 7), dp(activity, 12), dp(activity, 7))
                background = GradientDrawable().apply {
                    cornerRadius = dp(activity, 999).toFloat()
                    setColor(Color.parseColor("#24FFFFFF"))
                }
                setOnClickListener {
                    overlay.removeView(modal)
                    if (activePreviewModal === modal) activePreviewModal = null
                }
            }
            val mTitle = TextView(activity).apply {
                text = "${spec.name} · ${spec.tag}"
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            mTop.addView(backBtn)
            mTop.addView(mTitle)
            mTop.addView(View(activity).apply { layoutParams = LinearLayout.LayoutParams(dp(activity, 56), 1) })
            mCol.addView(mTop)

            val previewImg = ImageView(activity).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
                ).apply {
                    topMargin = dp(activity, 12)
                    bottomMargin = dp(activity, 14)
                }
            }
            mCol.addView(previewImg)

            // Instant preview from cached thumbs first
            val quickBmps = chosenAssets.mapNotNull { thumbBitmaps[it.id] }
            if (quickBmps.isNotEmpty()) {
                previewImg.setImageBitmap(renderDesignBitmap(spec, quickBmps, 540, 960))
            }

            val btnRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }

            val editBtn = TextView(activity).apply {
                text = "✎ Edit in Studio"
                textSize = 13.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                setPadding(dp(activity, 14), dp(activity, 14), dp(activity, 14), dp(activity, 14))
                background = GradientDrawable().apply {
                    cornerRadius = dp(activity, 999).toFloat()
                    setColor(Color.parseColor("#24FFFFFF"))
                    setStroke(dp(activity, 1), Color.parseColor("#44FFFFFF"))
                }
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(activity, 8)
                }
                setOnClickListener {
                    closeStudio()
                    onApplyToEditor(spec, chosenAssets)
                }
            }

            val hasVideoSelection = chosenAssets.any { it.isVideo }
            var saving = false
            val dlBtn = TextView(activity).apply {
                text = if (hasVideoSelection) "⬇ Export Video" else "⬇ Download HD"
                textSize = 13.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                setPadding(dp(activity, 14), dp(activity, 14), dp(activity, 14), dp(activity, 14))
                background = GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(Color.parseColor("#F97316"), Color.parseColor("#EC4899"))
                ).apply { cornerRadius = dp(activity, 999).toFloat() }
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            dlBtn.setOnClickListener {
                if (saving) return@setOnClickListener
                if (hasVideoSelection && onDownloadVideo != null) {
                    closeStudio()
                    onDownloadVideo(spec, chosenAssets)
                    return@setOnClickListener
                }
                saving = true
                dlBtn.text = "Saving HD…"
                Thread {
                    val hiBmps = mutableListOf<Bitmap>()
                    try {
                        for (a in chosenAssets) {
                            decodeBitmap(a.uri, 1280)?.let { hiBmps.add(it) }
                        }
                        if (hiBmps.isEmpty()) throw IllegalStateException("No media loaded")
                        val full = renderDesignBitmap(spec, hiBmps, 1080, 1920)
                        val fileName = saveToGallery(full)
                        full.recycle()
                        handler.post {
                            saving = false
                            dlBtn.text = "✓ Saved!"
                            Toast.makeText(activity, "HD Story saved: $fileName", Toast.LENGTH_LONG).show()
                        }
                    } catch (e: Exception) {
                        handler.post {
                            saving = false
                            dlBtn.text = if (hasVideoSelection) "⬇ Export Video" else "⬇ Download HD"
                            Toast.makeText(activity, "Save failed: ${e.message}", Toast.LENGTH_SHORT).show()
                        }
                    } finally {
                        hiBmps.forEach { if (!it.isRecycled) try { it.recycle() } catch (_: Exception) {} }
                    }
                }.start()
            }

            btnRow.addView(editBtn)
            btnRow.addView(dlBtn)
            mCol.addView(btnRow)
            modal.addView(mCol)
            activePreviewModal = modal
            overlay.addView(modal)
        }

        rebuildStrip = {
            stripRow.removeAllViews()
            val selectedList = selectedIds.toList()
            subTv.text = "${selectedIds.size} of ${assets.size} selected · Tap any design"
            val tileSize = dp(activity, 58)
            assets.forEach { a ->
                val orderIdx = selectedList.indexOf(a.id)
                val isSel = orderIdx >= 0
                val box = FrameLayout(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(tileSize, tileSize).apply {
                        marginEnd = dp(activity, 7)
                    }
                    setBackgroundColor(Color.parseColor("#1F2330"))
                    foreground = if (isSel) {
                        GradientDrawable().apply {
                            setStroke(dp(activity, 3), Color.parseColor("#F97316"))
                            cornerRadius = 0f // Sharp box!
                        }
                    } else null
                }
                val img = ImageView(activity).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                    thumbBitmaps[a.id]?.let { setImageBitmap(it) }
                    alpha = if (isSel) 1f else 0.52f
                }
                box.addView(img)
                if (a.isVideo) {
                    val vidBadge = TextView(activity).apply {
                        val sec = (a.durationMs / 1000L).coerceAtLeast(0L)
                        text = if (sec > 0L) "▶ ${sec / 60}:${"%02d".format(sec % 60)}" else "▶ VID"
                        textSize = 8f
                        typeface = Typeface.DEFAULT_BOLD
                        setTextColor(Color.parseColor("#FDBA74"))
                        setPadding(dp(activity, 3), dp(activity, 1), dp(activity, 3), dp(activity, 1))
                        setBackgroundColor(Color.parseColor("#CC000000"))
                        layoutParams = FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.WRAP_CONTENT,
                            FrameLayout.LayoutParams.WRAP_CONTENT,
                            Gravity.BOTTOM or Gravity.START
                        ).apply {
                            bottomMargin = dp(activity, 2)
                            marginStart = dp(activity, 2)
                        }
                    }
                    box.addView(vidBadge)
                }
                if (isSel) {
                    val badge = TextView(activity).apply {
                        text = "${orderIdx + 1}"
                        textSize = 10f
                        typeface = Typeface.DEFAULT_BOLD
                        setTextColor(Color.WHITE)
                        gravity = Gravity.CENTER
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(Color.parseColor("#F97316"))
                        }
                        layoutParams = FrameLayout.LayoutParams(dp(activity, 19), dp(activity, 19), Gravity.TOP or Gravity.END).apply {
                            topMargin = dp(activity, 3)
                            marginEnd = dp(activity, 3)
                        }
                    }
                    box.addView(badge)
                }
                box.setOnClickListener {
                    if (selectedIds.contains(a.id)) {
                        if (selectedIds.size > 1) selectedIds.remove(a.id)
                        else Toast.makeText(activity, "At least 1 item needed", Toast.LENGTH_SHORT).show()
                    } else {
                        selectedIds.add(a.id)
                    }
                    rebuildStrip()
                    rebuildGallery()
                }
                stripRow.addView(box)
            }
        }

        rebuildGallery = gallery@{
            renderGeneration += 1
            val myGen = renderGeneration
            gridRows.removeAllViews()
            val chosen = selectedIds.mapNotNull { id -> assets.find { it.id == id } }
            if (chosen.isEmpty()) return@gallery

            val designs = generateDesigns(chosen.size, seed)
            val cardW = ((activity.resources.displayMetrics.widthPixels - dp(activity, 34)) / 2).coerceAtLeast(dp(activity, 120))
            val cardH = (cardW * 16f / 9f).toInt()

            var rowLayout: LinearLayout? = null
            designs.forEachIndexed { idx, spec ->
                if (idx % 2 == 0) {
                    rowLayout = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = dp(activity, 12) }
                    }
                    gridRows.addView(rowLayout)
                }

                val card = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx % 2 == 0) marginEnd = dp(activity, 7) else marginStart = dp(activity, 7)
                    }
                }

                val frame = FrameLayout(activity).apply {
                    setBackgroundColor(spec.bgStart)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        cardH
                    )
                }
                val iv = ImageView(activity).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                }
                val spinner = ProgressBar(activity).apply {
                    layoutParams = FrameLayout.LayoutParams(dp(activity, 26), dp(activity, 26), Gravity.CENTER)
                }
                val tagPill = TextView(activity).apply {
                    text = spec.tag
                    textSize = 9.5f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.WHITE)
                    setPadding(dp(activity, 7), dp(activity, 3), dp(activity, 7), dp(activity, 3))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(activity, 999).toFloat()
                        setColor(Color.parseColor("#B3000000"))
                    }
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        Gravity.TOP or Gravity.START
                    ).apply {
                        topMargin = dp(activity, 7)
                        marginStart = dp(activity, 7)
                    }
                }
                frame.addView(iv)
                frame.addView(spinner)
                frame.addView(tagPill)
                if (chosen.any { it.isVideo }) {
                    val vTag = TextView(activity).apply {
                        text = "▶ Video"
                        textSize = 9f
                        typeface = Typeface.DEFAULT_BOLD
                        setTextColor(Color.WHITE)
                        setPadding(dp(activity, 7), dp(activity, 3), dp(activity, 7), dp(activity, 3))
                        background = GradientDrawable().apply {
                            cornerRadius = dp(activity, 999).toFloat()
                            setColor(Color.parseColor("#E6F97316"))
                        }
                        layoutParams = FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.WRAP_CONTENT,
                            FrameLayout.LayoutParams.WRAP_CONTENT,
                            Gravity.TOP or Gravity.END
                        ).apply {
                            topMargin = dp(activity, 7)
                            marginEnd = dp(activity, 7)
                        }
                    }
                    frame.addView(vTag)
                }

                val meta = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(activity, 2), dp(activity, 6), dp(activity, 2), 0)
                }
                val nameTv = TextView(activity).apply {
                    text = spec.name
                    textSize = 12f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.WHITE)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                val useHint = TextView(activity).apply {
                    text = "Open ›"
                    textSize = 10.5f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.parseColor("#FB923C"))
                }
                meta.addView(nameTv)
                meta.addView(useHint)

                card.addView(frame)
                card.addView(meta)
                card.setOnClickListener { openDesignPreview(spec, chosen) }
                rowLayout?.addView(card)

                // Async fast thumbnail render (270x480)
                executor.execute {
                    if (closed || myGen != renderGeneration) return@execute
                    val bmps = chosen.mapNotNull { a ->
                        synchronized(thumbBitmaps) { thumbBitmaps[a.id] }
                            ?: decodeBitmap(a.uri, 420)?.also { b ->
                                synchronized(thumbBitmaps) { thumbBitmaps[a.id] = b }
                            }
                    }
                    if (closed || myGen != renderGeneration || bmps.isEmpty()) return@execute
                    val rendered = renderDesignBitmap(spec, bmps, 270, 480)
                    handler.post {
                        if (closed || myGen != renderGeneration) {
                            if (!rendered.isRecycled) rendered.recycle()
                            return@post
                        }
                        spinner.visibility = View.GONE
                        iv.setImageBitmap(rendered)
                    }
                }
            }
        }

        shuffleBtn.setOnClickListener {
            seed += 1
            rebuildGallery()
        }

        stripHdr.addView(stripTitle)
        stripHdr.addView(makeMiniPill("All") {
            assets.forEach { selectedIds.add(it.id) }
            rebuildStrip(); rebuildGallery()
        })
        stripHdr.addView(makeMiniPill("Top 4") {
            selectedIds.clear()
            assets.take(min(4, assets.size)).forEach { selectedIds.add(it.id) }
            rebuildStrip(); rebuildGallery()
        })
        stripHdr.addView(makeMiniPill("1st") {
            selectedIds.clear()
            assets.firstOrNull()?.let { selectedIds.add(it.id) }
            rebuildStrip(); rebuildGallery()
        })
        bottomPanel.addView(stripHdr)
        bottomPanel.addView(stripScroll)
        mainCol.addView(bottomPanel)
        overlay.addView(mainCol)
        hostRoot.addView(overlay)

        // Preload small strip thumbnails async for instant crisp bottom bar
        executor.execute {
            for (a in assets) {
                if (closed) break
                val existing = synchronized(thumbBitmaps) { thumbBitmaps[a.id] }
                if (existing == null) {
                    val bmp = decodeBitmap(a.uri, 360)
                    if (bmp != null && !closed) {
                        synchronized(thumbBitmaps) { thumbBitmaps[a.id] = bmp }
                    }
                }
            }
            if (!closed) handler.post { rebuildStrip() }
        }

        rebuildStrip()
        rebuildGallery()
        return {
            when {
                closed -> false
                activePreviewModal != null -> {
                    val m = activePreviewModal
                    activePreviewModal = null
                    try { overlay.removeView(m) } catch (_: Exception) {}
                    true
                }
                else -> {
                    closeStudio()
                    true
                }
            }
        }
    }
}
