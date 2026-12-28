package com.minimalpulse.music.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Lightweight dominant hue extractor with 64-entry LRU caching and bounded network timeouts.
 * Feeds the ECHOO AmbientPalette directly from each song's artwork HSV hue.
 */
object ArtworkColorHelper {

    private val hueCache = LruCache<String, Float>(64)

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    suspend fun extractDominantHue(context: Context, artworkUrl: String?): Float? =
        withContext(Dispatchers.IO) {
            if (artworkUrl.isNullOrBlank()) return@withContext null
            hueCache.get(artworkUrl)?.let { return@withContext it }

            val bitmap = runCatching {
                val opts = BitmapFactory.Options().apply { inSampleSize = 8 }
                if (artworkUrl.startsWith("content://") || artworkUrl.startsWith("file://")) {
                    context.contentResolver.openInputStream(Uri.parse(artworkUrl))?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, opts)
                    }
                } else {
                    val req = Request.Builder().url(artworkUrl).build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use null
                        resp.body?.byteStream()?.use { stream ->
                            BitmapFactory.decodeStream(stream, null, opts)
                        }
                    }
                }
            }.getOrNull() ?: return@withContext null

            val scaled = runCatching { Bitmap.createScaledBitmap(bitmap, 24, 24, true) }.getOrNull()
            if (scaled == null) {
                bitmap.recycle()
                return@withContext null
            }

            var sumSin = 0.0
            var sumCos = 0.0
            var totalWeight = 0.0
            val hsv = FloatArray(3)

            for (x in 0 until scaled.width) {
                for (y in 0 until scaled.height) {
                    val pixel = scaled.getPixel(x, y)
                    Color.colorToHSV(pixel, hsv)
                    val sat = hsv[1]
                    val valB = hsv[2]
                    if (sat < 0.20f || valB < 0.14f || valB > 0.96f) continue
                    val weight = (sat * valB).toDouble()
                    val rad = Math.toRadians(hsv[0].toDouble())
                    sumSin += kotlin.math.sin(rad) * weight
                    sumCos += kotlin.math.cos(rad) * weight
                    totalWeight += weight
                }
            }

            if (scaled != bitmap) scaled.recycle()
            bitmap.recycle()

            if (totalWeight <= 0.1) return@withContext null

            var deg = Math.toDegrees(kotlin.math.atan2(sumSin, sumCos))
            if (deg < 0) deg += 360.0
            val result = deg.toFloat()
            hueCache.put(artworkUrl, result)
            result
        }

    suspend fun extractBestPalette(context: Context, artworkUrl: String?): PixelPalette? {
        val deg = extractDominantHue(context, artworkUrl) ?: return null
        return when {
            deg < 48f || deg >= 325f -> PixelPalette.SUNSET
            deg < 175f -> PixelPalette.SAGE
            deg < 255f -> PixelPalette.OCEAN
            else -> PixelPalette.LAVENDER
        }
    }
}
