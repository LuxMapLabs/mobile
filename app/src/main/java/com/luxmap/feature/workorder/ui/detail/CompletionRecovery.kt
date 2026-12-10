package com.luxmap.feature.workorder.ui.detail

import com.luxmap.core.theme.WorkOrderTaskKind
import com.luxmap.core.theme.workOrderTaskKindFromWire

enum class CompletionRecovery { RESEND, EDIT_REPORT, REPLACE_PHOTOS, REOPEN_GPS, RECONCILE }

fun completionRecoveryActions(
    taskKind: String,
    photoStatuses: List<String>,
    photoMissingOnServer: Boolean,
    submissionStatus: String? = null,
): List<CompletionRecovery> {
    val rejected = "replaceable_error" in photoStatuses
    val kind = workOrderTaskKindFromWire(taskKind)
    val reconcilable =
        setOf(
            WorkOrderTaskKind.INSPECTION,
            WorkOrderTaskKind.REPAIR,
            WorkOrderTaskKind.POLE_GPS_UPDATE,
            WorkOrderTaskKind.MAINTENANCE,
        )
    if (kind in reconcilable &&
        (submissionStatus == "conflict" || "conflict" in photoStatuses)
    ) {
        return listOf(CompletionRecovery.RECONCILE)
    }
    val edit =
        when {
            kind == WorkOrderTaskKind.POLE_GPS_UPDATE -> CompletionRecovery.REOPEN_GPS
            kind == WorkOrderTaskKind.SURVEY -> null
            rejected -> CompletionRecovery.REPLACE_PHOTOS
            else -> CompletionRecovery.EDIT_REPORT
        }
    val resend =
        CompletionRecovery.RESEND.takeUnless { rejected || photoMissingOnServer || "conflict" in photoStatuses }
    return listOfNotNull(resend, edit)
}
