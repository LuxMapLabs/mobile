package com.luxmap.feature.workorder.ui.detail.sections

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.Dimens
import com.luxmap.core.theme.LuxTheme
import com.luxmap.core.theme.Spacing
import com.luxmap.core.theme.WorkOrderStatus
import com.luxmap.core.theme.badgeColors
import com.luxmap.core.ui.components.LuxCard
import com.luxmap.core.ui.components.LuxCollapsibleSection
import com.luxmap.core.ui.components.LuxListItem
import com.luxmap.core.ui.components.PoleIdentificationDetails
import com.luxmap.core.ui.components.StatusBadge
import com.luxmap.feature.workorder.polegps.data.AttachmentStatus
import com.luxmap.feature.workorder.polegps.data.CorridorCheck
import com.luxmap.feature.workorder.polegps.data.MeasurementSource
import com.luxmap.feature.workorder.polegps.data.POLE_SHIFT_WARNING_METRES
import com.luxmap.feature.workorder.polegps.data.PoleGpsAttachment
import com.luxmap.feature.workorder.polegps.data.PoleMeasurement
import com.luxmap.feature.workorder.polegps.data.PoleReference
import com.luxmap.feature.workorder.polegps.data.ROUTE_CORRIDOR_METRES
import com.luxmap.feature.workorder.polegps.data.keepsPosition
import com.luxmap.feature.workorder.polegps.data.poleShiftMetres
import com.luxmap.feature.workorder.polegps.ui.corridorListLabel
import com.luxmap.feature.workorder.polegps.ui.measure.label
import com.luxmap.feature.workorder.polegps.ui.outsideCorridorLabel
import com.luxmap.feature.workorder.polegps.ui.poleShiftLabel
import com.luxmap.feature.workorder.ui.detail.PoleGpsOutsidePole
import com.luxmap.feature.workorder.ui.detail.PoleGpsReportSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

internal const val POLE_GPS_REPORT_OVERVIEW_TAG = "pole_gps_report_overview"

internal fun poleGpsRowTag(poleId: String) = "pole_gps_row_$poleId"

data class PoleFocusRequest(val poleId: String, val serial: Int)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PoleGpsSection(
    attachments: List<PoleGpsAttachment>,
    references: List<PoleReference>,
    measurements: List<PoleMeasurement>,
    canCapture: Boolean,
    showReport: Boolean,
    summary: PoleGpsReportSummary,
    reportNote: String,
    locked: Boolean,
    onOpenPdf: (String) -> Unit,
    onMeasurePole: (String) -> Unit,
    onRetryAttachment: (String) -> Unit,
    onReportNoteChanged: (String) -> Unit,
    onAttachmentFeedback: (String) -> Unit,
    onOpenMap: (poleId: String, lat: Double?, lng: Double?, isProposed: Boolean) -> Unit = { _, _, _, _ -> },
    focusRequest: PoleFocusRequest? = null,
    onShowPole: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingDownload by remember { mutableStateOf<PoleGpsAttachment?>(null) }
    val saveLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
            val localPath = pendingDownload?.localPath
            pendingDownload = null
            if (uri != null && localPath != null) {
                scope.launch {
                    val saved =
                        withContext(Dispatchers.IO) {
                            runCatching {
                                checkNotNull(context.contentResolver.openOutputStream(uri)).use { output ->
                                    File(localPath).inputStream().use { it.copyTo(output) }
                                }
                            }.isSuccess
                        }
                    val message = if (saved) "Đã lưu file vào thiết bị" else "Không lưu được file"
                    onAttachmentFeedback(message)
                }
            }
        }
    val codes = references.associate { it.poleId to it.displayCode }

    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xl)) {
        if (attachments.isNotEmpty()) {
            LuxCollapsibleSection(
                title = "Tệp đính kèm",
                summary = "${attachments.size} tệp PDF",
                expandOn =
                    attachments
                        .filter { it.status == AttachmentStatus.FAILED }
                        .map { it.attachmentId }
                        .toSet()
                        .takeIf { it.isNotEmpty() },
                contentPadding = PaddingValues(bottom = Spacing.xs),
                modifier = Modifier.fillMaxWidth(),
            ) {
                attachments.forEachIndexed { index, attachment ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    PdfAttachmentItem(
                        attachment = attachment,
                        onOpen = { onOpenPdf(attachment.attachmentId) },
                        onRetry = { onRetryAttachment(attachment.attachmentId) },
                        onDownload = {
                            pendingDownload = attachment
                            saveLauncher.launch(attachment.fileName)
                        },
                    )
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            CountedSectionHeader(
                title = "Cột đèn",
                count = "${summary.includedCount}/${summary.assignedPoleIds.size} trong báo cáo",
            )
            if (canCapture) {
                PoleGpsReportOverview(summary = summary, codes = codes, onShowPole = onShowPole)
            }
            if (measurements.any { it.source == MeasurementSource.SERVER }) {
                Text(
                    "Cột đã báo trước sẽ được gửi lại với vị trí cũ. " +
                        "Chỉ cần đo lại cột Quản lý yêu cầu.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ListCard {
                references.forEachIndexed { index, reference ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    val measurement = measurements.firstOrNull { it.poleId == reference.poleId }
                    val requester = remember { BringIntoViewRequester() }
                    LaunchedEffect(focusRequest) {
                        if (focusRequest?.poleId == reference.poleId) requester.bringIntoView()
                    }
                    PoleGpsItem(
                        reference = reference,
                        measurement = measurement,
                        missingPhoto = reference.poleId in summary.missingPhotoPoleIds,
                        reportStatus = if (canCapture) summary.reportStatus(reference.poleId) else null,
                        highlighted = focusRequest?.poleId == reference.poleId,
                        modifier =
                            Modifier
                                .testTag(poleGpsRowTag(reference.poleId))
                                .bringIntoViewRequester(requester),
                        canCapture = canCapture,
                        onOpenMap = {
                            val lat = measurement?.lat
                            val lng = measurement?.lng
                            val keeps = measurement?.keepsPosition(reference.mayKeepPosition) == true
                            when {
                                !keeps && lat != null && lng != null -> {
                                    onOpenMap(reference.poleId, lat, lng, true)
                                }
                                else -> onOpenMap(reference.poleId, reference.lat, reference.lng, false)
                            }
                        },
                        onMeasure = { onMeasurePole(reference.poleId) },
                    )
                }
            }
        }
        if (showReport) {
            ReportNoteField(
                title = "Báo cáo",
                value = reportNote,
                onValueChange = onReportNoteChanged,
                placeholder = "VD: Đã đo xong các cột, 1 cột chưa bắt được tín hiệu GPS",
                locked = locked,
            )
        }
    }
}

@Composable
private fun ListCard(content: @Composable () -> Unit) {
    LuxCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = Spacing.xs)) {
        content()
    }
}

@Composable
private fun PdfAttachmentItem(
    attachment: PoleGpsAttachment,
    onOpen: () -> Unit,
    onRetry: () -> Unit,
    onDownload: () -> Unit,
) {
    val (supporting, onTap) =
        when (attachment.status) {
            AttachmentStatus.READY -> "Chạm để xem" to onOpen
            AttachmentStatus.FAILED -> "Tải lỗi. Chạm để thử lại." to onRetry
            AttachmentStatus.DOWNLOADING -> "Đang tải…" to null
            AttachmentStatus.PENDING -> "Chờ tải" to null
        }
    LuxListItem(
        headline = attachment.fileName,
        supporting = supporting,
        leadingIcon = Icons.Rounded.Description,
        onClick = onTap,
        showChevron = false,
        trailing =
            if (attachment.status == AttachmentStatus.READY) {
                {
                    IconButton(onClick = onDownload) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Tải file ${attachment.fileName} về máy",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            } else {
                null
            },
    )
}

@Composable
private fun PoleGpsItem(
    reference: PoleReference,
    measurement: PoleMeasurement?,
    missingPhoto: Boolean,
    reportStatus: PoleReportStatus?,
    highlighted: Boolean,
    canCapture: Boolean,
    onOpenMap: () -> Unit,
    onMeasure: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val oldPosition =
        if (reference.lat != null && reference.lng != null) {
            "%.6f, %.6f".format(Locale.ROOT, reference.lat, reference.lng)
        } else {
            "Chưa có"
        }
    Column(
        modifier
            .then(
                if (highlighted) {
                    Modifier.border(2.dp, LuxTheme.colors.focusRing, MaterialTheme.shapes.small)
                } else {
                    Modifier
                },
            )
            .padding(bottom = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        LuxListItem(
            headline = reference.displayCode,
            leadingIcon = Icons.Rounded.LocationOn,
            onClick = onOpenMap,
            showChevron = false,
            trailing =
                if (canCapture) {
                    {
                        if (measurement == null || missingPhoto) {
                            FilledTonalButton(
                                onClick = onMeasure,
                                contentPadding = PaddingValues(horizontal = Spacing.sm, vertical = 0.dp),
                                modifier = Modifier.heightIn(min = Dimens.minTouchTarget),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CameraAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(modifier = Modifier.width(Spacing.xs))
                                Text("Đo GPS", style = MaterialTheme.typography.labelSmall)
                            }
                        } else {
                            IconButton(
                                onClick = onMeasure,
                                modifier = Modifier.size(Dimens.minTouchTarget),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Replay,
                                    contentDescription = "Đo lại GPS cột ${reference.displayCode}",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                } else {
                    null
                },
        )
        val measured = measurement != null && !missingPhoto
        val badgeText =
            when {
                reportStatus != null -> reportStatus.label
                canCapture && measurement == null -> "Chưa chụp"
                measurement != null && missingPhoto -> "Thiếu ảnh"
                measurement?.source == MeasurementSource.DEVICE -> "Đã đo"
                measurement?.source == MeasurementSource.SERVER -> "Đã báo trước"
                else -> "Chưa bắt đầu"
            }
        val badgeColors =
            if (reportStatus != null) {
                if (reportStatus.ready) WorkOrderStatus.VERIFIED.badgeColors() else WorkOrderStatus.OPEN.badgeColors()
            } else if (canCapture) {
                if (measured && measurement?.source == MeasurementSource.DEVICE) {
                    WorkOrderStatus.VERIFIED.badgeColors()
                } else {
                    WorkOrderStatus.OPEN.badgeColors()
                }
            } else if (measured) {
                WorkOrderStatus.VERIFIED.badgeColors()
            } else {
                WorkOrderStatus.OPEN.badgeColors()
            }
        StatusBadge(
            text = badgeText,
            colors = badgeColors,
            modifier = Modifier.padding(horizontal = Spacing.lg),
        )
        val keeps = measurement?.keepsPosition(reference.mayKeepPosition) == true
        reference.identification?.let { item ->
            PoleIdentificationDetails(
                poleId = reference.poleId,
                displayCode = reference.displayCode,
                position = reference.position,
                segmentId = item.segmentId,
                segmentLabel = item.segmentLabel,
                note = item.note,
                fixtureType = item.fixtureType,
                lampWatt = item.lampWatt,
                lampCount = item.lampCount,
                fixtureCount = item.fixtureCount,
                nearSensitivePoi = item.nearSensitivePoi,
                lat = measurement?.lat?.takeUnless { keeps } ?: reference.lat,
                lng = measurement?.lng?.takeUnless { keeps } ?: reference.lng,
                onOpenMap = onOpenMap,
                modifier = Modifier.padding(horizontal = Spacing.lg),
            )
        }
        Text(
            "GPS cũ: $oldPosition",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Spacing.lg),
        )
        measurement?.let {
            Text(
                if (keeps || it.lat == null || it.lng == null) {
                    "Giữ vị trí cũ, chỉ ghi trạng thái đèn"
                } else {
                    "GPS đã ghi nhận: %.6f, %.6f".format(Locale.ROOT, it.lat, it.lng)
                },
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = Spacing.lg),
            )
            if (reference.acceptsLampState) {
                Text(
                    "Trạng thái đèn: ${it.observedLampState.label()}",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = Spacing.lg),
                )
            }
            if (!keeps) {
                poleShiftMetres(reference.lat, reference.lng, it.lat, it.lng)?.let { shift ->
                    CheckLine(poleShiftLabel(shift), warn = shift > POLE_SHIFT_WARNING_METRES)
                }
                corridorListLabel(it.corridor)?.let { label ->
                    CheckLine(label, warn = it.corridor is CorridorCheck.Outside)
                }
            }
        }
    }
}

@Composable
private fun CheckLine(
    label: String,
    warn: Boolean,
) {
    Row(
        modifier = Modifier.padding(horizontal = Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        if (warn) {
            Icon(
                imageVector = Icons.Rounded.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = if (warn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

internal enum class PoleReportStatus(val label: String, val ready: Boolean) {
    NOT_INCLUDED("Chưa đo", false),
    MISSING_PHOTO("Thiếu ảnh", false),
    UNVERIFIED_PHOTO("Chưa xác minh ảnh", false),
    NEW("Đã đo", true),
    RETAINED("Giữ từ lần trước", true),
}

internal fun PoleGpsReportSummary.reportStatus(poleId: String): PoleReportStatus =
    when (poleId) {
        in missingPhotoPoleIds -> PoleReportStatus.MISSING_PHOTO
        in unverifiedPhotoPoleIds -> PoleReportStatus.UNVERIFIED_PHOTO
        in newPoleIds -> PoleReportStatus.NEW
        in retainedPoleIds -> PoleReportStatus.RETAINED
        else -> PoleReportStatus.NOT_INCLUDED
    }

internal fun poleCountLabel(count: Int) = "$count cột"

internal fun absentPolesNotice(count: Int) = "$count cột chưa đo sẽ vắng trong lần nộp này."

@Composable
internal fun PoleGpsReportRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = Dimens.minTouchTarget)
                .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(value, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun PoleGpsReportOverview(
    summary: PoleGpsReportSummary,
    codes: Map<String, String>,
    onShowPole: (String) -> Unit,
) {
    fun code(poleId: String) = codes[poleId] ?: poleId
    LuxCard(
        modifier = Modifier.fillMaxWidth().testTag(POLE_GPS_REPORT_OVERVIEW_TAG),
        contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.sm),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text("Kiểm tra trước khi nộp", style = MaterialTheme.typography.titleMedium)
            PoleGpsReportRow("Cập nhật vị trí", poleCountLabel(summary.movedPoleIds.size))
            PoleGpsReportRow("Giữ vị trí cũ", poleCountLabel(summary.keptPositionPoleIds.size))
            if (summary.retainedPoleIds.isNotEmpty()) {
                PoleGpsReportRow("Giữ từ lần trước", poleCountLabel(summary.retainedPoleIds.size))
            }
            PoleGpsReportRow("Chưa đưa vào báo cáo", poleCountLabel(summary.notIncludedPoleIds.size))
            if (summary.notIncludedPoleIds.isNotEmpty()) {
                Text(
                    absentPolesNotice(summary.notIncludedPoleIds.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (summary.missingPhotoPoleIds.isNotEmpty()) {
                Text(
                    "Thiếu ảnh: " + summary.missingPhotoPoleIds.joinToString(", ") { code(it) },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (summary.unverifiedPhotoPoleIds.isNotEmpty()) {
                Text(
                    "Chưa xác minh ảnh: " + summary.unverifiedPhotoPoleIds.joinToString(", ") { code(it) } +
                        ". Cần có mạng để kiểm tra ảnh đã nộp.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LuxTheme.colors.warning,
                )
            }
            PoleGpsOutsideList(summary.outsideCorridor, codes, onShowPole)
        }
    }
}

@Composable
internal fun PoleGpsOutsideList(
    outside: List<PoleGpsOutsidePole>,
    codes: Map<String, String>,
    onShowPole: (String) -> Unit,
) {
    if (outside.isEmpty()) return
    Column {
        Text(
            "Ngoài hành lang ${"%.0f".format(Locale.ROOT, ROUTE_CORRIDOR_METRES)} m",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.error,
        )
        outside.forEach { pole ->
            val code = codes[pole.poleId] ?: pole.poleId
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    outsideCorridorLabel(code, pole.distanceM),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = { onShowPole(pole.poleId) },
                    modifier =
                        Modifier
                            .heightIn(min = Dimens.minTouchTarget)
                            .semantics { contentDescription = "Xem cột $code" },
                ) {
                    Text("Xem", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
