package com.luxmap.core.camera

import android.media.MediaMetadataRetriever
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.regex.Pattern

// Where and when a photo or clip from the gallery was really taken, read from the file itself.
// Either part can be missing: the system photo picker may strip the location, and an edited or
// re-encoded file loses its metadata.
data class MediaOrigin(
    val lat: Double?,
    val lng: Double?,
    val capturedAt: Instant?,
) {
    val hasLocation: Boolean get() = lat != null && lng != null
}

private val ISO_6709 = Pattern.compile("^([+-]\\d+(?:\\.\\d+)?)([+-]\\d+(?:\\.\\d+)?)")
private val BASIC_ISO_DATE = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss[.SSS]")

internal fun validLocationOrNull(
    lat: Double,
    lng: Double,
): Pair<Double, Double>? =
    if (lat.isFinite() && lng.isFinite() && lat in -90.0..90.0 && lng in -180.0..180.0 && !(lat == 0.0 && lng == 0.0)) {
        lat to lng
    } else {
        null
    }

// "+10.9700+106.4900/" as written by the MP4 location atom.
internal fun parseIso6709(value: String?): Pair<Double, Double>? {
    val matcher = ISO_6709.matcher(value?.trim().orEmpty())
    if (!matcher.find()) return null
    val lat = matcher.group(1)?.toDoubleOrNull() ?: return null
    val lng = matcher.group(2)?.toDoubleOrNull() ?: return null
    return validLocationOrNull(lat, lng)
}

// "20261201T103000.000Z" as written by the MP4 creation date; always UTC.
internal fun parseVideoDate(value: String?): Instant? {
    val text = value?.trim()?.removeSuffix("Z")?.takeIf { it.isNotEmpty() } ?: return null
    return runCatching { LocalDateTime.parse(text, BASIC_ISO_DATE).toInstant(ZoneOffset.UTC) }.getOrNull()
}

fun readPhotoOrigin(file: File): MediaOrigin =
    runCatching {
        val exif = ExifInterface(file.absolutePath)
        val location = exif.latLong?.let { validLocationOrNull(it[0], it[1]) }
        MediaOrigin(location?.first, location?.second, exif.dateTimeOriginal?.let(Instant::ofEpochMilli))
    }.getOrDefault(MediaOrigin(null, null, null))

fun readVideoOrigin(file: File): MediaOrigin {
    val retriever = MediaMetadataRetriever()
    return try {
        runCatching {
            retriever.setDataSource(file.absolutePath)
            val location = parseIso6709(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION))
            val capturedAt = parseVideoDate(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE))
            MediaOrigin(location?.first, location?.second, capturedAt)
        }.getOrDefault(MediaOrigin(null, null, null))
    } finally {
        retriever.release()
    }
}
