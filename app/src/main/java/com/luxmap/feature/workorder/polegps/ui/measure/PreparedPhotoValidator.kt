package com.luxmap.feature.workorder.polegps.ui.measure

import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject

class PreparedPhotoValidator
    @Inject
    constructor() {
        suspend fun canDecode(file: File): Boolean =
            withContext(Dispatchers.IO) {
                if (!file.isFile || file.length() == 0L) return@withContext false
                try {
                    val bitmap =
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, _, _ ->
                                decoder.setTargetSize(1, 1)
                            }
                        } else {
                            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeFile(file.path, bounds)
                            val size = maxOf(bounds.outWidth, bounds.outHeight)
                            if (size <= 0) return@withContext false
                            val options = BitmapFactory.Options().apply { inSampleSize = Integer.highestOneBit(size) }
                            BitmapFactory.decodeFile(file.path, options) ?: return@withContext false
                        }
                    bitmap.recycle()
                    true
                } catch (_: IOException) {
                    false
                } catch (_: RuntimeException) {
                    false
                }
            }
    }
