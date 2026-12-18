package com.luxmap.feature.workorder.ui.detail.sections

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.luxmap.core.common.poleLampLabel
import com.luxmap.core.common.polePositionLabel
import com.luxmap.core.theme.AssetCondition
import com.luxmap.core.theme.Dimens
import com.luxmap.core.theme.LuxTheme
import com.luxmap.core.theme.Spacing
import com.luxmap.core.theme.WorkOrderStatus
import com.luxmap.core.theme.badgeColors
import com.luxmap.core.ui.components.LuxActionPair
import com.luxmap.core.ui.components.LuxCard
import com.luxmap.core.ui.components.LuxCollapsibleSection
import com.luxmap.core.ui.components.LuxListItem
import com.luxmap.core.ui.components.LuxOutlineButton
import com.luxmap.core.ui.components.LuxTextButton
import com.luxmap.core.ui.components.StatusBadge
import com.luxmap.core.ui.icons.LuxIcons
import com.luxmap.feature.workorder.polegps.data.AttachmentStatus
import com.luxmap.feature.workorder.polegps.data.CorridorCheck
import com.luxmap.feature.workorder.polegps.data.MeasurementSource
import com.luxmap.feature.workorder.polegps.data.ObservedLampState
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

@OptIn(ExperimentalLayoutApi::class)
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
    val keeps = measurement?.keepsPosition(reference.mayKeepPosition) == true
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
    val ident = reference.identification
    val metaLine =
        listOfNotNull(
            polePositionLabel(reference.position, ident?.segmentLabel ?: ident?.segmentId),
            ident?.let { poleLampLabel(it.fixtureType, it.lampWatt, it.lampCount, it.fixtureCount) },
        ).joinToString(" · ")
    val photoFile = measurement?.photoFilePath?.let(::File)?.takeIf { it.exists() }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .then(
                    if (highlighted) {
                        Modifier.border(2.dp, LuxTheme.colors.focusRing, MaterialTheme.shapes.small)
                    } else {
                        Modifier
                    },
                )
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            if (photoFile != null) {
                AsyncImage(
                    model = photoFile,
                    contentDescription = "Ảnh cột ${reference.displayCode}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(48.dp).clip(MaterialTheme.shapes.small),
                )
            } else {
                Box(
                    modifier =
                        Modifier
                            .size(44.dp)
                            .background(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.shapes.small),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = LuxIcons.MapPin,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Text(text = reference.displayCode, style = MaterialTheme.typography.titleMedium)
                if (metaLine.isNotEmpty()) {
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            StatusBadge(text = badgeText, colors = badgeColors)
        }

        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.small)
                    .padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            GpsCoordRow(label = "GPS cũ", value = oldPosition)
            if (measurement != null) {
                val newPosText =
                    if (keeps || measurement.lat == null || measurement.lng == null) {
                        "Giữ vị trí cũ (chỉ báo trạng thái đèn)"
                    } else {
                        "%.6f, %.6f".format(Locale.ROOT, measurement.lat, measurement.lng)
                    }
                GpsCoordRow(label = "GPS mới", value = newPosText, emphasize = true)
            }
            if (measurement != null && reference.acceptsLampState) {
                val lampCondition =
                    when (measurement.observedLampState) {
                        ObservedLampState.ON -> AssetCondition.NORMAL
                        ObservedLampState.OFF -> AssetCondition.OUT
                        null -> AssetCondition.UNKNOWN
                    }
                val lampIcon =
                    when (measurement.observedLampState) {
                        ObservedLampState.ON -> LuxIcons.Lightbulb
                        ObservedLampState.OFF -> LuxIcons.LightbulbOff
                        null -> LuxIcons.CircleHelp
                    }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(top = Spacing.xxs),
                ) {
                    StatusBadge(
                        text = "Đèn: ${measurement.observedLampState.label()}",
                        colors = lampCondition.badgeColors(),
                        icon = lampIcon,
                    )
                    if (ident?.nearSensitivePoi == true) {
                        StatusBadge(text = "Gần trường/cầu", colors = LuxTheme.status.kind)
                    }
                }
            } else if (ident?.nearSensitivePoi == true) {
                StatusBadge(text = "Gần trường/cầu", colors = LuxTheme.status.kind)
            }
        }

        if (measurement != null && !keeps) {
            val shift = poleShiftMetres(reference.lat, reference.lng, measurement.lat, measurement.lng)
            val corridor = corridorListLabel(measurement.corridor)
            val warnShift = shift != null && shift > POLE_SHIFT_WARNING_METRES
            val warnCorridor = measurement.corridor is CorridorCheck.Outside
            if (shift != null || corridor != null) {
                val hasWarning = warnShift || warnCorridor
                Surface(
                    color =
                        if (hasWarning) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                    ) {
                        if (shift != null) {
                            CheckLine(poleShiftLabel(shift), warn = warnShift)
                        }
                        if (corridor != null) {
                            CheckLine(corridor, warn = warnCorridor)
                        }
                    }
                }
            }
        }

        if (canCapture) {
            LuxActionPair(
                secondary = { btnMod ->
                    LuxOutlineButton(
                        text = "Xem bản đồ",
                        leadingIcon = LuxIcons.MapPin,
                        onClick = onOpenMap,
                        modifier = btnMod,
                    )
                },
                primary = { btnMod ->
                    if (measurement == null || missingPhoto) {
                        FilledTonalButton(
                            onClick = onMeasure,
                            shape = MaterialTheme.shapes.medium,
                            colors =
                                ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                ),
                            modifier = btnMod.heightIn(min = Dimens.minTouchTarget),
                        ) {
                            Icon(
                                imageVector = LuxIcons.Camera,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(Spacing.sm))
                            Text("Đo GPS", style = MaterialTheme.typography.labelLarge)
                        }
                    } else {
                        LuxOutlineButton(
                            text = "Đo lại",
                            leadingIcon = LuxIcons.RefreshCw,
                            contentColor = MaterialTheme.colorScheme.primary,
                            onClick = onMeasure,
                            modifier =
                                btnMod.semantics {
                                    contentDescription = "Đo lại GPS cột ${reference.displayCode}"
                                },
                        )
                    }
                },
            )
        } else {
            LuxOutlineButton(
                text = "Xem bản đồ",
                leadingIcon = LuxIcons.MapPin,
                onClick = onOpenMap,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun GpsCoordRow(
    label: String,
    value: String,
    emphasize: Boolean = false,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(64.dp),
        )
        Text(
            text = value,
            style = if (emphasize) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodySmall,
            color = if (emphasize) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CheckLine(
    label: String,
    warn: Boolean,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        if (warn) {
            Icon(
                imageVector = LuxIcons.TriangleAlert,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color =
                if (warn) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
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
                    imageVector = LuxIcons.TriangleAlert,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    outsideCorridorLabel(code, pole.distanceM),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                LuxTextButton(
                    text = "Xem",
                    onClick = { onShowPole(pole.poleId) },
                    modifier = Modifier.semantics { contentDescription = "Xem cột $code" },
                )
            }
        }
    }
}
