package com.luxmap.feature.workorder.maintenance.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ElectricalServices
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.luxmap.core.common.DateFormatUtils
import com.luxmap.core.theme.LuxTheme
import com.luxmap.core.theme.Spacing
import com.luxmap.core.theme.WorkOrderStatus
import com.luxmap.core.theme.badgeColors
import com.luxmap.core.ui.components.LOADING_PLACEHOLDER_DELAY_MS
import com.luxmap.core.ui.components.LuxActionPair
import com.luxmap.core.ui.components.LuxBanner
import com.luxmap.core.ui.components.LuxBannerTone
import com.luxmap.core.ui.components.LuxCard
import com.luxmap.core.ui.components.LuxOutlineButton
import com.luxmap.core.ui.components.LuxSecondaryButton
import com.luxmap.core.ui.components.LuxSectionHeader
import com.luxmap.core.ui.components.LuxSkeleton
import com.luxmap.core.ui.components.StatusBadge
import com.luxmap.core.ui.components.rememberVisibleAfter
import com.luxmap.core.ui.icons.LuxIcons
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
    onOpenMap: (lat: Double, lng: Double) -> Unit = onNavigate,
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
        LuxSectionHeader(title = "Tài sản cần bảo dưỡng", count = count)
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
                    onOpenMap = onOpenMap,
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
                        onOpenMap = onOpenMap,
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

private data class AssetMetaField(val label: String, val value: String)

private data class AssetRow(
    val assetKind: String?,
    val assetId: String,
    val icon: ImageVector,
    val title: String,
    val code: String?,
    val badgeLabel: String,
    val isRemoved: Boolean,
    val missingLocation: Boolean,
    val metaFields: List<AssetMetaField>,
    val lat: Double?,
    val lng: Double?,
)

@Composable
private fun AssetRows(
    rows: List<AssetRow>,
    onOpenMap: (lat: Double, lng: Double) -> Unit,
    photos: AssetPhotos,
    onOpenAsset: ((String, String) -> Unit)?,
) {
    LuxCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = Spacing.xs)) {
        rows.forEachIndexed { index, row ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            MaintenanceAssetItem(
                row = row,
                onOpenMap = onOpenMap,
                photos = photos,
                onOpenAsset = onOpenAsset,
            )
        }
    }
}

@Composable
private fun MaintenanceAssetItem(
    row: AssetRow,
    onOpenMap: (lat: Double, lng: Double) -> Unit,
    photos: AssetPhotos,
    onOpenAsset: ((String, String) -> Unit)?,
) {
    val hasLocation = row.lat != null && row.lng != null
    val openMapAction: (() -> Unit)? =
        if (row.lat != null && row.lng != null) {
            { onOpenMap(row.lat, row.lng) }
        } else {
            null
        }
    val openDetailAction: (() -> Unit)? =
        row.assetKind?.let { kind -> onOpenAsset?.let { open -> { open(kind, row.assetId) } } }

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        val headerModifier =
            if (openMapAction != null) {
                Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .clickable(role = Role.Button, onClick = openMapAction)
                    .semantics { contentDescription = "Xem ${row.title} trên bản đồ" }
            } else {
                Modifier.fillMaxWidth()
            }
        Row(
            modifier = headerModifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(44.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.shapes.small),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = row.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Text(text = row.title, style = MaterialTheme.typography.titleMedium)
                if (row.code != null) {
                    Text(
                        text = row.code,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            StatusBadge(
                text = row.badgeLabel,
                colors =
                    if (row.isRemoved) {
                        WorkOrderStatus.CANCELLED.badgeColors()
                    } else {
                        LuxTheme.status.kind
                    },
            )
            if (openMapAction != null) {
                Icon(
                    imageVector = LuxIcons.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        if (row.metaFields.isNotEmpty()) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.small)
                        .padding(Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                row.metaFields.forEach { field ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = field.label,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(120.dp),
                        )
                        Text(
                            text = field.value,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        if (row.isRemoved || row.missingLocation) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    Icon(
                        imageVector = LuxIcons.TriangleAlert,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = if (row.isRemoved) "Đã gỡ khỏi hệ thống" else "Chưa có vị trí trên bản đồ",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        }

        val assetKind = row.assetKind
        if (assetKind != null) {
            val taken = photos.of(row.assetId)
            if (photos.editable || taken.isNotEmpty()) {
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

        when {
            hasLocation && openDetailAction != null ->
                LuxActionPair(
                    secondary = { btnMod ->
                        LuxOutlineButton(
                            text = "Chi tiết",
                            leadingIcon = LuxIcons.Info,
                            onClick = openDetailAction,
                            modifier = btnMod,
                        )
                    },
                    primary = { btnMod ->
                        LuxOutlineButton(
                            text = "Xem bản đồ",
                            leadingIcon = LuxIcons.MapPin,
                            contentColor = MaterialTheme.colorScheme.primary,
                            onClick = openMapAction!!,
                            modifier = btnMod.semantics { contentDescription = "Chỉ đường tới ${row.title}" },
                        )
                    },
                )
            hasLocation ->
                LuxOutlineButton(
                    text = "Xem bản đồ",
                    leadingIcon = LuxIcons.MapPin,
                    contentColor = MaterialTheme.colorScheme.primary,
                    onClick = openMapAction!!,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = "Chỉ đường tới ${row.title}" },
                )
            openDetailAction != null ->
                LuxOutlineButton(
                    text = "Chi tiết",
                    leadingIcon = LuxIcons.Info,
                    onClick = openDetailAction,
                    modifier = Modifier.fillMaxWidth(),
                )
        }
    }
}

private fun MaintenanceAsset.toRow(): AssetRow {
    val fields = mutableListOf<AssetMetaField>()
    if (kind == MaintenanceAssetKind.IOT_NODE) {
        (cabinetName ?: cabinetId)?.let { fields += AssetMetaField("Gắn tại", it) }
    }
    if (!isRemoved) {
        fields +=
            AssetMetaField(
                label = "Bảo dưỡng gần nhất",
                value = lastMaintainedAt?.let { DateFormatUtils.formatIsoDateOnly(it) } ?: "Chưa có",
            )
        nextMaintenanceDue?.let {
            fields += AssetMetaField("Hạn kế tiếp", DateFormatUtils.formatPlainDate(it))
        }
    }
    val badge =
        when {
            isRemoved -> "Đã gỡ"
            kind == MaintenanceAssetKind.CABINET -> "Tủ điện"
            kind == MaintenanceAssetKind.IOT_NODE -> "IoT node"
            else -> "Tài sản"
        }
    return AssetRow(
        assetKind = kind.wireValue().takeUnless { isRemoved },
        assetId = assetId,
        icon = kindIcon(kind),
        title = title(kind, assetId, cabinetName),
        code = assetId.takeIf { kind == MaintenanceAssetKind.CABINET && cabinetName != null },
        badgeLabel = badge,
        isRemoved = isRemoved,
        missingLocation = !isRemoved && (lat == null || lng == null),
        metaFields = fields,
        lat = lat.takeUnless { isRemoved },
        lng = lng.takeUnless { isRemoved },
    )
}

private fun WorkOrderAssetTarget.toRow(): AssetRow {
    val kind = assetKindOf(assetKind)
    val badge =
        when (kind) {
            MaintenanceAssetKind.CABINET -> "Tủ điện"
            MaintenanceAssetKind.IOT_NODE -> "IoT node"
            MaintenanceAssetKind.OTHER -> "Tài sản"
        }
    return AssetRow(
        assetKind = kind.wireValue(),
        assetId = assetId,
        icon = kindIcon(kind),
        title = title(kind, assetId, null),
        code = assetId.takeIf { kind == MaintenanceAssetKind.CABINET },
        badgeLabel = badge,
        isRemoved = false,
        missingLocation = false,
        metaFields = emptyList(),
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
