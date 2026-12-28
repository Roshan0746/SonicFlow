package com.minimalpulse.music.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL

/**
 * Lightweight zero-dependency dominant hue extractor.
 * Samples a downscaled album-art bitmap and maps its dominant vibrant hue
 * to the closest Material You PixelPalette.
 */
object ArtworkColorHelper {

    suspend fun extractBestPalette(context: Context, artworkUrl: String?): PixelPalette? =
        withContext(Dispatchers.IO) {
            if (artworkUrl.isNullOrBlank()) return@withContext null
            val bitmap = runCatching {
                val stream = if (artworkUrl.startsWith("content://") || artworkUrl.startsWith("file://")) {
                    context.contentResolver.openInputStream(Uri.parse(artworkUrl))
                } else {
                    URL(artworkUrl).openStream()
                } ?: return@withContext null
                stream.use {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 8 }
                    BitmapFactory.decodeStream(it, null, opts)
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

            if (totalWeight <= 0.1) return@withContext PixelPalette.SAGE

            var deg = Math.toDegrees(kotlin.math.atan2(sumSin, sumCos))
            if (deg < 0) deg += 360.0

            val available = PixelPalette.entries
            // Map hue angle cleanly to our curated Material You palettes
            when {
                deg < 48.0 || deg >= 325.0 -> available.firstOrNull { it.name.contains("CORAL") || it.name.contains("ROSE") || it.name.contains("SUNSET") || it.name.contains("AMBER") } ?: available.first()
                deg < 175.0 -> available.firstOrNull { it.name.contains("SAGE") || it.name.contains("FOREST") || it.name.contains("MINT") } ?: available.first()
                deg < 255.0 -> available.firstOrNull { it.name.contains("OCEAN") || it.name.contains("BLUE") || it.name.contains("SLATE") } ?: available.first()
                else -> available.firstOrNull { it.name.contains("LAVENDER") || it.name.contains("VIOLET") || it.name.contains("PLUM") } ?: available.first()
            }
        }
}
