package com.luxmap.feature.workorder.polegps.ui.measure

import com.luxmap.feature.workorder.polegps.data.GpsFix
import java.io.Serializable

internal enum class PhotoPhase { COPY, PREPARE, REVIEW, REJECTED }

internal data class MeasurePhotoDraft(
    val path: String,
    val gallery: Boolean,
    val phase: PhotoPhase,
    val uri: String? = null,
    val fix: GpsFix? = null,
    val returnedAtNanos: Long = 0,
    val oldPhotoAccepted: Boolean = false,
    val error: String? = null,
) : Serializable
