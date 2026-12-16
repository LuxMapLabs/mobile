package com.luxmap.core.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class WorkOrderTaskKindTest {
    @Test
    fun `inspection wire value maps to Inspection`() {
        assertEquals(WorkOrderTaskKind.INSPECTION, workOrderTaskKindFromWire("inspection"))
    }

    @Test
    fun `repair wire value maps to Repair`() {
        assertEquals(WorkOrderTaskKind.REPAIR, workOrderTaskKindFromWire("repair"))
    }

    @Test
    fun `survey wire value maps to Survey`() {
        assertEquals(WorkOrderTaskKind.SURVEY, workOrderTaskKindFromWire("survey"))
    }

    @Test
    fun `an unknown wire value maps to Unknown, not to a known workflow`() {
        assertEquals(WorkOrderTaskKind.UNKNOWN, workOrderTaskKindFromWire("something_new"))
    }

    @Test
    fun `labels are Kiểm tra, Sửa chữa, and Khảo sát`() {
        assertEquals("Kiểm tra", WorkOrderTaskKind.INSPECTION.label())
        assertEquals("Sửa chữa", WorkOrderTaskKind.REPAIR.label())
        assertEquals("Khảo sát", WorkOrderTaskKind.SURVEY.label())
    }

    @Test
    fun `wire value maps to POLE_GPS_UPDATE`() {
        assertEquals(WorkOrderTaskKind.POLE_GPS_UPDATE, workOrderTaskKindFromWire("pole_gps_update"))
    }

    @Test
    fun `maintenance wire value maps to Maintenance`() {
        assertEquals(WorkOrderTaskKind.MAINTENANCE, workOrderTaskKindFromWire("maintenance"))
    }

    @Test
    fun `maintenance and unknown kinds have Vietnamese labels`() {
        assertEquals("Bảo dưỡng", WorkOrderTaskKind.MAINTENANCE.label())
        assertEquals("Lệnh khác", WorkOrderTaskKind.UNKNOWN.label())
    }

    @Test
    fun `label is the Vietnamese pole GPS name`() {
        assertEquals("Cập nhật vị trí và trạng thái đèn", WorkOrderTaskKind.POLE_GPS_UPDATE.label())
    }
}
