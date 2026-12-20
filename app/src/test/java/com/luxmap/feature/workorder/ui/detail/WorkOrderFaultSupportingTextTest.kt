package com.luxmap.feature.workorder.ui.detail

import com.luxmap.feature.workorder.data.WorkOrderFaultDetail
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkOrderFaultSupportingTextTest {
    private val fault =
        WorkOrderFaultDetail(
            faultId = "FAULT-1",
            poleId = null,
            lat = 10.97,
            lng = 106.49,
            faultType = "voltage_anomaly",
            faultStatus = "detected",
            severity = "high",
            inspectionOutcome = null,
        )

    @Test
    fun `device details are listed apart from the supporting text`() {
        val device =
            fault.copy(
                cabinetId = "CAB-001",
                originNodeId = "NODE-004",
                feederId = "FDR-001",
                iotAnomalyCode = "voltage_loss",
            )
        assertEquals(
            listOf("Tủ điện" to "CAB-001", "Node" to "NODE-004", "Mạch" to "FDR-001"),
            faultDeviceDetails(device),
        )
        assertEquals("FAULT-1", faultSupportingText(device))
    }

    @Test
    fun `an electrical fault is headed by its anomaly and other faults by their type`() {
        assertEquals("Mất điện áp", faultHeadline(fault.copy(iotAnomalyCode = "voltage_loss")))
        assertEquals("Điện áp bất thường", faultHeadline(fault))
        assertEquals("Lỗi IoT: future_code\nFAULT-1", faultSupportingText(fault.copy(iotAnomalyCode = "future_code")))
    }

    @Test
    fun `blank device values are trimmed or hidden`() {
        assertEquals(
            listOf("Node" to "NODE-004"),
            faultDeviceDetails(fault.copy(cabinetId = " ", originNodeId = " NODE-004 ", feederId = "")),
        )
    }

    @Test
    fun `pole faults retain the existing pole and fault identifiers`() {
        assertEquals("POLE-1\nFAULT-1", faultSupportingText(fault.copy(poleId = "POLE-1")))
        assertEquals("FAULT-1", faultSupportingText(fault))
    }
}
