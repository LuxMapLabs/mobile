package com.luxmap.feature.workorder.ui.detail

import com.luxmap.feature.workorder.data.WorkOrderDetail
import com.luxmap.feature.workorder.data.WorkOrderFaultDetail
import com.luxmap.feature.workorder.polegps.data.CorridorCheck
import com.luxmap.feature.workorder.polegps.data.MeasurementSource
import com.luxmap.feature.workorder.polegps.data.PoleMeasurement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.LocalDate

class SubmissionRequirementsTest {
    private val note = "Đã kiểm tra xong toàn tuyến"
    private val photo = File.createTempFile("submit-req", ".jpg").apply { deleteOnExit() }

    private fun detail(
        taskKind: String,
        scheduledDate: String? = null,
        faults: List<WorkOrderFaultDetail> = emptyList(),
        poleIds: List<String> = emptyList(),
    ) = WorkOrderDetail(
        workOrderId = "WO-9",
        title = "Lệnh thử",
        woStatus = "in_progress",
        taskKind = taskKind,
        dueDate = null,
        scheduledDate = scheduledDate,
        note = null,
        allowedActions = listOf("complete"),
        faults = faults,
        poleIds = poleIds,
    )

    private fun fault(id: String) = WorkOrderFaultDetail(id, null, 10.0, 106.0, "lamp_out", "in_progress", "high", null)

    private fun List<SubmitRequirement>.doneCount() = count { it.met }

    @Test
    fun `a complete report waiting for its day lists y of y and the bar shows the date lock`() {
        val today = LocalDate.of(2026, 12, 17)
        val state =
            WorkOrderDetailUiState.Success(
                detail = detail("inspection", scheduledDate = "2026-12-18", faults = listOf(fault("F-1"))),
                reportNote = note,
                faultOutcomes = mapOf("F-1" to "fault_present"),
            )
        val requirements = state.submissionRequirements().orEmpty()
        assertEquals(requirements.size, requirements.doneCount())
        assertTrue(state.canSubmit())
        assertFalse(state.canSubmitNow(today))
        assertTrue(state.canSubmitNow(LocalDate.of(2026, 12, 18)))
        val window = workOrderScheduleWindow(state.detail.scheduledDate, today)
        assertNotNull(window.submitOpensOn)
        assertEquals(
            "Nộp được từ 18/12/2026",
            submitHint("Nộp được từ 18/12/2026", requirements, state.submissionNotes(), null),
        )
    }

    @Test
    fun `a gps report with one measured pole is ready and warns about the rest`() {
        val state =
            WorkOrderDetailUiState.Success(
                detail = detail("pole_gps_update", poleIds = listOf("P-1", "P-2", "P-3")),
                reportNote = note,
                poleMeasurements =
                    listOf(
                        PoleMeasurement(
                            poleId = "P-1",
                            lat = 10.5,
                            lng = 106.0,
                            accuracyM = 4.0,
                            capturedAt = Instant.EPOCH,
                            source = MeasurementSource.DEVICE,
                            photoFilePath = photo.absolutePath,
                            corridor = CorridorCheck.Unknown,
                        ),
                    ),
            )
        val requirements = state.submissionRequirements().orEmpty()
        assertEquals(5, requirements.size)
        assertEquals(5, requirements.doneCount())
        assertTrue(state.canSubmit())
        assertEquals(listOf("2 cột chưa đo, vẫn nộp được"), state.submissionNotes())
        assertEquals(
            "2 cột chưa đo, vẫn nộp được",
            submitHint(null, requirements, state.submissionNotes(), null),
        )
    }

    @Test
    fun `a gps report with a pole outside the corridor cannot be sent until it is measured again`() {
        fun state(corridor: CorridorCheck) =
            WorkOrderDetailUiState.Success(
                detail = detail("pole_gps_update", poleIds = listOf("P-1", "P-2")),
                reportNote = note,
                poleMeasurements =
                    listOf("P-1" to CorridorCheck.Inside(3.0), "P-2" to corridor).map { (id, check) ->
                        PoleMeasurement(
                            poleId = id,
                            lat = 10.5,
                            lng = 106.0,
                            accuracyM = 4.0,
                            capturedAt = Instant.EPOCH,
                            source = MeasurementSource.DEVICE,
                            photoFilePath = photo.absolutePath,
                            corridor = check,
                        )
                    },
            )

        val outside = state(CorridorCheck.Outside(7344.0))
        assertFalse(outside.canSubmit())
        assertFalse(outside.canSubmitNow(LocalDate.of(2026, 12, 18)))
        assertEquals(
            "Còn 1 cột xa tuyến đường quá 25 m, cần đo lại",
            submitHint(null, outside.submissionRequirements().orEmpty(), outside.submissionNotes(), null),
        )

        assertTrue(state(CorridorCheck.Inside(24.9)).canSubmit())
        assertTrue(state(CorridorCheck.Unknown).canSubmit())
    }

    @Test
    fun `one missing item shows y minus one and the bar names that item`() {
        val state =
            WorkOrderDetailUiState.Success(
                detail = detail("inspection", faults = listOf(fault("F-1"), fault("F-2"))),
                reportNote = note,
                faultOutcomes = mapOf("F-1" to "fault_present"),
            )
        val requirements = state.submissionRequirements().orEmpty()
        assertEquals(2, requirements.size)
        assertEquals(1, requirements.doneCount())
        assertFalse(state.canSubmit())
        assertEquals(
            "Còn 1 sự cố chưa có kết quả",
            submitHint(null, requirements, state.submissionNotes(), "Đã quá lịch 13/12/2026, vẫn làm tiếp được"),
        )
    }

    @Test
    fun `an unknown kind has no requirements and can never be submitted`() {
        val state = WorkOrderDetailUiState.Success(detail = detail("street_cleaning"), reportNote = note)
        assertNull(state.submissionRequirements())
        assertFalse(state.canSubmit())
    }

    @Test
    fun `a gps report with nothing measured yet does not say it can be sent`() {
        val state =
            WorkOrderDetailUiState.Success(
                detail = detail("pole_gps_update", poleIds = listOf("P-1", "P-2")),
                reportNote = note,
            )
        assertFalse(state.canSubmit())
        assertEquals(emptyList<String>(), state.submissionNotes())
        assertEquals(
            "Cần đo ít nhất 1 cột",
            submitHint(null, state.submissionRequirements().orEmpty(), state.submissionNotes(), null),
        )
    }

    @Test
    fun `electrical IoT fault_present needs a diagnosis and a note while fault_absent needs neither`() {
        val electrical1 =
            WorkOrderFaultDetail(
                "F-1",
                null,
                10.0,
                106.0,
                "current_anomaly",
                "detected",
                "high",
                null,
                iotAnomalyCode = "current_drop",
            )
        val electrical2 =
            WorkOrderFaultDetail(
                "F-2",
                null,
                10.0,
                106.0,
                "voltage_anomaly",
                "detected",
                "high",
                null,
                iotAnomalyCode = "voltage_loss",
            )
        val nonElectrical =
            WorkOrderFaultDetail(
                "F-3",
                null,
                10.0,
                106.0,
                "iot_hardware_fault",
                "detected",
                "medium",
                null,
                iotAnomalyCode = "ina226_read_failed",
            )
        val base =
            WorkOrderDetailUiState.Success(
                detail = detail("inspection", faults = listOf(electrical1, electrical2, nonElectrical)),
                reportNote = note,
                faultOutcomes =
                    mapOf(
                        "F-1" to "fault_present",
                        "F-2" to "fault_absent",
                        "F-3" to "fault_absent",
                    ),
            )
        assertFalse(base.copy(faultDiagnosisNotes = mapOf("F-1" to "Đứt dây")).canSubmit())
        val circuit = base.copy(faultDiagnoses = mapOf("F-1" to "circuit_fault"))
        assertFalse(circuit.canSubmit())
        assertFalse(circuit.copy(faultDiagnosisNotes = mapOf("F-1" to "   ")).canSubmit())
        assertFalse(circuit.copy(faultDiagnosisNotes = mapOf("F-1" to "A".repeat(2001))).canSubmit())
        assertFalse(
            circuit.copy(
                faultDiagnoses = mapOf("F-1" to "unknown"),
                faultDiagnosisNotes = mapOf("F-1" to "Đứt dây"),
            ).canSubmit(),
        )
        assertFalse(
            circuit.copy(
                faultOutcomes = mapOf("F-1" to "inconclusive", "F-2" to "fault_absent", "F-3" to "fault_absent"),
                faultDiagnosisNotes = mapOf("F-1" to "Đứt dây"),
            ).canSubmit(),
        )
        assertTrue(circuit.copy(faultDiagnosisNotes = mapOf("F-1" to "  " + "A".repeat(2000) + "  ")).canSubmit())
        assertTrue(
            base.copy(
                faultDiagnoses = mapOf("F-1" to "iot_measurement_fault"),
                faultDiagnosisNotes = mapOf("F-1" to "Đồng hồ đối chiếu bình thường"),
            ).canSubmit(),
        )
        assertTrue(
            base.copy(
                faultOutcomes = mapOf("F-1" to "fault_absent", "F-2" to "fault_absent", "F-3" to "fault_absent"),
            ).canSubmit(),
        )
    }
}
