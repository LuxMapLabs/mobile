package com.luxmap.feature.survey.data.dao

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import com.luxmap.core.database.AppDatabase
import com.luxmap.feature.survey.data.entity.LocalPolePhotoEntity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class PolePhotoDaoTest {
    private lateinit var database: AppDatabase
    private lateinit var dao: PolePhotoDao

    private fun photo(
        photoId: String,
        workOrderId: String = "WO-1",
        poleId: String = "POLE-1",
        capturedAt: Instant = Instant.parse("2026-10-15T10:00:00Z"),
    ) = LocalPolePhotoEntity(
        photoId = photoId,
        workOrderId = workOrderId,
        poleId = poleId,
        filePath = "/data/pole-photos/$photoId.jpg",
        capturedAt = capturedAt,
        lat = 10.97,
        lng = 106.49,
    )

    @Before
    fun setUp() {
        database =
            Room
                .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        dao = database.polePhotoDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun observeByWorkOrderReturnsOnlyRowsForThatWorkOrder() =
        runTest {
            dao.insert(photo("PH-1", workOrderId = "WO-1"))
            dao.insert(photo("PH-2", workOrderId = "WO-2"))

            dao.observeByWorkOrder("WO-1").test {
                assertEquals(listOf("PH-1"), awaitItem().map { it.photoId })
            }
        }

    @Test
    fun observeByWorkOrderOrdersNewestFirst() =
        runTest {
            dao.insert(photo("OLD", capturedAt = Instant.parse("2026-10-15T09:00:00Z")))
            dao.insert(photo("NEW", capturedAt = Instant.parse("2026-10-15T10:00:00Z")))

            dao.observeByWorkOrder("WO-1").test {
                assertEquals(listOf("NEW", "OLD"), awaitItem().map { it.photoId })
            }
        }

    @Test
    fun aGalleryReplacementTakenBeforeTheCurrentPhotoStillComesFirst() =
        runTest {
            dao.insert(photo("CAMERA", capturedAt = Instant.parse("2026-10-15T10:00:00Z")))
            dao.insert(photo("GALLERY", capturedAt = Instant.parse("2026-10-14T20:00:00Z")))

            dao.observeByWorkOrder("WO-1").test {
                assertEquals(listOf("GALLERY", "CAMERA"), awaitItem().map { it.photoId })
            }
            assertEquals(listOf("GALLERY", "CAMERA"), dao.byPole("WO-1", "POLE-1").map { it.photoId })
        }

    @Test
    fun observeByWorkOrderCanReturnTwoRowsForTheSamePoleWhenRecaptured() =
        runTest {
            dao.insert(photo("FIRST", poleId = "POLE-1", capturedAt = Instant.parse("2026-10-15T09:00:00Z")))
            dao.insert(photo("SECOND", poleId = "POLE-1", capturedAt = Instant.parse("2026-10-15T10:00:00Z")))

            dao.observeByWorkOrder("WO-1").test {
                val rows = awaitItem()
                assertEquals(2, rows.size)
                assertEquals(setOf("POLE-1"), rows.map { it.poleId }.toSet())
            }

            @Test
            fun acknowledgingAiComparisonUpdatesOnlyTheCurrentMediaInTheWorkOrder() =
                runTest {
                    dao.insert(photo("FIRST").copy(engineerObservation = "off"))
                    dao.insert(photo("SECOND").copy(engineerObservation = "on"))

                    dao.acknowledgeAiComparison("WO-2", "SECOND")
                    assertEquals(false, dao.byId("SECOND")?.aiComparisonAcknowledged)
                    dao.acknowledgeAiComparison("WO-1", "FIRST")
                    assertEquals(false, dao.byId("FIRST")?.aiComparisonAcknowledged)

                    dao.acknowledgeAiComparison("WO-1", "SECOND")
                    assertEquals(true, dao.byId("SECOND")?.aiComparisonAcknowledged)
                    assertEquals("on", dao.byId("SECOND")?.engineerObservation)
                }
        }

    @Test
    fun byServerPhotoIdReturnsTheMatchingRow() =
        runTest {
            dao.insert(photo("PH-1"))
            dao.updateServerPhotoId("PH-1", "PPH-000001")

            val row = dao.byServerPhotoId("PPH-000001")

            assertEquals("PH-1", row?.photoId)
        }

    @Test
    fun byServerPhotoIdReturnsNullWhenNoRowMatches() =
        runTest {
            dao.insert(photo("PH-1"))

            assertEquals(null, dao.byServerPhotoId("PPH-DOES-NOT-EXIST"))
        }

    @Test
    fun updateAiResultSetsAllAiFieldsOnTheMatchingRow() =
        runTest {
            dao.insert(photo("PH-1"))
            val analyzedAt = Instant.parse("2026-10-16T10:00:10Z")
            val decidedAt = Instant.parse("2026-10-16T11:00:00Z")

            dao.updateAiResult(
                photoId = "PH-1",
                aiStatus = "available",
                cvState = "on",
                confidence = 0.92,
                modelVersion = "cv-v1",
                analyzedAt = analyzedAt,
                finalCvState = null,
                reviewNote = null,
                reviewedBy = null,
                reviewedAt = null,
                decision = "confirm",
                decisionNote = "Đã kiểm tra thực tế",
                decidedBy = "U-9",
                decidedAt = decidedAt,
            )

            val row = dao.byId("PH-1")
            assertEquals("available", row?.aiStatus)
            assertEquals("on", row?.cvState)
            assertEquals(0.92, row?.confidence)
            assertEquals("cv-v1", row?.modelVersion)
            assertEquals(analyzedAt, row?.analyzedAt)
            assertEquals("confirm", row?.decision)
            assertEquals("Đã kiểm tra thực tế", row?.decisionNote)
            assertEquals("U-9", row?.decidedBy)
            assertEquals(decidedAt, row?.decidedAt)
        }

    @Test
    fun updateDraftReviewSetsBothDraftColumns() =
        runTest {
            dao.insert(photo("PH-1"))

            dao.updateDraftReview("PH-1", "off", "Thấy đèn tắt khi kiểm tra")

            val row = dao.byId("PH-1")
            assertEquals("off", row?.draftFinalCvState)
            assertEquals("Thấy đèn tắt khi kiểm tra", row?.draftReviewNote)
        }

    @Test
    fun updateDraftReviewWithNullsClearsAPreviouslySavedDraft() =
        runTest {
            dao.insert(photo("PH-1"))
            dao.updateDraftReview("PH-1", "off", "Thấy đèn tắt khi kiểm tra")

            dao.updateDraftReview("PH-1", null, null)

            val row = dao.byId("PH-1")
            assertEquals(null, row?.draftFinalCvState)
            assertEquals(null, row?.draftReviewNote)
        }

    @Test
    fun updateAiResultDoesNotTouchAPreviouslySavedDraft() =
        runTest {
            dao.insert(photo("PH-1"))
            dao.updateDraftReview("PH-1", "off", "Thấy đèn tắt khi kiểm tra")

            dao.updateAiResult(
                photoId = "PH-1",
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

            val row = dao.byId("PH-1")
            assertEquals("off", row?.draftFinalCvState)
            assertEquals("Thấy đèn tắt khi kiểm tra", row?.draftReviewNote)
        }

    @Test
    fun updateUploadAiResultWritesTheAiFieldsAndKeepsTheDraftReview() =
        runTest {
            dao.insert(photo("PH-1").copy(draftFinalCvState = "on", draftReviewNote = "thấy sáng"))
            dao.updateUploadAiResult("PH-1", "available", "off", 0.9, "cv-1", Instant.parse("2026-11-17T03:00:00Z"))

            val row = dao.byId("PH-1")!!
            assertEquals("available", row.aiStatus)
            assertEquals("off", row.cvState)
            assertEquals(0.9, row.confidence!!, 0.0)
            assertEquals("cv-1", row.modelVersion)
            assertEquals("on", row.draftFinalCvState)
            assertEquals("thấy sáng", row.draftReviewNote)
        }
}
