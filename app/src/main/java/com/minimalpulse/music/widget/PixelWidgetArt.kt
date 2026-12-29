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
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import java.net.HttpURLConnection
import java.net.URL

/**
 * Pure Canvas renderer for Pixel Player's V84 2x2 80%-blur glass widget.
 * Deep dark blur + bright luminous waveform in Dark mode;
 * airy frosted pastel blur + high-contrast rich waveform in Light mode.
 */
object PixelWidgetArt {

    val DEFAULT_ACCENT_DARK: Int = Color.parseColor("#FFFFA870")
    val DEFAULT_ACCENT_LIGHT: Int = Color.parseColor("#FFC84A14")
    val DEFAULT_SHELL_DARK: Int = Color.parseColor("#FF0E0E11")
    val DEFAULT_SHELL_LIGHT: Int = Color.parseColor("#FFF4F3F1")

    private val WAVE_HEIGHTS = floatArrayOf(
        0.24f, 0.38f, 0.62f, 0.44f, 0.84f, 0.98f, 0.56f, 0.72f, 0.36f, 0.48f,
        0.90f, 1.00f, 0.74f, 0.52f, 0.34f, 0.66f, 0.86f, 0.42f, 0.30f, 0.58f,
        0.38f, 0.24f
    )

    data class BannerBundle(
        val accentDark: Int,
        val accentLight: Int,
        val cardDark: Bitmap,
        val cardLight: Bitmap
    )

    private fun openArtStream(context: Context, urlStr: String): java.io.InputStream? {
        return if (urlStr.startsWith("content://") || urlStr.startsWith("file://")) {
            context.contentResolver.openInputStream(Uri.parse(urlStr))
        } else {
            val conn = (URL(urlStr).openConnection() as? HttpURLConnection) ?: return null
            conn.connectTimeout = 5000
            conn.readTimeout = 6000
            conn.instanceFollowRedirects = true
            conn.inputStream
        }
    }

    private fun computeSampleSize(outW: Int, outH: Int, target: Int = 320): Int {
        var sample = 1
        while (outW / (sample * 2) >= target && outH / (sample * 2) >= target) {
            sample *= 2
        }
        return sample.coerceAtLeast(1)
    }

    fun decodeRawBitmap(context: Context, urlStr: String): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openArtStream(context, urlStr)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val sample = if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                computeSampleSize(bounds.outWidth, bounds.outHeight, 320)
            } else {
                2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            openArtStream(context, urlStr)?.use { BitmapFactory.decodeStream(it, null, opts) }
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
        // Bright glowing accent for Dark mode, deep crisp accent for Light mode
        val accentDark = Color.HSVToColor(floatArrayOf(hue, 0.48f, 1.0f))
        val accentLight = Color.HSVToColor(floatArrayOf(hue, 0.78f, 0.56f))
        return Pair(accentDark, accentLight)
    }

    fun buildBannerBundle(raw: Bitmap): BannerBundle {
        val (accentDark, accentLight) = extractAccents(raw)
        val cardDark = renderHeavyBlurGlassCard(raw, isNight = true)
        val cardLight = renderHeavyBlurGlassCard(raw, isNight = false)
        return BannerBundle(
            accentDark = accentDark,
            accentLight = accentLight,
            cardDark = cardDark,
            cardLight = cardLight
        )
    }

    fun defaultCard(isNight: Boolean): Bitmap {
        val size = 320
        val radius = 56f
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val rect = RectF(0f, 0f, size.toFloat(), size.toFloat())
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isNight) DEFAULT_SHELL_DARK else DEFAULT_SHELL_LIGHT
        }
        canvas.drawRoundRect(rect, radius, radius, fill)
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4.5f
            color = if (isNight) Color.argb(90, 255, 255, 255) else Color.argb(120, 20, 20, 24)
        }
        canvas.drawRoundRect(RectF(2.5f, 2.5f, size - 2.5f, size - 2.5f), radius, radius, border)
        return out
    }

    private fun renderHeavyBlurGlassCard(raw: Bitmap, isNight: Boolean): Bitmap {
        val size = 320
        val radius = 56f
        val cropped = centerCrop(raw, size, size)

        // Heavy ~80% multi-pass iOS frosted blur (zero distracting sharp lines behind waveform)
        val pass1 = Bitmap.createScaledBitmap(cropped, 28, 28, true)
        if (cropped !== raw) cropped.recycle()
        val pass2 = Bitmap.createScaledBitmap(pass1, 12, 12, true)
        pass1.recycle()
        val pass3 = Bitmap.createScaledBitmap(pass2, 7, 7, true)
        pass2.recycle()
        val blurredFull = Bitmap.createScaledBitmap(pass3, size, size, true)
        pass3.recycle()

        // Compose final rounded card
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val rect = RectF(0f, 0f, size.toFloat(), size.toFloat())
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawRoundRect(rect, radius, radius, maskPaint)
        maskPaint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)

        // 1. 80%-blurred artwork fills entire card
        canvas.drawBitmap(blurredFull, 0f, 0f, maskPaint)
        blurredFull.recycle()

        // 2. Inverse frosted scrim:
        //    Dark mode -> deeply darkened velvet glass so luminous waveform pops
        //    Light mode -> airy bright frosted glass so rich dark waveform pops
        val baseRgb = if (isNight) Color.rgb(10, 10, 13) else Color.rgb(245, 244, 242)
        val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, size.toFloat(),
                intArrayOf(
                    Color.argb(if (isNight) 138 else 156, Color.red(baseRgb), Color.green(baseRgb), Color.blue(baseRgb)),
                    Color.argb(if (isNight) 186 else 198, Color.red(baseRgb), Color.green(baseRgb), Color.blue(baseRgb)),
                    Color.argb(if (isNight) 220 else 232, Color.red(baseRgb), Color.green(baseRgb), Color.blue(baseRgb))
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        }
        canvas.drawRect(rect, scrimPaint)

        // 3. Soft top inner specular sheen for real iOS glass depth
        val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, size * 0.28f,
                intArrayOf(
                    Color.argb(if (isNight) 38 else 110, 255, 255, 255),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        }
        canvas.drawRect(rect, sheenPaint)

        // 4. Crisp outer glass rim
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            color = if (isNight) Color.argb(72, 255, 255, 255) else Color.argb(135, 255, 255, 255)
        }
        canvas.drawRoundRect(RectF(2f, 2f, size - 2f, size - 2f), radius, radius, border)
        return out
    }

    fun drawBannerWaveform(progressPercent: Int, accentColor: Int, isNight: Boolean): Bitmap {
        val w = 360
        val h = 44
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val count = WAVE_HEIGHTS.size
        val slot = w.toFloat() / count
        val barW = slot * 0.40f
        val activeCount = ((progressPercent.coerceIn(0, 100) / 100f) * count).toInt()

        val inactiveColor = if (isNight) Color.argb(92, 255, 255, 255) else Color.argb(58, 18, 18, 22)
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(
                if (isNight) 85 else 42,
                Color.red(accentColor),
                Color.green(accentColor),
                Color.blue(accentColor)
            )
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        for (i in 0 until count) {
            val bh = (WAVE_HEIGHTS[i] * (h - 10f)).coerceAtLeast(7f)
            val left = i * slot + (slot - barW) / 2f
            val top = (h - bh) / 2f
            if (i < activeCount) {
                // Soft luminous halo behind active bars
                canvas.drawRoundRect(
                    RectF(left - 2.2f, top - 2.2f, left + barW + 2.2f, top + bh + 2.2f),
                    (barW + 4.4f) / 2f,
                    (barW + 4.4f) / 2f,
                    glowPaint
                )
                // Bright high-contrast core bar
                paint.color = if (isNight) Color.WHITE else accentColor
                if (isNight) {
                    // Blend slightly toward accent while keeping ultra-bright glow
                    val r = (Color.red(accentColor) * 0.65f + 255f * 0.35f).toInt().coerceIn(0, 255)
                    val g = (Color.green(accentColor) * 0.65f + 255f * 0.35f).toInt().coerceIn(0, 255)
                    val b = (Color.blue(accentColor) * 0.65f + 255f * 0.35f).toInt().coerceIn(0, 255)
                    paint.color = Color.rgb(r, g, b)
                }
            } else {
                paint.color = inactiveColor
            }
            canvas.drawRoundRect(RectF(left, top, left + barW, top + bh), barW / 2f, barW / 2f, paint)
        }
        return out
    }

    private fun centerCrop(src: Bitmap, targetW: Int, targetH: Int): Bitmap {
        if (src.width <= 0 || src.height <= 0) return defaultCard(isNight = true)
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
