package com.luxmap.feature.survey.ui.polephoto

import com.luxmap.feature.survey.data.entity.LocalPolePhotoEntity
import com.luxmap.feature.survey.data.entity.LocalSurveyPoleSkipEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class SurveyProgressTest {
    private val poles = listOf("P1", "P2", "P3", "P4", "P5")

    @Test
    fun `nothing captured yet reports only the pole count`() {
        val progress = surveyProgressOf(poles, emptyList(), emptyList(), emptyMap())

        assertEquals(SurveyProgress(5, 0, 0, 0, 0, 0), progress)
        assertFalse(progress.hasStarted)
    }

    @Test
    fun `labelled captures and skips count as done`() {
        val photos =
            listOf(
                photo("P1", observation = "on", serverPhotoId = "PPH-1"),
                photo("P2", observation = "off"),
                photo("P3", observation = "unsure", serverPhotoId = "PPH-3"),
            )
        val skips = listOf(skip("P4"))
        val statuses = mapOf("PH-P2" to "queued")

        val progress = surveyProgressOf(poles, photos, skips, statuses)

        assertEquals(SurveyProgress(5, 4, 1, 1, 1, 1), progress)
        assertTrue(progress.hasStarted)
    }

    @Test
    fun `a rejected upload is counted by label but not as done`() {
        val photos = listOf(photo("P1", observation = "on"))

        val progress = surveyProgressOf(poles, photos, emptyList(), mapOf("PH-P1" to "failed"))

        assertEquals(0, progress.done)
        assertEquals(1, progress.onCount)
    }

    @Test
    fun `an unlabelled capture counts only once its review is confirmed on the server copy`() {
        val confirmed = photo("P1", serverPhotoId = "PPH-1", finalCvState = "off")
        val pending = photo("P2", finalCvState = "on")

        val progress = surveyProgressOf(poles, listOf(confirmed, pending), emptyList(), mapOf("PH-P2" to "syncing"))

        assertEquals(1, progress.done)
    }

    @Test
    fun `only the latest capture of a pole is used`() {
        val photos =
            listOf(
                photo("P1", observation = "off", serverPhotoId = "PPH-2", id = "PH-new"),
                photo("P1", observation = "on", serverPhotoId = "PPH-1", id = "PH-old"),
            )

        val progress = surveyProgressOf(poles, photos, emptyList(), emptyMap())

        assertEquals(1, progress.offCount)
        assertEquals(0, progress.onCount)
    }

    @Test
    fun `captures of poles outside the route are ignored`() {
        val photos = listOf(photo("P9", observation = "on", serverPhotoId = "PPH-9"))

        val progress = surveyProgressOf(poles, photos, emptyList(), emptyMap())

        assertEquals(0, progress.done)
        assertEquals(0, progress.onCount)
    }

    private fun photo(
        poleId: String,
        observation: String? = null,
        serverPhotoId: String? = null,
        finalCvState: String? = null,
        id: String = "PH-$poleId",
    ) = LocalPolePhotoEntity(
        photoId = id,
        workOrderId = "WO-1",
        poleId = poleId,
        filePath = "/data/$id.jpg",
        capturedAt = Instant.parse("2026-12-03T10:00:00Z"),
        lat = 10.0,
        lng = 106.0,
        serverPhotoId = serverPhotoId,
        finalCvState = finalCvState,
        engineerObservation = observation,
    )

    private fun skip(poleId: String) =
        LocalSurveyPoleSkipEntity(
            workOrderId = "WO-1",
            poleId = poleId,
            reason = "Cột chưa có vị trí",
            skippedAt = Instant.parse("2026-12-03T10:00:00Z"),
        )

    @Test
    fun `a status confirmed at the check step is counted instead of the capture label`() {
        val photo =
            photo("P1", "on").copy(
                serverPhotoId = "PPH-1",
                draftFinalCvState = "off",
                aiComparisonAcknowledged = true,
            )

        val progress = surveyProgressOf(listOf("P1"), listOf(photo), emptyList(), emptyMap())

        assertEquals(0, progress.onCount)
        assertEquals(1, progress.offCount)
        assertEquals(1, progress.done)
    }
}
