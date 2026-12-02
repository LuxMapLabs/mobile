package com.luxmap.feature.survey.ui.polephoto

import com.luxmap.feature.survey.data.PoleListItem
import org.junit.Assert.assertEquals
import org.junit.Test

class PoleDisplayCodeTest {
    private fun row(
        item: PoleListItem?,
        observation: Observation? = null,
    ) = PoleListRowState(
        poleId = "POLE-0047",
        position = 3,
        fixtureStatus = "unknown",
        serverPhotoId = null,
        syncStatus = null,
        identification = item,
        observation = observation,
        filePath = "/photo.jpg",
        aiStatus = "available",
        cvState = "on",
    )

    private fun item(externalRef: String?) =
        PoleListItem(
            poleId = "POLE-0047",
            position = 3,
            lat = 10.0,
            lng = 106.0,
            fixtureStatus = "unknown",
            segmentId = "SEG-3",
            externalRef = externalRef,
            segmentExternalRef = "DX-03",
            segmentName = "Đường liên thôn 3",
        )

    @Test
    fun `a row shows the pole code and falls back to the id`() {
        assertEquals("TB-047", row(item("TB-047")).displayCode)
        assertEquals("POLE-0047", row(item(null)).displayCode)
        assertEquals("POLE-0047", row(null).displayCode)
    }

    @Test
    fun `a pole item labels its road by code first`() {
        assertEquals("DX-03", item("TB-047").segmentLabel)
        assertEquals("TB-047", item("TB-047").displayCode)
    }

    @Test
    fun `a pole to confirm on the check screen carries the code to show`() {
        val disputed = row(item("TB-047"), Observation.OFF)

        assertEquals(SurveyReviewGroup.NEEDS_CONFIRMATION, disputed.reviewGroup())
        assertEquals("TB-047", disputed.displayCode)
        assertEquals("POLE-0047", disputed.poleId)
    }
}
