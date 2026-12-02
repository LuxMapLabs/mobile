package com.luxmap.feature.survey.data.sync

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

internal const val POLE_MEDIA_FILE_MISSING = "Local pole media file missing"

@Serializable
data class PolePhotoSyncPayload(
    @SerialName("photo_id") val photoId: String,
)
