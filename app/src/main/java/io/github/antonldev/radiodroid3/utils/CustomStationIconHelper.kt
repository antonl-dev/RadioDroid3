package io.github.antonldev.radiodroid3.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Persists user-picked station icons as downscaled local PNG files under `filesDir/custom_icons`.
 */
object CustomStationIconHelper {
    private const val TAG = "CustomStationIcon"
    private const val ICON_DIR = "custom_icons"
    private const val MAX_ICON_PX = 256
    private const val PNG_QUALITY = 100

    fun savePickedIcon(context: Context, stationUuid: String, sourceUri: Uri): String? {
        val safeKey = sanitizeKey(stationUuid)
        val dir = File(context.filesDir, ICON_DIR).apply { mkdirs() }
        val decoded = decodeScaledBitmap(context, sourceUri) ?: return null

        deleteCustomIcons(context, stationUuid)
        val outFile = File(dir, "${safeKey}_${System.currentTimeMillis()}.png")
        return try {
            FileOutputStream(outFile).use { stream ->
                decoded.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, stream)
            }
            Uri.fromFile(outFile).toString()
        } catch (e: IOException) {
            Log.e(TAG, "Failed to save custom icon for $stationUuid", e)
            outFile.delete()
            null
        } finally {
            decoded.recycle()
        }
    }

    fun deleteCustomIcons(context: Context, stationUuid: String) {
        val safeKey = sanitizeKey(stationUuid)
        val dir = File(context.filesDir, ICON_DIR)
        if (!dir.exists()) return
        dir.listFiles { file -> file.name.startsWith("${safeKey}_") }?.forEach { it.delete() }
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri): Bitmap? =
        decodeImageBounds(context, uri)?.let { bounds ->
            val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight)
            val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            decodeStreamWithOptions(context, uri, options)?.let(::downscaleIfNeeded)
        }

    private fun decodeImageBounds(context: Context, uri: Uri): BitmapFactory.Options? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        decodeStreamWithOptions(context, uri, bounds)
        return bounds.takeIf { it.outWidth > 0 && it.outHeight > 0 }
    }

    private fun decodeStreamWithOptions(
        context: Context,
        uri: Uri,
        options: BitmapFactory.Options
    ): Bitmap? = try {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
        }
    } catch (e: IOException) {
        Log.e(TAG, "Failed reading image stream", e)
        null
    } catch (e: SecurityException) {
        Log.e(TAG, "Permission denied reading image stream", e)
        null
    }

    private fun downscaleIfNeeded(sampled: Bitmap): Bitmap {
        val maxDim = max(sampled.width, sampled.height)
        if (maxDim <= MAX_ICON_PX) return sampled
        val scale = MAX_ICON_PX.toFloat() / maxDim.toFloat()
        val targetW = (sampled.width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (sampled.height * scale).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(sampled, targetW, targetH, true)
        if (scaled !== sampled) sampled.recycle()
        return scaled
    }

    private fun computeInSampleSize(width: Int, height: Int): Int {
        var inSampleSize = 1
        while (width / (inSampleSize * 2) >= MAX_ICON_PX && height / (inSampleSize * 2) >= MAX_ICON_PX) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun sanitizeKey(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9_-]"), "_").ifEmpty { "station" }
}
