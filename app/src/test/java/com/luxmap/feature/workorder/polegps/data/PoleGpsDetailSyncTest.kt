package com.luxmap.feature.workorder.polegps.data

import com.luxmap.feature.workorder.data.dto.WorkOrderAttachmentDto
import com.luxmap.feature.workorder.data.dto.WorkOrderDetailDto
import com.luxmap.feature.workorder.data.dto.WorkOrderPoleLampReportDto
import com.luxmap.feature.workorder.data.dto.WorkOrderPoleLocationDto
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PoleGpsDetailSyncTest {
    private val dao = mockk<PoleGpsDao>(relaxed = true)
    private val scheduler = mockk<AttachmentDownloadScheduler>(relaxed = true)
    private val files = mockk<PoleGpsFiles>(relaxed = true)
    private val sync = PoleGpsDetailSync(dao, scheduler, files)

    private fun dto(
        kind: String = "pole_gps_update",
        status: String = "assigned",
    ) = WorkOrderDetailDto(
        workOrderId = "WO-1",
        title = "t",
        taskKind = kind,
        woStatus = status,
        poleIds = listOf("P-1"),
        attachments =
            listOf(
                WorkOrderAttachmentDto(
                    "A-1",
                    "a.pdf",
                    10,
                    "2026-11-13T01:00:00Z",
                    "/api/v1/work-orders/WO-1/attachments/A-1",
                ),
            ),
        poleLocations = listOf(WorkOrderPoleLocationDto("P-1", 1.0, 2.0, 3.0, "2026-11-13T02:00:00Z")),
    )

    @Test
    fun `active order is cached, attachments stored, prefill stored and download scheduled`() =
        runTest {
            val items = slot<List<LocalWorkOrderAttachmentEntity>>()
            val prefill = slot<List<LocalPoleGpsMeasurementEntity>>()
            coEvery { dao.replaceAttachments("WO-1", capture(items)) } returns Unit
            coEvery { dao.replaceServerMeasurements(any(), capture(prefill)) } returns Unit
            sync.store(dto())
            coVerify { dao.replaceServerMeasurements(any(), any()) }
            assertEquals(AttachmentStatusColumn.PENDING, items.captured.single().status)
            assertEquals(MeasurementSourceColumn.SERVER, prefill.captured.single().source)
            verify { scheduler.schedule("WO-1") }
        }

    @Test
    fun `prefill keeps the lamp label reported before a return and null when not observed`() =
        runTest {
            val prefill = slot<List<LocalPoleGpsMeasurementEntity>>()
            coEvery { dao.replaceServerMeasurements(any(), capture(prefill)) } returns Unit
            val location = dto().poleLocations.single()
            sync.store(
                dto().copy(
                    poleIds = listOf("P-1", "P-2"),
                    poleLocations =
                        listOf(location.copy(observedLampState = "off"), location.copy(poleId = "P-2")),
                ),
            )
            assertEquals(listOf("off", null), prefill.captured.map { it.observedLampState })
        }

    @Test
    fun `prefill stores a lamp-only report without a position`() =
        runTest {
            val prefill = slot<List<LocalPoleGpsMeasurementEntity>>()
            coEvery { dao.replaceServerMeasurements(any(), capture(prefill)) } returns Unit
            sync.store(
                dto().copy(
                    poleIds = listOf("P-1", "P-2"),
                    poleLampReports = listOf(WorkOrderPoleLampReportDto("P-2", "2026-11-13T02:00:00Z", "off")),
                ),
            )
            val lampOnly = prefill.captured.single { it.poleId == "P-2" }
            assertNull(lampOnly.lat)
            assertNull(lampOnly.lng)
            assertNull(lampOnly.accuracyM)
            assertEquals("off", lampOnly.observedLampState)
            assertEquals(MeasurementSourceColumn.SERVER, lampOnly.source)
            assertTrue(lampOnly.keepPosition)
            assertFalse(prefill.captured.single { it.poleId == "P-1" }.keepPosition)
        }

    @Test
    fun `finished order drops its files and rows`() =
        runTest {
            sync.store(dto(status = "done"))
            verify { files.deleteOrder("WO-1") }
            coVerify { dao.deleteAttachments("WO-1") }
            verify(exactly = 0) { scheduler.schedule(any()) }
        }

    @Test
    fun `other task kinds are ignored`() =
        runTest {
            sync.store(dto(kind = "repair"))
            coVerify(exactly = 0) { dao.replaceServerMeasurements(any(), any()) }
        }

    @Test
    fun `cached returns the stored detail and null when missing`() =
        runTest {
            val stored = slot<LocalPoleGpsOrderEntity>()
            coEvery { dao.replaceServerMeasurements(capture(stored), any()) } returns Unit
            sync.store(dto())
            coEvery { dao.order("WO-1") } returns stored.captured
            coEvery { dao.order("WO-2") } returns null
            assertEquals(listOf("P-1"), sync.cached("WO-1")!!.poleIds)
            assertNull(sync.cached("WO-2"))
        }

    @Test
    fun `cached keeps the poles that accept a lamp label`() =
        runTest {
            val stored = slot<LocalPoleGpsOrderEntity>()
            coEvery { dao.replaceServerMeasurements(capture(stored), any()) } returns Unit
            sync.store(dto().copy(lampStatePoleIds = listOf("P-1")))
            coEvery { dao.order("WO-1") } returns stored.captured
            assertEquals(listOf("P-1"), sync.cached("WO-1")!!.lampStatePoleIds)
        }
}
