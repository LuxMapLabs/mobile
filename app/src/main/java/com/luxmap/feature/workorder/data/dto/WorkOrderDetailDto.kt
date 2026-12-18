package com.luxmap.feature.workorder.data.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class WorkOrderDetailDto(
    @SerialName("work_order_id") val workOrderId: String,
    val title: String,
    @SerialName("task_kind") val taskKind: String,
    @SerialName("wo_status") val woStatus: String,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("due_date") val dueDate: String? = null,
    @SerialName("scheduled_date") val scheduledDate: String? = null,
    val note: String? = null,
    @SerialName("review_note") val reviewNote: String? = null,
    @SerialName("report_note") val reportNote: String? = null,
    @SerialName("materials_used") val materialsUsed: String? = null,
    @SerialName("allowed_actions") val allowedActions: List<String> = emptyList(),
    @SerialName("cancellation_request_status") val cancellationRequestStatus: String = "none",
    @SerialName("cancellation_request_note") val cancellationRequestNote: String? = null,
    @SerialName("cancellation_requested_at") val cancellationRequestedAt: String? = null,
    @SerialName("cancellation_reject_note") val cancellationRejectNote: String? = null,
    @SerialName("cancellation_rejected_at") val cancellationRejectedAt: String? = null,
    val faults: List<WorkOrderFaultDetailDto> = emptyList(),
    @SerialName("pole_ids") val poleIds: List<String> = emptyList(),
    @SerialName("segment_id") val segmentId: String? = null,
    val attachments: List<WorkOrderAttachmentDto> = emptyList(),
    @SerialName("pole_locations") val poleLocations: List<WorkOrderPoleLocationDto> = emptyList(),
    @SerialName("lamp_state_pole_ids") val lampStatePoleIds: List<String> = emptyList(),
    // PG-24: poles that had a position when the order was created. They are reported with their lamp state only.
    @SerialName("gps_optional_pole_ids") val gpsOptionalPoleIds: List<String> = emptyList(),
    @SerialName("pole_lamp_reports") val poleLampReports: List<WorkOrderPoleLampReportDto> = emptyList(),
    @SerialName("asset_targets") val assetTargets: List<AssetTargetDto> = emptyList(),
    @SerialName("maintenance_ids") val maintenanceIds: List<String> = emptyList(),
    @SerialName("assigned_at") val assignedAt: String? = null,
    @SerialName("fixture_changes") val fixtureChanges: List<WorkOrderFixtureChangeDto> = emptyList(),
    @SerialName("inspection_reports") val inspectionReports: List<IotInspectionReportDto> = emptyList(),
)

@Serializable
data class WorkOrderFaultDetailDto(
    @SerialName("fault_id") val faultId: String,
    @SerialName("pole_id") val poleId: String? = null,
    val location: WorkOrderFaultLocationDto,
    @SerialName("fault_type") val faultType: String,
    @SerialName("fault_status") val faultStatus: String,
    val severity: String,
    @SerialName("inspection_outcome") val inspectionOutcome: String? = null,
    @SerialName("origin_node_id") val originNodeId: String? = null,
    @SerialName("feeder_id") val feederId: String? = null,
    @SerialName("cabinet_id") val cabinetId: String? = null,
    @SerialName("iot_anomaly_code") val iotAnomalyCode: String? = null,
)

@Serializable
data class WorkOrderFaultLocationDto(
    val lat: Double,
    val lng: Double,
)

@Serializable
data class WorkOrderAttachmentDto(
    @SerialName("attachment_id") val attachmentId: String,
    @SerialName("file_name") val fileName: String,
    @SerialName("byte_count") val byteCount: Long,
    @SerialName("uploaded_at") val uploadedAt: String,
    @SerialName("download_url") val downloadUrl: String,
)

@Serializable
data class WorkOrderPoleLocationDto(
    @SerialName("pole_id") val poleId: String,
    val lat: Double,
    val lng: Double,
    @SerialName("accuracy_m") val accuracyM: Double? = null,
    @SerialName("captured_at") val capturedAt: String,
    @SerialName("observed_lamp_state") val observedLampState: String? = null,
)

// PG-24: a pole reported with its lamp state only. Its position is the one it already had.
@Serializable
data class WorkOrderPoleLampReportDto(
    @SerialName("pole_id") val poleId: String,
    @SerialName("captured_at") val capturedAt: String,
    @SerialName("observed_lamp_state") val observedLampState: String,
)

@Serializable
data class PoleCoordinateDto(
    val lat: Double,
    val lng: Double,
)

@Serializable
data class IotInspectionReportDto(
    @SerialName("report_id") val reportId: String,
    @SerialName("work_order_id") val workOrderId: String,
    @SerialName("fault_id") val faultId: String,
    val revision: Int,
    @SerialName("commune_id") val communeId: String,
    val diagnosis: String,
    @SerialName("diagnosis_note") val diagnosisNote: String,
    val status: String,
    @SerialName("reported_by") val reportedBy: String,
    @SerialName("reported_at") val reportedAt: String,
    @SerialName("server_id") val serverId: String? = null,
    @SerialName("node_id") val nodeId: String? = null,
    @SerialName("feeder_id") val feederId: String? = null,
    @SerialName("cabinet_id") val cabinetId: String? = null,
    @SerialName("anomaly_code") val anomalyCode: String,
    @SerialName("superseded_at") val supersededAt: String? = null,
    @SerialName("completed_at") val completedAt: String? = null,
    @SerialName("completed_by") val completedBy: String? = null,
    @SerialName("completion_note") val completionNote: String? = null,
    @SerialName("evidence_url") val evidenceUrl: String,
)
