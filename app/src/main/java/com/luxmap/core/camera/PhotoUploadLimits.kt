package com.luxmap.core.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

internal const val MAX_PHOTO_BYTES = 10L * 1024 * 1024
internal const val MAX_PHOTO_PIXELS = 24_000_000L
internal const val TARGET_LONG_SIDE = 4096
private val QUALITY_STEPS = intArrayOf(90, 80, 70)

internal fun photoNeedsShrinking(
    width: Int,
    height: Int,
    bytes: Long,
): Boolean = bytes > MAX_PHOTO_BYTES || width.toLong() * height > MAX_PHOTO_PIXELS

internal fun shrunkSize(
    width: Int,
    height: Int,
): Pair<Int, Int> {
    val longSide = max(width, height)
    if (longSide <= TARGET_LONG_SIDE) return width to height
    val scale = TARGET_LONG_SIDE.toDouble() / longSide
    return maxOf(1, (width * scale).toInt()) to maxOf(1, (height * scale).toInt())
}

internal fun decodeSampleSize(
    width: Int,
    height: Int,
): Int {
    var sample = 1
    while (max(width, height) / (sample * 2) >= TARGET_LONG_SIDE) sample *= 2
    return sample
}

internal fun orientationMatrix(orientation: Int): Matrix? =
    Matrix().apply {
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                postRotate(90f)
                postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                postRotate(270f)
                postScale(-1f, 1f)
            }
            else -> return null
        }
    }

// The server refuses a photo over 16 MB or 40 million pixels for good, so one taken at the camera's
// full resolution could never be sent. A photo already within bounds is left exactly as it is;
// a larger one is scaled down and re-encoded in place. Any failure leaves the original untouched.
suspend fun shrinkPhotoForUpload(file: File): Boolean =
    withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val width = bounds.outWidth
            val height = bounds.outHeight
            if (width <= 0 || height <= 0) return@runCatching false
            if (!photoNeedsShrinking(width, height, file.length())) return@runCatching true

            val orientation =
                ExifInterface(file.absolutePath)
                    .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            val decoded =
                BitmapFactory.decodeFile(
                    file.absolutePath,
                    BitmapFactory.Options().apply { inSampleSize = decodeSampleSize(width, height) },
                ) ?: return@runCatching false
            val (targetWidth, targetHeight) = shrunkSize(width, height)
            val scaled =
                if (decoded.width > targetWidth) {
                    Bitmap.createScaledBitmap(decoded, targetWidth, targetHeight, true)
                } else {
                    decoded
                }
            if (scaled !== decoded) decoded.recycle()
            val upright =
                orientationMatrix(orientation)?.let {
                    Bitmap.createBitmap(scaled, 0, 0, scaled.width, scaled.height, it, true)
                } ?: scaled
            if (upright !== scaled) scaled.recycle()

            val temporary = File(file.parentFile, "${file.name}.shrink")
            try {
                for (quality in QUALITY_STEPS) {
                    temporary.outputStream().use { upright.compress(Bitmap.CompressFormat.JPEG, quality, it) }
                    if (temporary.length() <= MAX_PHOTO_BYTES) break
                }
                temporary.length() > 0 && temporary.renameTo(file).also { if (!it) temporary.delete() }
            } finally {
                upright.recycle()
                if (temporary.exists()) temporary.delete()
            }
        }.getOrDefault(false)
    }
