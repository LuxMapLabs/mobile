package com.luxmap.feature.workorder.polegps.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.luxmap.core.database.AppDatabase
import com.luxmap.core.network.WorkOrdersApi
import com.luxmap.core.network.dto.PagedResultDto
import com.luxmap.core.security.TokenStore
import com.luxmap.core.sync.SyncOpResult
import com.luxmap.feature.workorder.data.RealWorkOrderEvidenceRepository
import com.luxmap.feature.workorder.data.dto.EvidenceItemDto
import com.luxmap.feature.workorder.data.dto.PoleLocationRequestDto
import com.luxmap.feature.workorder.data.dto.WorkOrderDetailDto
import com.luxmap.feature.workorder.data.dto.WorkOrderPoleLocationDto
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderCompletionEntity
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderEvidenceEntity
import com.luxmap.feature.workorder.data.sync.CompleteWorkOrderSyncHandler
import com.luxmap.feature.workorder.data.sync.CompletionSyncPayload
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException
import java.time.Instant

class PoleGpsSubmissionTest {
    private lateinit var db: AppDatabase
    private lateinit var gps: PoleGpsRepository
    private lateinit var evidenceApi: WorkOrdersApi
    private lateinit var evidence: RealWorkOrderEvidenceRepository
    private lateinit var detailSync: PoleGpsDetailSync
    private val files = mutableListOf<File>()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val report =
        LocalWorkOrderCompletionEntity("WO-1", "Đã đo các cột được giao", null, null, "COMP-1", "pending")
    private val at = Instant.parse("2026-11-18T02:00:00Z")

    @Before
    fun setup() {
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        detailSync = PoleGpsDetailSync(db.poleGpsDao(), mockk(relaxed = true), mockk(relaxed = true))
        val tokens = mockk<TokenStore>()
        coEvery { tokens.identitySessionId() } returns "session"
        coEvery { tokens.cachedUserId() } returns "crew-1"
        evidenceApi = mockk<WorkOrdersApi>()
        coEvery { evidenceApi.evidence("WO-1", 1, 100) } returns PagedResultDto(1, 100, 0, emptyList())
        evidence = RealWorkOrderEvidenceRepository(evidenceApi, db.offlineSnapshotDao(), tokens)
        gps =
            PoleGpsRepository(
                db, db.poleGpsDao(), mockk(relaxed = true), mockk(relaxed = true), detailSync,
                db.poleListCacheDao(), db.workOrderCompletionDao(), mockk(relaxed = true), mockk(relaxed = true),
                evidence,
            )
        runTest { detailSync.store(gpsDetail()) }
    }

    private fun gpsDetail(vararg locations: WorkOrderPoleLocationDto) =
        WorkOrderDetailDto(
            "WO-1",
            "Đo GPS",
            "pole_gps_update",
            "in_progress",
            poleIds = listOf("P-1", "P-2"),
            lampStatePoleIds = listOf("P-1"),
            poleLocations = locations.toList(),
        )

    private fun serverLocation(
        poleId: String,
        lat: Double,
    ) = WorkOrderPoleLocationDto(poleId, lat, 106.0, 3.0, at.toString())

    private fun serverPhoto(
        id: String,
        kind: String,
        poleId: String,
    ) = EvidenceItemDto(id, kind, at.toString(), 10.0, 106.0, "/thumb/$id", "/original/$id", poleId)

    @After
    fun cleanup() {
        db.close()
        files.forEach { it.delete() }
    }

    private fun gpsApi(): WorkOrdersApi =
        mockk<WorkOrdersApi>(relaxed = true).also {
            coEvery { it.detail("WO-1") } returns WorkOrderDetailDto("WO-1", "GPS", "pole_gps_update", "in_progress")
        }

    private suspend fun measure(
        poleId: String = "P-1",
        lat: Double = 10.0,
    ) {
        val photo = File.createTempFile("gps-proof", ".jpg", context.cacheDir).apply { writeText("image") }
        files += photo
        gps.saveCapturedPhoto("WO-1", poleId, photo.path, lat, 106.0, 3.0, at)
    }

    private suspend fun payload(): CompletionSyncPayload =
        Json.decodeFromString(
            db.workOrderCompletionDao().submissionOperation("COMP-1", "complete_work_order")!!.payloadJson,
        )

    @Test
    fun a_pole_with_a_position_is_moved_unless_the_engineer_keeps_it() =
        runTest {
            detailSync.store(
                gpsDetail().copy(lampStatePoleIds = listOf("P-1", "P-2"), gpsOptionalPoleIds = listOf("P-1", "P-2")),
            )
            for (poleId in listOf("P-1", "P-2")) {
                val photo = File.createTempFile("gps-proof", ".jpg", context.cacheDir).apply { writeText("image") }
                files += photo
                gps.saveCapturedPhoto(
                    "WO-1",
                    poleId,
                    photo.path,
                    10.5,
                    106.5,
                    3.0,
                    at,
                    ObservedLampState.ON,
                    keepPosition = poleId == "P-2",
                )
            }
            assertTrue(gps.stageCompletion(report))
            val sent = payload().poleLocations!!.associateBy { it.poleId }
            assertEquals(10.5, sent.getValue("P-1").lat!!, 0.0)
            assertEquals("on", sent.getValue("P-1").observedLampState)
            assertNull(sent.getValue("P-2").lat)
            assertNull(sent.getValue("P-2").accuracyM)
            assertEquals("on", sent.getValue("P-2").observedLampState)
            assertEquals(2, payload().evidenceClientOpIds!!.size)
        }

    @Test
    fun partial_report_is_snapshotted_with_photo_dependencies_and_duplicate_submit_is_ignored() =
        runTest {
            measure()
            assertTrue(gps.stageCompletion(report))
            assertFalse(gps.stageCompletion(report.copy(clientOpId = "COMP-DUPLICATE")))
            val submitted = payload()
            assertEquals(listOf("P-1"), submitted.poleLocations!!.map { it.poleId })
            assertEquals(1, submitted.evidenceClientOpIds!!.size)
            assertEquals(2, db.syncQueueDao().queuedRows().size)
            assertNotNull(db.workOrderCompletionDao().completionByWorkOrderId("WO-1"))
        }

    @Test
    fun snapshot_keeps_lamp_labels_only_for_poles_that_accept_them() =
        runTest {
            measure("P-1")
            measure("P-2", lat = 11.0)
            listOf("P-1", "P-2").forEach { poleId ->
                val row = db.poleGpsDao().measurements("WO-1").single { it.poleId == poleId }
                db.poleGpsDao().upsertDeviceMeasurement(row.copy(observedLampState = "off"))
            }
            gps.stageCompletion(report)
            val sent = payload().poleLocations!!.associate { it.poleId to it.observedLampState }
            assertEquals(mapOf("P-1" to "off", "P-2" to null), sent)
        }

    @Test
    fun incomplete_photo_set_rolls_back_the_entire_submission() =
        runTest {
            measure()
            db.poleGpsDao().upsertDeviceMeasurement(
                LocalPoleGpsMeasurementEntity("WO-1", "P-2", 11.0, 106.0, 3.0, at, "device", "/missing.jpg"),
            )
            assertTrue(runCatching { gps.stageCompletion(report) }.isFailure)
            assertNull(db.workOrderCompletionDao().completionByWorkOrderId("WO-1"))
            assertTrue(db.workOrderCompletionDao().evidenceForCompletion("WO-1", "observation").isEmpty())
            assertTrue(db.syncQueueDao().queuedRows().isEmpty())
            assertNull(db.poleGpsDao().measurements("WO-1").first { it.poleId == "P-1" }.evidenceClientOpId)
        }

    @Test
    fun waiting_photo_blocks_complete_and_retry_sends_original_coordinates() =
        runTest {
            measure()
            gps.stageCompletion(report)
            val submitted = payload()
            val api = gpsApi()
            val handler =
                CompleteWorkOrderSyncHandler(
                    api,
                    db.workOrderCompletionDao(),
                    gps,
                    evidenceRepository = mockk(relaxed = true),
                    repairFixtures = mockk(relaxed = true),
                )
            val operation = db.workOrderCompletionDao().submissionOperation("COMP-1", "complete_work_order")!!
            assertEquals(SyncOpResult.WaitingForDependency, handler.handle(operation.payloadJson))
            coVerify(exactly = 0) { api.complete(any(), any()) }
            measure(lat = 12.0)
            db.workOrderCompletionDao().updateEvidenceUploadStatus(submitted.evidenceClientOpIds!!.single(), "synced")
            assertEquals(SyncOpResult.Done, handler.handle(operation.payloadJson))
            coVerify { api.complete("WO-1", match { it.poleLocations!!.single().lat == 10.0 }) }
        }

    @Test
    fun legacy_submission_is_upgraded_durably_and_waits_for_photos() =
        runTest {
            measure()
            db.workOrderCompletionDao().insertOrReplaceCompletion(report)
            val now = Instant.now()
            db.syncQueueDao().insert(
                com.luxmap.core.sync.SyncQueueEntity(
                    clientOpId = "COMP-1",
                    opType = "complete_work_order",
                    payloadJson = "{\"work_order_id\":\"WO-1\"}",
                    dependsOnClientOpId = null,
                    status = "queued",
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            val api = gpsApi()
            val handler =
                CompleteWorkOrderSyncHandler(
                    api,
                    db.workOrderCompletionDao(),
                    gps,
                    evidenceRepository = mockk(relaxed = true),
                    repairFixtures = mockk(relaxed = true),
                )
            assertEquals(SyncOpResult.WaitingForDependency, handler.handle("{\"work_order_id\":\"WO-1\"}"))
            assertEquals(1, payload().poleLocations!!.size)
            assertEquals(1, payload().evidenceClientOpIds!!.size)
            coVerify(exactly = 0) { api.complete(any(), any()) }
        }

    @Test
    fun failed_gps_submission_reopens_without_deleting_measurements_or_photos() =
        runTest {
            measure()
            gps.stageCompletion(report)
            val operation = db.workOrderCompletionDao().submissionOperation("COMP-1", "complete_work_order")!!
            db.syncQueueDao().updateStatus(operation.id, "failed", 0, "Missing data", Instant.now())
            db.workOrderCompletionDao().updateCompletionSubmitStatus("WO-1", "failed")
            assertTrue(gps.reopenFailedCompletion("WO-1"))
            assertEquals("draft", db.workOrderCompletionDao().completionByWorkOrderId("WO-1")!!.submitStatus)
            assertEquals(1, db.poleGpsDao().measurements("WO-1").size)
            assertEquals(1, db.workOrderCompletionDao().evidenceForCompletion("WO-1", "observation").size)
            assertTrue(files.single().isFile)
        }

    @Test
    fun returned_order_with_retaken_photo_uses_new_evidence_without_reuploading_the_old_photo() =
        runTest {
            measure()
            gps.stageCompletion(report)
            val oldPhoto = payload().evidenceClientOpIds!!.single()
            val oldUpload = db.workOrderCompletionDao().submissionOperation(oldPhoto, "upload_work_order_evidence")!!
            val oldComplete = db.workOrderCompletionDao().submissionOperation("COMP-1", "complete_work_order")!!
            db.workOrderCompletionDao().updateEvidenceUploadStatus(oldPhoto, "synced")
            db.syncQueueDao().updateStatus(oldUpload.id, "done", 0, null, Instant.now())
            db.syncQueueDao().updateStatus(oldComplete.id, "done", 0, null, Instant.now())
            db.workOrderCompletionDao().updateCompletionSubmitStatus("WO-1", "synced")
            db.workOrderCompletionDao().deleteSyncedCompletion("WO-1", "COMP-1")
            measure(lat = 11.0)
            assertTrue(gps.stageCompletion(report.copy(clientOpId = "COMP-2")))
            val next =
                Json.decodeFromString<CompletionSyncPayload>(
                    db.workOrderCompletionDao().submissionOperation("COMP-2", "complete_work_order")!!.payloadJson,
                )
            assertEquals(11.0, next.poleLocations!!.single().lat!!, 0.0)
            assertTrue(next.evidenceClientOpIds!!.single() != oldPhoto)
            assertEquals(
                "done",
                db.workOrderCompletionDao().submissionOperation(oldPhoto, "upload_work_order_evidence")!!.status,
            )
            assertEquals(2, db.syncQueueDao().queuedRows().size)
        }

    @Test
    fun rework_on_another_device_reuses_page_two_photo() =
        runTest {
            detailSync.store(gpsDetail(serverLocation("P-1", 10.0)))
            coEvery { evidenceApi.evidence("WO-1", 1, 100) } returns
                PagedResultDto(1, 100, 2, listOf(serverPhoto("wrong-pole", "observation", "P-2")))
            coEvery { evidenceApi.evidence("WO-1", 2, 100) } returns
                PagedResultDto(2, 100, 2, listOf(serverPhoto("right-photo", "observation", "P-1")))
            evidence.refreshFromServer("WO-1")
            measure(poleId = "P-2", lat = 11.0)
            assertTrue(gps.stageCompletion(report))
            val submitted = payload()
            assertEquals(setOf("P-1", "P-2"), submitted.poleLocations!!.map { it.poleId }.toSet())
            assertEquals(1, submitted.evidenceClientOpIds!!.size)
            assertEquals(
                "P-2",
                db.workOrderCompletionDao().evidenceForCompletion("WO-1", "observation").single().poleId,
            )
        }

    @Test
    fun offline_rework_reuses_complete_cache_for_old_device_measurement_without_its_file() =
        runTest {
            val oldPhoto = File.createTempFile("prior-proof", ".jpg", context.cacheDir)
            files += oldPhoto
            gps.saveCapturedPhoto("WO-1", "P-1", oldPhoto.path, 10.0, 106.0, 3.0, at.plusNanos(234))
            db.poleGpsDao().linkEvidence("WO-1", "P-1", "prior-upload")
            oldPhoto.delete()
            detailSync.store(gpsDetail(serverLocation("P-1", 10.0)))
            coEvery { evidenceApi.evidence("WO-1", 1, 100) } returns
                PagedResultDto(1, 100, 2, listOf(serverPhoto("wrong-type", "after", "P-1")))
            coEvery { evidenceApi.evidence("WO-1", 2, 100) } returns
                PagedResultDto(2, 100, 2, listOf(serverPhoto("right-photo", "observation", "P-1")))
            evidence.refreshFromServer("WO-1")
            coEvery { evidenceApi.evidence("WO-1", any(), any()) } throws IOException("offline")
            measure(poleId = "P-2", lat = 11.0)
            assertTrue(gps.stageCompletion(report))
            assertEquals(setOf("P-1", "P-2"), payload().poleLocations!!.map { it.poleId }.toSet())
            assertEquals(1, payload().evidenceClientOpIds!!.size)
        }

    @Test
    fun a_fresh_photo_is_queued_even_when_its_exif_matches_the_prior_server_measurement() =
        runTest {
            detailSync.store(gpsDetail(serverLocation("P-1", 10.0)))
            coEvery { evidenceApi.evidence("WO-1", 1, 100) } returns
                PagedResultDto(1, 100, 1, listOf(serverPhoto("prior", "observation", "P-1")))
            evidence.refreshFromServer("WO-1")
            measure()
            assertTrue(gps.stageCompletion(report))
            assertEquals(1, payload().evidenceClientOpIds!!.size)
            assertEquals(2, db.syncQueueDao().queuedRows().size)
        }

    @Test
    fun reopened_exact_exif_retake_keeps_its_unresolved_upload_dependency() =
        runTest {
            detailSync.store(gpsDetail(serverLocation("P-1", 10.0)))
            coEvery { evidenceApi.evidence("WO-1", 1, 100) } returns
                PagedResultDto(1, 100, 1, listOf(serverPhoto("prior", "observation", "P-1")))
            evidence.refreshFromServer("WO-1")
            measure()
            assertTrue(gps.stageCompletion(report))
            val firstPhoto = payload().evidenceClientOpIds!!.single()
            val complete = db.workOrderCompletionDao().submissionOperation("COMP-1", "complete_work_order")!!
            db.syncQueueDao().updateStatus(complete.id, "failed", 0, "upload not complete", at)
            db.workOrderCompletionDao().updateCompletionSubmitStatus("WO-1", "failed")

            assertTrue(gps.reopenFailedCompletion("WO-1"))
            assertTrue(gps.stageCompletion(report))
            assertEquals(listOf(firstPhoto), payload().evidenceClientOpIds)
        }

    @Test
    fun rejection_refresh_clears_only_retained_poles_with_confirmed_observations() =
        runTest {
            detailSync.store(gpsDetail(serverLocation("P-1", 10.0)))
            measure(poleId = "P-2", lat = 11.0)
            coEvery { evidenceApi.evidence("WO-1", 1, 100) } returns
                PagedResultDto(
                    1, 100, 2,
                    listOf(serverPhoto("P-1-old", "observation", "P-1"), serverPhoto("P-2-old", "observation", "P-2")),
                )

            gps.markPhotosMissingOnServer("WO-1", listOf("P-1", "P-2"))

            assertEquals(
                listOf("P-2"),
                gps.allMeasurements("WO-1").filter { it.photoMissingOnServer }.map { it.poleId },
            )
        }

    @Test
    fun a_changed_server_location_preserves_the_missing_photo_marker() =
        runTest {
            detailSync.store(gpsDetail(serverLocation("P-1", 10.0)))
            gps.markPhotosMissingOnServer("WO-1", listOf("P-1"))
            detailSync.store(gpsDetail(serverLocation("P-1", 10.5)))

            val updated = gps.allMeasurements("WO-1").single()
            assertEquals(10.5, updated.lat!!, 0.0)
            assertTrue(updated.photoMissingOnServer)
        }

    @Test
    fun wrong_kind_and_wrong_pole_cannot_cover_a_retained_measurement() =
        runTest {
            detailSync.store(gpsDetail(serverLocation("P-1", 10.0)))
            coEvery { evidenceApi.evidence("WO-1", 1, 100) } returns
                PagedResultDto(
                    1, 100, 2,
                    listOf(serverPhoto("wrong-type", "after", "P-1"), serverPhoto("wrong-pole", "observation", "P-2")),
                )
            evidence.refreshFromServer("WO-1")
            measure(poleId = "P-2", lat = 11.0)
            assertTrue(runCatching { gps.stageCompletion(report) }.exceptionOrNull() is IllegalStateException)
            assertTrue(db.syncQueueDao().queuedRows().isEmpty())
        }

    @Test
    fun refreshed_detail_replaces_server_rows_without_overwriting_device_measurements() =
        runTest {
            detailSync.store(gpsDetail(serverLocation("P-1", 10.0), serverLocation("P-2", 11.0)))
            measure("P-2", 11.5)
            detailSync.store(gpsDetail(serverLocation("P-1", 10.5), serverLocation("P-2", 11.0)))
            val rows = gps.allMeasurements("WO-1").associateBy { it.poleId }
            assertEquals(10.5, rows.getValue("P-1").lat!!, 0.0)
            assertEquals(11.5, rows.getValue("P-2").lat!!, 0.0)
            detailSync.store(gpsDetail())
            assertEquals(listOf("P-2"), gps.allMeasurements("WO-1").map { it.poleId })
        }

    @Test
    fun rework_resends_previous_server_coordinates_without_new_photos() =
        runTest {
            db.poleGpsDao().insertServerMeasurements(
                listOf(
                    LocalPoleGpsMeasurementEntity("WO-1", "P-1", 10.0, 106.0, 3.0, at, MeasurementSourceColumn.SERVER),
                ),
            )
            db.workOrderCompletionDao().insertEvidence(
                LocalWorkOrderEvidenceEntity(
                    clientOpId = "PHOTO-ROUND-1",
                    workOrderId = "WO-1",
                    kind = "observation",
                    filePath = "/round-1.jpg",
                    capturedAt = at,
                    lat = 10.0,
                    lng = 106.0,
                    uploadStatus = "synced",
                    poleId = "P-1",
                ),
            )
            measure(poleId = "P-2", lat = 11.0)
            assertTrue(gps.stageCompletion(report))
            val submitted = payload()
            assertEquals(setOf("P-1", "P-2"), submitted.poleLocations!!.map { it.poleId }.toSet())
            assertEquals(10.0, submitted.poleLocations!!.single { it.poleId == "P-1" }.lat!!, 0.0)
            assertEquals(1, submitted.evidenceClientOpIds!!.size)
        }

    @Test
    fun server_pole_without_any_photo_on_this_device_is_refused_and_nothing_is_queued() =
        runTest {
            db.poleGpsDao().insertServerMeasurements(
                listOf(
                    LocalPoleGpsMeasurementEntity("WO-1", "P-1", 10.0, 106.0, 3.0, at, MeasurementSourceColumn.SERVER),
                ),
            )
            measure(poleId = "P-2", lat = 11.0)
            val error = runCatching { gps.stageCompletion(report) }.exceptionOrNull()
            assertTrue(error is IllegalStateException)
            assertTrue(db.syncQueueDao().queuedRows().isEmpty())
            assertNull(db.workOrderCompletionDao().completionByWorkOrderId("WO-1"))
        }

    @Test
    fun pole_the_server_reported_without_a_photo_must_be_retaken_before_resubmitting() =
        runTest {
            measure()
            gps.markPhotosMissingOnServer("WO-1", listOf("P-1"))
            assertTrue(runCatching { gps.stageCompletion(report) }.exceptionOrNull() is IllegalStateException)
            assertNull(db.workOrderCompletionDao().completionByWorkOrderId("WO-1"))
            measure(lat = 10.5)
            assertTrue(gps.stageCompletion(report))
            assertEquals(10.5, payload().poleLocations!!.single().lat!!, 0.0)
        }

    @Test
    fun conflicting_exact_exif_photo_still_requires_replacement_after_server_refresh() =
        runTest {
            val completion = db.workOrderCompletionDao()
            val queue = db.syncQueueDao()
            detailSync.store(gpsDetail(serverLocation("P-1", 10.0)))
            measure()
            measure(poleId = "P-2", lat = 11.0)
            assertTrue(gps.stageCompletion(report))
            val conflictedId =
                db.poleGpsDao().measurements("WO-1")
                    .single { it.poleId == "P-1" }.evidenceClientOpId!!
            val otherId =
                db.poleGpsDao().measurements("WO-1")
                    .single { it.poleId == "P-2" }.evidenceClientOpId!!
            queue.claimUnowned("crew-1")
            val submitted = completion.submissionOperation("COMP-1", "complete_work_order")!!
            val photo = completion.submissionOperation(conflictedId, "upload_work_order_evidence")!!
            val other = completion.submissionOperation(otherId, "upload_work_order_evidence")!!
            queue.updateStatus(submitted.id, "conflict", 1, "conflict", at)
            queue.updateStatus(photo.id, "conflict", 1, "conflict", at)
            completion.updateCompletionSubmitStatus("WO-1", "conflict")

            suspend fun reopen(
                owner: String,
                snapshot: String,
            ) = completion.resolveEvidenceSubmission("WO-1", "COMP-1", false, owner, snapshot)

            assertFalse(reopen("other-user", submitted.payloadJson))
            assertFalse(reopen("crew-1", submitted.payloadJson))
            queue.updateStatus(other.id, "syncing", 1, null, at)
            assertFalse(reopen("crew-1", submitted.payloadJson))
            queue.updateStatus(other.id, "done", 1, null, at)
            assertFalse(reopen("crew-1", submitted.payloadJson + " "))
            val foreignId = queue.insert(photo.copy(id = 0, status = "conflict", ownerUserId = "another-crew"))
            assertFalse(reopen("crew-1", submitted.payloadJson))
            completion.deleteTerminalSurveyOperation(foreignId)
            assertTrue(reopen("crew-1", submitted.payloadJson))
            assertEquals("superseded", queue.statusOf(conflictedId))

            val oldPhoto = serverPhoto("OLD", "observation", "P-1")
            coEvery { evidenceApi.evidence("WO-1", 1, 100) } returns PagedResultDto(1, 100, 1, listOf(oldPhoto))
            val refreshed = evidence.refreshFromServer("WO-1").observationPoleIds()
            assertEquals(setOf("P-1"), refreshed)
            gps.confirmRetainedPhotos("WO-1", refreshed)
            detailSync.store(gpsDetail(serverLocation("P-1", 10.0)))
            assertTrue(gps.allMeasurements("WO-1").single { it.poleId == "P-1" }.photoReplacementRequired)
            assertFalse(gps.allMeasurements("WO-1").single { it.poleId == "P-2" }.photoReplacementRequired)

            val revised = report.copy(clientOpId = "COMP-2")
            val failure = runCatching { gps.stageCompletion(revised) }.exceptionOrNull()
            assertTrue(failure is IllegalStateException && failure.message.orEmpty().contains("P-1"))
            measure()
            assertTrue(gps.stageCompletion(revised))
            val replacementId =
                db.poleGpsDao().measurements("WO-1")
                    .single { it.poleId == "P-1" }.evidenceClientOpId!!
            assertTrue(replacementId != conflictedId)
            assertEquals("queued", queue.statusOf(replacementId))
        }

    @Test
    fun malformed_gps_snapshot_is_neither_accepted_nor_reopened_by_the_transaction() =
        runTest {
            measure()
            assertTrue(gps.stageCompletion(report))

            val completion = db.workOrderCompletionDao()
            val queue = db.syncQueueDao()
            queue.claimUnowned("crew-1")
            val reportOp = completion.submissionOperation("COMP-1", "complete_work_order")!!
            queue.updateStatus(reportOp.id, "conflict", 1, "conflict", at)
            completion.updateCompletionSubmitStatus("WO-1", "conflict")
            val valid = PoleLocationRequestDto("P-1", 10.0, 106.0, 3.0, at.toString())
            val invalid =
                listOf(
                    valid.copy(lat = 91.0),
                    valid.copy(lng = 181.0),
                    valid.copy(accuracyM = -1.0),
                    valid.copy(capturedAt = "invalid"),
                    valid.copy(observedLampState = "unknown"),
                )
            for (location in invalid) {
                val frozen = Json.encodeToString(CompletionSyncPayload("WO-1", poleLocations = listOf(location)))
                completion.updateCompletionPayload("COMP-1", frozen)
                assertFalse(completion.resolveEvidenceSubmission("WO-1", "COMP-1", true, "crew-1", frozen))
                assertFalse(completion.resolveEvidenceSubmission("WO-1", "COMP-1", false, "crew-1", frozen))
                assertEquals("conflict", completion.completionByWorkOrderId("WO-1")?.submitStatus)
            }
        }

    @Test
    fun remeasured_server_pole_is_sent_once_with_its_new_coordinates() =
        runTest {
            db.poleGpsDao().insertServerMeasurements(
                listOf(
                    LocalPoleGpsMeasurementEntity("WO-1", "P-1", 10.0, 106.0, 3.0, at, MeasurementSourceColumn.SERVER),
                ),
            )
            measure(poleId = "P-1", lat = 11.0)
            assertTrue(gps.stageCompletion(report))
            val location = payload().poleLocations!!.single()
            assertEquals("P-1", location.poleId)
            assertEquals(11.0, location.lat!!, 0.0)
        }

    @Test
    fun report_with_only_server_coordinates_is_refused_and_nothing_is_queued() =
        runTest {
            db.poleGpsDao().insertServerMeasurements(
                listOf(
                    LocalPoleGpsMeasurementEntity("WO-1", "P-1", 10.0, 106.0, 3.0, at, MeasurementSourceColumn.SERVER),
                ),
            )
            val error = runCatching { gps.stageCompletion(report) }.exceptionOrNull()
            assertTrue(error is IllegalStateException)
            assertTrue(db.syncQueueDao().queuedRows().isEmpty())
            assertNull(db.workOrderCompletionDao().completionByWorkOrderId("WO-1"))
        }

    @Test
    fun reopened_report_retries_exhausted_upload_while_replacing_a_rejected_photo() =
        runTest {
            measure()
            measure(poleId = "P-2", lat = 11.0)
            gps.stageCompletion(report)
            val old = payload()
            val firstPhoto = old.evidenceClientOpIds!![0]
            val secondPhoto = old.evidenceClientOpIds!![1]
            val firstOp = db.workOrderCompletionDao().submissionOperation(firstPhoto, "upload_work_order_evidence")!!
            val secondOp = db.workOrderCompletionDao().submissionOperation(secondPhoto, "upload_work_order_evidence")!!
            val complete = db.workOrderCompletionDao().submissionOperation("COMP-1", "complete_work_order")!!
            db.syncQueueDao().updateStatus(
                firstOp.id,
                "failed",
                8,
                com.luxmap.core.sync.SYNC_ATTEMPTS_EXHAUSTED,
                Instant.now(),
            )
            db.syncQueueDao().updateStatus(
                secondOp.id,
                "failed",
                0,
                com.luxmap.feature.workorder.data.sync.EVIDENCE_REPLACEMENT_REQUIRED,
                Instant.now(),
            )
            db.syncQueueDao().updateStatus(complete.id, "failed", 0, "Evidence failed", Instant.now())
            db.workOrderCompletionDao().updateCompletionSubmitStatus("WO-1", "failed")
            gps.reopenFailedCompletion("WO-1")
            measure(poleId = "P-2", lat = 12.0)
            gps.stageCompletion(report.copy(clientOpId = "COMP-2"))
            assertEquals(
                "queued",
                db.workOrderCompletionDao().submissionOperation(firstPhoto, "upload_work_order_evidence")!!.status,
            )
            assertEquals(
                0,
                db.workOrderCompletionDao().submissionOperation(
                    firstPhoto,
                    "upload_work_order_evidence",
                )!!.attemptCount,
            )
        }

    @Test
    fun interrupted_complete_is_selected_for_recovery() =
        runTest {
            measure()
            gps.stageCompletion(report)
            val operation = db.workOrderCompletionDao().submissionOperation("COMP-1", "complete_work_order")!!
            db.syncQueueDao().updateStatus(operation.id, "syncing", 0, null, Instant.now())
            assertTrue(db.syncQueueDao().queuedRows().any { it.clientOpId == "COMP-1" })
            db.workOrderCompletionDao().insertOrReplaceCompletion(
                report.copy(workOrderId = "WO-OTHER", clientOpId = "COMP-OTHER"),
            )
            db.syncQueueDao().insert(operation.copy(id = 0, clientOpId = "COMP-OTHER", status = "syncing"))
            assertTrue(db.syncQueueDao().queuedRows().any { it.clientOpId == "COMP-OTHER" })
        }
}
