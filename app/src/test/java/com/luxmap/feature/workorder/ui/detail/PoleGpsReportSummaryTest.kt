package com.luxmap.feature.workorder.ui.detail

import com.luxmap.feature.workorder.data.WorkOrderDetail
import com.luxmap.feature.workorder.data.WorkOrderPoleLocation
import com.luxmap.feature.workorder.polegps.data.CorridorCheck
import com.luxmap.feature.workorder.polegps.data.MeasurementSource
import com.luxmap.feature.workorder.polegps.data.ObservedLampState
import com.luxmap.feature.workorder.polegps.data.PoleMeasurement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant

class PoleGpsReportSummaryTest {
    private val photo = File.createTempFile("pole-gps", ".jpg").apply { deleteOnExit() }
    private val takenAt = Instant.parse("2026-12-01T19:00:00.123456789Z")

    private fun detail(
        poleIds: List<String>,
        poleLocations: List<WorkOrderPoleLocation> = emptyList(),
    ) = WorkOrderDetail(
        workOrderId = "WO-9",
        title = "Đo GPS tuyến B",
        woStatus = "in_progress",
        taskKind = "pole_gps_update",
        dueDate = null,
        scheduledDate = null,
        note = null,
        allowedActions = listOf("complete"),
        faults = emptyList(),
        poleIds = poleIds,
        poleLocations = poleLocations,
    )

    private fun prior(poleId: String) = WorkOrderPoleLocation(poleId, 10.0, 106.0, 4.0, takenAt)

    private fun measurement(
        poleId: String,
        source: MeasurementSource = MeasurementSource.DEVICE,
        lat: Double = 10.5,
        photoFilePath: String? = photo.absolutePath,
        corridor: CorridorCheck = CorridorCheck.Unknown,
    ) = PoleMeasurement(
        poleId = poleId,
        lat = lat,
        lng = 106.0,
        accuracyM = 4.0,
        capturedAt = takenAt,
        source = source,
        photoFilePath = photoFilePath,
        corridor = corridor,
    )

    @Test
    fun `counts new, retained and absent poles over the assigned poles only`() {
        val state =
            WorkOrderDetailUiState.Success(
                detail =
                    detail(
                        poleIds = listOf("P-1", "P-2", "P-3", "P-4", "P-5", "P-6", "P-1"),
                        poleLocations = listOf(prior("P-3"), prior("P-4"), prior("P-5")),
                    ),
                serverObservationPoleIds = setOf("P-3", "P-4", "P-5"),
                poleMeasurements =
                    listOf(
                        measurement("P-1"),
                        measurement("P-2", corridor = CorridorCheck.Outside(31.4)),
                        measurement("P-3", source = MeasurementSource.SERVER, lat = 10.0),
                        measurement("P-4", lat = 10.0, photoFilePath = "/gone/p4.jpg"),
                        measurement("P-5", lat = 10.0, corridor = CorridorCheck.Inside(3.0)),
                        measurement("P-9"),
                    ),
            )

        val summary = state.poleGpsReportSummary()

        assertEquals(listOf("P-1", "P-2", "P-3", "P-4", "P-5", "P-6"), summary.assignedPoleIds)
        assertEquals(listOf("P-1", "P-2"), summary.newPoleIds)
        assertEquals(listOf("P-3", "P-4", "P-5"), summary.retainedPoleIds)
        assertEquals(listOf("P-6"), summary.notIncludedPoleIds)
        assertEquals(5, summary.includedCount)
        assertEquals(listOf(PoleGpsOutsidePole("P-2", 31.4)), summary.outsideCorridor)
        assertTrue(summary.missingPhotoPoleIds.isEmpty())
        assertTrue(summary.unverifiedPhotoPoleIds.isEmpty())
    }

    @Test
    fun `separates confirmed missing photos from photos that could not be checked`() {
        val state =
            WorkOrderDetailUiState.Success(
                detail = detail(poleIds = listOf("P-1", "P-2"), poleLocations = listOf(prior("P-2"))),
                serverObservationPoleIds = null,
                poleMeasurements =
                    listOf(
                        measurement("P-1", photoFilePath = "/gone/p1.jpg"),
                        measurement("P-2", lat = 10.0),
                    ),
            )

        val summary = state.poleGpsReportSummary()

        assertEquals(listOf("P-1"), summary.missingPhotoPoleIds)
        assertEquals(listOf("P-2"), summary.unverifiedPhotoPoleIds)
        assertEquals(listOf("P-2"), summary.retainedPoleIds)
    }

    @Test
    fun `splits poles measured this time into moved and kept positions`() {
        val state =
            WorkOrderDetailUiState.Success(
                detail =
                    detail(
                        poleIds = listOf("P-1", "P-2", "P-3", "P-4"),
                    ).copy(gpsOptionalPoleIds = listOf("P-2", "P-3", "P-4")),
                serverObservationPoleIds = emptySet(),
                poleMeasurements =
                    listOf(
                        measurement("P-1"),
                        measurement("P-2").copy(keepPosition = true, observedLampState = ObservedLampState.ON),
                        measurement("P-3").copy(keepPosition = true, observedLampState = ObservedLampState.OFF),
                        measurement("P-4").copy(keepPosition = true),
                    ),
            )

        val summary = state.poleGpsReportSummary()

        assertEquals(listOf("P-1", "P-2", "P-3", "P-4"), summary.newPoleIds)
        assertEquals(listOf("P-2", "P-3"), summary.keptPositionPoleIds)
        assertEquals(listOf("P-1", "P-4"), summary.movedPoleIds)
        assertTrue(summary.retainedPoleIds.isEmpty())
        assertEquals(4, summary.includedCount)
    }

    @Test
    fun `a moved device measurement counts as measured this time`() {
        val state =
            WorkOrderDetailUiState.Success(
                detail = detail(poleIds = listOf("P-1"), poleLocations = listOf(prior("P-1"))),
                serverObservationPoleIds = setOf("P-1"),
                poleMeasurements = listOf(measurement("P-1", lat = 10.2)),
            )

        val summary = state.poleGpsReportSummary()

        assertEquals(listOf("P-1"), summary.newPoleIds)
        assertTrue(summary.retainedPoleIds.isEmpty())
    }
}
