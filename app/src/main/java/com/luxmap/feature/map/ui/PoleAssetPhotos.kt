package com.luxmap.feature.map.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.HideImage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.luxmap.core.common.DateFormatUtils
import com.luxmap.core.theme.Dimens
import com.luxmap.core.theme.LuxTheme
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.components.LuxBottomSheet
import com.luxmap.core.ui.components.LuxTextButton
import com.luxmap.core.ui.icons.LuxIcons
import com.luxmap.feature.map.data.PoleAssetPhoto
import com.luxmap.feature.map.data.mainPhoto
import com.luxmap.feature.map.data.newestFirst
import com.luxmap.feature.survey.ui.polephoto.PhotoViewerDialog

const val MAX_POLE_PHOTOS = 10

@Composable
internal fun AssetPhotosSection(photos: List<PoleAssetPhoto>) {
    val main = photos.mainPhoto()
    if (main == null) {
        NoAssetPhoto()
        return
    }
    var viewing by remember { mutableStateOf<PoleAssetPhoto?>(null) }
    var showingAll by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(text = "Ảnh cột đèn", style = MaterialTheme.typography.titleMedium)
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(MAIN_PHOTO_HEIGHT)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable(role = Role.Image, onClickLabel = "Xem ảnh lớn") { viewing = main },
        ) {
            AsyncImage(
                model = main.thumbnailUrl,
                contentDescription = photoDescription(main),
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
            Icon(
                imageVector = LuxIcons.Maximize2,
                contentDescription = null,
                tint = Color.White,
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(Spacing.sm)
                        .clip(MaterialTheme.shapes.extraSmall)
                        .background(LuxTheme.colors.overlayOnMedia)
                        .padding(Spacing.xs)
                        .size(16.dp),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Ảnh cột: ${photos.size}/$MAX_POLE_PHOTOS",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LuxTextButton(text = "Xem tất cả", onClick = { showingAll = true })
        }
    }
    if (showingAll) {
        AllAssetPhotosSheet(
            photos = photos,
            mainPhotoId = main.photoId,
            onOpen = { viewing = it },
            onDismiss = { showingAll = false },
        )
    }
    viewing?.let { photo ->
        PhotoViewerDialog(model = photo.originalUrl, onDismiss = { viewing = null })
    }
}

@Composable
private fun AllAssetPhotosSheet(
    photos: List<PoleAssetPhoto>,
    mainPhotoId: String,
    onOpen: (PoleAssetPhoto) -> Unit,
    onDismiss: () -> Unit,
) {
    LuxBottomSheet(title = "Ảnh cột đèn (${photos.size}/$MAX_POLE_PHOTOS)", onDismiss = onDismiss) {
        photos.newestFirst().forEach { photo ->
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = Dimens.minTouchTarget)
                        .clip(MaterialTheme.shapes.small)
                        .clickable(role = Role.Image, onClickLabel = "Xem ảnh lớn") { onOpen(photo) }
                        .padding(vertical = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                AsyncImage(
                    model = photo.thumbnailUrl,
                    contentDescription = photoDescription(photo),
                    contentScale = ContentScale.Crop,
                    modifier =
                        Modifier
                            .size(GALLERY_THUMBNAIL_SIZE)
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Ngày tải ${DateFormatUtils.formatIsoDateOnly(photo.createdAt)}",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    if (photo.photoId == mainPhotoId) {
                        Text(
                            text = if (photo.isCover) "Ảnh chính" else "Ảnh chính (mặc định)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NoAssetPhoto() {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(PHOTO_PLACEHOLDER_HEIGHT)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.HideImage,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = "Chưa có ảnh cột đèn",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun photoDescription(photo: PoleAssetPhoto): String =
    "Ảnh cột đèn ngày ${DateFormatUtils.formatIsoDateOnly(photo.createdAt)}"

private val MAIN_PHOTO_HEIGHT = 200.dp
private val GALLERY_THUMBNAIL_SIZE = 72.dp
private val PHOTO_PLACEHOLDER_HEIGHT = 140.dp
