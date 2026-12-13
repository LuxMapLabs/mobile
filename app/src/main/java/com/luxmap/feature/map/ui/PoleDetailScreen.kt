package com.luxmap.feature.map.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.HideImage
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.luxmap.core.common.DateFormatUtils
import com.luxmap.core.common.openInMaps
import com.luxmap.core.theme.AssetCondition
import com.luxmap.core.theme.Spacing
import com.luxmap.core.theme.badgeColors
import com.luxmap.core.theme.label
import com.luxmap.core.ui.components.LuxBanner
import com.luxmap.core.ui.components.LuxBannerTone
import com.luxmap.core.ui.components.LuxChildTopBar
import com.luxmap.core.ui.components.LuxEmptyState
import com.luxmap.core.ui.components.LuxErrorKind
import com.luxmap.core.ui.components.LuxErrorState
import com.luxmap.core.ui.components.LuxLoadingRegion
import com.luxmap.core.ui.components.LuxSecondaryButton
import com.luxmap.core.ui.components.LuxSkeleton
import com.luxmap.core.ui.components.StatusBadge
import com.luxmap.feature.map.data.PoleAssetPhoto
import com.luxmap.feature.map.data.PoleDetail
import com.luxmap.feature.map.data.PoleDetailFault
import com.luxmap.feature.map.data.PoleDetailFrame
import com.luxmap.feature.map.data.PoleLuminancePoint
import com.luxmap.feature.map.data.PoleRuntimePoint
import java.util.Locale

@Composable
fun PoleDetailRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PoleDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    PoleDetailScreen(
        uiState = uiState,
        onBack = onBack,
        onNavigateToPole = { lat, lng -> openInMaps(context, lat, lng) },
        onRetry = viewModel::retry,
        modifier = modifier,
    )
}

// FM-27 — chi tiết cột đèn mở từ bản đồ (mở rộng từ PoleQuickViewBottomSheet), tách khỏi
// FM-17 vì không cần Work Order gán trước.
@Composable
fun PoleDetailScreen(
    uiState: PoleDetailUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToPole: (lat: Double, lng: Double) -> Unit = { _, _ -> },
    onRetry: () -> Unit = {},
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            LuxChildTopBar(
                title = "Chi tiết cột đèn",
                onBack = onBack,
                subtitle = (uiState as? PoleDetailUiState.Success)?.detail?.displayCode,
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { contentPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(contentPadding)) {
            when (uiState) {
                is PoleDetailUiState.Loading ->
                    LuxLoadingRegion(description = "Đang tải chi tiết cột", modifier = Modifier.padding(Spacing.lg)) {
                        LuxSkeleton(Modifier.fillMaxWidth().height(96.dp), MaterialTheme.shapes.medium)
                        LuxSkeleton(Modifier.fillMaxWidth().height(160.dp), MaterialTheme.shapes.medium)
                        LuxSkeleton(Modifier.fillMaxWidth().height(120.dp), MaterialTheme.shapes.medium)
                    }
                is PoleDetailUiState.Success ->
                    PoleDetailContent(
                        detail = uiState.detail,
                        onNavigateToPole = onNavigateToPole,
                    )
                is PoleDetailUiState.Empty ->
                    LuxEmptyState(
                        title = "Không tìm thấy cột đèn này",
                        message = "Cột có thể đã bị xoá hoặc không thuộc địa bàn của bạn.",
                    )
                is PoleDetailUiState.Error ->
                    LuxErrorState(
                        onRetry = onRetry,
                        kind = if (uiState.isNetworkError) LuxErrorKind.NETWORK else LuxErrorKind.GENERIC,
                        title = "Không tải được chi tiết cột",
                        message =
                            if (uiState.isNetworkError) {
                                "Kiểm tra kết nối rồi thử lại."
                            } else {
                                "Vui lòng thử lại sau ít phút."
                            },
                    )
            }
        }
    }
}

@Composable
private fun PoleDetailContent(
    detail: PoleDetail,
    onNavigateToPole: (lat: Double, lng: Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.xl),
    ) {
        PoleHeaderSection(detail)
        PriorityAlertCard(detail)
        AssetPhotosSection(photos = detail.assetPhotos)
        NavigateToPoleButton(detail = detail, onNavigateToPole = onNavigateToPole)
        FixtureInfoSection(detail)
        OpenFaultsSection(faults = detail.openFaults)
    }
}

@Composable
private fun PoleHeaderSection(detail: PoleDetail) {
    Column {
        Text(
            text = detail.segmentName ?: "Chưa gắn tuyến đường",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.sm))
        StatusBadge(
            text = detail.lampState.label(),
            colors = detail.lampState.badgeColors(),
            icon = Icons.Rounded.Lightbulb,
        )
        if (detail.determinedAt != null) {
            Spacer(Modifier.height(Spacing.sm))
            val updatedAt = DateFormatUtils.formatIsoInstant(detail.determinedAt)
            val sourceLabel = detail.sourceChannel?.toSourceChannelLabel() ?: "-"
            val workOrder =
                detail.statusWorkOrderId?.takeIf { detail.sourceChannel == "repair" }?.let { " ($it)" }.orEmpty()
            Text(
                text = "Cập nhật $updatedAt\nNguồn: $sourceLabel$workOrder",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun String.toSourceChannelLabel(): String =
    when (this) {
        "cv" -> "AI/CV"
        "iot" -> "Cảm biến IoT"
        "repair" -> "Nghiệm thu sửa chữa"
        "field_report" -> "Báo cáo hiện trường"
        else -> this
    }

// Design System v3.0.1: priority alert card, colored/worded by fixture status. Hidden for
// NORMAL and UNKNOWN — nothing urgent to surface, so no card is emitted at all (not an empty
// one), which also means PoleDetailContent's spacedBy() adds no extra gap for it.
@Composable
private fun PriorityAlertCard(detail: PoleDetail) {
    val title: String
    val body: String
    when (detail.fixtureStatus) {
        AssetCondition.DIM -> {
            title = "Cần kiểm tra trong ca làm việc"
            body = dimAlertBody(detail)
        }
        AssetCondition.OUT -> {
            title = "Cần xử lý ngay — đèn hỏng"
            body = outAlertBody(detail)
        }
        AssetCondition.NORMAL, AssetCondition.UNKNOWN -> return
    }
    LuxBanner(
        title = title,
        message = body,
        tone = if (detail.fixtureStatus == AssetCondition.OUT) LuxBannerTone.ERROR else LuxBannerTone.WARNING,
    )
}

// baseline_ratio of the latest luminance point — same value the trend chart's endpoint dot
// shows — falls back to a percentage-free sentence when there is no history yet.
private fun dimAlertBody(detail: PoleDetail): String {
    val latestPercent =
        detail.luminanceHistory.lastOrNull { it.baselineRatio != null }?.baselineRatio?.let { (it * 100).toInt() }
    return if (latestPercent != null) {
        "Độ sáng còn $latestPercent% so với mức chuẩn. Đèn có dấu hiệu suy giảm quang thông."
    } else {
        "Đèn có dấu hiệu suy giảm quang thông so với mức chuẩn, cần kiểm tra."
    }
}

private fun outAlertBody(detail: PoleDetail): String {
    val since = DateFormatUtils.formatIsoInstant(detail.determinedAt)
    return "Không phát sáng từ $since. Ảnh hưởng an toàn giao thông ban đêm."
}

@Composable
private fun NavigateToPoleButton(
    detail: PoleDetail,
    onNavigateToPole: (lat: Double, lng: Double) -> Unit,
) {
    val lat = detail.lat
    val lng = detail.lng
    LuxSecondaryButton(
        text = "Đường đi",
        onClick = { if (lat != null && lng != null) onNavigateToPole(lat, lng) },
        enabled = lat != null && lng != null,
        leadingIcon = Icons.Rounded.Directions,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun FixtureInfoSection(detail: PoleDetail) {
    SectionCard {
        Text(text = "Thông số kỹ thuật", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(Spacing.sm))
        SpecRow(label = "Tuyến", value = detail.segmentName ?: "Chưa gán")
        SpecRow(label = "Nguồn cấp", value = powerSourceLabel(detail.powerSource))
        SpecRow(label = "Bộ đèn", value = fixtureLabel(detail))
        if (detail.fixtureType != null) {
            SpecRow(label = "Hãng", value = detail.manufacturer ?: "—")
            SpecRow(label = "Mã bộ đèn", value = detail.fixtureId ?: "—")
        }
        SpecRow(
            label = "Tọa độ GPS",
            value =
                if (detail.lat != null && detail.lng != null) {
                    "%.5f° N\n%.5f° E".format(Locale.US, detail.lat, detail.lng)
                } else {
                    "Chưa có toạ độ"
                },
        )
        SpecRow(label = "Lắp đặt", value = detail.installDate?.let { DateFormatUtils.formatPlainDate(it) } ?: "—")
        SpecRow(
            label = "Hạn bảo hành",
            value = detail.warrantyExpiry?.let { DateFormatUtils.formatPlainDate(it) } ?: "—",
        )
        detail.lifetimeAlert?.let { SpecRow(label = "Tuổi thọ", value = it) }
        if (detail.nearSensitivePoi) {
            SpecRow(label = "Vị trí nhạy cảm", value = "Gần trường học")
        }
        SpecRow(label = "Ghi chú vị trí", value = detail.note?.takeIf { it.isNotBlank() } ?: "-")
    }
}

private fun powerSourceLabel(source: String?): String =
    when (source) {
        "grid" -> "Điện lưới"
        "solar" -> "Năng lượng mặt trời"
        else -> "-"
    }

private fun fixtureLabel(detail: PoleDetail): String {
    val type = detail.fixtureType ?: return "Chưa lắp đèn"
    val name = if (type == "led_road_lamp") "Đèn LED đường phố" else type
    val watt = detail.lampWatt ?: return name
    val count = detail.lampCount?.takeIf { it > 1 }?.let { " × $it" }.orEmpty()
    return "$name (${watt}W$count)"
}

@Composable
private fun SectionCard(content: @Composable () -> Unit) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.medium)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                .padding(Spacing.lg),
    ) {
        content()
    }
}

@Composable
private fun SpecRow(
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
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun OpenFaultsSection(faults: List<PoleDetailFault>) {
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(Spacing.sm))
            Text(
                text = "Sự cố đang ghi nhận",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            if (faults.isNotEmpty()) {
                StatusBadge(text = "${faults.size} sự cố", colors = AssetCondition.OUT.badgeColors())
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        if (faults.isEmpty()) {
            Text(
                text = "Không có sự cố nào đang ghi nhận",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                faults.forEach { fault -> FaultCard(fault = fault) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FaultCard(fault: PoleDetailFault) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.small)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
                .padding(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(
            text = fault.faultId,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            severityColors(fault.severity)?.let { colors ->
                StatusBadge(text = severityLabel(fault.severity), colors = colors)
            }
            StatusBadge(text = faultStatusLabel(fault.faultStatus), colors = AssetCondition.UNKNOWN.badgeColors())
        }
        Text(text = poleFaultTypeLabel(fault.faultType), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun severityColors(severity: String) =
    when (severity) {
        "critical", "high" -> AssetCondition.OUT.badgeColors()
        "medium" -> AssetCondition.DIM.badgeColors()
        "low" -> AssetCondition.UNKNOWN.badgeColors()
        else -> null
    }

private fun severityLabel(severity: String): String =
    when (severity) {
        "critical" -> "Khẩn cấp"
        "high" -> "Cao"
        "medium" -> "Trung bình"
        "low" -> "Thấp"
        else -> severity
    }

private fun faultStatusLabel(status: String): String =
    when (status) {
        "detected" -> "Mới phát hiện"
        "confirmed" -> "Đã xác nhận"
        "in_progress" -> "Đang sửa chữa"
        "resolved" -> "Đã khắc phục"
        "verified" -> "Đã nghiệm thu"
        "rejected" -> "Đã từ chối"
        else -> status
    }

private fun poleFaultTypeLabel(type: String): String =
    when (type) {
        "lamp_out" -> "Đèn tắt hoàn toàn"
        "lamp_dim" -> "Đèn mờ / Sụt quang thông"
        "segment_outage" -> "Mất điện toàn tuyến"
        "node_offline" -> "Cảm biến IoT mất tín hiệu"
        "runtime_decline" -> "Suy giảm thời gian chiếu sáng"
        "voltage_anomaly" -> "Bất thường điện áp"
        "current_anomaly" -> "Bất thường dòng điện"
        "iot_hardware_fault" -> "Lỗi phần cứng IoT"
        else -> type
    }

@Composable
private fun AssetPhotosSection(photos: List<PoleAssetPhoto>) {
    if (photos.isEmpty()) {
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
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(text = "Ảnh cột đèn", style = MaterialTheme.typography.titleMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            items(photos) { photo ->
                Box(modifier = Modifier.size(FRAME_THUMBNAIL_SIZE).clip(MaterialTheme.shapes.small)) {
                    AsyncImage(
                        model = photo.thumbnailUrl,
                        contentDescription = "Ảnh cột đèn ${DateFormatUtils.formatIsoDateOnly(photo.createdAt)}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize(),
                    )
                }
            }
        }
    }
}

private val FRAME_THUMBNAIL_SIZE = 96.dp
private val PHOTO_PLACEHOLDER_HEIGHT = 140.dp

private fun sampleDetailDim() =
    PoleDetail(
        poleId = "POLE-0047",
        segmentId = "SEG-002",
        segmentName = "Tuyến B - Nguyễn Văn Ni",
        lat = 10.964558,
        lng = 106.495788,
        fixtureType = "solar_all_in_one",
        powerSource = "solar",
        lampWatt = 60,
        installDate = "2023-01-04",
        warrantyExpiry = "2028-01-04",
        fixtureStatus = AssetCondition.DIM,
        statusConfidence = 0.81,
        determinedAt = "2026-08-19T12:00:00Z",
        sourceChannel = "cv",
        hasIotNode = true,
        iotNodeStatus = "online",
        iotLastReportAt = "2026-08-20T06:00:00Z",
        luminanceHistory =
            listOf(
                PoleLuminancePoint("2026-08-13T20:00:00Z", 0.818, AssetCondition.NORMAL),
                PoleLuminancePoint("2026-08-14T20:00:00Z", 0.814, AssetCondition.NORMAL),
                PoleLuminancePoint("2026-08-15T20:00:00Z", 0.812, AssetCondition.NORMAL),
                PoleLuminancePoint("2026-08-16T20:00:00Z", 0.762, AssetCondition.DIM),
                PoleLuminancePoint("2026-08-17T20:00:00Z", 0.729, AssetCondition.DIM),
                PoleLuminancePoint("2026-08-18T20:00:00Z", 0.706, AssetCondition.DIM),
                PoleLuminancePoint("2026-08-19T20:00:00Z", 0.733, AssetCondition.DIM),
            ),
        runtimeHistory =
            listOf(
                PoleRuntimePoint("2026-08-18", 6.98),
                PoleRuntimePoint("2026-08-19", 6.65),
            ),
        openFaults =
            listOf(
                PoleDetailFault("FAULT-0027", "runtime_decline", "medium", "detected"),
            ),
        recentFrames =
            listOf(
                PoleDetailFrame("FRM-88213", "2026-08-19T12:00:00Z", "/api/v1/frames/FRM-88213/thumbnail"),
            ),
        note = null,
        dimThresholdRatio = 0.8,
    )

private fun sampleDetailNormal() =
    PoleDetail(
        poleId = "POLE-0001",
        segmentId = "SEG-001",
        segmentName = "Tuyến A - Tỉnh Lộ 8",
        lat = 10.970187,
        lng = 106.489639,
        fixtureType = "led_road_lamp",
        powerSource = "grid",
        lampWatt = 100,
        installDate = "2022-03-24",
        warrantyExpiry = "2024-03-24",
        fixtureStatus = AssetCondition.NORMAL,
        statusConfidence = 0.92,
        determinedAt = "2026-08-19T12:00:00Z",
        sourceChannel = "cv",
        hasIotNode = false,
        iotNodeStatus = null,
        iotLastReportAt = null,
        luminanceHistory =
            listOf(
                PoleLuminancePoint("2026-08-13T20:00:00Z", 0.971, AssetCondition.NORMAL),
                PoleLuminancePoint("2026-08-14T20:00:00Z", 0.988, AssetCondition.NORMAL),
                PoleLuminancePoint("2026-08-15T20:00:00Z", 0.953, AssetCondition.NORMAL),
                PoleLuminancePoint("2026-08-16T20:00:00Z", 1.005, AssetCondition.NORMAL),
                PoleLuminancePoint("2026-08-17T20:00:00Z", 0.979, AssetCondition.NORMAL),
                PoleLuminancePoint("2026-08-18T20:00:00Z", 0.991, AssetCondition.NORMAL),
                PoleLuminancePoint("2026-08-19T20:00:00Z", 0.994, AssetCondition.NORMAL),
            ),
        runtimeHistory = emptyList(),
        openFaults = emptyList(),
        recentFrames =
            listOf(
                PoleDetailFrame("FRM-88301", "2026-08-19T12:00:00Z", "/api/v1/frames/FRM-88301/thumbnail"),
            ),
        note = null,
        dimThresholdRatio = 0.8,
    )

private fun sampleDetailOut() =
    PoleDetail(
        poleId = "POLE-0014",
        segmentId = "SEG-001",
        segmentName = "Tuyến A - Tỉnh Lộ 8",
        lat = 10.972274,
        lng = 106.493301,
        fixtureType = "led_road_lamp",
        powerSource = "grid",
        lampWatt = 100,
        installDate = "2021-11-18",
        warrantyExpiry = "2024-11-18",
        fixtureStatus = AssetCondition.OUT,
        statusConfidence = 0.88,
        determinedAt = "2026-08-19T20:00:00Z",
        sourceChannel = "cv",
        hasIotNode = false,
        iotNodeStatus = null,
        iotLastReportAt = null,
        luminanceHistory =
            listOf(
                PoleLuminancePoint("2026-08-13T20:00:00Z", 0.87, AssetCondition.NORMAL),
                PoleLuminancePoint("2026-08-14T20:00:00Z", 0.81, AssetCondition.NORMAL),
                PoleLuminancePoint("2026-08-15T20:00:00Z", 0.74, AssetCondition.DIM),
                PoleLuminancePoint("2026-08-16T20:00:00Z", 0.55, AssetCondition.DIM),
                PoleLuminancePoint("2026-08-17T20:00:00Z", 0.31, AssetCondition.DIM),
                PoleLuminancePoint("2026-08-18T20:00:00Z", 0.08, AssetCondition.OUT),
                PoleLuminancePoint("2026-08-19T20:00:00Z", 0.0, AssetCondition.OUT),
            ),
        runtimeHistory = emptyList(),
        openFaults =
            listOf(
                PoleDetailFault("FAULT-0031", "no_light_output", "high", "detected"),
            ),
        recentFrames = emptyList(),
        note = null,
        dimThresholdRatio = 0.8,
    )

@Preview(showBackground = true)
@Composable
private fun PoleDetailScreenLoadingPreview() {
    PoleDetailScreen(uiState = PoleDetailUiState.Loading, onBack = {})
}

@Preview(name = "Success - Dim", showBackground = true, heightDp = 1400)
@Composable
private fun PoleDetailScreenDimPreview() {
    PoleDetailScreen(uiState = PoleDetailUiState.Success(detail = sampleDetailDim()), onBack = {})
}

@Preview(name = "Success - Normal", showBackground = true, heightDp = 1200)
@Composable
private fun PoleDetailScreenNormalPreview() {
    PoleDetailScreen(uiState = PoleDetailUiState.Success(detail = sampleDetailNormal()), onBack = {})
}

@Preview(name = "Success - Out", showBackground = true, heightDp = 1300)
@Composable
private fun PoleDetailScreenOutPreview() {
    PoleDetailScreen(uiState = PoleDetailUiState.Success(detail = sampleDetailOut()), onBack = {})
}

@Preview(showBackground = true)
@Composable
private fun PoleDetailScreenEmptyPreview() {
    PoleDetailScreen(uiState = PoleDetailUiState.Empty, onBack = {})
}

@Preview(showBackground = true)
@Composable
private fun PoleDetailScreenErrorPreview() {
    PoleDetailScreen(uiState = PoleDetailUiState.Error(message = "Không tải được dữ liệu"), onBack = {})
}
