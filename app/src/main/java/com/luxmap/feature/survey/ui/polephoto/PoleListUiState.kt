package com.luxmap.feature.survey.ui.polephoto

import com.luxmap.core.theme.SyncStatus
import java.time.Instant

fun poleNumberLabel(position: Int?): String = position?.let { "Cột $it" } ?: "Chưa có GPS"

fun com.luxmap.feature.survey.data.PoleListItem.isMissingLocation(): Boolean = lat == null || lng == null

data class PoleLuxInfo(
    val luxValue: Double,
    val isSyncFailed: Boolean,
)

data class PoleListRowState(
    val poleId: String,
    val position: Int?,
    val fixtureStatus: String,
    // The real backend photo_id, only known once UploadPolePhotoSyncHandler captures it from
    // the upload response - not the local row's own id. Null until then.
    val serverPhotoId: String?,
    val syncStatus: SyncStatus?,
    // True when this pole's latest photo has a draft review not yet sent (Task 3's
    // enqueuePendingReviews is what sends it, on "Hoàn tất").
    val hasPendingReview: Boolean = false,
    val hasPendingDecision: Boolean = false,
    val aiVerdict: PoleAiVerdict? = null,
    val isConfirmed: Boolean = false,
    val identification: com.luxmap.feature.survey.data.PoleListItem? = null,
    val lux: PoleLuxInfo? = null,
    // The engineer's own label picked at capture time (latest photo), or null for videos and
    // photos taken before this existed - those still go through the AI result review.
    val observation: Observation? = null,
    val skipReason: String? = null,
    val filePath: String? = null,
    val aiStatus: String? = null,
    val cvState: String? = null,
    val confidence: Double? = null,
    val mediaType: String = "photo",
    val fileCapturedAt: Instant? = null,
    val locationFromDevice: Boolean = false,
    val observedAfterAi: Boolean = false,
    val localMediaId: String? = null,
    val isAiComparisonAcknowledged: Boolean = false,
    val chosenStatus: Observation? = null,
) {
    // Every route pole needs an answer before "Hoàn tất": a labelled photo, a skip reason, or a
    // confirmed AI result for a video.
    val isCovered: Boolean
        get() = skipReason != null || (!isUploadRejected && (observation != null || isConfirmed))

    val isUploadRejected: Boolean
        get() = serverPhotoId == null && (syncStatus == SyncStatus.FAILED || syncStatus == SyncStatus.CONFLICT)

    val isMissingLocation: Boolean
        get() = identification?.isMissingLocation() == true

    val displayCode: String
        get() = identification?.displayCode ?: poleId

    val canCompareWithAi: Boolean
        get() = skipReason == null && !isUploadRejected && observation != null && filePath != null

    val confirmedStatus: Observation?
        get() = chosenStatus?.takeIf { isAiComparisonAcknowledged && it != Observation.UNSURE }
}

enum class SurveyReviewGroup { NEEDS_CONFIRMATION, MATCHES_AI, AWAITING_AI }

fun PoleListRowState.reviewGroup(): SurveyReviewGroup? {
    if (!canCompareWithAi) return null
    val seen = observation ?: return null
    return when {
        seen == Observation.UNSURE -> SurveyReviewGroup.NEEDS_CONFIRMATION
        aiStatus == null -> SurveyReviewGroup.AWAITING_AI
        isConclusive(cvState) && cvState == seen.wireValue -> SurveyReviewGroup.MATCHES_AI
        else -> SurveyReviewGroup.NEEDS_CONFIRMATION
    }
}

// A pole on the end-of-route check: the AI either read the photo differently from the engineer
// or could not decide. Never changes the engineer's label by itself.
data class AiMismatch(
    val poleId: String,
    val position: Int?,
    val filePath: String,
    val observation: Observation,
    val cvState: String?,
    val confidence: Double?,
    val mediaType: String = "photo",
    val displayCode: String = poleId,
    val localMediaId: String? = null,
    val isAcknowledged: Boolean = false,
)

fun PoleListRowState.aiMismatch(): AiMismatch? {
    if (reviewGroup() != SurveyReviewGroup.NEEDS_CONFIRMATION) return null
    val seen = observation ?: return null
    val path = filePath ?: return null
    return AiMismatch(
        poleId, position, path, seen, cvState, confidence, mediaType, displayCode, localMediaId,
        isAiComparisonAcknowledged,
    )
}

enum class SurveySubmissionStatus {
    EDITING,
    PENDING,
    SYNCED,
    FAILED,
    CONFLICT,
    ;

    val canRequestReopen: Boolean get() = this == FAILED || this == CONFLICT

    companion object {
        fun fromStorage(status: String?): SurveySubmissionStatus =
            when (status) {
                null, "draft" -> EDITING
                "pending" -> PENDING
                "synced" -> SYNCED
                "conflict" -> CONFLICT
                else -> FAILED
            }
    }
}

sealed interface PoleListUiState {
    data object Loading : PoleListUiState

    data class Success(
        val poles: List<PoleListRowState>,
        // True when showing the cached pole list because the live fetch just failed.
        val isStale: Boolean = false,
        val submissionStatus: SurveySubmissionStatus = SurveySubmissionStatus.EDITING,
    ) : PoleListUiState {
        val isCompleted: Boolean get() = submissionStatus != SurveySubmissionStatus.EDITING
        val remainingCount: Int get() = poles.count { !it.isCovered }
        val nextRemainingCode: String? get() = poles.firstOrNull { !it.isCovered }?.displayCode
        val needsConfirmation: List<PoleListRowState>
            get() = poles.filter { it.reviewGroup() == SurveyReviewGroup.NEEDS_CONFIRMATION }
        val unconfirmedCount: Int get() = needsConfirmation.count { it.confirmedStatus == null }
        val canComplete: Boolean
            get() = !isCompleted && poles.isNotEmpty() && remainingCount == 0 && unconfirmedCount == 0
        val aiMismatches: List<AiMismatch> get() = poles.mapNotNull { it.aiMismatch() }
        val aiAgreementCount: Int get() = poles.count { it.reviewGroup() == SurveyReviewGroup.MATCHES_AI }
        val awaitingAiCount: Int get() = poles.count { it.reviewGroup() == SurveyReviewGroup.AWAITING_AI }

        val onCount: Int get() = countOf(Observation.ON)
        val offCount: Int get() = countOf(Observation.OFF)
        val unsureCount: Int get() = countOf(Observation.UNSURE)
        val skippedCount: Int get() = poles.count { it.skipReason != null }
        val pendingUploadCount: Int get() = poles.count { it.skipReason == null && it.syncStatus in PENDING_UPLOAD }
        val failedUploadCount: Int get() = poles.count { it.skipReason == null && it.syncStatus in REJECTED_UPLOAD }
        val segmentLabel: String?
            get() = poles.mapNotNull { it.identification?.segmentLabel }.distinct().singleOrNull()

        fun countOf(observation: Observation) = poles.count { it.skipReason == null && it.observation == observation }

        private companion object {
            val PENDING_UPLOAD = setOf(SyncStatus.QUEUED_OFFLINE, SyncStatus.QUEUED_ONLINE, SyncStatus.SYNCING)
            val REJECTED_UPLOAD = setOf(SyncStatus.FAILED, SyncStatus.CONFLICT)
        }
    }

    data object Empty : PoleListUiState

    data class Error(val message: String, val isNetworkError: Boolean = false) : PoleListUiState
}

// State for the on-demand "Xem kết quả AI" bottom sheet - separate from PoleListUiState
// because it covers a single photo, not the whole list.
sealed interface PolePhotoResultUiState {
    data object Loading : PolePhotoResultUiState

    data class Success(
        // Local file path (LocalPolePhotoEntity.filePath) - the photo was captured on this
        // device, so it's shown straight from disk, no network/auth needed.
        val filePath: String,
        // Null means the AI model itself failed to run (ai_status = "unavailable") - the Field
        // Engineer can still review/classify manually in that case (business rule D-2, ticket
        // PHOTO-REVIEW), so this is no longer routed to the Empty state below.
        val cvState: String?,
        val confidence: Double?,
        val modelVersion: String?,
        val analyzedAt: Instant?,
        // The Field Engineer's correction/agreement on cvState (ticket PHOTO-REVIEW, 2026-10-20).
        // Null until reviewed - never defaults to cvState. See contract-drift.md "PATCH .../review".
        val finalCvState: String? = null,
        val reviewNote: String? = null,
        val reviewedBy: String? = null,
        val reviewedAt: Instant? = null,
        // The Field Engineer's not-yet-sent draft correction (ReviewCard's local save) - distinct
        // from finalCvState/reviewNote above, which only hold a server-confirmed review. Null
        // once sent (SubmitPolePhotoReviewSyncHandler clears it) or if never reviewed.
        val draftFinalCvState: String? = null,
        val draftReviewNote: String? = null,
        val decision: String?,
        val decisionNote: String?,
        val decidedBy: String?,
        val decidedAt: Instant?,
        // True while showing a cached Room value and a network refresh hasn't confirmed it yet
        // (offline-first: shown immediately instead of a Loading spinner when a cache exists).
        val isStale: Boolean = false,
        val mediaType: String = "photo",
        val videoUrl: String? = null,
        val luxValue: Double? = null,
    ) : PolePhotoResultUiState

    // Defensive-only fallback, kept for the mandatory 4-state UiState pattern (CLAUDE.md) - the
    // server contract guarantees ai_status is always "available" or "unavailable" once fetched
    // (never a literal null), so PoleListViewModel.toResultUiState never actually produces this
    // for a real response. ai_status = "unavailable" now maps into Success (cvState = null)
    // instead, since the Field Engineer must still be able to review it (business rule D-2).
    data object Empty : PolePhotoResultUiState

    data class Error(val message: String, val isNetworkError: Boolean = false) : PolePhotoResultUiState
}
