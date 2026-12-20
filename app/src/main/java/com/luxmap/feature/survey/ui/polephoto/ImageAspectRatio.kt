package com.luxmap.feature.survey.ui.polephoto

import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun rememberImageAspectRatio(file: File): State<Float?> =
    produceState<Float?>(initialValue = null, file.path, file.lastModified()) {
        value = withContext(Dispatchers.IO) { imageAspectRatio(file) }
    }

fun imageAspectRatio(file: File): Float? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val rotated = runCatching { ExifInterface(file.path).rotationDegrees % 180 != 0 }.getOrDefault(false)
    return if (rotated) {
        bounds.outHeight.toFloat() / bounds.outWidth
    } else {
        bounds.outWidth.toFloat() / bounds.outHeight
    }
}
