package com.minimalpulse.music.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import java.net.URL

/**
 * Pure Canvas renderer for Pixel Player's flagship 2x2 iOS-Blur Banner Fade widget.
 * Builds the blurred card once per track change (zero redraw overhead on progress ticks).
 */
object PixelWidgetArt {

    val DEFAULT_ACCENT_DARK: Int = Color.parseColor("#FFFF8C5A")
    val DEFAULT_ACCENT_LIGHT: Int = Color.parseColor("#FFD85A26")
    val DEFAULT_SHELL_DARK: Int = Color.parseColor("#FF141416")
    val DEFAULT_SHELL_LIGHT: Int = Color.parseColor("#FFF6F5F3")

    private val WAVE_HEIGHTS = floatArrayOf(
        0.24f, 0.38f, 0.60f, 0.42f, 0.80f, 0.96f, 0.54f, 0.68f, 0.36f, 0.46f,
        0.88f, 0.98f, 0.72f, 0.50f, 0.32f, 0.64f, 0.82f, 0.40f, 0.28f, 0.56f,
        0.36f, 0.24f
    )

    data class BannerBundle(
        val accentDark: Int,
        val accentLight: Int,
        val cardDark: Bitmap,
        val cardLight: Bitmap
    )

    fun decodeRawBitmap(context: Context, urlStr: String): Bitmap? {
        return runCatching {
            val stream = if (urlStr.startsWith("content://") || urlStr.startsWith("file://")) {
                context.contentResolver.openInputStream(Uri.parse(urlStr))
            } else {
                URL(urlStr).openStream()
            } ?: return null
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            stream.use { BitmapFactory.decodeStream(it, null, opts) }
        }.getOrNull()
    }

    fun extractAccents(raw: Bitmap): Pair<Int, Int> {
        val tiny = runCatching { Bitmap.createScaledBitmap(raw, 20, 20, true) }.getOrNull()
            ?: return Pair(DEFAULT_ACCENT_DARK, DEFAULT_ACCENT_LIGHT)
        val bins = DoubleArray(36)
        val sinSum = DoubleArray(36)
        val cosSum = DoubleArray(36)
        val hsv = FloatArray(3)
        var total = 0.0
        for (x in 0 until tiny.width) {
            for (y in 0 until tiny.height) {
                Color.colorToHSV(tiny.getPixel(x, y), hsv)
                val s = hsv[1]
                val v = hsv[2]
                if (s < 0.20f || v < 0.14f || v > 0.96f) continue
                val w = (s * s * (0.4f + v)).toDouble()
                val bin = (hsv[0] / 10f).toInt().coerceIn(0, 35)
                val rad = Math.toRadians(hsv[0].toDouble())
                bins[bin] += w
                sinSum[bin] += kotlin.math.sin(rad) * w
                cosSum[bin] += kotlin.math.cos(rad) * w
                total += w
            }
        }
        if (tiny != raw) tiny.recycle()
        if (total <= 0.05) {
            return Pair(DEFAULT_ACCENT_DARK, DEFAULT_ACCENT_LIGHT)
        }
        var best = 0
        var bestScore = -1.0
        for (i in 0 until 36) {
            val sc = bins[(i + 35) % 36] * 0.45 + bins[i] + bins[(i + 1) % 36] * 0.45
            if (sc > bestScore) { bestScore = sc; best = i }
        }
        val group = listOf((best + 35) % 36, best, (best + 1) % 36)
        val sA = group.sumOf { sinSum[it] }
        val cA = group.sumOf { cosSum[it] }
        var hue = Math.toDegrees(kotlin.math.atan2(sA, cA)).toFloat()
        if (hue < 0f) hue += 360f
        val accentDark = Color.HSVToColor(floatArrayOf(hue, 0.56f, 0.98f))
        val accentLight = Color.HSVToColor(floatArrayOf(hue, 0.68f, 0.72f))
        return Pair(accentDark, accentLight)
    }

    fun buildBannerBundle(raw: Bitmap): BannerBundle {
        val (accentDark, accentLight) = extractAccents(raw)
        val cardDark = renderIosBlurBannerCard(raw, isNight = true)
        val cardLight = renderIosBlurBannerCard(raw, isNight = false)
        return BannerBundle(
            accentDark = accentDark,
            accentLight = accentLight,
            cardDark = cardDark,
            cardLight = cardLight
        )
    }

    fun defaultCard(isNight: Boolean): Bitmap {
        val size = 320
        val radius = 52f
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val rect = RectF(0f, 0f, size.toFloat(), size.toFloat())
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isNight) DEFAULT_SHELL_DARK else DEFAULT_SHELL_LIGHT
        }
        canvas.drawRoundRect(rect, radius, radius, fill)
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            color = if (isNight) Color.argb(120, 42, 42, 48) else Color.argb(130, 224, 221, 215)
        }
        canvas.drawRoundRect(RectF(3f, 3f, size - 3f, size - 3f), radius, radius, border)
        return out
    }

    private fun renderIosBlurBannerCard(raw: Bitmap, isNight: Boolean): Bitmap {
        val size = 320
        val radius = 52f
        val sharpFull = centerCrop(raw, size, size)

        // Creamy two-pass iOS Gaussian-style blur for the whole lower background
        val mid = Bitmap.createScaledBitmap(sharpFull, 34, 34, true)
        val tiny = Bitmap.createScaledBitmap(mid, 14, 14, true)
        mid.recycle()
        val blurredFull = Bitmap.createScaledBitmap(tiny, size, size, true)
        tiny.recycle()

        // Create masked top sharp banner fading smoothly into transparent at y = 44%
        val topBanner = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val topCanvas = Canvas(topBanner)
        val bannerRect = Rect(0, 0, size, (size * 0.56f).toInt())
        topCanvas.drawBitmap(sharpFull, bannerRect, bannerRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        val fadeMask = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, size * 0.24f, 0f, size * 0.54f,
                intArrayOf(Color.WHITE, Color.argb(180, 255, 255, 255), Color.TRANSPARENT),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        topCanvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), fadeMask)
        sharpFull.recycle()

        // Compose final rounded card
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val rect = RectF(0f, 0f, size.toFloat(), size.toFloat())
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawRoundRect(rect, radius, radius, maskPaint)
        maskPaint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)

        // 1. Blurred artwork fills entire card
        canvas.drawBitmap(blurredFull, 0f, 0f, maskPaint)
        blurredFull.recycle()

        // 2. Frosted Day/Night iOS glass gradient scrim over blurred area
        val baseRgb = if (isNight) Color.rgb(18, 18, 22) else Color.rgb(246, 245, 243)
        val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, size.toFloat(),
                intArrayOf(
                    Color.argb(if (isNight) 26 else 18, Color.red(baseRgb), Color.green(baseRgb), Color.blue(baseRgb)),
                    Color.argb(if (isNight) 156 else 178, Color.red(baseRgb), Color.green(baseRgb), Color.blue(baseRgb)),
                    Color.argb(if (isNight) 212 else 224, Color.red(baseRgb), Color.green(baseRgb), Color.blue(baseRgb))
                ),
                floatArrayOf(0f, 0.50f, 1f),
                Shader.TileMode.CLAMP
            )
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        }
        canvas.drawRect(rect, scrimPaint)

        // 3. Sharp top album art banner smoothly melting into the blurred glass gradient
        val topPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        }
        canvas.drawBitmap(topBanner, 0f, 0f, topPaint)
        topBanner.recycle()

        // 4. Subtle outer glass rim (matches Vinyl-Deck silhouette cleanly)
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 5f
            color = if (isNight) Color.argb(64, 255, 255, 255) else Color.argb(120, 255, 255, 255)
        }
        canvas.drawRoundRect(RectF(2.5f, 2.5f, size - 2.5f, size - 2.5f), radius, radius, border)
        return out
    }

    fun drawBannerWaveform(progressPercent: Int, accentColor: Int, isNight: Boolean): Bitmap {
        val w = 360
        val h = 38
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val count = WAVE_HEIGHTS.size
        val slot = w.toFloat() / count
        val barW = slot * 0.42f
        val activeCount = ((progressPercent.coerceIn(0, 100) / 100f) * count).toInt()
        val inactiveColor = if (isNight) Color.argb(56, 255, 255, 255) else Color.argb(46, 20, 20, 24)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until count) {
            val bh = (WAVE_HEIGHTS[i] * (h - 6f)).coerceAtLeast(6f)
            val left = i * slot + (slot - barW) / 2f
            val top = (h - bh) / 2f
            paint.color = if (i < activeCount) accentColor else inactiveColor
            canvas.drawRoundRect(RectF(left, top, left + barW, top + bh), barW / 2f, barW / 2f, paint)
        }
        return out
    }

    private fun centerCrop(src: Bitmap, targetW: Int, targetH: Int): Bitmap {
        val scale = maxOf(targetW.toFloat() / src.width, targetH.toFloat() / src.height)
        val sw = (targetW / scale).toInt().coerceIn(1, src.width)
        val sh = (targetH / scale).toInt().coerceIn(1, src.height)
        val sx = (src.width - sw) / 2
        val sy = (src.height - sh) / 2
        val cropped = Bitmap.createBitmap(src, sx, sy, sw, sh)
        val scaled = Bitmap.createScaledBitmap(cropped, targetW, targetH, true)
        if (cropped != src && cropped != scaled) cropped.recycle()
        return scaled
    }
}
