package com.luxmap.feature.survey.ui.polephoto

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.LuxTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

private const val FRAME_MAX_SIDE_PX = 320

internal fun readVideoFrame(path: String): Bitmap? {
    val retriever = MediaMetadataRetriever()
    return try {
        runCatching {
            retriever.setDataSource(path)
            retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let(::shrink)
        }.getOrNull()
    } finally {
        runCatching { retriever.release() }
    }
}

private fun shrink(frame: Bitmap): Bitmap {
    val longest = max(frame.width, frame.height)
    if (longest <= FRAME_MAX_SIDE_PX) return frame
    val scale = FRAME_MAX_SIDE_PX.toFloat() / longest
    val shrunk =
        Bitmap.createScaledBitmap(
            frame,
            (frame.width * scale).roundToInt().coerceAtLeast(1),
            (frame.height * scale).roundToInt().coerceAtLeast(1),
            true,
        )
    if (shrunk !== frame) frame.recycle()
    return shrunk
}

@Composable
internal fun VideoFrameThumbnail(
    path: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val frame by produceState<ImageBitmap?>(initialValue = null, path) {
        value = path?.let { withContext(Dispatchers.IO) { readVideoFrame(it)?.asImageBitmap() } }
    }
    Box(
        modifier =
            modifier
                .then(
                    if (onClick == null) {
                        Modifier
                    } else {
                        Modifier.clickable(onClickLabel = "Xem video", role = Role.Button, onClick = onClick)
                    },
                ).background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        val loaded = frame
        if (loaded == null) {
            Icon(
                imageVector = Icons.Rounded.Videocam,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("video_frame_fallback"),
            )
        } else {
            Image(
                bitmap = loaded,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize().testTag("video_frame"),
            )
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier =
                    Modifier
                        .size(32.dp)
                        .background(LuxTheme.colors.overlayOnMedia, CircleShape)
                        .padding(4.dp),
            )
        }
    }
}
