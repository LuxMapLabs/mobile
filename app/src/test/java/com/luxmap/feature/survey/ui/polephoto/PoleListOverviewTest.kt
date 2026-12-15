package com.luxmap.feature.survey.ui.polephoto

import com.luxmap.core.theme.SyncStatus
import com.luxmap.feature.survey.data.PoleListItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PoleListOverviewTest {
    private fun row(
        poleId: String,
        observation: Observation? = null,
        skipReason: String? = null,
        sync: SyncStatus? = null,
        segmentId: String? = null,
    ) = PoleListRowState(
        poleId = poleId,
        position = null,
        fixtureStatus = "unknown",
        serverPhotoId = null,
        syncStatus = sync,
        observation = observation,
        skipReason = skipReason,
        identification = segmentId?.let { item(poleId, it) },
    )

    private fun item(
        poleId: String,
        segmentId: String,
    ) = PoleListItem(
        poleId = poleId,
        position = null,
        lat = null,
        lng = null,
        fixtureStatus = "unknown",
        segmentId = segmentId,
    )

    private fun state(vararg poles: PoleListRowState) = PoleListUiState.Success(poles.toList())

    @Test
    fun `labels are counted per kind`() {
        val state =
            state(
                row("P1", Observation.ON),
                row("P2", Observation.ON),
                row("P3", Observation.OFF),
                row("P4", Observation.UNSURE),
                row("P5"),
            )

        assertEquals(2, state.onCount)
        assertEquals(1, state.offCount)
        assertEquals(1, state.unsureCount)
        assertEquals(0, state.skippedCount)
    }

    @Test
    fun `a skipped pole counts as skipped and not under its label`() {
        val state = state(row("P1", Observation.ON, skipReason = "Bị che"), row("P2", skipReason = "Không tới được"))

        assertEquals(0, state.onCount)
        assertEquals(2, state.skippedCount)
    }

    @Test
    fun `uploads still on their way are counted apart from the failed ones`() {
        val state =
            state(
                row("P1", sync = SyncStatus.QUEUED_OFFLINE),
                row("P2", sync = SyncStatus.QUEUED_ONLINE),
                row("P3", sync = SyncStatus.SYNCING),
                row("P4", sync = SyncStatus.DONE),
                row("P5", sync = SyncStatus.FAILED),
                row("P6", sync = SyncStatus.CONFLICT),
                row("P7"),
            )

        assertEquals(3, state.pendingUploadCount)
        assertEquals(2, state.failedUploadCount)
    }

    @Test
    fun `the title names the road, or counts the roads when the survey spans several`() {
        assertEquals("S1", state(row("P1", segmentId = "S1"), row("P2", segmentId = "S1")).routeTitle)
        assertEquals("2 tuyến", state(row("P1", segmentId = "S1"), row("P2", segmentId = "S2")).routeTitle)
        assertNull(state(row("P1")).routeTitle)
    }

    @Test
    fun `tallies follow the status the engineer settled at the check step, not the capture label`() {
        val state =
            PoleListUiState.Success(
                poles =
                    listOf(
                        row("P1", observation = Observation.OFF).copy(
                            isAiComparisonAcknowledged = true,
                            chosenStatus = Observation.ON,
                        ),
                        row("P2", observation = Observation.OFF),
                        row("P3", observation = Observation.ON),
                    ),
            )

        assertEquals(2, state.onCount)
        assertEquals(1, state.offCount)
    }

    @Test
    fun `a status picked but not yet confirmed does not change the tallies`() {
        val state =
            PoleListUiState.Success(
                poles = listOf(row("P1", observation = Observation.OFF).copy(chosenStatus = Observation.ON)),
            )

        assertEquals(0, state.onCount)
        assertEquals(1, state.offCount)
    }
}
