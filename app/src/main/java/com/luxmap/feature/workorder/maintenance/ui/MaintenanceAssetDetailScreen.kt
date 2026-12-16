package com.luxmap.feature.workorder.maintenance.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.luxmap.core.common.DateFormatUtils
import com.luxmap.core.common.openInMaps
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.components.BottomActionBar
import com.luxmap.core.ui.components.LuxBanner
import com.luxmap.core.ui.components.LuxBannerTone
import com.luxmap.core.ui.components.LuxCard
import com.luxmap.core.ui.components.LuxChildTopBar
import com.luxmap.core.ui.components.LuxEmptyState
import com.luxmap.core.ui.components.LuxErrorKind
import com.luxmap.core.ui.components.LuxErrorState
import com.luxmap.core.ui.components.LuxLoadingRegion
import com.luxmap.core.ui.components.LuxSkeleton
import com.luxmap.core.ui.components.LuxSummaryCard
import com.luxmap.feature.workorder.maintenance.data.MaintenanceAsset
import com.luxmap.feature.workorder.maintenance.data.MaintenanceAssetKind
import com.luxmap.feature.workorder.maintenance.data.MaintenanceRecord
import java.util.Locale

@Composable
fun MaintenanceAssetDetailRoute(
    onBack: () -> Unit,
    viewModel: MaintenanceAssetDetailViewModel = hiltViewModel(),
) {
    val info by viewModel.info.collectAsState()
    val history by viewModel.history.collectAsState()
    val context = LocalContext.current
    MaintenanceAssetDetailScreen(
        assetKind = viewModel.assetKind,
        assetId = viewModel.assetId,
        info = info,
        history = history,
        onBack = onBack,
        onNavigate = { lat, lng -> openInMaps(context, lat, lng) },
        onRetryInfo = viewModel::retryInfo,
        onRetryHistory = viewModel::retryHistory,
    )
}

@Composable
fun MaintenanceAssetDetailScreen(
    assetKind: String,
    assetId: String,
    info: MaintenanceAssetInfoUiState,
    history: MaintenanceHistoryUiState,
    onBack: () -> Unit,
    onNavigate: (lat: Double, lng: Double) -> Unit = { _, _ -> },
    onRetryInfo: () -> Unit = {},
    onRetryHistory: () -> Unit = {},
) {
    val isIot = assetKind == "iot_node"
    val asset = (info as? MaintenanceAssetInfoUiState.Success)?.asset
    val lat = asset?.lat
    val lng = asset?.lng
    Scaffold(
        topBar = {
            LuxChildTopBar(
                title = if (isIot) "Chi tiết IoT node" else "Chi tiết tủ điện",
                onBack = onBack,
                titleMaxLines = 1,
            )
        },
        bottomBar = {
            if (asset != null && lat != null && lng != null && !asset.isRemoved) {
                BottomActionBar(
                    ctaText = "Đường đi",
                    onCtaClick = { onNavigate(lat, lng) },
                    ctaEnabled = true,
                    ctaIcon = Icons.Rounded.Directions,
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState()),
        ) {
            LuxSummaryCard(
                title = assetId,
                overline = if (isIot) "IoT node" else "Tủ điện",
                overlapsTopBar = true,
            ) {
                asset?.let {
                    val status =
                        if (it.isRemoved) {
                            "Đã gỡ khỏi hệ thống"
                        } else {
                            maintenanceStatusLabel(
                                it.maintenanceStatus,
                            )
                        }
                    Text(
                        text = "Tình trạng: $status",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Column(
                modifier = Modifier.padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.xl),
            ) {
                InfoSection(info, onRetryInfo)
                HistorySection(history, onRetryHistory)
            }
        }
    }
}

@Composable
private fun InfoSection(
    state: MaintenanceAssetInfoUiState,
    onRetry: () -> Unit,
) {
    when (state) {
        MaintenanceAssetInfoUiState.Loading ->
            LuxLoadingRegion(description = "Đang tải thông tin tài sản") {
                LuxSkeleton(Modifier.fillMaxWidth().height(200.dp), MaterialTheme.shapes.medium)
            }
        is MaintenanceAssetInfoUiState.Success -> {
            if (state.isStale) {
                LuxBanner(
                    title = "Đang xem dữ liệu đã lưu",
                    message = "Tải lúc " + DateFormatUtils.formatInstant(state.fetchedAt),
                    tone = LuxBannerTone.NEUTRAL,
                )
            }
            AssetInfoCard(state.asset)
        }
        MaintenanceAssetInfoUiState.Empty ->
            LuxEmptyState(
                title = "Tài sản không còn trong lệnh",
                message = "Quản lý có thể đã đổi danh sách tài sản của lệnh này.",
            )
        is MaintenanceAssetInfoUiState.Error ->
            LuxErrorState(
                onRetry = onRetry,
                kind = if (state.isNetworkError) LuxErrorKind.NETWORK else LuxErrorKind.GENERIC,
                title = "Không tải được thông tin tài sản",
                message = retryMessage(state.isNetworkError),
            )
    }
}

@Composable
private fun AssetInfoCard(asset: MaintenanceAsset) {
    LuxCard(modifier = Modifier.fillMaxWidth()) {
        Text(text = "Thông tin tài sản", style = MaterialTheme.typography.titleMedium)
        if (asset.kind == MaintenanceAssetKind.CABINET) {
            asset.cabinetName?.let { InfoRow("Tên tủ", it) }
        } else {
            InfoRow("Tủ điện gắn kèm", asset.cabinetName ?: asset.cabinetId ?: "—")
        }
        InfoRow(
            "Vị trí",
            if (asset.lat != null && asset.lng != null) {
                "%.5f, %.5f".format(
                    Locale.US,
                    asset.lat,
                    asset.lng,
                )
            } else {
                "Chưa có vị trí"
            },
        )
        InfoRow("Ngày lắp đặt", asset.installDate?.let { DateFormatUtils.formatPlainDate(it) } ?: "—")
        InfoRow("Chu kỳ bảo dưỡng", asset.maintenanceIntervalMonths?.let { "$it tháng" } ?: "—")
        InfoRow(
            "Bảo dưỡng gần nhất",
            asset.lastMaintainedAt?.let { DateFormatUtils.formatIsoDateOnly(it) } ?: "Chưa có",
        )
        InfoRow("Hạn kế tiếp", asset.nextMaintenanceDue?.let { DateFormatUtils.formatPlainDate(it) } ?: "—")
    }
}

@Composable
private fun HistorySection(
    state: MaintenanceHistoryUiState,
    onRetry: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(text = "Lịch sử bảo dưỡng", style = MaterialTheme.typography.titleMedium)
        when (state) {
            MaintenanceHistoryUiState.Loading ->
                LuxLoadingRegion(description = "Đang tải lịch sử bảo dưỡng") {
                    LuxSkeleton(Modifier.fillMaxWidth().height(120.dp), MaterialTheme.shapes.medium)
                }
            is MaintenanceHistoryUiState.Success -> {
                if (state.isStale) {
                    LuxBanner(
                        title = "Đang xem dữ liệu đã lưu",
                        message = "Tải lúc " + DateFormatUtils.formatInstant(state.fetchedAt),
                        tone = LuxBannerTone.NEUTRAL,
                    )
                }
                LuxCard(modifier = Modifier.fillMaxWidth()) {
                    state.records.forEachIndexed { index, record ->
                        if (index > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = Spacing.sm),
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                        }
                        RecordRow(record)
                    }
                }
            }
            MaintenanceHistoryUiState.Empty ->
                LuxCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Chưa có lần bảo dưỡng nào được ghi nhận.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            is MaintenanceHistoryUiState.Error ->
                LuxBanner(
                    title = "Không tải được lịch sử bảo dưỡng",
                    message = retryMessage(state.isNetworkError),
                    tone = LuxBannerTone.NEUTRAL,
                    actionLabel = "Thử lại",
                    onAction = onRetry,
                )
        }
    }
}

@Composable
private fun RecordRow(record: MaintenanceRecord) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
        Text(text = DateFormatUtils.formatIsoInstant(record.performedAt), style = MaterialTheme.typography.labelLarge)
        val meta = listOfNotNull(record.performedByName, record.workOrderId?.let { "Phiếu $it" })
        if (meta.isNotEmpty()) {
            Text(
                text = meta.joinToString(", "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        record.note?.let { Text(text = it, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun InfoRow(
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(modifier = Modifier.weight(1f)) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

internal fun maintenanceStatusLabel(status: String): String =
    when (status) {
        "upcoming" -> "Sắp tới"
        "due" -> "Đến hạn bảo dưỡng"
        "overdue" -> "Quá hạn bảo dưỡng"
        else -> "Chưa rõ"
    }

private fun retryMessage(isNetworkError: Boolean): String =
    if (isNetworkError) "Kiểm tra kết nối rồi thử lại." else "Vui lòng thử lại sau ít phút."
