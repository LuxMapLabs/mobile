package com.luxmap.feature.survey.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.luxmap.core.sync.SyncQueueEntity
import com.luxmap.feature.survey.data.entity.LocalPolePhotoEntity
import com.luxmap.feature.survey.data.entity.LocalSurveyPoleSkipEntity
import kotlinx.coroutines.flow.Flow
import java.time.Instant

@Dao
interface PolePhotoDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(photo: LocalPolePhotoEntity)

    @Insert
    suspend fun insertUpload(operation: SyncQueueEntity)

    @Transaction
    suspend fun stageCapture(
        photo: LocalPolePhotoEntity,
        operation: SyncQueueEntity,
    ) {
        insert(photo)
        deleteSkip(photo.workOrderId, photo.poleId)
        insertUpload(operation)
    }

    @Query("SELECT * FROM local_pole_photo WHERE workOrderId = :workOrderId ORDER BY rowid DESC")
    fun observeByWorkOrder(workOrderId: String): Flow<List<LocalPolePhotoEntity>>

    @Query(
        """
        SELECT photo.* FROM local_pole_photo AS photo
        WHERE photo.workOrderId = :workOrderId AND photo.draftFinalCvState IS NOT NULL
            AND NOT EXISTS (
                SELECT 1 FROM local_survey_pole_skip AS skip
                WHERE skip.workOrderId = photo.workOrderId AND skip.poleId = photo.poleId
            )
            AND photo.rowid = (
                SELECT MAX(latest.rowid) FROM local_pole_photo AS latest
                WHERE latest.workOrderId = photo.workOrderId AND latest.poleId = photo.poleId
            )
        """,
    )
    suspend fun latestUnskippedDrafts(workOrderId: String): List<LocalPolePhotoEntity>

    @Query(
        """
        UPDATE local_pole_photo SET aiComparisonAcknowledged = 1
        WHERE workOrderId = :workOrderId AND photoId = :localMediaId
            AND NOT EXISTS (
                SELECT 1 FROM local_survey_pole_skip AS skip
                WHERE skip.workOrderId = local_pole_photo.workOrderId AND skip.poleId = local_pole_photo.poleId
            )
            AND rowid = (
                SELECT MAX(latest.rowid) FROM local_pole_photo AS latest
                WHERE latest.workOrderId = local_pole_photo.workOrderId AND latest.poleId = local_pole_photo.poleId
            )
        """,
    )
    suspend fun acknowledgeAiComparison(
        workOrderId: String,
        localMediaId: String,
    )

    @Query(
        """
        UPDATE local_pole_photo
        SET draftFinalCvState = :status, draftReviewNote = :note, aiComparisonAcknowledged = 1
        WHERE workOrderId = :workOrderId AND photoId = :localMediaId
            AND NOT EXISTS (
                SELECT 1 FROM local_survey_pole_skip AS skip
                WHERE skip.workOrderId = local_pole_photo.workOrderId AND skip.poleId = local_pole_photo.poleId
            )
            AND rowid = (
                SELECT MAX(latest.rowid) FROM local_pole_photo AS latest
                WHERE latest.workOrderId = local_pole_photo.workOrderId AND latest.poleId = local_pole_photo.poleId
            )
        """,
    )
    suspend fun confirmStatus(
        workOrderId: String,
        localMediaId: String,
        status: String,
        note: String?,
    )

    @Query(
        """
        UPDATE local_pole_photo
        SET aiComparisonAcknowledged = 0, draftReviewNote = NULL,
            draftFinalCvState = CASE WHEN engineerObservation IN ('on', 'off') THEN engineerObservation END
        WHERE workOrderId = :workOrderId AND photoId = :localMediaId
            AND NOT EXISTS (
                SELECT 1 FROM local_survey_pole_skip AS skip
                WHERE skip.workOrderId = local_pole_photo.workOrderId AND skip.poleId = local_pole_photo.poleId
            )
            AND rowid = (
                SELECT MAX(latest.rowid) FROM local_pole_photo AS latest
                WHERE latest.workOrderId = local_pole_photo.workOrderId AND latest.poleId = local_pole_photo.poleId
            )
        """,
    )
    suspend fun clearConfirmation(
        workOrderId: String,
        localMediaId: String,
    )

    @Query("SELECT * FROM local_pole_photo WHERE photoId = :photoId LIMIT 1")
    suspend fun byId(photoId: String): LocalPolePhotoEntity?

    @Query("DELETE FROM local_pole_photo WHERE photoId = :photoId")
    suspend fun deleteByPolePhotoId(photoId: String)

    @Query("SELECT * FROM local_pole_photo WHERE serverPhotoId = :serverPhotoId LIMIT 1")
    suspend fun byServerPhotoId(serverPhotoId: String): LocalPolePhotoEntity?

    @Query("DELETE FROM local_pole_photo WHERE workOrderId = :workOrderId AND serverPhotoId = :serverPhotoId")
    suspend fun deleteByServerPhotoId(
        workOrderId: String,
        serverPhotoId: String,
    )

    @Query(
        "SELECT * FROM local_pole_photo WHERE workOrderId = :workOrderId AND poleId = :poleId " +
            "ORDER BY rowid DESC",
    )
    suspend fun byPole(
        workOrderId: String,
        poleId: String,
    ): List<LocalPolePhotoEntity>

    @Query("DELETE FROM local_pole_photo WHERE photoId IN (:photoIds)")
    suspend fun deleteByIds(photoIds: List<String>)

    @Query("UPDATE local_pole_photo SET serverPhotoId = :serverPhotoId WHERE photoId = :photoId")
    suspend fun updateServerPhotoId(
        photoId: String,
        serverPhotoId: String,
    )

    @Query(
        """
        UPDATE local_pole_photo SET
            aiStatus = :aiStatus,
            cvState = :cvState,
            confidence = :confidence,
            modelVersion = :modelVersion,
            analyzedAt = :analyzedAt
        WHERE photoId = :photoId
        """,
    )
    suspend fun updateUploadAiResult(
        photoId: String,
        aiStatus: String,
        cvState: String?,
        confidence: Double?,
        modelVersion: String?,
        analyzedAt: Instant?,
    )

    // Writes the full server PolePhotoItem snapshot into Room. Used both after fetching the AI
    // result (GET) and after a review (PATCH .../review) - both return the same full item shape.
    @Query(
        """
        UPDATE local_pole_photo SET
            aiStatus = :aiStatus,
            cvState = :cvState,
            confidence = :confidence,
            modelVersion = :modelVersion,
            analyzedAt = :analyzedAt,
            finalCvState = :finalCvState,
            reviewNote = :reviewNote,
            reviewedBy = :reviewedBy,
            reviewedAt = :reviewedAt,
            decision = :decision,
            decisionNote = :decisionNote,
            decidedBy = :decidedBy,
            decidedAt = :decidedAt,
            videoUrl = :videoUrl
        WHERE photoId = :photoId
        """,
    )
    suspend fun updateAiResult(
        photoId: String,
        aiStatus: String,
        cvState: String?,
        confidence: Double?,
        modelVersion: String?,
        analyzedAt: Instant?,
        finalCvState: String?,
        reviewNote: String?,
        reviewedBy: String?,
        reviewedAt: Instant?,
        decision: String?,
        decisionNote: String?,
        decidedBy: String?,
        decidedAt: Instant?,
        videoUrl: String? = null,
    )

    @Query(
        """
        UPDATE local_pole_photo SET
            draftFinalCvState = :draftFinalCvState,
            draftReviewNote = :draftReviewNote
        WHERE photoId = :photoId
        """,
    )
    suspend fun updateDraftReview(
        photoId: String,
        draftFinalCvState: String?,
        draftReviewNote: String?,
    )

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSkip(skip: LocalSurveyPoleSkipEntity)

    @Query(
        """
        SELECT photo.* FROM local_pole_photo AS photo
        WHERE photo.workOrderId = :workOrderId AND photo.poleId = :poleId AND photo.serverPhotoId IS NULL
            AND EXISTS (
                SELECT 1 FROM sync_queue WHERE clientOpId = photo.photoId AND status IN ('failed', 'conflict')
            )
        """,
    )
    suspend fun rejectedMedia(
        workOrderId: String,
        poleId: String,
    ): List<LocalPolePhotoEntity>

    @Query(
        "DELETE FROM sync_queue WHERE clientOpId IN (:clientOpIds) AND " +
            "(status IN ('failed', 'conflict') OR (opType = 'submit_pole_photo_review' AND status = 'queued'))",
    )
    suspend fun deleteRejectedMediaOperations(clientOpIds: List<String>)

    @Transaction
    suspend fun skipAndDropRejectedMedia(skip: LocalSurveyPoleSkipEntity): List<LocalPolePhotoEntity> {
        val rejected = rejectedMedia(skip.workOrderId, skip.poleId)
        deleteRejectedMediaOperations(rejected.flatMap { listOf(it.photoId, "${it.photoId}:review") })
        deleteByIds(rejected.map { it.photoId })
        upsertSkip(skip)
        return rejected
    }

    @Query("DELETE FROM local_survey_pole_skip WHERE workOrderId = :workOrderId AND poleId = :poleId")
    suspend fun deleteSkip(
        workOrderId: String,
        poleId: String,
    )

    @Query("SELECT * FROM local_survey_pole_skip WHERE workOrderId = :workOrderId")
    fun observeSkips(workOrderId: String): Flow<List<LocalSurveyPoleSkipEntity>>
}
