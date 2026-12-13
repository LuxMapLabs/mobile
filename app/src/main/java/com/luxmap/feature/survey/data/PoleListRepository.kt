package com.luxmap.feature.survey.data

import com.luxmap.core.common.poleDisplayCode
import com.luxmap.core.common.segmentDisplayLabel
import kotlinx.coroutines.flow.Flow

data class PoleListItem(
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
) {
    val displayCode: String get() = poleDisplayCode(poleId, externalRef)
    val segmentLabel: String? get() = segmentDisplayLabel(segmentId, segmentExternalRef, segmentName)
}

data class PoleListResult(
    val poles: List<PoleListItem>,
    // True when this came from the local cache after a failed fetch, not the live backend.
    val isStale: Boolean,
)

interface PoleListRepository {
    suspend fun poles(workOrderId: String): Result<PoleListResult>

    // The list last saved on this device, no network: empty when it was never fetched.
    suspend fun cachedPoles(workOrderId: String): List<PoleListItem>

    fun observeCachedPoleIds(workOrderId: String): Flow<List<String>>
}
