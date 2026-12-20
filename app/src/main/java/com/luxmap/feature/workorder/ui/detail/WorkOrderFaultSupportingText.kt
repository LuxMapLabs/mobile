package com.luxmap.feature.workorder.ui.detail

import com.luxmap.feature.workorder.data.WorkOrderFaultDetail
import com.luxmap.feature.workorder.data.isElectricalIot

internal fun faultDeviceDetails(fault: WorkOrderFaultDetail): List<Pair<String, String>> =
    listOf(
        "Tủ điện" to fault.cabinetId,
        "Node" to fault.originNodeId,
        "Mạch" to fault.feederId,
    ).mapNotNull { (label, value) -> value?.trim()?.takeIf { it.isNotEmpty() }?.let { label to it } }

internal fun faultSupportingText(
    fault: WorkOrderFaultDetail,
    poleCode: String? = null,
): String =
    buildList {
        fault.iotAnomalyCode
            ?.trim()
            ?.takeIf { it.isNotEmpty() && !fault.isElectricalIot() }
            ?.let { add("Lỗi IoT: $it") }
        (poleCode ?: fault.poleId)?.let { add(it) }
        add(fault.faultId)
    }.joinToString("\n")

internal fun faultHeadline(fault: WorkOrderFaultDetail): String =
    fault.iotAnomalyCode?.takeIf { fault.isElectricalIot() }?.let(::iotAnomalyLabel) ?: faultTypeLabel(fault.faultType)
