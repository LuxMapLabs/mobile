package com.luxmap.feature.survey.ui.polephoto

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.luxmap.core.security.TokenStore
import com.luxmap.core.theme.SyncStatus
import com.luxmap.feature.survey.data.LuxReading
import com.luxmap.feature.survey.data.LuxReadingRepository
import com.luxmap.feature.survey.data.PoleListItem
import com.luxmap.feature.survey.data.PoleListRepository
import com.luxmap.feature.survey.data.PoleListResult
import com.luxmap.feature.survey.data.PolePhotoRepository
import com.luxmap.feature.survey.data.entity.LocalPolePhotoEntity
import com.luxmap.feature.survey.data.entity.LocalSurveyPoleSkipEntity
import com.luxmap.feature.workorder.data.WorkOrderCompletionRepository
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderCompletionEntity
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.Instant

private const val WORK_ORDER_ID = "WO-1"

private fun savedStateHandle() = SavedStateHandle(mapOf(PoleListViewModel.WORK_ORDER_ID_ARG to WORK_ORDER_ID))

private fun luxReadings(vararg readings: LuxReading): LuxReadingRepository =
    mockk {
        every { observeReadings(WORK_ORDER_ID) } returns flowOf(readings.toList())
    }

private fun photo(
    poleId: String,
    serverPhotoId: String? = null,
    aiStatus: String? = null,
    cvState: String? = null,
    mediaType: String = "photo",
    videoUrl: String? = null,
) = LocalPolePhotoEntity(
    photoId = "PH-$poleId",
    workOrderId = WORK_ORDER_ID,
    poleId = poleId,
    filePath = "/data/$poleId.jpg",
    capturedAt = Instant.parse("2026-10-15T10:00:00Z"),
    lat = 10.0,
    lng = 106.0,
    serverPhotoId = serverPhotoId,
    aiStatus = aiStatus,
    cvState = cvState,
    mediaType = mediaType,
    videoUrl = videoUrl,
)

@OptIn(ExperimentalCoroutinesApi::class)
class PoleListViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `releases a completion the manager returned before showing the poles`() =
        runTest {
            val pole = PoleListItem("POLE-1", 1, lat = null, lng = null, fixtureStatus = "normal")
            val poleListRepository = mockk<PoleListRepository>()
            val polePhotoRepository = mockk<PolePhotoRepository>()
            val completionRepository = mockk<WorkOrderCompletionRepository>(relaxed = true)
            coEvery { poleListRepository.poles(WORK_ORDER_ID) } returns
                Result.success(PoleListResult(listOf(pole), isStale = false))
            every { polePhotoRepository.observeSkips(WORK_ORDER_ID) } returns flowOf(emptyList())
            every { polePhotoRepository.observePhotos(WORK_ORDER_ID) } returns flowOf(emptyList())
            every { polePhotoRepository.observeUploadStatuses(emptyList()) } returns flowOf(emptyMap())
            every { completionRepository.observeCompletion(WORK_ORDER_ID) } returns flowOf(null)
            val vm =
                PoleListViewModel(
                    savedStateHandle(),
                    poleListRepository,
                    polePhotoRepository,
                    completionRepository,
                    mockk<TokenStore>(relaxed = true),
                    luxReadings(),
                )

            vm.uiState.test {
                assertEquals(PoleListUiState.Loading, awaitItem())
                awaitItem()
                cancelAndIgnoreRemainingEvents()
            }

            coVerifyOrder {
                completionRepository.releaseReturnedCompletions(listOf(WORK_ORDER_ID))
                poleListRepository.poles(WORK_ORDER_ID)
            }
        }

    @Test
    fun `emits Loading then Success with the sync status of each pole's latest photo`() =
        runTest {
            val pole1 = PoleListItem("POLE-1", 1, lat = null, lng = null, fixtureStatus = "normal")
            val pole2 = PoleListItem("POLE-2", 2, lat = null, lng = null, fixtureStatus = "dim")
            val poleListRepository = mockk<PoleListRepository>()
            val polePhotoRepository = mockk<PolePhotoRepository>()
            val completionRepository = mockk<WorkOrderCompletionRepository>(relaxed = true)
            coEvery { poleListRepository.poles(WORK_ORDER_ID) } returns
                Result.success(
                    PoleListResult(
                        listOf(
                            pole1,
                            pole2,
                        ),
                        isStale = false,
                    ),
                )
            every { polePhotoRepository.observeSkips(WORK_ORDER_ID) } returns flowOf(emptyList())
            every { polePhotoRepository.observePhotos(WORK_ORDER_ID) } returns
                flowOf(listOf(photo("POLE-1", serverPhotoId = "SERVER-PH-POLE-1")))
            every { polePhotoRepository.observeUploadStatuses(listOf("PH-POLE-1")) } returns
                flowOf(mapOf("PH-POLE-1" to "done"))
            every { completionRepository.observeCompletion(WORK_ORDER_ID) } returns flowOf(null)
            val vm =
                PoleListViewModel(
                    savedStateHandle(),
                    poleListRepository,
                    polePhotoRepository,
                    completionRepository,
                    mockk<TokenStore>(relaxed = true),
                    luxReadings(),
                )

            vm.uiState.test {
                assertEquals(PoleListUiState.Loading, awaitItem())
                val success = awaitItem() as PoleListUiState.Success
                assertEquals(
                    listOf(
                        PoleListRowState(
                            "POLE-1",
                            1,
                            "normal",
                            serverPhotoId = "SERVER-PH-POLE-1",
                            syncStatus = SyncStatus.DONE,
                            identification = pole1,
                            filePath = "/data/POLE-1.jpg",
                            localMediaId = "PH-POLE-1",
                            remoteFrameUrl =
                                "/api/v1/work-orders/$WORK_ORDER_ID/pole-photos/SERVER-PH-POLE-1/thumbnail"
                                    .toAbsoluteMediaUrl(),
                        ),
                        PoleListRowState(
                            "POLE-2",
                            2,
                            "dim",
                            serverPhotoId = null,
                            syncStatus = null,
                            identification = pole2,
                        ),
                    ),
                    success.poles,
                )
                assertEquals(false, success.isStale)
                assertEquals(false, success.isCompleted)
            }
        }

    @Test
    fun `onComplete blocks when a pole has an unconfirmed AI result`() =
        runTest {
            val poleListRepository = mockk<PoleListRepository>()
            val polePhotoRepository = mockk<PolePhotoRepository>()
            val completionRepository = mockk<WorkOrderCompletionRepository>(relaxed = true)
            coEvery { poleListRepository.poles(WORK_ORDER_ID) } returns
                Result.success(
                    PoleListResult(
                        listOf(
                            PoleListItem("POLE-1", 1, lat = null, lng = null, fixtureStatus = "normal"),
                            PoleListItem("POLE-2", 2, lat = null, lng = null, fixtureStatus = "dim"),
                        ),
                        isStale = false,
                    ),
                )
            every { polePhotoRepository.observeSkips(WORK_ORDER_ID) } returns flowOf(emptyList())
            every { polePhotoRepository.observePhotos(WORK_ORDER_ID) } returns
                flowOf(
                    listOf(
                        photo("POLE-1", serverPhotoId = "SERVER-PH-POLE-1").copy(draftFinalCvState = "on"),
                        photo("POLE-2", serverPhotoId = "SERVER-PH-POLE-2", aiStatus = "available", cvState = "off"),
                    ),
                )
            every { polePhotoRepository.observeUploadStatuses(listOf("PH-POLE-1", "PH-POLE-2")) } returns
                flowOf(mapOf("PH-POLE-1" to "done", "PH-POLE-2" to "done"))
            every { completionRepository.observeCompletion(WORK_ORDER_ID) } returns flowOf(null)
            coEvery { polePhotoRepository.enqueuePendingReviews(WORK_ORDER_ID) } returns 0
            val vm =
                PoleListViewModel(
                    savedStateHandle(),
                    poleListRepository,
                    polePhotoRepository,
                    completionRepository,
                    mockk<TokenStore>(relaxed = true),
                    luxReadings(),
                )

            vm.uiState.test {
                awaitItem() // Loading
                awaitItem() // Success
            }
            vm.onComplete()
            dispatcher.scheduler.advanceUntilIdle()

            coVerify(exactly = 0) { polePhotoRepository.enqueuePendingReviews(any()) }
            coVerify(exactly = 0) { completionRepository.submitCompletion(any(), any(), any(), any(), any()) }
        }

    // Found on a real device 2026-10-29: tapping "Hoan tat" gave no feedback at all. This event
    // lets the Route show a toast right on this screen instead of navigating away silently.
    @Test
    fun `onComplete submits when one pole is confirmed and the other was skipped with a reason`() =
        runTest {
            val poleListRepository = mockk<PoleListRepository>()
            val polePhotoRepository = mockk<PolePhotoRepository>()
            val completionRepository = mockk<WorkOrderCompletionRepository>(relaxed = true)
            coEvery { poleListRepository.poles(WORK_ORDER_ID) } returns
                Result.success(
                    PoleListResult(
                        listOf(
                            PoleListItem("POLE-1", 1, lat = null, lng = null, fixtureStatus = "normal"),
                            PoleListItem("POLE-2", 2, lat = null, lng = null, fixtureStatus = "normal"),
                        ),
                        isStale = false,
                    ),
                )
            every { polePhotoRepository.observeSkips(WORK_ORDER_ID) } returns
                flowOf(listOf(LocalSurveyPoleSkipEntity(WORK_ORDER_ID, "POLE-2", "Bị che", Instant.EPOCH)))
            every { polePhotoRepository.observePhotos(WORK_ORDER_ID) } returns
                flowOf(listOf(photo("POLE-1", serverPhotoId = "SERVER-PH-POLE-1").copy(draftFinalCvState = "on")))
            every { polePhotoRepository.observeUploadStatuses(listOf("PH-POLE-1")) } returns
                flowOf(mapOf("PH-POLE-1" to "done"))
            every { completionRepository.observeCompletion(WORK_ORDER_ID) } returns flowOf(null)
            coEvery { polePhotoRepository.enqueuePendingReviews(WORK_ORDER_ID) } returns 0
            val vm =
                PoleListViewModel(
                    savedStateHandle(),
                    poleListRepository,
                    polePhotoRepository,
                    completionRepository,
                    mockk<TokenStore>(relaxed = true),
                    luxReadings(),
                )
            dispatcher.scheduler.advanceUntilIdle()

            vm.onComplete()
            dispatcher.scheduler.runCurrent()
            coVerify {
                completionRepository.submitCompletion(
                    workOrderId = WORK_ORDER_ID,
                    taskKind = "survey",
                    reportNote =
                        "Đã khảo sát 1/2 cột: sáng 0, tắt 0, không rõ 0. Bỏ qua 1 cột: POLE-2 (Bị che).",
                    materialsUsed = null,
                    faultOutcomes = null,
                )
            }
        }

    // Found on a real device 2026-10-29: the Hub card looked completely unchanged after
    // completing a survey, since nothing locally tracked a pending completion for it - this is
    // the same local_work_order_completion row WorkOrderDetailScreen already relies on for
    // repair/inspection, just read here too.
    @Test
    fun `a local completion row marks the state isCompleted and locks further reporting`() =
        runTest {
            val poleListRepository = mockk<PoleListRepository>()
            val polePhotoRepository = mockk<PolePhotoRepository>()
            val completionRepository = mockk<WorkOrderCompletionRepository>(relaxed = true)
            coEvery { poleListRepository.poles(WORK_ORDER_ID) } returns
                Result.success(
                    PoleListResult(
                        listOf(PoleListItem("POLE-1", 1, lat = null, lng = null, fixtureStatus = "normal")),
                        isStale = false,
                    ),
                )
            every { polePhotoRepository.observeSkips(WORK_ORDER_ID) } returns flowOf(emptyList())
            every { polePhotoRepository.observePhotos(WORK_ORDER_ID) } returns flowOf(emptyList())
            every { polePhotoRepository.observeUploadStatuses(emptyList()) } returns flowOf(emptyMap())
            val completion =
                LocalWorkOrderCompletionEntity(
                    workOrderId = WORK_ORDER_ID,
                    reportNote = "Đã khảo sát 1/1 cột đèn bằng ảnh chụp.",
                    materialsUsed = null,
                    faultOutcomesJson = null,
                    clientOpId = "OP-1",
                    submitStatus = "pending",
                )
            val completions = MutableStateFlow(completion)
            every { completionRepository.observeCompletion(WORK_ORDER_ID) } returns completions
            val vm =
                PoleListViewModel(
                    savedStateHandle(),
                    poleListRepository,
                    polePhotoRepository,
                    completionRepository,
                    mockk<TokenStore>(relaxed = true),
                    luxReadings(),
                )

            vm.uiState.test {
                awaitItem() // Loading
                val success = awaitItem() as PoleListUiState.Success
                assertEquals(true, success.isCompleted)
                assertEquals(SurveySubmissionStatus.PENDING, success.submissionStatus)
                completions.value = completion.copy(submitStatus = "conflict")
                assertEquals(SurveySubmissionStatus.CONFLICT, (awaitItem() as PoleListUiState.Success).submissionStatus)
                completions.value = completion.copy(submitStatus = "synced")
                assertEquals(SurveySubmissionStatus.SYNCED, (awaitItem() as PoleListUiState.Success).submissionStatus)
            }
        }

    @Test
    fun `onComplete blocks while a pole has neither a photo nor a skip`() =
        runTest {
            val poleListRepository = mockk<PoleListRepository>()
            val polePhotoRepository = mockk<PolePhotoRepository>()
            val completionRepository = mockk<WorkOrderCompletionRepository>(relaxed = true)
            coEvery { poleListRepository.poles(WORK_ORDER_ID) } returns
                Result.success(
                    PoleListResult(
                        listOf(PoleListItem("POLE-1", 1, lat = null, lng = null, fixtureStatus = "normal")),
                        isStale = false,
                    ),
                )
            every { polePhotoRepository.observeSkips(WORK_ORDER_ID) } returns flowOf(emptyList())
            every { polePhotoRepository.observePhotos(WORK_ORDER_ID) } returns flowOf(emptyList())
            every { polePhotoRepository.observeUploadStatuses(emptyList()) } returns flowOf(emptyMap())
            every { completionRepository.observeCompletion(WORK_ORDER_ID) } returns flowOf(null)
            coEvery { polePhotoRepository.enqueuePendingReviews(WORK_ORDER_ID) } returns 0
            val vm =
                PoleListViewModel(
                    savedStateHandle(),
                    poleListRepository,
                    polePhotoRepository,
                    completionRepository,
                    mockk<TokenStore>(relaxed = true),
                    luxReadings(),
                )

            vm.uiState.test {
                awaitItem() // Loading
                awaitItem() // Success
            }
            vm.onComplete()
            dispatcher.scheduler.advanceUntilIdle()

            coVerify(exactly = 0) { completionRepository.submitCompletion(any(), any(), any(), any(), any()) }
        }

    @Test
    fun `emits Success with isStale when the repository falls back to its cache`() =
        runTest {
            val poleListRepository = mockk<PoleListRepository>()
            val polePhotoRepository = mockk<PolePhotoRepository>()
            val completionRepository = mockk<WorkOrderCompletionRepository>(relaxed = true)
            coEvery { poleListRepository.poles(WORK_ORDER_ID) } returns
                Result.success(
                    PoleListResult(
                        listOf(PoleListItem("POLE-1", 1, lat = null, lng = null, fixtureStatus = "normal")),
                        isStale = true,
                    ),
                )
            every { polePhotoRepository.observeSkips(WORK_ORDER_ID) } returns flowOf(emptyList())
            every { polePhotoRepository.observePhotos(WORK_ORDER_ID) } returns flowOf(emptyList())
            every { polePhotoRepository.observeUploadStatuses(emptyList()) } returns flowOf(emptyMap())
            every { completionRepository.observeCompletion(WORK_ORDER_ID) } returns flowOf(null)
            val vm =
                PoleListViewModel(
                    savedStateHandle(),
                    poleListRepository,
                    polePhotoRepository,
                    completionRepository,
                    mockk<TokenStore>(relaxed = true),
                    luxReadings(),
                )

            vm.uiState.test {
                assertEquals(PoleListUiState.Loading, awaitItem())
                val success = awaitItem() as PoleListUiState.Success
                assertEquals(true, success.isStale)
            }
        }

    @Test
    fun `emits Empty when the work order has no poles`() =
        runTest {
            val poleListRepository = mockk<PoleListRepository>()
            val polePhotoRepository = mockk<PolePhotoRepository>()
            coEvery { poleListRepository.poles(WORK_ORDER_ID) } returns
                Result.success(PoleListResult(emptyList(), isStale = false))
            val vm =
                PoleListViewModel(
                    savedStateHandle(),
                    poleListRepository,
                    polePhotoRepository,
                    mockk<WorkOrderCompletionRepository>(relaxed = true),
                    mockk<TokenStore>(relaxed = true),
                    luxReadings(),
                )

            vm.uiState.test {
                assertEquals(PoleListUiState.Loading, awaitItem())
                assertEquals(PoleListUiState.Empty, awaitItem())
            }
        }

    @Test
    fun `emits Error when the pole list request fails`() =
        runTest {
            val poleListRepository = mockk<PoleListRepository>()
            val polePhotoRepository = mockk<PolePhotoRepository>()
            coEvery { poleListRepository.poles(WORK_ORDER_ID) } returns
                Result.failure(IllegalStateException("network down"))
            val vm =
                PoleListViewModel(
                    savedStateHandle(),
                    poleListRepository,
                    polePhotoRepository,
                    mockk<WorkOrderCompletionRepository>(relaxed = true),
                    mockk<TokenStore>(relaxed = true),
                    luxReadings(),
                )

            vm.uiState.test {
                assertEquals(PoleListUiState.Loading, awaitItem())
                val error = awaitItem() as PoleListUiState.Error
                assertEquals("network down", error.message)
                assertEquals(false, error.isNetworkError)
            }
        }

    @Test
    fun `onViewAiResult shows Loading then the fetched result when nothing is cached yet`() =
        runTest {
            val poleListRepository = mockk<PoleListRepository>()
            val polePhotoRepository = mockk<PolePhotoRepository>()
            coEvery { poleListRepository.poles(WORK_ORDER_ID) } returns
                Result.success(PoleListResult(emptyList(), isStale = false))
            coEvery { polePhotoRepository.cachedResult("SERVER-PH-1") } returns null
            coEvery { polePhotoRepository.fetchResult(WORK_ORDER_ID, "SERVER-PH-1") } returns
                Result.success(photo("POLE-1", serverPhotoId = "SERVER-PH-1", aiStatus = "available", cvState = "on"))
            val vm =
                PoleListViewModel(
                    savedStateHandle(),
                    poleListRepository,
                    polePhotoRepository,
                    mockk<WorkOrderCompletionRepository>(relaxed = true),
                    mockk<TokenStore>(relaxed = true),
                    luxReadings(),
                )

            vm.aiResultState.test {
                assertEquals(null, awaitItem())
                vm.onViewAiResult("SERVER-PH-1")
                assertEquals(PolePhotoResultUiState.Loading, awaitItem())
                val result = awaitItem() as PolePhotoResultUiState.Success
                assertEquals("on", result.cvState)
                assertEquals(false, result.isStale)
            }
        }

    @Test
    fun `onViewAiResult maps mediaType through for a video row`() =
        runTest {
            val poleListRepository = mockk<PoleListRepository>()
            val polePhotoRepository = mockk<PolePhotoRepository>()
            coEvery { poleListRepository.poles(WORK_ORDER_ID) } returns
                Result.success(PoleListResult(emptyList(), isStale = false))
            coEvery { polePhotoRepository.cachedResult("SERVER-PH-1") } returns null
            coEvery { polePhotoRepository.fetchResult(WORK_ORDER_ID, "SERVER-PH-1") } returns
                Result.success(
                    photo("POLE-1", serverPhotoId = "SERVER-PH-1", aiStatus = "available", mediaType = "video"),
                )
            val vm =
                PoleListViewModel(
                    savedStateHandle(),
                    poleListRepository,
                    polePhotoRepository,
                    mockk<WorkOrderCompletionRepository>(relaxed = true),
                    mockk<TokenStore>(relaxed = true),
                    luxReadings(),
                )

            vm.aiResultState.test {
                awaitItem()
                vm.onViewAiResult("SERVER-PH-1")
                awaitItem()
                val result = awaitItem() as PolePhotoResultUiState.Success
                assertEquals("video", result.mediaType)
            }
        }

    @Test
    fun `onViewAiResult maps videoUrl through for a video row`() =
        runTest {
            val poleListRepository = mockk<PoleListRepository>()
            val polePhotoRepository = mockk<PolePhotoRepository>()
            coEvery { poleListRepository.poles(WORK_ORDER_ID) } returns
                Result.success(PoleListResult(emptyList(), isStale = false))
            coEvery { polePhotoRepository.cachedResult("SERVER-PH-1") } returns null
            coEvery { polePhotoRepository.fetchResult(WORK_ORDER_ID, "SERVER-PH-1") } returns
                Result.success(
                    photo(
                        "POLE-1",
                        serverPhotoId = "SERVER-PH-1",
                        aiStatus = "available",
                        mediaType = "video",
                        videoUrl = "/api/v1/work-orders/WO-1/pole-photos/SERVER-PH-1/video",
                    ),
                )
            val vm =
                PoleListViewModel(
                    savedStateHandle(),
                    poleListRepository,
                    polePhotoRepository,
                    mockk<WorkOrderCompletionRepository>(relaxed = true),
                    mockk<TokenStore>(relaxed = true),
                    luxReadings(),
                )

            vm.aiResultState.test {
                awaitItem()
                vm.onViewAiResult("SERVER-PH-1")
                awaitItem()
                val result = awaitItem() as PolePhotoResultUiState.Success
                assertEquals("/api/v1/work-orders/WO-1/pole-photos/SERVER-PH-1/video", result.videoUrl)
            }
        }

    @Test
    fun `onViewAiResult replaces the stale cache with the fresh result on success`() =
        runTest {
            val poleListRepository = mockk<PoleListRepository>()
            val polePhotoRepository = mockk<PolePhotoRepository>()
            coEvery { poleListRepository.poles(WORK_ORDER_ID) } returns
                Result.success(PoleListResult(emptyList(), isStale = false))
            coEvery { polePhotoRepository.cachedResult("SERVER-PH-1") } returns
                photo("POLE-1", serverPhotoId = "SERVER-PH-1", aiStatus = "available", cvState = "off")
            coEvery { polePhotoRepository.fetchResult(WORK_ORDER_ID, "SERVER-PH-1") } returns
                Result.success(photo("POLE-1", serverPhotoId = "SERVER-PH-1", aiStatus = "available", cvState = "on"))
            val vm =
                PoleListViewModel(
                    savedStateHandle(),
                    poleListRepository,
                    polePhotoRepository,
                    mockk<WorkOrderCompletionRepository>(relaxed = true),
                    mockk<TokenStore>(relaxed = true),
                    luxReadings(),
                )

            vm.aiResultState.test {
                assertEquals(null, awaitItem())
                vm.onViewAiResult("SERVER-PH-1")
                val stale = awaitItem() as PolePhotoResultUiState.Success
                assertEquals("off", stale.cvState)
                assertEquals(true, stale.isStale)
                val fresh = awaitItem() as PolePhotoResultUiState.Success
                assertEquals("on", fresh.cvState)
                assertEquals(false, fresh.isStale)
            }
        }

    @Test
    fun `onViewAiResult keeps the stale cached result instead of Error when the refresh fails`() =
        runTest {
            val poleListRepository = mockk<PoleListRepository>()
            val polePhotoRepository = mockk<PolePhotoRepository>()
            coEvery { poleListRepository.poles(WORK_ORDER_ID) } returns
                Result.success(PoleListResult(emptyList(), isStale = false))
            coEvery { polePhotoRepository.cachedResult("SERVER-PH-1") } returns
                photo("POLE-1", serverPhotoId = "SERVER-PH-1", aiStatus = "available", cvState = "off")
            coEvery { polePhotoRepository.fetchResult(WORK_ORDER_ID, "SERVER-PH-1") } returns
                Result.failure(IllegalStateException("network down"))
            val vm =
                PoleListViewModel(
                    savedStateHandle(),
                    poleListRepository,
                    polePhotoRepository,
                    mockk<WorkOrderCompletionRepository>(relaxed = true),
                    mockk<TokenStore>(relaxed = true),
                    luxReadings(),
                )

            vm.aiResultState.test {
                assertEquals(null, awaitItem())
                vm.onViewAiResult("SERVER-PH-1")
                // Only one emission: the failed refresh re-assigns the same cached value, which
                // StateFlow conflates away (no distinct second emission to await).
                val stale = awaitItem() as PolePhotoResultUiState.Success
                assertEquals("off", stale.cvState)
                assertEquals(true, stale.isStale)
            }
        }

    @Test
    fun `onViewAiResult maps ai_status unavailable to Success with a null cvState, not Empty`() =
        runTest {
            val poleListRepository = mockk<PoleListRepository>()
            val polePhotoRepository = mockk<PolePhotoRepository>()
            coEvery { poleListRepository.poles(WORK_ORDER_ID) } returns
                Result.success(PoleListResult(emptyList(), isStale = false))
            coEvery { polePhotoRepository.cachedResult("SERVER-PH-1") } returns null
            coEvery { polePhotoRepository.fetchResult(WORK_ORDER_ID, "SERVER-PH-1") } returns
                Result.success(photo("POLE-1", serverPhotoId = "SERVER-PH-1", aiStatus = "unavailable", cvState = null))
            val vm =
                PoleListViewModel(
                    savedStateHandle(),
                    poleListRepository,
                    polePhotoRepository,
                    mockk<WorkOrderCompletionRepository>(relaxed = true),
                    mockk<TokenStore>(relaxed = true),
                    luxReadings(),
                )

            vm.aiResultState.test {
                assertEquals(null, awaitItem())
                vm.onViewAiResult("SERVER-PH-1")
                assertEquals(PolePhotoResultUiState.Loading, awaitItem())
                // The Field Engineer must still be able to review a photo even when the AI model
                // failed outright (business rule D-2) - this must not be the Empty dead end.
                val result = awaitItem() as PolePhotoResultUiState.Success
                assertEquals(null, result.cvState)
            }
        }

    @Test
    fun `onSubmitReview saves the draft locally and reflects it in aiResultState without calling the server`() =
        runTest {
            val poleListRepository = mockk<PoleListRepository>()
            val polePhotoRepository = mockk<PolePhotoRepository>(relaxed = true)
            coEvery { poleListRepository.poles(WORK_ORDER_ID) } returns
                Result.success(PoleListResult(emptyList(), isStale = false))
            coEvery { polePhotoRepository.cachedResult("SERVER-PH-1") } returns null
            coEvery { polePhotoRepository.fetchResult(WORK_ORDER_ID, "SERVER-PH-1") } returns
                Result.success(photo("POLE-1", serverPhotoId = "SERVER-PH-1", aiStatus = "available", cvState = "on"))
            val vm =
                PoleListViewModel(
                    savedStateHandle(),
                    poleListRepository,
                    polePhotoRepository,
                    mockk<WorkOrderCompletionRepository>(relaxed = true),
                    mockk<TokenStore>(relaxed = true),
                    luxReadings(),
                )

            vm.aiResultState.test {
                assertEquals(null, awaitItem())
                vm.onViewAiResult("SERVER-PH-1")
                assertEquals(PolePhotoResultUiState.Loading, awaitItem())
                awaitItem() // the fetched result, not under test here

                vm.onSubmitReview("SERVER-PH-1", "off", "Thấy đèn tắt")
                val saved = awaitItem() as PolePhotoResultUiState.Success
                assertEquals("off", saved.draftFinalCvState)
                assertEquals("Thấy đèn tắt", saved.draftReviewNote)
            }
            coVerify { polePhotoRepository.saveDraftReview("SERVER-PH-1", "off", "Thấy đèn tắt") }
            coVerify(exactly = 0) { polePhotoRepository.enqueuePendingReviews(any()) }
        }

    @Test
    fun `onComplete enqueues pending reviews before submitting completion`() =
        runTest {
            val poleListRepository = mockk<PoleListRepository>()
            val polePhotoRepository = mockk<PolePhotoRepository>()
            val completionRepository = mockk<WorkOrderCompletionRepository>(relaxed = true)
            coEvery { poleListRepository.poles(WORK_ORDER_ID) } returns
                Result.success(
                    PoleListResult(
                        listOf(PoleListItem("POLE-1", 1, lat = null, lng = null, fixtureStatus = "normal")),
                        isStale = false,
                    ),
                )
            every { polePhotoRepository.observeSkips(WORK_ORDER_ID) } returns flowOf(emptyList())
            every { polePhotoRepository.observePhotos(WORK_ORDER_ID) } returns
                flowOf(listOf(photo("POLE-1", serverPhotoId = "SERVER-PH-POLE-1").copy(draftFinalCvState = "on")))
            every { polePhotoRepository.observeUploadStatuses(listOf("PH-POLE-1")) } returns
                flowOf(mapOf("PH-POLE-1" to "done"))
            every { completionRepository.observeCompletion(WORK_ORDER_ID) } returns flowOf(null)
            coEvery { polePhotoRepository.enqueuePendingReviews(WORK_ORDER_ID) } returns 2
            val vm =
                PoleListViewModel(
                    savedStateHandle(),
                    poleListRepository,
                    polePhotoRepository,
                    completionRepository,
                    mockk<TokenStore>(relaxed = true),
                    luxReadings(),
                )
            vm.uiState.test {
                awaitItem() // Loading
                awaitItem() // Success
            }

            vm.onComplete()
            dispatcher.scheduler.runCurrent()
            coVerify { polePhotoRepository.enqueuePendingReviews(WORK_ORDER_ID) }
            coVerify { completionRepository.submitCompletion(any(), any(), any(), any(), any()) }
        }

    @Test
    fun `onComplete reports a failed local save instead of completing`() =
        runTest {
            val poleListRepository = mockk<PoleListRepository>()
            val polePhotoRepository = mockk<PolePhotoRepository>()
            val completionRepository = mockk<WorkOrderCompletionRepository>(relaxed = true)
            coEvery { poleListRepository.poles(WORK_ORDER_ID) } returns
                Result.success(
                    PoleListResult(
                        listOf(PoleListItem("POLE-1", 1, lat = null, lng = null, fixtureStatus = "normal")),
                        isStale = false,
                    ),
                )
            every { polePhotoRepository.observeSkips(WORK_ORDER_ID) } returns flowOf(emptyList())
            every { polePhotoRepository.observePhotos(WORK_ORDER_ID) } returns
                flowOf(listOf(photo("POLE-1", serverPhotoId = "SERVER-PH-POLE-1").copy(draftFinalCvState = "on")))
            every { polePhotoRepository.observeUploadStatuses(listOf("PH-POLE-1")) } returns
                flowOf(mapOf("PH-POLE-1" to "done"))
            every { completionRepository.observeCompletion(WORK_ORDER_ID) } returns flowOf(null)
            coEvery { polePhotoRepository.enqueuePendingReviews(WORK_ORDER_ID) } returns 0
            coEvery { completionRepository.submitCompletion(any(), any(), any(), any(), any()) } throws
                IllegalStateException("disk full")
            val vm =
                PoleListViewModel(
                    savedStateHandle(),
                    poleListRepository,
                    polePhotoRepository,
                    completionRepository,
                    mockk<TokenStore>(relaxed = true),
                    luxReadings(),
                )
            vm.uiState.test {
                awaitItem()
                awaitItem()
            }

            vm.surveyCompleteFailed.test {
                vm.onComplete()
                assertEquals("disk full", awaitItem())
            }
        }

    @Test
    fun `a pole's row carries hasPendingReview when its latest photo has an unsent draft`() =
        runTest {
            val poleListRepository = mockk<PoleListRepository>()
            val polePhotoRepository = mockk<PolePhotoRepository>()
            val completionRepository = mockk<WorkOrderCompletionRepository>(relaxed = true)
            coEvery { poleListRepository.poles(WORK_ORDER_ID) } returns
                Result.success(
                    PoleListResult(
                        listOf(PoleListItem("POLE-1", 1, lat = null, lng = null, fixtureStatus = "normal")),
                        isStale = false,
                    ),
                )
            every { polePhotoRepository.observeSkips(WORK_ORDER_ID) } returns flowOf(emptyList())
            every { polePhotoRepository.observePhotos(WORK_ORDER_ID) } returns
                flowOf(
                    listOf(
                        photo("POLE-1", serverPhotoId = "SERVER-PH-POLE-1").copy(draftFinalCvState = "off"),
                    ),
                )
            every { polePhotoRepository.observeUploadStatuses(listOf("PH-POLE-1")) } returns
                flowOf(mapOf("PH-POLE-1" to "done"))
            every { completionRepository.observeCompletion(WORK_ORDER_ID) } returns flowOf(null)
            val vm =
                PoleListViewModel(
                    savedStateHandle(),
                    poleListRepository,
                    polePhotoRepository,
                    completionRepository,
                    mockk<TokenStore>(relaxed = true),
                    luxReadings(),
                )

            vm.uiState.test {
                awaitItem() // Loading
                val success = awaitItem() as PoleListUiState.Success
                assertEquals(true, success.poles.single().hasPendingReview)
            }
        }

    @Test
    fun `a pole's row carries hasPendingDecision once reviewed and sent, before a Manager decides`() =
        runTest {
            val poleListRepository = mockk<PoleListRepository>()
            val polePhotoRepository = mockk<PolePhotoRepository>()
            val completionRepository = mockk<WorkOrderCompletionRepository>(relaxed = true)
            coEvery { poleListRepository.poles(WORK_ORDER_ID) } returns
                Result.success(
                    PoleListResult(
                        listOf(PoleListItem("POLE-1", 1, lat = null, lng = null, fixtureStatus = "normal")),
                        isStale = false,
                    ),
                )
            every { polePhotoRepository.observeSkips(WORK_ORDER_ID) } returns flowOf(emptyList())
            every { polePhotoRepository.observePhotos(WORK_ORDER_ID) } returns
                flowOf(
                    listOf(
                        photo("POLE-1", serverPhotoId = "SERVER-PH-POLE-1").copy(reviewedBy = "U-1", decision = null),
                    ),
                )
            every { polePhotoRepository.observeUploadStatuses(listOf("PH-POLE-1")) } returns
                flowOf(mapOf("PH-POLE-1" to "done"))
            every { completionRepository.observeCompletion(WORK_ORDER_ID) } returns flowOf(null)
            val vm =
                PoleListViewModel(
                    savedStateHandle(),
                    poleListRepository,
                    polePhotoRepository,
                    completionRepository,
                    mockk<TokenStore>(relaxed = true),
                    luxReadings(),
                )

            vm.uiState.test {
                awaitItem() // Loading
                val success = awaitItem() as PoleListUiState.Success
                assertEquals(false, success.poles.single().hasPendingReview)
                assertEquals(true, success.poles.single().hasPendingDecision)
            }
        }

    @Test
    fun `a pole's row has neither pending badge once a Manager has decided`() =
        runTest {
            val poleListRepository = mockk<PoleListRepository>()
            val polePhotoRepository = mockk<PolePhotoRepository>()
            val completionRepository = mockk<WorkOrderCompletionRepository>(relaxed = true)
            coEvery { poleListRepository.poles(WORK_ORDER_ID) } returns
                Result.success(
                    PoleListResult(
                        listOf(PoleListItem("POLE-1", 1, lat = null, lng = null, fixtureStatus = "normal")),
                        isStale = false,
                    ),
                )
            every { polePhotoRepository.observeSkips(WORK_ORDER_ID) } returns flowOf(emptyList())
            every { polePhotoRepository.observePhotos(WORK_ORDER_ID) } returns
                flowOf(
                    listOf(
                        photo("POLE-1", serverPhotoId = "SERVER-PH-POLE-1")
                            .copy(reviewedBy = "U-1", decision = "confirm"),
                    ),
                )
            every { polePhotoRepository.observeUploadStatuses(listOf("PH-POLE-1")) } returns
                flowOf(mapOf("PH-POLE-1" to "done"))
            every { completionRepository.observeCompletion(WORK_ORDER_ID) } returns flowOf(null)
            val vm =
                PoleListViewModel(
                    savedStateHandle(),
                    poleListRepository,
                    polePhotoRepository,
                    completionRepository,
                    mockk<TokenStore>(relaxed = true),
                    luxReadings(),
                )

            vm.uiState.test {
                awaitItem() // Loading
                val success = awaitItem() as PoleListUiState.Success
                assertEquals(false, success.poles.single().hasPendingReview)
                assertEquals(false, success.poles.single().hasPendingDecision)
            }
        }

    @Test
    fun `an IOException from the pole list is a network error`() =
        runTest {
            val poleListRepository = mockk<PoleListRepository>()
            val polePhotoRepository = mockk<PolePhotoRepository>()
            coEvery { poleListRepository.poles(WORK_ORDER_ID) } returns Result.failure(java.io.IOException("x"))
            val vm =
                PoleListViewModel(
                    savedStateHandle(),
                    poleListRepository,
                    polePhotoRepository,
                    mockk<WorkOrderCompletionRepository>(relaxed = true),
                    mockk<TokenStore>(relaxed = true),
                    luxReadings(),
                )

            vm.uiState.test {
                assertEquals(PoleListUiState.Loading, awaitItem())
                assertEquals(true, (awaitItem() as PoleListUiState.Error).isNetworkError)
            }
        }

    @Test
    fun `an IOException from the ai result with no cache is a network error`() =
        runTest {
            val poleListRepository = mockk<PoleListRepository>()
            val polePhotoRepository = mockk<PolePhotoRepository>()
            coEvery { poleListRepository.poles(WORK_ORDER_ID) } returns
                Result.success(PoleListResult(emptyList(), isStale = false))
            coEvery { polePhotoRepository.cachedResult("SERVER-PH-1") } returns null
            coEvery { polePhotoRepository.fetchResult(WORK_ORDER_ID, "SERVER-PH-1") } returns
                Result.failure(java.io.IOException("x"))
            val vm =
                PoleListViewModel(
                    savedStateHandle(),
                    poleListRepository,
                    polePhotoRepository,
                    mockk<WorkOrderCompletionRepository>(relaxed = true),
                    mockk<TokenStore>(relaxed = true),
                    luxReadings(),
                )

            vm.aiResultState.test {
                assertEquals(null, awaitItem())
                vm.onViewAiResult("SERVER-PH-1")
                assertEquals(PolePhotoResultUiState.Loading, awaitItem())
                assertEquals(true, (awaitItem() as PolePhotoResultUiState.Error).isNetworkError)
            }
        }

    @Test
    fun `a pole with a cached ai result carries its verdict`() =
        runTest {
            val poleListRepository = mockk<PoleListRepository>()
            val polePhotoRepository = mockk<PolePhotoRepository>()
            val completionRepository = mockk<WorkOrderCompletionRepository>(relaxed = true)
            coEvery { poleListRepository.poles(WORK_ORDER_ID) } returns
                Result.success(
                    PoleListResult(
                        listOf(PoleListItem("POLE-1", 1, lat = null, lng = null, fixtureStatus = "dim")),
                        isStale = false,
                    ),
                )
            every { polePhotoRepository.observeSkips(WORK_ORDER_ID) } returns flowOf(emptyList())
            every { polePhotoRepository.observePhotos(WORK_ORDER_ID) } returns
                flowOf(listOf(photo("POLE-1", serverPhotoId = "S-1", aiStatus = "available", cvState = "off")))
            every { polePhotoRepository.observeUploadStatuses(listOf("PH-POLE-1")) } returns
                flowOf(mapOf("PH-POLE-1" to "done"))
            every { completionRepository.observeCompletion(WORK_ORDER_ID) } returns flowOf(null)
            val vm =
                PoleListViewModel(
                    savedStateHandle(),
                    poleListRepository,
                    polePhotoRepository,
                    completionRepository,
                    mockk<TokenStore>(relaxed = true),
                    luxReadings(),
                )

            vm.uiState.test {
                awaitItem()
                val success = awaitItem() as PoleListUiState.Success
                assertEquals(PoleAiVerdict.OFF, success.poles.single().aiVerdict)
            }
        }

    private fun reading(
        photoId: String,
        lux: Double,
        status: String? = "done",
        measuredAtMs: Long = 1_000,
    ) = LuxReading("L-$photoId-$measuredAtMs", "POLE-1", photoId, lux, Instant.ofEpochMilli(measuredAtMs), status)

    private fun listViewModel(vararg readings: LuxReading): PoleListViewModel {
        val poleListRepository = mockk<PoleListRepository>()
        val polePhotoRepository = mockk<PolePhotoRepository>()
        val completionRepository = mockk<WorkOrderCompletionRepository>(relaxed = true)
        coEvery { poleListRepository.poles(WORK_ORDER_ID) } returns
            Result.success(
                PoleListResult(
                    listOf(PoleListItem("POLE-1", 1, lat = null, lng = null, fixtureStatus = "normal")),
                    isStale = false,
                ),
            )
        every { polePhotoRepository.observeSkips(WORK_ORDER_ID) } returns flowOf(emptyList())
        every { polePhotoRepository.observePhotos(WORK_ORDER_ID) } returns
            flowOf(listOf(photo("POLE-1", serverPhotoId = "S-1", aiStatus = "available", cvState = "on")))
        every { polePhotoRepository.observeUploadStatuses(listOf("PH-POLE-1")) } returns
            flowOf(mapOf("PH-POLE-1" to "done"))
        every { completionRepository.observeCompletion(WORK_ORDER_ID) } returns flowOf(null)
        return PoleListViewModel(
            savedStateHandle(),
            poleListRepository,
            polePhotoRepository,
            completionRepository,
            mockk<TokenStore>(relaxed = true),
            luxReadings(*readings),
        )
    }

    @Test
    fun `a pole row carries the lux measured with its latest photo`() =
        runTest {
            val vm =
                listViewModel(
                    reading("PH-POLE-1", 0.5, measuredAtMs = 1_000),
                    reading("PH-POLE-1", 0.83, measuredAtMs = 2_000),
                )

            vm.uiState.test {
                awaitItem()
                val success = awaitItem() as PoleListUiState.Success
                assertEquals(PoleLuxInfo(0.83, isSyncFailed = false), success.poles.single().lux)
            }
        }

    @Test
    fun `a pole row ignores lux measured with an older photo`() =
        runTest {
            val vm = listViewModel(reading("PH-OLD", 0.83))

            vm.uiState.test {
                awaitItem()
                val success = awaitItem() as PoleListUiState.Success
                assertEquals(null, success.poles.single().lux)
            }
        }

    @Test
    fun `a pole row flags a lux reading that failed to sync`() =
        runTest {
            val vm = listViewModel(reading("PH-POLE-1", 0.83, status = "failed"))

            vm.uiState.test {
                awaitItem()
                val success = awaitItem() as PoleListUiState.Success
                assertEquals(PoleLuxInfo(0.83, isSyncFailed = true), success.poles.single().lux)
            }
        }

    @Test
    fun `onViewAiResult carries the lux measured with that photo`() =
        runTest {
            val poleListRepository = mockk<PoleListRepository>()
            val polePhotoRepository = mockk<PolePhotoRepository>()
            coEvery { poleListRepository.poles(WORK_ORDER_ID) } returns
                Result.success(PoleListResult(emptyList(), isStale = false))
            coEvery { polePhotoRepository.cachedResult("SERVER-PH-1") } returns null
            coEvery { polePhotoRepository.fetchResult(WORK_ORDER_ID, "SERVER-PH-1") } returns
                Result.success(photo("POLE-1", serverPhotoId = "SERVER-PH-1", aiStatus = "available"))
            val vm =
                PoleListViewModel(
                    savedStateHandle(),
                    poleListRepository,
                    polePhotoRepository,
                    mockk<WorkOrderCompletionRepository>(relaxed = true),
                    mockk<TokenStore>(relaxed = true),
                    luxReadings(reading("PH-POLE-1", 0.83), reading("PH-OTHER", 9.0)),
                )

            vm.aiResultState.test {
                awaitItem()
                vm.onViewAiResult("SERVER-PH-1")
                awaitItem()
                val result = awaitItem() as PolePhotoResultUiState.Success
                assertEquals(0.83, result.luxValue)
            }
        }

    private fun confirmationViewModel(
        photos: MutableStateFlow<List<LocalPolePhotoEntity>>,
        polePhotoRepository: PolePhotoRepository,
    ): PoleListViewModel {
        val pole = PoleListItem("POLE-1", 1, lat = null, lng = null, fixtureStatus = "normal")
        val poleListRepository = mockk<PoleListRepository>()
        val completionRepository = mockk<WorkOrderCompletionRepository>(relaxed = true)
        coEvery { poleListRepository.poles(WORK_ORDER_ID) } returns
            Result.success(PoleListResult(listOf(pole), isStale = false))
        every { polePhotoRepository.observeSkips(WORK_ORDER_ID) } returns flowOf(emptyList())
        every { polePhotoRepository.observePhotos(WORK_ORDER_ID) } returns photos
        every { polePhotoRepository.observeUploadStatuses(any()) } answers {
            flowOf(firstArg<List<String>>().associateWith { "done" })
        }
        every { completionRepository.observeCompletion(WORK_ORDER_ID) } returns flowOf(null)
        return PoleListViewModel(
            savedStateHandle(),
            poleListRepository,
            polePhotoRepository,
            completionRepository,
            mockk<TokenStore>(relaxed = true),
            luxReadings(),
        )
    }

    @Test
    fun `a pole the AI read differently blocks sending until its status is confirmed`() =
        runTest {
            val original =
                photo("POLE-1", serverPhotoId = "S-1", aiStatus = "available", cvState = "on")
                    .copy(engineerObservation = "off", draftFinalCvState = "off", confidence = 0.9)
            val photos = MutableStateFlow(listOf(original))
            val polePhotoRepository = mockk<PolePhotoRepository>()
            coEvery { polePhotoRepository.confirmStatus(WORK_ORDER_ID, original.photoId, "on", "Đèn sáng") } coAnswers {
                photos.value = listOf(original.copy(draftFinalCvState = "on", aiComparisonAcknowledged = true))
            }
            coEvery { polePhotoRepository.clearConfirmation(WORK_ORDER_ID, original.photoId) } coAnswers {
                photos.value = listOf(original)
            }
            val vm = confirmationViewModel(photos, polePhotoRepository)

            vm.uiState.test {
                awaitItem()
                val before = awaitItem() as PoleListUiState.Success
                assertEquals(SurveyReviewGroup.NEEDS_CONFIRMATION, before.poles.single().reviewGroup())
                assertEquals(1, before.unconfirmedCount)
                assertEquals(false, before.canComplete)

                vm.onConfirmStatus(original.photoId, Observation.ON, "Đèn sáng")
                val confirmed = awaitItem() as PoleListUiState.Success
                assertEquals(Observation.ON, confirmed.poles.single().confirmedStatus)
                assertEquals(Observation.OFF, confirmed.poles.single().observation)
                assertEquals(SurveyReviewGroup.NEEDS_CONFIRMATION, confirmed.poles.single().reviewGroup())
                assertEquals(true, confirmed.canComplete)

                vm.onChangeStatus(original.photoId)
                val changed = awaitItem() as PoleListUiState.Success
                assertEquals(null, changed.poles.single().confirmedStatus)
                assertEquals(false, changed.canComplete)
            }
        }

    @Test
    fun `an unsure pole can only be settled to lit or off`() =
        runTest {
            val original = photo("POLE-1", serverPhotoId = "S-1").copy(engineerObservation = "unsure")
            val photos = MutableStateFlow(listOf(original))
            val polePhotoRepository = mockk<PolePhotoRepository>(relaxed = true)
            val vm = confirmationViewModel(photos, polePhotoRepository)

            vm.uiState.test {
                awaitItem()
                val state = awaitItem() as PoleListUiState.Success
                assertEquals(SurveyReviewGroup.NEEDS_CONFIRMATION, state.poles.single().reviewGroup())
                assertEquals(false, state.canComplete)

                vm.onConfirmStatus(original.photoId, Observation.UNSURE)
                vm.onConfirmStatus(original.photoId, Observation.OFF)
                dispatcher.scheduler.advanceUntilIdle()
                cancelAndIgnoreRemainingEvents()
            }
            coVerify(exactly = 0) { polePhotoRepository.confirmStatus(any(), any(), "unsure", any()) }
            coVerify { polePhotoRepository.confirmStatus(WORK_ORDER_ID, original.photoId, "off", null) }
        }

    @Test
    fun `a pole that agrees with the AI cannot be confirmed again`() =
        runTest {
            val original =
                photo("POLE-1", serverPhotoId = "S-1", aiStatus = "available", cvState = "on")
                    .copy(engineerObservation = "on", draftFinalCvState = "on")
            val photos = MutableStateFlow(listOf(original))
            val polePhotoRepository = mockk<PolePhotoRepository>(relaxed = true)
            val vm = confirmationViewModel(photos, polePhotoRepository)

            vm.uiState.test {
                awaitItem()
                val state = awaitItem() as PoleListUiState.Success
                assertEquals(SurveyReviewGroup.MATCHES_AI, state.poles.single().reviewGroup())
                assertEquals(
                    "/api/v1/work-orders/$WORK_ORDER_ID/pole-photos/S-1/thumbnail",
                    state.poles.single().remoteFrameUrl?.substringAfter("5141"),
                )
                assertEquals(true, state.canComplete)

                vm.onConfirmStatus(original.photoId, Observation.OFF)
                dispatcher.scheduler.advanceUntilIdle()
                cancelAndIgnoreRemainingEvents()
            }
            coVerify(exactly = 0) { polePhotoRepository.confirmStatus(any(), any(), any(), any()) }
        }
}
