package com.luxmap.feature.workorder.maintenance.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ElectricalServices
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luxmap.core.common.DateFormatUtils
import com.luxmap.core.theme.Dimens
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.components.LOADING_PLACEHOLDER_DELAY_MS
import com.luxmap.core.ui.components.LuxBanner
import com.luxmap.core.ui.components.LuxBannerTone
import com.luxmap.core.ui.components.LuxCard
import com.luxmap.core.ui.components.LuxListItem
import com.luxmap.core.ui.components.LuxSecondaryButton
import com.luxmap.core.ui.components.LuxSkeleton
import com.luxmap.core.ui.components.rememberVisibleAfter
import com.luxmap.feature.workorder.data.WorkOrderAssetTarget
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderEvidenceEntity
import com.luxmap.feature.workorder.maintenance.data.MaintenanceAsset
import com.luxmap.feature.workorder.maintenance.data.MaintenanceAssetKind
import com.luxmap.feature.workorder.ui.detail.sections.CompletionEvidenceSection

internal const val MAINTENANCE_ASSETS_TAG = "maintenance_assets"

@Composable
fun MaintenanceAssetsSection(
    state: MaintenanceAssetsUiState,
    targets: List<WorkOrderAssetTarget>,
    onNavigate: (lat: Double, lng: Double) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    photosOf: (String) -> List<LocalWorkOrderEvidenceEntity> = { emptyList() },
    photosEditable: Boolean = false,
    onCapturePhoto: (assetKind: String, assetId: String) -> Unit = { _, _ -> },
    onRemovePhoto: (String) -> Unit = {},
    onOpenAsset: ((assetKind: String, assetId: String) -> Unit)? = null,
) {
    val photos = AssetPhotos(photosOf, photosEditable, onCapturePhoto, onRemovePhoto)
    Column(
        modifier = modifier.fillMaxWidth().testTag(MAINTENANCE_ASSETS_TAG),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        val count = (state as? MaintenanceAssetsUiState.Success)?.assets?.size ?: targets.size
        Text(
            text = "Tài sản cần bảo dưỡng ($count)",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        when (state) {
            MaintenanceAssetsUiState.Loading ->
                if (rememberVisibleAfter(LOADING_PLACEHOLDER_DELAY_MS)) {
                    LuxCard(modifier = Modifier.fillMaxWidth()) {
                        repeat(2) { LuxSkeleton(modifier = Modifier.fillMaxWidth().height(56.dp)) }
                    }
                }
            is MaintenanceAssetsUiState.Success -> {
                if (state.isStale) {
                    LuxBanner(
                        title = "Đang xem dữ liệu đã lưu",
                        message = "Tải lúc " + DateFormatUtils.formatInstant(state.fetchedAt),
                        tone = LuxBannerTone.NEUTRAL,
                    )
                }
                AssetRows(
                    rows = state.assets.map { it.toRow() },
                    onNavigate = onNavigate,
                    photos = photos,
                    onOpenAsset = onOpenAsset,
                )
            }
            MaintenanceAssetsUiState.Empty ->
                LuxCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Lệnh này không có tủ điện hay IoT node nào",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            is MaintenanceAssetsUiState.Error -> {
                LuxBanner(
                    title = if (state.isNetworkError) "Chưa tải được thông tin tài sản" else "Không tải được tài sản",
                    message =
                        if (state.isNetworkError) {
                            "Kiểm tra kết nối rồi thử lại. Bên dưới là mã tài sản trong lệnh."
                        } else {
                            "Thử lại sau. Bên dưới là mã tài sản trong lệnh."
                        },
                    tone = LuxBannerTone.NEUTRAL,
                )
                if (targets.isNotEmpty()) {
                    AssetRows(
                        rows = targets.map { it.toRow() },
                        onNavigate = onNavigate,
                        photos = photos,
                        onOpenAsset = onOpenAsset,
                    )
                }
                LuxSecondaryButton(text = "Thử lại", onClick = onRetry, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

private class AssetPhotos(
    val of: (String) -> List<LocalWorkOrderEvidenceEntity>,
    val editable: Boolean,
    val onCapture: (String, String) -> Unit,
    val onRemove: (String) -> Unit,
)

private data class AssetRow(
    val assetKind: String?,
    val assetId: String,
    val icon: ImageVector,
    val title: String,
    val supporting: String,
    val lat: Double?,
    val lng: Double?,
)

@Composable
private fun AssetRows(
    rows: List<AssetRow>,
    onNavigate: (lat: Double, lng: Double) -> Unit,
    photos: AssetPhotos,
    onOpenAsset: ((String, String) -> Unit)?,
) {
    LuxCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = Spacing.xs)) {
        rows.forEachIndexed { index, row ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            LuxListItem(
                headline = row.title,
                supporting = row.supporting,
                supportingMaxLines = Int.MAX_VALUE,
                leadingIcon = row.icon,
                onClick = row.assetKind?.let { kind -> onOpenAsset?.let { open -> { open(kind, row.assetId) } } },
                showChevron = false,
                trailing = {
                    if (row.lat != null && row.lng != null) {
                        IconButton(
                            onClick = { onNavigate(row.lat, row.lng) },
                            modifier = Modifier.size(Dimens.minTouchTarget),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Navigation,
                                contentDescription = "Chỉ đường tới ${row.title}",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                },
            )
            val assetKind = row.assetKind ?: return@forEachIndexed
            val taken = photos.of(row.assetId)
            if (photos.editable || taken.isNotEmpty()) {
                Box(modifier = Modifier.padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.md)) {
                    CompletionEvidenceSection(
                        title = "Ảnh bảo dưỡng",
                        required = false,
                        photos = taken,
                        editable = photos.editable,
                        onAdd = { photos.onCapture(assetKind, row.assetId) },
                        onRemove = photos.onRemove,
                    )
                }
            }
        }
    }
}

private fun MaintenanceAsset.toRow(): AssetRow {
    val lines = mutableListOf<String>()
    when (kind) {
        MaintenanceAssetKind.CABINET -> if (cabinetName != null) lines += assetId
        MaintenanceAssetKind.IOT_NODE -> (cabinetName ?: cabinetId)?.let { lines += "Gắn tại $it" }
        MaintenanceAssetKind.OTHER -> Unit
    }
    if (isRemoved) {
        lines += "Đã gỡ khỏi hệ thống"
    } else {
        lines += "Bảo dưỡng gần nhất: " + (lastMaintainedAt?.let { DateFormatUtils.formatIsoDateOnly(it) } ?: "Chưa có")
        nextMaintenanceDue?.let { lines += "Hạn kế tiếp: " + DateFormatUtils.formatPlainDate(it) }
        if (lat == null || lng == null) lines += "Chưa có vị trí"
    }
    return AssetRow(
        assetKind = kind.wireValue().takeUnless { isRemoved },
        assetId = assetId,
        icon = kindIcon(kind),
        title = title(kind, assetId, cabinetName),
        supporting = lines.joinToString("\n"),
        lat = lat.takeUnless { isRemoved },
        lng = lng.takeUnless { isRemoved },
    )
}

private fun WorkOrderAssetTarget.toRow(): AssetRow {
    val kind = assetKindOf(assetKind)
    return AssetRow(
        assetKind = kind.wireValue(),
        assetId = assetId,
        icon = kindIcon(kind),
        title = title(kind, assetId, null),
        supporting = if (kind == MaintenanceAssetKind.CABINET) assetId else "",
        lat = null,
        lng = null,
    )
}

private fun MaintenanceAssetKind.wireValue(): String? =
    when (this) {
        MaintenanceAssetKind.CABINET -> "cabinet"
        MaintenanceAssetKind.IOT_NODE -> "iot_node"
        MaintenanceAssetKind.OTHER -> null
    }

private fun assetKindOf(wire: String) =
    when (wire) {
        "cabinet" -> MaintenanceAssetKind.CABINET
        "iot_node" -> MaintenanceAssetKind.IOT_NODE
        else -> MaintenanceAssetKind.OTHER
    }

private fun title(
    kind: MaintenanceAssetKind,
    assetId: String,
    cabinetName: String?,
): String =
    when (kind) {
        MaintenanceAssetKind.CABINET -> cabinetName ?: "Tủ điện $assetId"
        MaintenanceAssetKind.IOT_NODE -> "IoT node $assetId"
        MaintenanceAssetKind.OTHER -> assetId
    }

private fun kindIcon(kind: MaintenanceAssetKind): ImageVector =
    when (kind) {
        MaintenanceAssetKind.CABINET -> Icons.Rounded.ElectricalServices
        MaintenanceAssetKind.IOT_NODE -> Icons.Rounded.Sensors
        MaintenanceAssetKind.OTHER -> Icons.Rounded.HelpOutline
    }
