package com.luxmap.feature.workorder.ui.detail

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.luxmap.feature.survey.data.PoleListRepository
import com.luxmap.feature.survey.data.PolePhotoRepository
import com.luxmap.feature.survey.data.entity.LocalPolePhotoEntity
import com.luxmap.feature.survey.data.entity.LocalSurveyPoleSkipEntity
import com.luxmap.feature.survey.ui.polephoto.SurveyProgress
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class SurveyProgressViewModelTest {
    @get:Rule val mainRule = DetailMainDispatcherRule()

    private val poleIds = MutableStateFlow(emptyList<String>())
    private val photos = MutableStateFlow(emptyList<LocalPolePhotoEntity>())
    private val skips = MutableStateFlow(emptyList<LocalSurveyPoleSkipEntity>())
    private val statuses = MutableStateFlow(mapOf("PH-P1" to "queued"))

    private val poleListRepository =
        mockk<PoleListRepository> { every { observeCachedPoleIds("W") } returns poleIds }
    private val polePhotoRepository =
        mockk<PolePhotoRepository> {
            every { observePhotos("W") } returns photos
            every { observeSkips("W") } returns skips
            every { observeUploadStatuses(any()) } returns statuses
        }

    private fun create() =
        SurveyProgressViewModel(
            SavedStateHandle(mapOf(WorkOrderDetailViewModel.WORK_ORDER_ID_ARG to "W")),
            poleListRepository,
            polePhotoRepository,
        )

    @Test
    fun `no cached poles means the progress is unknown`() =
        runTest {
            create().progress.test {
                assertNull(awaitItem())
            }
        }

    @Test
    fun `progress follows the cached poles and new captures`() =
        runTest {
            val viewModel = create()
            viewModel.progress.test {
                assertNull(awaitItem())
                poleIds.value = listOf("P1", "P2", "P3")
                assertEquals(SurveyProgress(3, 0, 0, 0, 0, 0), awaitItem())

                photos.value = listOf(photo("P1", "on"))
                assertEquals(SurveyProgress(3, 1, 1, 0, 0, 0), awaitItem())

                skips.value = listOf(skip("P2"))
                assertEquals(SurveyProgress(3, 2, 1, 0, 0, 1), awaitItem())

                statuses.value = mapOf("PH-P1" to "failed")
                assertEquals(SurveyProgress(3, 1, 1, 0, 0, 1), awaitItem())
            }
        }

    private fun photo(
        poleId: String,
        observation: String,
    ) = LocalPolePhotoEntity(
        photoId = "PH-$poleId",
        workOrderId = "W",
        poleId = poleId,
        filePath = "/data/$poleId.jpg",
        capturedAt = Instant.parse("2026-12-03T10:00:00Z"),
        lat = 10.0,
        lng = 106.0,
        engineerObservation = observation,
    )

    private fun skip(poleId: String) =
        LocalSurveyPoleSkipEntity(
            workOrderId = "W",
            poleId = poleId,
            reason = "Cột chưa có vị trí",
            skippedAt = Instant.parse("2026-12-03T10:00:00Z"),
        )
}
