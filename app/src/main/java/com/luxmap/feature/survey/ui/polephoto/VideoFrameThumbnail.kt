package com.luxmap.feature.survey.ui.polephoto

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.luxmap.core.theme.LuxTheme
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.icons.LuxIcons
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

internal enum class VideoFrameSource { LOADING, LOCAL, REMOTE, NONE }

internal fun videoFrameSource(
    localFrameFound: Boolean?,
    remoteFrameUrl: String?,
    remoteFrameFailed: Boolean,
): VideoFrameSource =
    when {
        localFrameFound == null -> VideoFrameSource.LOADING
        localFrameFound -> VideoFrameSource.LOCAL
        remoteFrameUrl != null && !remoteFrameFailed -> VideoFrameSource.REMOTE
        else -> VideoFrameSource.NONE
    }

private sealed interface LocalFrame {
    data object Reading : LocalFrame

    data class Found(val bitmap: ImageBitmap) : LocalFrame

    data object Missing : LocalFrame
}

@Composable
internal fun VideoFrameThumbnail(
    path: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    remoteFrameUrl: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val localFrame by produceState<LocalFrame>(initialValue = LocalFrame.Reading, path) {
        value =
            path
                ?.let { withContext(Dispatchers.IO) { readVideoFrame(it)?.asImageBitmap() } }
                ?.let { LocalFrame.Found(it) }
                ?: LocalFrame.Missing
    }
    var remoteFrameFailed by remember(remoteFrameUrl) { mutableStateOf(false) }
    val source =
        videoFrameSource(
            localFrameFound =
                when (localFrame) {
                    LocalFrame.Reading -> null
                    is LocalFrame.Found -> true
                    LocalFrame.Missing -> false
                },
            remoteFrameUrl = remoteFrameUrl,
            remoteFrameFailed = remoteFrameFailed,
        )
    BoxWithConstraints(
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
        val isCompactThumbnail = maxWidth < 88.dp
        when (source) {
            VideoFrameSource.LOADING -> Unit
            VideoFrameSource.NONE ->
                Icon(
                    imageVector = LuxIcons.Video,
                    contentDescription = contentDescription,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp).testTag("video_frame_fallback"),
                )
            VideoFrameSource.LOCAL ->
                (localFrame as? LocalFrame.Found)?.let {
                    Image(
                        bitmap = it.bitmap,
                        contentDescription = contentDescription,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize().testTag("video_frame"),
                    )
                }
            VideoFrameSource.REMOTE ->
                AsyncImage(
                    model = remoteFrameUrl,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    onError = { remoteFrameFailed = true },
                    modifier = Modifier.matchParentSize().testTag("video_frame_remote"),
                )
        }
        val showsFrame = source == VideoFrameSource.LOCAL || source == VideoFrameSource.REMOTE
        if (showsFrame && onClick != null) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier =
                    Modifier
                        .size(32.dp)
                        .background(LuxTheme.colors.overlayOnMedia, CircleShape)
                        .padding(4.dp)
                        .testTag("video_play_badge"),
            )
        } else if (showsFrame && isCompactThumbnail) {
            Icon(
                imageVector = LuxIcons.Video,
                contentDescription = null,
                tint = Color.White,
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(Spacing.xs)
                        .background(LuxTheme.colors.overlayOnMedia, MaterialTheme.shapes.extraSmall)
                        .padding(3.dp)
                        .size(14.dp)
                        .testTag("video_label"),
            )
        } else if (showsFrame) {
            Text(
                text = "Video",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                maxLines = 1,
                softWrap = false,
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(Spacing.xs)
                        .background(LuxTheme.colors.overlayOnMedia, MaterialTheme.shapes.extraSmall)
                        .padding(horizontal = Spacing.xs)
                        .testTag("video_label"),
            )
        }
    }
}
