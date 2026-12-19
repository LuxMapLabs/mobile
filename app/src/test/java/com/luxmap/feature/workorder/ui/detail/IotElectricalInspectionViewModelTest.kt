package com.luxmap.feature.workorder.ui.detail

import com.luxmap.feature.workorder.data.IotInspectionReport
import com.luxmap.feature.workorder.data.WorkOrderDraft
import com.luxmap.feature.workorder.data.WorkOrderFaultDetail
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderCompletionEntity
import com.luxmap.feature.workorder.data.sync.FaultOutcome
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.slot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class IotElectricalInspectionViewModelTest {
    @get:Rule
    val mainDispatcherRule = DetailMainDispatcherRule()

    private val electricalCircuitFault =
        WorkOrderFaultDetail(
            faultId = "FAULT-1",
            poleId = null,
            lat = 10.97,
            lng = 106.49,
            faultType = "current_anomaly",
            faultStatus = "detected",
            severity = "high",
            inspectionOutcome = null,
            iotAnomalyCode = "current_drop",
        )

    private val electricalMeasurementFault =
        WorkOrderFaultDetail(
            faultId = "FAULT-2",
            poleId = null,
            lat = 10.97,
            lng = 106.49,
            faultType = "voltage_anomaly",
            faultStatus = "detected",
            severity = "high",
            inspectionOutcome = null,
            iotAnomalyCode = "voltage_loss",
        )

    private val electricalAbsentFault =
        WorkOrderFaultDetail(
            faultId = "FAULT-3",
            poleId = null,
            lat = 10.97,
            lng = 106.49,
            faultType = "current_anomaly",
            faultStatus = "detected",
            severity = "high",
            inspectionOutcome = null,
            iotAnomalyCode = "current_when_off",
        )

    private val hardwareFault =
        WorkOrderFaultDetail(
            faultId = "FAULT-4",
            poleId = null,
            lat = 10.97,
            lng = 106.49,
            faultType = "iot_hardware_fault",
            faultStatus = "detected",
            severity = "medium",
            inspectionOutcome = null,
            iotAnomalyCode = "ina226_read_failed",
        )

    @Test
    fun `submit sends the chosen diagnosis only with fault_present for electrical IoT faults`() =
        runTest {
            val fixture = DetailViewModelFixture()
            val detail =
                fixture.detail("inspection").copy(
                    faults =
                        listOf(
                            electricalCircuitFault,
                            electricalMeasurementFault,
                            electricalAbsentFault,
                            hardwareFault,
                        ),
                )
            val vm = fixture.create(detail)
            advanceUntilIdle()

            vm.onReportNoteChanged("Đã kiểm tra thực tế và đo đối chiếu tại tủ điện.")
            vm.onFaultOutcomeSelected("FAULT-1", "fault_present")
            vm.onFaultDiagnosisSelected("FAULT-1", "circuit_fault")
            vm.onFaultDiagnosisNoteChanged("FAULT-1", "  Đứt dây dẫn ngoài tuyến.  ")
            vm.onFaultOutcomeSelected("FAULT-2", "fault_present")
            vm.onFaultDiagnosisSelected("FAULT-2", "iot_measurement_fault")
            vm.onFaultDiagnosisNoteChanged("FAULT-2", "  Đồng hồ đối chiếu bình thường.  ")
            vm.onFaultOutcomeSelected("FAULT-3", "fault_present")
            vm.onFaultDiagnosisSelected("FAULT-3", "circuit_fault")
            vm.onFaultDiagnosisNoteChanged("FAULT-3", "Ghi chú cũ")
            vm.onFaultOutcomeSelected("FAULT-3", "fault_absent")
            vm.onFaultOutcomeSelected("FAULT-4", "fault_present")

            val outcomesSlot = slot<List<FaultOutcome>>()
            vm.submit()
            advanceUntilIdle()

            coVerify(exactly = 1) {
                fixture.completions.submitCompletion(
                    workOrderId = "W",
                    taskKind = "inspection",
                    reportNote = "Đã kiểm tra thực tế và đo đối chiếu tại tủ điện.",
                    materialsUsed = null,
                    faultOutcomes = capture(outcomesSlot),
                )
            }
            val outcomes = outcomesSlot.captured.associateBy { it.faultId }
            assertEquals("circuit_fault", outcomes.getValue("FAULT-1").diagnosis)
            assertEquals("Đứt dây dẫn ngoài tuyến.", outcomes.getValue("FAULT-1").diagnosisNote)
            assertEquals("iot_measurement_fault", outcomes.getValue("FAULT-2").diagnosis)
            assertEquals("fault_present", outcomes.getValue("FAULT-2").outcome)
            assertEquals("Đồng hồ đối chiếu bình thường.", outcomes.getValue("FAULT-2").diagnosisNote)
            assertEquals("fault_absent", outcomes.getValue("FAULT-3").outcome)
            assertNull(outcomes.getValue("FAULT-3").diagnosis)
            assertNull(outcomes.getValue("FAULT-3").diagnosisNote)
            assertNull(outcomes.getValue("FAULT-4").diagnosis)
            assertNull(outcomes.getValue("FAULT-4").diagnosisNote)
        }

    @Test
    fun `chosen diagnosis is saved in the draft and restored on reopen`() =
        runTest {
            val fixture = DetailViewModelFixture()
            val detail = fixture.detail("inspection").copy(faults = listOf(electricalCircuitFault))
            val vm = fixture.create(detail)
            advanceUntilIdle()

            vm.onFaultOutcomeSelected("FAULT-1", "fault_present")
            vm.onFaultDiagnosisSelected("FAULT-1", "iot_measurement_fault")
            vm.onFaultDiagnosisNoteChanged("FAULT-1", "Đồng hồ đo bình thường")
            advanceUntilIdle()

            val saved =
                WorkOrderDraft(
                    reportNote = "",
                    materialsUsed = "",
                    faultOutcomes = mapOf("FAULT-1" to "fault_present"),
                    faultDiagnosisNotes = mapOf("FAULT-1" to "Đồng hồ đo bình thường"),
                    faultDiagnoses = mapOf("FAULT-1" to "iot_measurement_fault"),
                )
            coVerify { fixture.drafts.save("U", "W", saved) }

            val reopened = DetailViewModelFixture()
            coEvery { reopened.drafts.load("U", "W") } returns saved
            val restored = reopened.create(detail)
            advanceUntilIdle()

            assertEquals(mapOf("FAULT-1" to "iot_measurement_fault"), restored.success.faultDiagnoses)
            assertEquals("iot_measurement_fault", restored.success.electricalDiagnosisFor(electricalCircuitFault))
        }

    @Test
    fun `reloads work order detail after completion sync succeeds to display inspection_reports`() =
        runTest {
            val fixture = DetailViewModelFixture()
            val initial = fixture.detail("inspection").copy(faults = listOf(electricalMeasurementFault))
            val syncedReport =
                IotInspectionReport(
                    reportId = "REP-1",
                    workOrderId = "W",
                    faultId = "FAULT-2",
                    revision = 1,
                    communeId = "COM-1",
                    diagnosis = "iot_measurement_fault",
                    diagnosisNote = "INA226 báo sai.",
                    status = "reported",
                    reportedBy = "U-1",
                    reportedAt = Instant.EPOCH,
                    anomalyCode = "voltage_loss",
                    evidenceUrl = "/api/v1/work-orders/W/evidence",
                )
            val updated = initial.copy(woStatus = "done", inspectionReports = listOf(syncedReport))
            fixture.completion.value =
                LocalWorkOrderCompletionEntity("W", "Đã kiểm tra xong.", null, null, "OP-1", "pending")
            val vm = fixture.create(initial)
            advanceUntilIdle()
            assertEquals(emptyList<IotInspectionReport>(), vm.success.detail.inspectionReports)

            every { fixture.details.observeWorkOrderDetail("W") } returns flowOf(updated)
            fixture.completion.value =
                LocalWorkOrderCompletionEntity("W", "Đã kiểm tra xong.", null, null, "OP-1", "synced")
            advanceUntilIdle()

            assertEquals("done", vm.success.detail.woStatus)
            assertEquals(listOf(syncedReport), vm.success.detail.inspectionReports)
        }
}
