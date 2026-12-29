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
 * Pure Canvas renderer for Pixel Player's 2x2, 4x1, and 4x2 M3 Expressive widgets.
 * Zero extra dependencies — fast downscale/upscale blur, rounded backdrops,
 * circular progress-ring art orb, and 34-bar waveform seekbar.
 */
object PixelWidgetArt {

    private val WAVE_HEIGHTS = floatArrayOf(
        0.28f, 0.44f, 0.62f, 0.38f, 0.76f, 0.94f, 0.58f, 0.82f, 0.48f, 0.68f,
        0.90f, 0.42f, 0.60f, 0.84f, 0.96f, 0.52f, 0.70f, 0.40f, 0.86f, 0.64f,
        0.78f, 0.46f, 0.92f, 0.58f, 0.36f, 0.74f, 0.60f, 0.88f, 0.50f, 0.66f,
        0.42f, 0.72f, 0.54f, 0.32f
    )

    data class RenderedBundle(
        val seedAccent: Int,
        val seedDark: Int,
        val miniOrb: Bitmap,
        val roundedTile: Bitmap,
        val blurred2x2: Bitmap,
        val blurred4x2: Bitmap,
        val capsule4x1Bg: Bitmap,
        val rawCircleArt: Bitmap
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

    fun extractDominantAccent(raw: Bitmap): Pair<Int, Int> {
        val tiny = runCatching { Bitmap.createScaledBitmap(raw, 20, 20, true) }.getOrNull()
            ?: return Pair(Color.parseColor("#FFFFB59A"), Color.parseColor("#FF1A1211"))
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
            return Pair(Color.parseColor("#FFFFB59A"), Color.parseColor("#FF1A1211"))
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
        val accent = Color.HSVToColor(floatArrayOf(hue, 0.56f, 0.96f))
        val dark = Color.HSVToColor(floatArrayOf(hue, 0.42f, 0.13f))
        return Pair(accent, dark)
    }

    fun buildBundle(raw: Bitmap): RenderedBundle {
        val (accent, dark) = extractDominantAccent(raw)
        val miniOrb = circularBitmap(raw, 96, borderColor = Color.argb(120, 255, 255, 255), borderPx = 4f)
        val rawCircle = circularBitmap(raw, 128, borderColor = 0, borderPx = 0f)
        val roundedTile = roundedBitmap(raw, 144, 34f)
        val blurred2x2 = blurredRoundedCard(raw, 360, 360, 62f, dark)
        val blurred4x2 = blurredRoundedCard(raw, 640, 320, 56f, dark)
        val capsuleBg = blurredRoundedCard(raw, 640, 150, 75f, dark)
        return RenderedBundle(
            seedAccent = accent,
            seedDark = dark,
            miniOrb = miniOrb,
            roundedTile = roundedTile,
            blurred2x2 = blurred2x2,
            blurred4x2 = blurred4x2,
            capsule4x1Bg = capsuleBg,
            rawCircleArt = rawCircle
        )
    }

    fun defaultBackdrop(w: Int, h: Int, radius: Float, baseColor: Int): Bitmap {
        return roundedSolidCard(w, h, radius, baseColor)
    }

    fun drawProgressOrb(circleArt: Bitmap?, progressPercent: Int, accentColor: Int): Bitmap {
        val size = 156
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val stroke = 9f
        val inset = stroke / 2f + 2f
        val arcRect = RectF(inset, inset, size - inset, size - inset)

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            color = Color.argb(56, 255, 255, 255)
        }
        canvas.drawOval(arcRect, trackPaint)

        val progPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
            color = accentColor
        }
        val sweep = (progressPercent.coerceIn(0, 100) / 100f) * 360f
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke + 6f
            strokeCap = Paint.Cap.ROUND
            color = Color.argb(72, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
        }
        canvas.drawArc(arcRect, -90f, sweep.coerceAtLeast(6f), false, glowPaint)
        canvas.drawArc(arcRect, -90f, sweep.coerceAtLeast(6f), false, progPaint)

        if (circleArt != null) {
            val artSize = size - 34
            val dst = Rect(17, 17, 17 + artSize, 17 + artSize)
            canvas.drawBitmap(circleArt, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        }
        return out
    }

    fun drawWaveform(progressPercent: Int, accentColor: Int): Bitmap {
        val w = 560
        val h = 56
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val count = WAVE_HEIGHTS.size
        val slot = w.toFloat() / count
        val barW = slot * 0.58f
        val activeCount = ((progressPercent.coerceIn(0, 100) / 100f) * count).toInt()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until count) {
            val bh = (WAVE_HEIGHTS[i] * (h - 6f)).coerceAtLeast(8f)
            val left = i * slot + (slot - barW) / 2f
            val top = (h - bh) / 2f
            paint.color = if (i < activeCount) Color.WHITE else Color.argb(82, 255, 255, 255)
            if (i == activeCount - 1) {
                val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(85, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
                }
                canvas.drawRoundRect(RectF(left - 2.5f, (top - 2.5f).coerceAtLeast(0f), left + barW + 2.5f, (top + bh + 2.5f).coerceAtMost(h.toFloat())), barW, barW, glow)
                paint.color = accentColor
            }
            canvas.drawRoundRect(RectF(left, top, left + barW, top + bh), barW / 2f, barW / 2f, paint)
        }
        return out
    }

    private fun roundedBitmap(raw: Bitmap, size: Int, radius: Float): Bitmap {
        val scaled = centerCrop(raw, size, size)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), radius, radius, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(scaled, 0f, 0f, paint)
        if (scaled != raw) scaled.recycle()
        return out
    }

    private fun circularBitmap(raw: Bitmap, size: Int, borderColor: Int, borderPx: Float): Bitmap {
        val scaled = centerCrop(raw, size, size)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val r = size / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawCircle(r, r, r - borderPx, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(scaled, 0f, 0f, paint)
        if (borderPx > 0f && borderColor != 0) {
            val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = borderPx
                color = borderColor
            }
            canvas.drawCircle(r, r, r - borderPx / 2f, bp)
        }
        if (scaled != raw) scaled.recycle()
        return out
    }

    private fun blurredRoundedCard(raw: Bitmap, w: Int, h: Int, radius: Float, tintDark: Int): Bitmap {
        val cropped = centerCrop(raw, w, h)
        // Creamy two-pass frosted glass blur via stepped downscale -> upscale
        val mid = Bitmap.createScaledBitmap(cropped, 38, (38f * h / w).toInt().coerceAtLeast(18), true)
        val tiny = Bitmap.createScaledBitmap(mid, 18, (18f * h / w).toInt().coerceAtLeast(10), true)
        mid.recycle()
        val soft = Bitmap.createScaledBitmap(tiny, w, h, true)
        tiny.recycle()
        if (cropped != raw) cropped.recycle()

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
        canvas.drawRoundRect(rect, radius, radius, maskPaint)
        maskPaint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(soft, 0f, 0f, maskPaint)
        soft.recycle()

        // Translucent frosted glass tint so album colors glow through cleanly
        val scrim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                Color.argb(66, Color.red(tintDark), Color.green(tintDark), Color.blue(tintDark)),
                Color.argb(148, Color.red(tintDark), Color.green(tintDark), Color.blue(tintDark)),
                Shader.TileMode.CLAMP
            )
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        }
        canvas.drawRect(rect, scrim)

        // Diagonal glass specular sheen for real frosted depth
        val sheen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w * 0.85f, h * 0.9f,
                intArrayOf(
                    Color.argb(46, 255, 255, 255),
                    Color.argb(8, 255, 255, 255),
                    Color.argb(0, 255, 255, 255),
                    Color.argb(20, 255, 255, 255)
                ),
                floatArrayOf(0f, 0.35f, 0.7f, 1f),
                Shader.TileMode.CLAMP
            )
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        }
        canvas.drawRect(rect, sheen)

        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.6f
            color = Color.argb(80, 255, 255, 255)
        }
        canvas.drawRoundRect(RectF(1.3f, 1.3f, w - 1.3f, h - 1.3f), radius, radius, border)
        return out
    }

    private fun roundedSolidCard(w: Int, h: Int, radius: Float, baseColor: Int): Bitmap {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = baseColor }
        canvas.drawRoundRect(rect, radius, radius, fill)
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = Color.argb(38, 255, 255, 255)
        }
        canvas.drawRoundRect(RectF(1.25f, 1.25f, w - 1.25f, h - 1.25f), radius, radius, border)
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
