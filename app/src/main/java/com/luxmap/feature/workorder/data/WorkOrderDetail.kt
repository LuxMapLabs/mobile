package com.luxmap.feature.workorder.data

import com.luxmap.feature.workorder.data.dto.IotInspectionReportDto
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
    val inspectionReports: List<IotInspectionReport> = emptyList(),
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

data class IotInspectionReport(
    val reportId: String,
    val workOrderId: String,
    val faultId: String,
    val revision: Int,
    val communeId: String,
    val diagnosis: String,
    val diagnosisNote: String,
    val status: String,
    val reportedBy: String,
    val reportedAt: Instant,
    val serverId: String? = null,
    val nodeId: String? = null,
    val feederId: String? = null,
    val cabinetId: String? = null,
    val anomalyCode: String,
    val supersededAt: Instant? = null,
    val completedAt: Instant? = null,
    val completedBy: String? = null,
    val completionNote: String? = null,
    val evidenceUrl: String,
)

val ELECTRICAL_IOT_ANOMALY_CODES: Set<String> =
    setOf("current_drop", "current_when_off", "voltage_loss", "voltage_deviation")

const val DIAGNOSIS_CIRCUIT_FAULT = "circuit_fault"
const val DIAGNOSIS_IOT_MEASUREMENT_FAULT = "iot_measurement_fault"
const val MAX_DIAGNOSIS_NOTE_LENGTH = 2000

fun WorkOrderFaultDetail.isElectricalIot(): Boolean = iotAnomalyCode in ELECTRICAL_IOT_ANOMALY_CODES

fun electricalIotDiagnosisFor(outcome: String?): String? =
    when (outcome) {
        "fault_present" -> DIAGNOSIS_CIRCUIT_FAULT
        "fault_absent" -> DIAGNOSIS_IOT_MEASUREMENT_FAULT
        else -> null
    }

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
        inspectionReports = inspectionReports.map { it.toIotInspectionReport() },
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

private fun IotInspectionReportDto.toIotInspectionReport() =
    IotInspectionReport(
        reportId = reportId,
        workOrderId = workOrderId,
        faultId = faultId,
        revision = revision,
        communeId = communeId,
        diagnosis = diagnosis,
        diagnosisNote = diagnosisNote,
        status = status,
        reportedBy = reportedBy,
        reportedAt = OffsetDateTime.parse(reportedAt).toInstant(),
        serverId = serverId,
        nodeId = nodeId,
        feederId = feederId,
        cabinetId = cabinetId,
        anomalyCode = anomalyCode,
        supersededAt = supersededAt?.let { runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull() },
        completedAt = completedAt?.let { runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull() },
        completedBy = completedBy,
        completionNote = completionNote,
        evidenceUrl = evidenceUrl,
    )
