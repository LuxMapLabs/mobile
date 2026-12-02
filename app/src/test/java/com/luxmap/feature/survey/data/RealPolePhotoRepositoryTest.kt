package com.luxmap.feature.survey.data

import com.luxmap.core.network.WorkOrdersApi
import com.luxmap.core.sync.SyncQueueDao
import com.luxmap.core.sync.SyncQueueEntity
import com.luxmap.core.sync.SyncQueueManager
import com.luxmap.feature.survey.data.dao.PolePhotoDao
import com.luxmap.feature.survey.data.dto.PolePhotoItemDto
import com.luxmap.feature.survey.data.dto.PolePhotoVideoDto
import com.luxmap.feature.survey.data.entity.LocalPolePhotoEntity
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

private fun localPhoto(
    photoId: String = "PHOTO-1",
    serverPhotoId: String? = null,
) = LocalPolePhotoEntity(
    photoId = photoId,
    workOrderId = "WO-1",
    poleId = "POLE-1",
    filePath = "/data/photo.jpg",
    capturedAt = Instant.parse("2026-10-16T10:00:00Z"),
    lat = 10.97,
    lng = 106.49,
    serverPhotoId = serverPhotoId,
)

private fun polePhotoItemDto(
    photoId: String = "PPH-000001",
    aiStatus: String = "available",
    cvState: String? = "on",
    confidence: Double? = 0.92,
    video: PolePhotoVideoDto? = null,
) = PolePhotoItemDto(
    photoId = photoId,
    workOrderId = "WO-1",
    poleId = "POLE-1",
    dataSource = "pole_photo",
    capturedAt = "2026-10-16T10:00:00Z",
    lat = 10.97,
    lng = 106.49,
    uploadedBy = "U-1",
    uploadedAt = "2026-10-16T10:00:05Z",
    aiStatus = aiStatus,
    cvState = cvState,
    confidence = confidence,
    modelVersion = "cv-v1",
    artifactVersion = "art-v1",
    analyzedAt = "2026-10-16T10:00:10Z",
    video = video,
)

private fun queueRow(
    clientOpId: String,
    status: String,
) = SyncQueueEntity(
    clientOpId = clientOpId,
    opType = "upload_pole_photo",
    payloadJson = "{}",
    dependsOnClientOpId = null,
    status = status,
    attemptCount = 0,
    lastError = null,
    createdAt = Instant.parse("2026-10-16T10:00:00Z"),
    updatedAt = Instant.parse("2026-10-16T10:00:00Z"),
)

class RealPolePhotoRepositoryTest {
    @Test
    fun `a photo taken after an offline start waits for that start before uploading`() =
        runTest {
            val dao = mockk<PolePhotoDao>(relaxed = true)
            val syncQueueDao =
                mockk<SyncQueueDao>(relaxed = true) {
                    coEvery { statusOf("start:WO-1", null) } returns "queued"
                }
            val repository =
                RealPolePhotoRepository(
                    mockk(relaxed = true),
                    dao,
                    SyncQueueManager(syncQueueDao, mockk(relaxed = true)),
                    syncQueueDao,
                )

            val result = repository.capture("WO-1", "POLE-1", "/data/photo.jpg", 10.97, 106.49, observation = "on")

            coVerify {
                dao.stageCapture(result, match { it.dependsOnClientOpId == "start:WO-1" })
            }
        }

    @Test
    fun `capture stages the photo and an upload op keyed by its photo id`() =
        runTest {
            val api = mockk<WorkOrdersApi>(relaxed = true)
            val dao = mockk<PolePhotoDao>(relaxed = true)
            val syncQueueDao = mockk<SyncQueueDao>(relaxed = true)
            val syncQueueManager = SyncQueueManager(syncQueueDao, mockk(relaxed = true))
            val repository = RealPolePhotoRepository(api, dao, syncQueueManager, syncQueueDao)

            val result =
                repository.capture(
                    workOrderId = "WO-1",
                    poleId = "POLE-1",
                    filePath = "/data/photo.jpg",
                    lat = 10.97,
                    lng = 106.49,
                )

            coVerify {
                dao.stageCapture(
                    match {
                        it.photoId == result.photoId && it.workOrderId == "WO-1" &&
                            it.poleId == "POLE-1" && it.filePath == "/data/photo.jpg"
                    },
                    match {
                        it.opType == "upload_pole_photo" && it.clientOpId == result.photoId &&
                            it.payloadJson == "{\"photo_id\":\"${result.photoId}\"}"
                    },
                )
            }
        }

    @Test
    fun `capture stores where the file came from and how the label was chosen`() =
        runTest {
            val dao = mockk<PolePhotoDao>(relaxed = true)
            val syncQueueManager =
                mockk<SyncQueueManager>(relaxed = true) { coEvery { pendingStartOf(any()) } returns null }
            val repository =
                RealPolePhotoRepository(mockk(relaxed = true), dao, syncQueueManager, mockk(relaxed = true))
            val takenAt = java.time.Instant.parse("2026-11-28T13:15:00Z")

            repository.capture(
                workOrderId = "WO-1",
                poleId = "POLE-1",
                filePath = "/data/gallery-1.jpg",
                lat = 10.97,
                lng = 106.49,
                fileCapturedAt = takenAt,
                locationFromDevice = true,
                observedAfterAi = true,
            )

            coVerify {
                dao.stageCapture(
                    match { it.fileCapturedAt == takenAt && it.locationFromDevice && it.observedAfterAi },
                    any(),
                )
            }
        }

    @Test
    fun `captureVideo stages the video with its matching upload operation`() =
        runTest {
            val api = mockk<WorkOrdersApi>(relaxed = true)
            val dao = mockk<PolePhotoDao>(relaxed = true)
            val syncQueueDao = mockk<SyncQueueDao>(relaxed = true)
            val syncQueueManager = SyncQueueManager(syncQueueDao, mockk(relaxed = true))
            val repository = RealPolePhotoRepository(api, dao, syncQueueManager, syncQueueDao)

            val result =
                repository.captureVideo(
                    workOrderId = "WO-1",
                    poleId = "POLE-1",
                    filePath = "/data/clip.mp4",
                    lat = 10.97,
                    lng = 106.49,
                    observation = "off",
                )

            coVerify {
                dao.stageCapture(
                    match {
                        it.photoId == result.photoId && it.workOrderId == "WO-1" &&
                            it.poleId == "POLE-1" && it.filePath == "/data/clip.mp4" && it.mediaType == "video" &&
                            it.engineerObservation == "off" && it.draftFinalCvState == "off"
                    },
                    match {
                        it.opType == "upload_pole_video" && it.clientOpId == result.photoId &&
                            it.payloadJson == "{\"photo_id\":\"${result.photoId}\"}"
                    },
                )
            }
        }

    @Test
    fun `observeUploadStatuses maps sync_queue rows by clientOpId`() =
        runTest {
            val api = mockk<WorkOrdersApi>()
            val dao = mockk<PolePhotoDao>()
            val syncQueueManager = mockk<SyncQueueManager>()
            val syncQueueDao = mockk<SyncQueueDao>()
            every { syncQueueDao.observeStatusesFor(listOf("PHOTO-1", "PHOTO-2")) } returns
                flowOf(listOf(queueRow("PHOTO-1", "done"), queueRow("PHOTO-2", "failed")))
            val repository = RealPolePhotoRepository(api, dao, syncQueueManager, syncQueueDao)

            val result = repository.observeUploadStatuses(listOf("PHOTO-1", "PHOTO-2"))

            assertEquals(mapOf("PHOTO-1" to "done", "PHOTO-2" to "failed"), result.first())
        }

    @Test
    fun `observeUploadStatuses returns an empty map without querying when given no ids`() =
        runTest {
            val api = mockk<WorkOrdersApi>()
            val dao = mockk<PolePhotoDao>()
            val syncQueueManager = mockk<SyncQueueManager>()
            val syncQueueDao = mockk<SyncQueueDao>()
            val repository = RealPolePhotoRepository(api, dao, syncQueueManager, syncQueueDao)

            val result = repository.observeUploadStatuses(emptyList())

            assertEquals(emptyMap<String, String>(), result.first())
        }

    @Test
    fun `fetchResult looks up the local row by serverPhotoId then writes the AI result onto it`() =
        runTest {
            val api = mockk<WorkOrdersApi>()
            val dao = mockk<PolePhotoDao>(relaxed = true)
            val syncQueueManager = mockk<SyncQueueManager>()
            val syncQueueDao = mockk<SyncQueueDao>()
            coEvery { api.polePhotoDetail("WO-1", "PPH-000001") } returns polePhotoItemDto()
            coEvery { dao.byServerPhotoId("PPH-000001") } returns localPhoto(serverPhotoId = "PPH-000001")
            coEvery { dao.byId("PHOTO-1") } returns
                localPhoto(serverPhotoId = "PPH-000001").copy(aiStatus = "available", cvState = "on")
            val repository = RealPolePhotoRepository(api, dao, syncQueueManager, syncQueueDao)

            val result = repository.fetchResult("WO-1", "PPH-000001")

            assertTrue(result.isSuccess)
            assertEquals("on", result.getOrNull()?.cvState)
            coVerify {
                dao.updateAiResult(
                    photoId = "PHOTO-1",
                    aiStatus = "available",
                    cvState = "on",
                    confidence = 0.92,
                    modelVersion = "cv-v1",
                    analyzedAt = Instant.parse("2026-10-16T10:00:10Z"),
                    finalCvState = null,
                    reviewNote = null,
                    reviewedBy = null,
                    reviewedAt = null,
                    decision = null,
                    decisionNote = null,
                    decidedBy = null,
                    decidedAt = null,
                )
            }
        }

    @Test
    fun `fetchResult writes the video url onto the row when the server includes a video`() =
        runTest {
            val api = mockk<WorkOrdersApi>()
            val dao = mockk<PolePhotoDao>(relaxed = true)
            val syncQueueManager = mockk<SyncQueueManager>()
            val syncQueueDao = mockk<SyncQueueDao>()
            val videoUrl = "/api/v1/work-orders/WO-1/pole-photos/PPH-000001/video"
            coEvery { api.polePhotoDetail("WO-1", "PPH-000001") } returns
                polePhotoItemDto(video = PolePhotoVideoDto(videoUrl = videoUrl))
            coEvery { dao.byServerPhotoId("PPH-000001") } returns localPhoto(serverPhotoId = "PPH-000001")
            coEvery { dao.byId("PHOTO-1") } returns localPhoto(serverPhotoId = "PPH-000001")
            val repository = RealPolePhotoRepository(api, dao, syncQueueManager, syncQueueDao)

            repository.fetchResult("WO-1", "PPH-000001")

            coVerify {
                dao.updateAiResult(
                    photoId = "PHOTO-1",
                    aiStatus = "available",
                    cvState = "on",
                    confidence = 0.92,
                    modelVersion = "cv-v1",
                    analyzedAt = Instant.parse("2026-10-16T10:00:10Z"),
                    finalCvState = null,
                    reviewNote = null,
                    reviewedBy = null,
                    reviewedAt = null,
                    decision = null,
                    decisionNote = null,
                    decidedBy = null,
                    decidedAt = null,
                    videoUrl = "/api/v1/work-orders/WO-1/pole-photos/PPH-000001/video",
                )
            }
        }

    @Test
    fun `saveDraftReview writes both draft columns onto the row matching that serverPhotoId`() =
        runTest {
            val api = mockk<WorkOrdersApi>()
            val dao = mockk<PolePhotoDao>(relaxed = true)
            val syncQueueManager = mockk<SyncQueueManager>()
            val syncQueueDao = mockk<SyncQueueDao>()
            coEvery { dao.byServerPhotoId("PPH-000001") } returns localPhoto(serverPhotoId = "PPH-000001")
            val repository = RealPolePhotoRepository(api, dao, syncQueueManager, syncQueueDao)

            repository.saveDraftReview("PPH-000001", "off", "Thấy đèn tắt khi kiểm tra")

            coVerify { dao.updateDraftReview("PHOTO-1", "off", "Thấy đèn tắt khi kiểm tra") }
        }

    @Test
    fun `confirming a status stores it with a trimmed note and drops a blank one`() =
        runTest {
            val dao = mockk<PolePhotoDao>(relaxed = true)
            val repository = RealPolePhotoRepository(mockk(), dao, mockk(), mockk())

            repository.confirmStatus("WO-1", "PHOTO-1", "on", "  Đèn chập chờn  ")
            repository.confirmStatus("WO-1", "PHOTO-2", "off", "   ")

            coVerify { dao.confirmStatus("WO-1", "PHOTO-1", "on", "Đèn chập chờn") }
            coVerify { dao.confirmStatus("WO-1", "PHOTO-2", "off", null) }
        }

    @Test
    fun `only on or off can be confirmed`() =
        runTest {
            val dao = mockk<PolePhotoDao>(relaxed = true)
            val repository = RealPolePhotoRepository(mockk(), dao, mockk(), mockk())

            val result = runCatching { repository.confirmStatus("WO-1", "PHOTO-1", "unsure", null) }

            assertTrue(result.exceptionOrNull() is IllegalArgumentException)
            coVerify(exactly = 0) { dao.confirmStatus(any(), any(), any(), any()) }
        }

    @Test
    fun `saveDraftReview does nothing when no local row matches that serverPhotoId`() =
        runTest {
            val api = mockk<WorkOrdersApi>()
            val dao = mockk<PolePhotoDao>(relaxed = true)
            val syncQueueManager = mockk<SyncQueueManager>()
            val syncQueueDao = mockk<SyncQueueDao>()
            coEvery { dao.byServerPhotoId("PPH-000001") } returns null
            val repository = RealPolePhotoRepository(api, dao, syncQueueManager, syncQueueDao)

            repository.saveDraftReview("PPH-000001", "off", "note")

            coVerify(exactly = 0) { dao.updateDraftReview(any(), any(), any()) }
        }

    @Test
    fun `enqueuePendingReviews sends only the latest draft per pole`() =
        runTest {
            val api = mockk<WorkOrdersApi>()
            val dao = mockk<PolePhotoDao>()
            val syncQueueManager =
                mockk<SyncQueueManager>(relaxed = true) { coEvery { pendingStartOf(any()) } returns null }
            val syncQueueDao = mockk<SyncQueueDao>()
            coEvery { dao.latestUnskippedDrafts("WO-1") } returns
                listOf(localPhoto(photoId = "PHOTO-1").copy(draftFinalCvState = "off"))
            val repository = RealPolePhotoRepository(api, dao, syncQueueManager, syncQueueDao)

            val count = repository.enqueuePendingReviews("WO-1")

            assertEquals(1, count)
            coVerify {
                syncQueueManager.enqueue(
                    opType = "submit_pole_photo_review",
                    payloadJson = "{\"photo_id\":\"PHOTO-1\"}",
                    clientOpId = "PHOTO-1:review",
                    // Not uploaded yet, so the review waits for the photo's upload op.
                    dependsOnClientOpId = "PHOTO-1",
                )
            }
            coVerify(exactly = 0) { syncQueueManager.enqueue(any(), any(), "PHOTO-2:review", any()) }
        }

    @Test
    fun `enqueuePendingReviews enqueues nothing when no photo has a draft`() =
        runTest {
            val api = mockk<WorkOrdersApi>()
            val dao = mockk<PolePhotoDao>()
            val syncQueueManager =
                mockk<SyncQueueManager>(relaxed = true) { coEvery { pendingStartOf(any()) } returns null }
            val syncQueueDao = mockk<SyncQueueDao>()
            coEvery { dao.latestUnskippedDrafts("WO-1") } returns emptyList()
            val repository = RealPolePhotoRepository(api, dao, syncQueueManager, syncQueueDao)

            val count = repository.enqueuePendingReviews("WO-1")

            assertEquals(0, count)
            coVerify(exactly = 0) { syncQueueManager.enqueue(any(), any(), any()) }
        }

    @Test
    fun `fetchResult fails when no local row matches that serverPhotoId`() =
        runTest {
            val api = mockk<WorkOrdersApi>()
            val dao = mockk<PolePhotoDao>()
            val syncQueueManager = mockk<SyncQueueManager>()
            val syncQueueDao = mockk<SyncQueueDao>()
            coEvery { api.polePhotoDetail("WO-1", "PPH-000001") } returns polePhotoItemDto()
            coEvery { dao.byServerPhotoId("PPH-000001") } returns null
            val repository = RealPolePhotoRepository(api, dao, syncQueueManager, syncQueueDao)

            assertTrue(repository.fetchResult("WO-1", "PPH-000001").isFailure)
        }

    @Test
    fun `fetchResult fails when the backend request fails`() =
        runTest {
            val api = mockk<WorkOrdersApi>()
            val dao = mockk<PolePhotoDao>()
            val syncQueueManager = mockk<SyncQueueManager>()
            val syncQueueDao = mockk<SyncQueueDao>()
            coEvery { api.polePhotoDetail("WO-1", "PPH-000001") } throws IllegalStateException("network down")
            val repository = RealPolePhotoRepository(api, dao, syncQueueManager, syncQueueDao)

            assertTrue(repository.fetchResult("WO-1", "PPH-000001").isFailure)
        }

    @Test
    fun `cachedResult delegates straight to the DAO's byServerPhotoId lookup`() =
        runTest {
            val api = mockk<WorkOrdersApi>()
            val dao = mockk<PolePhotoDao>()
            val syncQueueManager = mockk<SyncQueueManager>()
            val syncQueueDao = mockk<SyncQueueDao>()
            val cached = localPhoto(serverPhotoId = "PPH-000001")
            coEvery { dao.byServerPhotoId("PPH-000001") } returns cached
            val repository = RealPolePhotoRepository(api, dao, syncQueueManager, syncQueueDao)

            assertEquals(cached, repository.cachedResult("PPH-000001"))
        }
}
