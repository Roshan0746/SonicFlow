package com.minimalpulse.music.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.net.Uri
import java.net.URL

/**
 * Lightweight renderer for Pixel Player's minimal M3 Expressive widgets.
 * Produces crisp thumbnails (zero heavy blur or waveform IPC) and extracts
 * a dynamic dark surface + accent color pair from the track artwork.
 */
object PixelWidgetArt {

    val DEFAULT_ACCENT: Int = Color.parseColor("#FFB8D2C0")
    val DEFAULT_DARK: Int = Color.parseColor("#FF171B19")

    data class MinimalBundle(
        val seedAccent: Int,
        val seedDark: Int,
        val tileArt: Bitmap,
        val circleArt: Bitmap,
        val fullArt2x2: Bitmap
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
            ?: return Pair(DEFAULT_ACCENT, DEFAULT_DARK)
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
            return Pair(DEFAULT_ACCENT, DEFAULT_DARK)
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
        val accent = Color.HSVToColor(floatArrayOf(hue, 0.36f, 0.92f))
        val dark = Color.HSVToColor(floatArrayOf(hue, 0.34f, 0.14f))
        return Pair(accent, dark)
    }

    fun buildMinimalBundle(raw: Bitmap): MinimalBundle {
        val (accent, dark) = extractDominantAccent(raw)
        val tileArt = roundedBitmap(raw, 144, 34f)
        val circleArt = circularBitmap(raw, 128)
        val fullArt2x2 = roundedBitmap(raw, 256, 44f)
        return MinimalBundle(
            seedAccent = accent,
            seedDark = dark,
            tileArt = tileArt,
            circleArt = circleArt,
            fullArt2x2 = fullArt2x2
        )
    }

    fun roundedBitmap(raw: Bitmap, size: Int, radius: Float): Bitmap {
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

    fun circularBitmap(raw: Bitmap, size: Int): Bitmap {
        val scaled = centerCrop(raw, size, size)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val r = size / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawCircle(r, r, r, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(scaled, 0f, 0f, paint)
        if (scaled != raw) scaled.recycle()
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
