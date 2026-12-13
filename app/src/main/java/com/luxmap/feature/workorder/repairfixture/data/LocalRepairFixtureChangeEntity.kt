package com.luxmap.feature.workorder.repairfixture.data

import androidx.room.ColumnInfo
import androidx.room.Entity

@Entity(tableName = "local_repair_fixture_change", primaryKeys = ["ownerUserId", "workOrderId", "poleId"])
data class LocalRepairFixtureChangeEntity(
    val ownerUserId: String,
    val workOrderId: String,
    val poleId: String,
    val action: String,
    val replacedOn: String?,
    val manufacturer: String,
    val lampModel: String,
    val lampCode: String,
    val lampWatt: Int?,
    val lampCount: Int?,
    val warrantyMonths: Int?,
    val labelPhotoMissingReason: String,
    val note: String,
    val serverErrorCode: String?,
    @ColumnInfo(defaultValue = "0") val submitted: Boolean = false,
)
