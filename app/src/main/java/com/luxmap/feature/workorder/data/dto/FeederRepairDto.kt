package com.luxmap.feature.workorder.data.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class FeederRepairRequestDto(
    val action: String,
    @SerialName("feeder_id") val feederId: String? = null,
)

@Serializable
data class FeederRepairDto(
    val id: Long,
    @SerialName("work_order_id") val workOrderId: String,
    @SerialName("feeder_id") val feederId: String,
    val status: String,
    @SerialName("started_at") val startedAt: String,
    @SerialName("ended_at") val endedAt: String? = null,
)
