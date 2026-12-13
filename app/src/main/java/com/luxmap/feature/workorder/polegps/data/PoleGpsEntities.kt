package com.luxmap.feature.workorder.polegps.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.Instant

object AttachmentStatusColumn {
    const val PENDING = "pending"
    const val DOWNLOADING = "downloading"
    const val READY = "ready"
    const val FAILED = "failed"
}

const val PHOTO_MISSING_ON_SERVER = "missing_on_server"
const val PHOTO_REPLACEMENT_REQUIRED = "replacement_required"

object MeasurementSourceColumn {
    const val DEVICE = "device"
    const val SERVER = "server"
}

@Entity(tableName = "local_pole_gps_order")
data class LocalPoleGpsOrderEntity(
    @PrimaryKey val workOrderId: String,
    val detailJson: String,
    val fetchedAt: Instant,
)

@Entity(tableName = "local_work_order_attachment", primaryKeys = ["workOrderId", "attachmentId"])
data class LocalWorkOrderAttachmentEntity(
    val workOrderId: String,
    val attachmentId: String,
    val fileName: String,
    val byteCount: Long,
    val downloadUrl: String,
    val status: String,
    val localPath: String?,
)

@Entity(tableName = "local_pole_gps_measurement", primaryKeys = ["workOrderId", "poleId"])
data class LocalPoleGpsMeasurementEntity(
    val workOrderId: String,
    val poleId: String,
    // Null only for a lamp-only report read back from the server (PG-24).
    val lat: Double?,
    val lng: Double?,
    val accuracyM: Double?,
    val capturedAt: Instant,
    val source: String,
    val photoFilePath: String? = null,
    val evidenceClientOpId: String? = null,
    val evidenceUploadStatus: String? = null,
    val observedLampState: String? = null,
    // PG-24: the engineer kept the pole's stored position, so only the lamp state is reported; lat and lng stay the photo's.
    @ColumnInfo(defaultValue = "0") val keepPosition: Boolean = false,
)

@Entity(tableName = "local_pole_gps_route")
data class LocalPoleGpsRouteEntity(
    @PrimaryKey val workOrderId: String,
    val segmentId: String,
    val geomWkt: String?,
    val fetchedAt: Instant,
)
