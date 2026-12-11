package com.luxmap.feature.survey.data.entity

import androidx.room.Entity

// Cache of the last successfully fetched pole list per work order - lets PoleListScreen still
// show something (marked isStale) when GET work-orders/{id}/poles fails offline. A pole can only
// belong to one work order's list at a time in practice, but the composite key keeps this cache
// correct even if the same poleId ever appears under two different work orders.
@Entity(tableName = "local_pole_list_item", primaryKeys = ["workOrderId", "poleId"])
data class LocalPoleListItemEntity(
    val workOrderId: String,
    val poleId: String,
    val position: Int?,
    val lat: Double?,
    val lng: Double?,
    val fixtureStatus: String,
    val segmentId: String? = null,
    val note: String? = null,
    val fixtureType: String? = null,
    val lampWatt: Int? = null,
    val lampCount: Int? = null,
    val fixtureCount: Int? = null,
    val nearSensitivePoi: Boolean? = null,
    val externalRef: String? = null,
    val segmentExternalRef: String? = null,
    val segmentName: String? = null,
    val fixtureId: String? = null,
    val warrantyExpiry: String? = null,
    val manufacturer: String? = null,
    val lampModel: String? = null,
)
