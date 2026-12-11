package com.luxmap.feature.workorder.data

import com.luxmap.feature.workorder.data.dto.WorkOrderDetailDto
import com.luxmap.feature.workorder.data.dto.WorkOrderFaultDetailDto
import com.luxmap.feature.workorder.data.dto.WorkOrderPoleLampReportDto
import com.luxmap.feature.workorder.data.dto.WorkOrderPoleLocationDto
import java.time.Instant
import java.time.OffsetDateTime

data class WorkOrderDetail(
    val workOrderId: String,
    val title: String,
    val woStatus: String,
    val taskKind: String,
    val dueDate: String?,
    val scheduledDate: String?,
    val note: String?,
    val reviewNote: String? = null,
    val reportNote: String? = null,
    val materialsNote: String? = null,
    val materialsUsed: String? = null,
    val allowedActions: List<String>,
    val cancellationRequestStatus: String = "none",
    val cancellationRequestNote: String? = null,
    val cancellationRejectNote: String? = null,
    val faults: List<WorkOrderFaultDetail>,
    val poleIds: List<String> = emptyList(),
    val segmentId: String? = null,
    val attachments: List<WorkOrderAttachment> = emptyList(),
    val poleLocations: List<WorkOrderPoleLocation> = emptyList(),
    val gpsOptionalPoleIds: List<String> = emptyList(),
    val assetTargets: List<WorkOrderAssetTarget> = emptyList(),
    val assignedAt: Instant? = null,
    val fixtureChanges: List<WorkOrderFixtureChange> = emptyList(),
    // Started on this device without signal: the start is queued and sent when the network
    // returns. The order is shown as in progress meanwhile.
    val startPendingSync: Boolean = false,
    val startFailed: Boolean = false,
    val updatedAt: String? = null,
    val isStale: Boolean = false,
)

data class WorkOrderFixtureChange(
    val poleId: String,
    val action: String,
    val replacedOn: String?,
    val manufacturer: String?,
    val lampModel: String?,
    val lampCode: String?,
    val lampWatt: Int?,
    val lampCount: Int?,
    val warrantyMonths: Int?,
    val labelPhotoMissingReason: String?,
    val note: String?,
    val newFixtureId: String?,
    val fixtureMissing: Boolean,
)

data class WorkOrderAssetTarget(
    val assetKind: String,
    val assetId: String,
)

data class WorkOrderAttachment(
    val attachmentId: String,
    val fileName: String,
    val byteCount: Long,
    val uploadedAt: Instant,
    val downloadUrl: String,
)

// lat and lng are null for a lamp-only report (PG-24): the pole keeps the position it already had.
data class WorkOrderPoleLocation(
    val poleId: String,
    val lat: Double?,
    val lng: Double?,
    val accuracyM: Double?,
    val capturedAt: Instant,
    val observedLampState: String? = null,
)

data class WorkOrderFaultDetail(
    val faultId: String,
    val poleId: String?,
    val lat: Double,
    val lng: Double,
    val faultType: String,
    val faultStatus: String,
    val severity: String,
    val inspectionOutcome: String?,
    val originNodeId: String? = null,
    val feederId: String? = null,
    val cabinetId: String? = null,
    val iotAnomalyCode: String? = null,
)

fun WorkOrderFaultDetail.hasLocation(): Boolean = lat != 0.0 || lng != 0.0

fun WorkOrderDetailDto.toWorkOrderDetail(): WorkOrderDetail =
    WorkOrderDetail(
        workOrderId = workOrderId,
        updatedAt = updatedAt,
        title = title,
        woStatus = woStatus,
        taskKind = taskKind,
        dueDate = dueDate,
        scheduledDate = scheduledDate,
        note = note,
        reviewNote = reviewNote,
        reportNote = reportNote,
        materialsNote = materialsNote,
        materialsUsed = materialsUsed,
        allowedActions = allowedActions,
        cancellationRequestStatus = cancellationRequestStatus,
        cancellationRequestNote = cancellationRequestNote,
        cancellationRejectNote = cancellationRejectNote,
        faults = faults.map { it.toWorkOrderFaultDetail() },
        poleIds = poleIds,
        segmentId = segmentId,
        attachments =
            attachments.map {
                WorkOrderAttachment(
                    it.attachmentId,
                    it.fileName,
                    it.byteCount,
                    OffsetDateTime.parse(it.uploadedAt).toInstant(),
                    it.downloadUrl,
                )
            },
        poleLocations = reportedPoleLocations(),
        gpsOptionalPoleIds = gpsOptionalPoleIds,
        assetTargets = assetTargets.map { WorkOrderAssetTarget(it.assetKind, it.assetId) },
        assignedAt = assignedAt?.let { runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull() },
        fixtureChanges =
            fixtureChanges.map {
                WorkOrderFixtureChange(
                    poleId = it.poleId,
                    action = it.action,
                    replacedOn = it.replacedOn,
                    manufacturer = it.manufacturer,
                    lampModel = it.lampModel,
                    lampCode = it.lampCode,
                    lampWatt = it.lampWatt,
                    lampCount = it.lampCount,
                    warrantyMonths = it.warrantyMonths,
                    labelPhotoMissingReason = it.labelPhotoMissingReason,
                    note = it.note,
                    newFixtureId = it.newFixtureId,
                    fixtureMissing = it.fixtureMissing,
                )
            },
    )

// Every pole the server holds a report for: with a position, or with the lamp state only (PG-24).
internal fun WorkOrderDetailDto.reportedPoleLocations(): List<WorkOrderPoleLocation> =
    poleLocations.map { it.toWorkOrderPoleLocation() } + poleLampReports.map { it.toWorkOrderPoleLocation() }

internal fun WorkOrderPoleLocationDto.toWorkOrderPoleLocation() =
    WorkOrderPoleLocation(poleId, lat, lng, accuracyM, OffsetDateTime.parse(capturedAt).toInstant(), observedLampState)

internal fun WorkOrderPoleLampReportDto.toWorkOrderPoleLocation() =
    WorkOrderPoleLocation(poleId, null, null, null, OffsetDateTime.parse(capturedAt).toInstant(), observedLampState)

private fun WorkOrderFaultDetailDto.toWorkOrderFaultDetail() =
    WorkOrderFaultDetail(
        faultId = faultId,
        poleId = poleId,
        lat = location.lat,
        lng = location.lng,
        faultType = faultType,
        faultStatus = faultStatus,
        severity = severity,
        inspectionOutcome = inspectionOutcome,
        originNodeId = originNodeId,
        feederId = feederId,
        cabinetId = cabinetId,
        iotAnomalyCode = iotAnomalyCode,
    )
