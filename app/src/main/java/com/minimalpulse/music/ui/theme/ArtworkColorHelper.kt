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
 * Lightweight dominant hue extractor with LRU caching and bounded network timeouts.
 * Samples a downscaled album-art bitmap and maps its dominant vibrant hue
 * to the closest Material You PixelPalette.
 */
object ArtworkColorHelper {

    private val paletteCache = LruCache<String, PixelPalette>(64)
    private val seedColorCache = LruCache<String, Int>(64)

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    suspend fun extractBestPalette(context: Context, artworkUrl: String?): PixelPalette? =
        withContext(Dispatchers.IO) {
            if (artworkUrl.isNullOrBlank()) return@withContext null
            paletteCache.get(artworkUrl)?.let { return@withContext it }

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
                    // Ignore near-black, near-white, and desaturated grays
                    if (sat < 0.22f || valB < 0.16f || valB > 0.96f) continue
                    val weight = (sat * valB).toDouble()
                    val rad = Math.toRadians(hsv[0].toDouble())
                    sumSin += kotlin.math.sin(rad) * weight
                    sumCos += kotlin.math.cos(rad) * weight
                    totalWeight += weight
                }
            }

            if (scaled != bitmap) scaled.recycle()
            bitmap.recycle()

            val resolved = if (totalWeight <= 0.1) {
                PixelPalette.SAGE
            } else {
                var deg = Math.toDegrees(kotlin.math.atan2(sumSin, sumCos))
                if (deg < 0) deg += 360.0
                val available = PixelPalette.entries
                when {
                    deg < 48.0 || deg >= 325.0 -> available.firstOrNull {
                        it.name.contains("CORAL") || it.name.contains("ROSE") || it.name.contains("SUNSET") || it.name.contains("AMBER")
                    } ?: available.first()
                    deg < 175.0 -> available.firstOrNull {
                        it.name.contains("SAGE") || it.name.contains("FOREST") || it.name.contains("MINT")
                    } ?: available.first()
                    deg < 255.0 -> available.firstOrNull {
                        it.name.contains("OCEAN") || it.name.contains("BLUE") || it.name.contains("SLATE")
                    } ?: available.first()
                    else -> available.firstOrNull {
                        it.name.contains("LAVENDER") || it.name.contains("VIOLET") || it.name.contains("PLUM")
                    } ?: available.first()
                }
            }
            paletteCache.put(artworkUrl, resolved)
            resolved
        }

    /**
     * Extracts the true dominant vibrant ARGB seed color from album artwork
     * using a 36-bin (10°) weighted hue histogram so red covers stay red,
     * teal stays teal, gold stays gold — without snapping to 5 fixed presets.
     */
    suspend fun extractSeedColor(context: Context, artworkUrl: String?): Int? =
        withContext(Dispatchers.IO) {
            if (artworkUrl.isNullOrBlank()) return@withContext null
            seedColorCache.get(artworkUrl)?.let { return@withContext it }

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

            val scaled = runCatching { Bitmap.createScaledBitmap(bitmap, 28, 28, true) }.getOrNull()
            if (scaled == null) {
                bitmap.recycle()
                return@withContext null
            }

            val binWeight = DoubleArray(36)
            val binSat = DoubleArray(36)
            val binVal = DoubleArray(36)
            val binSin = DoubleArray(36)
            val binCos = DoubleArray(36)
            val hsv = FloatArray(3)
            var totalWeight = 0.0

            for (x in 0 until scaled.width) {
                for (y in 0 until scaled.height) {
                    val pixel = scaled.getPixel(x, y)
                    Color.colorToHSV(pixel, hsv)
                    val sat = hsv[1]
                    val valB = hsv[2]
                    if (sat < 0.20f || valB < 0.14f || valB > 0.96f) continue
                    // Strongly favor saturated, bold poster colors over muted skin tones
                    val w = (sat * sat * (0.4f + valB)).toDouble()
                    val bin = ((hsv[0] / 10f).toInt()).coerceIn(0, 35)
                    val rad = Math.toRadians(hsv[0].toDouble())
                    binWeight[bin] += w
                    binSat[bin] += sat * w
                    binVal[bin] += valB * w
                    binSin[bin] += kotlin.math.sin(rad) * w
                    binCos[bin] += kotlin.math.cos(rad) * w
                    totalWeight += w
                }
            }

            if (scaled != bitmap) scaled.recycle()
            bitmap.recycle()

            if (totalWeight <= 0.05) return@withContext null

            // Smooth neighboring bins (circular wrap for red 350°..10°)
            var bestBin = 0
            var bestScore = -1.0
            for (i in 0 until 36) {
                val prev = (i + 35) % 36
                val next = (i + 1) % 36
                val score = binWeight[prev] * 0.45 + binWeight[i] + binWeight[next] * 0.45
                if (score > bestScore) {
                    bestScore = score
                    bestBin = i
                }
            }

            val group = listOf((bestBin + 35) % 36, bestBin, (bestBin + 1) % 36)
            val gWeight = group.sumOf { binWeight[it] }
            if (gWeight <= 0.01) return@withContext null

            val avgSin = group.sumOf { binSin[it] }
            val avgCos = group.sumOf { binCos[it] }
            var hue = Math.toDegrees(kotlin.math.atan2(avgSin, avgCos)).toFloat()
            if (hue < 0f) hue += 360f
            val avgSat = (group.sumOf { binSat[it] } / gWeight).toFloat().coerceIn(0.32f, 0.90f)
            val avgVal = (group.sumOf { binVal[it] } / gWeight).toFloat().coerceIn(0.45f, 0.95f)

            val seed = Color.HSVToColor(floatArrayOf(hue, avgSat, avgVal))
            seedColorCache.put(artworkUrl, seed)
            seed
        }
}
