package com.luxmap.feature.survey.ui.polephoto

import com.luxmap.core.theme.SyncStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class SurveyReviewGroupTest {
    private fun row(
        observation: Observation?,
        aiStatus: String? = "available",
        cvState: String? = null,
        skipReason: String? = null,
        syncStatus: SyncStatus? = SyncStatus.DONE,
        serverPhotoId: String? = "PPH-1",
        filePath: String? = "/data/p.jpg",
        acknowledged: Boolean = false,
        chosen: Observation? = null,
    ) = PoleListRowState(
        poleId = "POLE-1",
        position = 1,
        fixtureStatus = "normal",
        serverPhotoId = serverPhotoId,
        syncStatus = syncStatus,
        observation = observation,
        skipReason = skipReason,
        filePath = filePath,
        aiStatus = aiStatus,
        cvState = cvState,
        localMediaId = "PH-1",
        isAiComparisonAcknowledged = acknowledged,
        chosenStatus = chosen,
    )

    @Test
    fun `a label the AI read the same way matches`() {
        assertEquals(SurveyReviewGroup.MATCHES_AI, row(Observation.ON, cvState = "on").reviewGroup())
        assertEquals(SurveyReviewGroup.MATCHES_AI, row(Observation.OFF, cvState = "off").reviewGroup())
    }

    @Test
    fun `a label the AI read differently, could not decide on or could not read needs confirmation`() {
        assertEquals(SurveyReviewGroup.NEEDS_CONFIRMATION, row(Observation.ON, cvState = "off").reviewGroup())
        assertEquals(SurveyReviewGroup.NEEDS_CONFIRMATION, row(Observation.OFF, cvState = "inconclusive").reviewGroup())
        assertEquals(
            SurveyReviewGroup.NEEDS_CONFIRMATION,
            row(Observation.ON, aiStatus = "unavailable", cvState = null).reviewGroup(),
        )
    }

    @Test
    fun `a lit or off label without an AI result yet is awaiting the AI`() {
        assertEquals(SurveyReviewGroup.AWAITING_AI, row(Observation.ON, aiStatus = null).reviewGroup())
        assertEquals(
            SurveyReviewGroup.AWAITING_AI,
            row(Observation.OFF, aiStatus = null, syncStatus = SyncStatus.QUEUED_OFFLINE, serverPhotoId = null)
                .reviewGroup(),
        )
    }

    @Test
    fun `an unsure label always needs confirmation, even before the AI has read it`() {
        assertEquals(SurveyReviewGroup.NEEDS_CONFIRMATION, row(Observation.UNSURE, aiStatus = null).reviewGroup())
        assertEquals(SurveyReviewGroup.NEEDS_CONFIRMATION, row(Observation.UNSURE, cvState = "on").reviewGroup())
    }

    @Test
    fun `skipped, rejected or unlabelled media is in no group`() {
        assertEquals(null, row(Observation.ON, cvState = "off", skipReason = "Bị che").reviewGroup())
        assertEquals(
            null,
            row(Observation.ON, cvState = "off", syncStatus = SyncStatus.FAILED, serverPhotoId = null).reviewGroup(),
        )
        assertEquals(null, row(null, cvState = "off").reviewGroup())
        assertEquals(null, row(Observation.ON, cvState = "off", filePath = null).reviewGroup())
    }

    @Test
    fun `only an acknowledged lit or off choice counts as confirmed`() {
        assertEquals(null, row(Observation.ON, cvState = "off", chosen = Observation.OFF).confirmedStatus)
        assertEquals(
            Observation.OFF,
            row(Observation.ON, cvState = "off", acknowledged = true, chosen = Observation.OFF).confirmedStatus,
        )
        assertEquals(
            null,
            row(Observation.UNSURE, acknowledged = true, chosen = Observation.UNSURE).confirmedStatus,
        )
    }

    @Test
    fun `sending waits for every pole that needs confirmation`() {
        val agreed = row(Observation.ON, cvState = "on").copy(poleId = "P1")
        val pending = row(Observation.OFF, aiStatus = null).copy(poleId = "P2")
        val disputed = row(Observation.ON, cvState = "off").copy(poleId = "P3")

        val waiting = PoleListUiState.Success(listOf(agreed, pending, disputed))
        assertEquals(1, waiting.unconfirmedCount)
        assertEquals(false, waiting.canComplete)

        val settled =
            PoleListUiState.Success(
                listOf(
                    agreed,
                    pending,
                    disputed.copy(isAiComparisonAcknowledged = true, chosenStatus = Observation.ON),
                ),
            )
        assertEquals(0, settled.unconfirmedCount)
        assertEquals(true, settled.canComplete)
    }
}
