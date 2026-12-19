package com.luxmap.feature.workorder.ui.detail

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.luxmap.core.network.ConnectivityObserver
import com.luxmap.core.network.WorkOrdersApi
import com.luxmap.core.network.dto.PagedResultDto
import com.luxmap.core.offline.LocalOfflineSnapshotEntity
import com.luxmap.core.offline.OfflineSnapshotDao
import com.luxmap.core.security.TokenStore
import com.luxmap.core.theme.SyncStatus
import com.luxmap.feature.survey.data.PoleListItem
import com.luxmap.feature.survey.data.PoleListRepository
import com.luxmap.feature.survey.data.PoleListResult
import com.luxmap.feature.workorder.data.EvidenceReconciliation
import com.luxmap.feature.workorder.data.RealWorkOrderEvidenceRepository
import com.luxmap.feature.workorder.data.WorkOrderCompletionRepository
import com.luxmap.feature.workorder.data.WorkOrderDetail
import com.luxmap.feature.workorder.data.WorkOrderDetailRepository
import com.luxmap.feature.workorder.data.WorkOrderDraftRepository
import com.luxmap.feature.workorder.data.WorkOrderEvidenceRepository
import com.luxmap.feature.workorder.data.WorkOrderFaultDetail
import com.luxmap.feature.workorder.data.dto.EvidenceItemDto
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderCompletionEntity
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderEvidenceEntity
import com.luxmap.feature.workorder.data.sync.FaultOutcome
import com.luxmap.feature.workorder.polegps.data.MeasurementSource
import com.luxmap.feature.workorder.polegps.data.PoleGpsRepository
import com.luxmap.feature.workorder.polegps.data.PoleMeasurement
import com.luxmap.feature.workorder.polegps.data.PoleReference
import com.luxmap.feature.workorder.repairfixture.data.RepairFixtureRepository
import io.mockk.coEvery
import io.mockk.coJustRun
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.time.Instant

private const val WORK_ORDER_ID = "WO-1"

private fun savedStateHandle() = SavedStateHandle(mapOf(WorkOrderDetailViewModel.WORK_ORDER_ID_ARG to WORK_ORDER_ID))

private fun repairDetail(
    allowedActions: List<String> = listOf("start"),
    faults: List<WorkOrderFaultDetail> = emptyList(),
    reviewNote: String? = null,
) = WorkOrderDetail(
    workOrderId = WORK_ORDER_ID,
    title = "Sửa đèn tuyến A",
    woStatus = "assigned",
    taskKind = "repair",
    dueDate = null,
    scheduledDate = null,
    note = null,
    reviewNote = reviewNote,
    reportNote = null,
    materialsUsed = null,
    allowedActions = allowedActions,
    faults = faults,
)

private fun inspectionPhoto(workOrderId: String) =
    LocalWorkOrderEvidenceEntity(
        clientOpId = "inspection-photo",
        workOrderId = workOrderId,
        kind = "observation",
        filePath = "/data/inspection.jpg",
        capturedAt = Instant.parse("2026-10-06T10:00:00Z"),
        lat = 10.0,
        lng = 106.0,
        uploadStatus = "draft",
    )

private fun inspectionDetail(faults: List<WorkOrderFaultDetail>) =
    repairDetail(allowedActions = listOf("complete"), faults = faults).copy(taskKind = "inspection")

private fun poleGpsDetail(poleIds: List<String> = listOf("P-1", "P-2")) =
    repairDetail(allowedActions = listOf("complete")).copy(taskKind = "pole_gps_update", poleIds = poleIds)

private fun fault(id: String) =
    WorkOrderFaultDetail(
        faultId = id,
        poleId = null,
        lat = 10.0,
        lng = 106.0,
        faultType = "lamp_out",
        faultStatus = "confirmed",
        severity = "high",
        inspectionOutcome = null,
    )

@OptIn(ExperimentalCoroutinesApi::class)
class WorkOrderDetailViewModelTest {
    @get:Rule
    val gpsPhotoFiles = TemporaryFolder()

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(
        detailFlow: Flow<WorkOrderDetail?>,
        detailRepository: WorkOrderDetailRepository = mockk(),
        completionRepository: WorkOrderCompletionRepository = mockk(),
        poleGpsRepository: PoleGpsRepository? = null,
        poleListRepository: PoleListRepository? = null,
        isOnline: Boolean = true,
        evidence: LocalWorkOrderEvidenceEntity? = null,
        completion: LocalWorkOrderCompletionEntity? = null,
        evidenceRepository: WorkOrderEvidenceRepository = mockk(relaxed = true),
    ): WorkOrderDetailViewModel {
        every { detailRepository.observeWorkOrderDetail(WORK_ORDER_ID) } returns detailFlow
        every { completionRepository.observeEvidenceList(WORK_ORDER_ID) } returns flowOf(listOfNotNull(evidence))
        every { completionRepository.observeCompletion(WORK_ORDER_ID) } returns flowOf(completion)
        every { completionRepository.observeSubmissionError(WORK_ORDER_ID) } returns flowOf(null)
        every { completionRepository.observeIsSyncing(WORK_ORDER_ID) } returns flowOf(false)
        val resolvedPoleGpsRepository =
            poleGpsRepository ?: mockk<PoleGpsRepository>().also {
                every { it.observeMeasurements(WORK_ORDER_ID) } returns flowOf(emptyList())
                every { it.observeAttachments(WORK_ORDER_ID) } returns flowOf(emptyList())
                coEvery { it.poleReferences(WORK_ORDER_ID) } returns emptyList()
                coEvery { it.refreshRoute(WORK_ORDER_ID) } returns Unit
            }
        val resolvedPoleListRepository =
            poleListRepository ?: mockk<PoleListRepository>().also {
                coEvery { it.poles(WORK_ORDER_ID) } returns Result.success(PoleListResult(emptyList(), isStale = false))
                coEvery { it.cachedPoles(WORK_ORDER_ID) } returns emptyList()
            }
        val connectivityObserver = mockk<ConnectivityObserver>()
        every { connectivityObserver.isOnline } returns flowOf(isOnline)
        return WorkOrderDetailViewModel(
            savedStateHandle(),
            detailRepository,
            completionRepository,
            resolvedPoleGpsRepository,
            resolvedPoleListRepository,
            connectivityObserver,
            mockk<WorkOrderDraftRepository>(relaxed = true).also {
                coEvery { it.ownerUserId() } returns "U"
                coEvery { it.load(any(), any()) } returns null
            },
            evidenceRepository = evidenceRepository,
            repairFixtureRepository =
                mockk<RepairFixtureRepository>(relaxed = true).also {
                    every { it.observe(any()) } returns flowOf(emptyList())
                },
        )
    }

    private fun viewModel(
        detail: WorkOrderDetail?,
        detailRepository: WorkOrderDetailRepository = mockk(),
        completionRepository: WorkOrderCompletionRepository = mockk(),
        poleGpsRepository: PoleGpsRepository? = null,
        poleListRepository: PoleListRepository? = null,
        isOnline: Boolean = true,
        evidence: LocalWorkOrderEvidenceEntity? = null,
        completion: LocalWorkOrderCompletionEntity? = null,
        evidenceRepository: WorkOrderEvidenceRepository = mockk(relaxed = true),
    ) = viewModel(
        flowOf(detail),
        detailRepository,
        completionRepository,
        poleGpsRepository,
        poleListRepository,
        isOnline,
        evidence,
        completion,
        evidenceRepository,
    )

    @Test
    fun `emits Loading then Success when the repository has the work order`() =
        runTest {
            val vm = viewModel(detail = repairDetail())

            vm.uiState.test {
                assertEquals(WorkOrderDetailUiState.Loading, awaitItem())
                val success = awaitItem() as WorkOrderDetailUiState.Success
                assertEquals(WORK_ORDER_ID, success.detail.workOrderId)
            }
        }

    @Test
    fun `emits Empty when the repository returns null`() =
        runTest {
            val vm = viewModel(detail = null)

            vm.uiState.test {
                assertEquals(WorkOrderDetailUiState.Loading, awaitItem())
                assertEquals(WorkOrderDetailUiState.Empty, awaitItem())
            }
        }

    @Test
    fun `emits Error when the repository flow fails`() =
        runTest {
            val vm = viewModel(detailFlow = flow { throw IllegalStateException("network down") })

            vm.uiState.test {
                assertEquals(WorkOrderDetailUiState.Loading, awaitItem())
                val error = awaitItem() as WorkOrderDetailUiState.Error
                assertEquals("network down", error.message)
            }
        }

    @Test
    fun `a network failure marks the error as a network error`() =
        runTest {
            val vm = viewModel(detailFlow = flow { throw IOException("timeout") })
            advanceUntilIdle()

            val error = vm.uiState.value as WorkOrderDetailUiState.Error
            assertTrue(error.isNetworkError)
        }

    @Test
    fun `a non network failure is not marked as a network error`() =
        runTest {
            val vm = viewModel(detailFlow = flow { throw IllegalStateException("bad data") })
            advanceUntilIdle()

            val error = vm.uiState.value as WorkOrderDetailUiState.Error
            assertFalse(error.isNetworkError)
        }

    @Test
    fun `retry after an error reloads the work order`() =
        runTest {
            var attempts = 0
            val vm =
                viewModel(
                    detailFlow =
                        flow {
                            attempts++
                            if (attempts == 1) throw IOException("offline")
                            emit(repairDetail())
                        },
                )
            advanceUntilIdle()
            assertTrue(vm.uiState.value is WorkOrderDetailUiState.Error)

            vm.retry()
            assertEquals(WorkOrderDetailUiState.Loading, vm.uiState.value)
            advanceUntilIdle()

            assertTrue(vm.uiState.value is WorkOrderDetailUiState.Success)
            assertEquals(2, attempts)
        }

    @Test
    fun `retrying several times keeps exactly one live data collection`() =
        runTest {
            var attempts = 0
            val completionRepository = mockk<WorkOrderCompletionRepository>()
            val vm =
                viewModel(
                    detailFlow =
                        flow {
                            attempts++
                            if (attempts == 1) throw IOException("offline")
                            emit(repairDetail())
                        },
                    completionRepository = completionRepository,
                )
            val evidenceFlow = MutableSharedFlow<List<LocalWorkOrderEvidenceEntity>>(replay = 1)
            evidenceFlow.tryEmit(emptyList())
            every { completionRepository.observeEvidenceList(WORK_ORDER_ID) } returns evidenceFlow
            advanceUntilIdle()
            assertEquals(1, evidenceFlow.subscriptionCount.value)

            vm.retry()
            vm.retry()
            vm.retry()
            advanceUntilIdle()

            assertEquals(1, evidenceFlow.subscriptionCount.value)
            assertTrue(vm.uiState.value is WorkOrderDetailUiState.Success)
        }

    @Test
    fun `retry is ignored once the work order is loaded so typed input is kept`() =
        runTest {
            val vm = viewModel(detail = repairDetail(allowedActions = listOf("complete")))
            advanceUntilIdle()
            vm.onReportNoteChanged("Đã thay bóng LED")

            vm.retry()
            advanceUntilIdle()

            val success = vm.uiState.value as WorkOrderDetailUiState.Success
            assertEquals("Đã thay bóng LED", success.reportNote)
        }

    @Test
    fun `start sets isStarting immediately, then swaps in the backend's returned detail directly`() =
        runTest {
            val detailRepository = mockk<WorkOrderDetailRepository>()
            coEvery { detailRepository.start(WORK_ORDER_ID) } coAnswers {
                delay(10)
                Result.success(repairDetail(allowedActions = emptyList()))
            }
            val vm =
                viewModel(detail = repairDetail(allowedActions = listOf("start")), detailRepository = detailRepository)

            vm.uiState.test {
                assertEquals(WorkOrderDetailUiState.Loading, awaitItem())
                val loaded = awaitItem() as WorkOrderDetailUiState.Success
                assertFalse(loaded.isStarting)

                vm.start()

                val starting = awaitItem() as WorkOrderDetailUiState.Success
                assertTrue(starting.isStarting)

                val started = awaitItem() as WorkOrderDetailUiState.Success
                assertTrue(started.detail.allowedActions.isEmpty())
                assertFalse(started.isStarting)
            }
            coVerify(exactly = 1) { detailRepository.start(WORK_ORDER_ID) }
        }

    @Test
    fun `an offline start reloads the detail once the start reaches the server`() =
        runTest {
            val detailRepository = mockk<WorkOrderDetailRepository>()
            val sent = CompletableDeferred<Unit>()
            coEvery { detailRepository.start(WORK_ORDER_ID) } returns
                Result.success(repairDetail(allowedActions = listOf("complete")).copy(startPendingSync = true))
            coEvery { detailRepository.awaitStartSent(WORK_ORDER_ID) } coAnswers { sent.await() }
            var loads = 0
            val vm =
                viewModel(
                    detailFlow =
                        flow {
                            loads++
                            emit(repairDetail(allowedActions = if (loads == 1) listOf("start") else listOf("complete")))
                        },
                    detailRepository = detailRepository,
                )
            advanceUntilIdle()
            vm.start()
            advanceUntilIdle()
            assertTrue((vm.uiState.value as WorkOrderDetailUiState.Success).detail.startPendingSync)

            sent.complete(Unit)
            advanceUntilIdle()

            assertEquals(2, loads)
            assertFalse((vm.uiState.value as WorkOrderDetailUiState.Success).detail.startPendingSync)
        }

    @Test
    fun `calling start twice before the first call returns only sends one request`() =
        runTest {
            val detailRepository = mockk<WorkOrderDetailRepository>()
            coEvery { detailRepository.start(WORK_ORDER_ID) } coAnswers {
                delay(10)
                Result.success(repairDetail(allowedActions = emptyList()))
            }
            val vm =
                viewModel(detail = repairDetail(allowedActions = listOf("start")), detailRepository = detailRepository)

            vm.uiState.test {
                assertEquals(WorkOrderDetailUiState.Loading, awaitItem())
                awaitItem() as WorkOrderDetailUiState.Success

                vm.start()
                vm.start()

                awaitItem() as WorkOrderDetailUiState.Success
                awaitItem() as WorkOrderDetailUiState.Success
            }
            coVerify(exactly = 1) { detailRepository.start(WORK_ORDER_ID) }
        }

    @Test
    fun `start failure keeps the loaded detail and sets a start error instead of discarding the page`() =
        runTest {
            val detailRepository = mockk<WorkOrderDetailRepository>()
            coEvery { detailRepository.start(WORK_ORDER_ID) } returns Result.failure(IllegalStateException("conflict"))
            val vm = viewModel(detail = repairDetail(), detailRepository = detailRepository)

            vm.uiState.test {
                assertEquals(WorkOrderDetailUiState.Loading, awaitItem())
                awaitItem() as WorkOrderDetailUiState.Success

                vm.start()

                val starting = awaitItem() as WorkOrderDetailUiState.Success
                assertTrue(starting.isStarting)
                val failed = awaitItem() as WorkOrderDetailUiState.Success
                assertFalse(failed.isStarting)
                assertEquals("Không bắt đầu được lệnh này", failed.startError)
            }
        }

    @Test
    fun `a network failure on start shows a connectivity message, not the raw exception`() =
        runTest {
            val detailRepository = mockk<WorkOrderDetailRepository>()
            coEvery { detailRepository.start(WORK_ORDER_ID) } returns
                Result.failure(IOException("Unable to resolve host"))
            val vm = viewModel(detail = repairDetail(), detailRepository = detailRepository)

            vm.uiState.test {
                assertEquals(WorkOrderDetailUiState.Loading, awaitItem())
                awaitItem() as WorkOrderDetailUiState.Success

                vm.start()

                awaitItem() as WorkOrderDetailUiState.Success
                val failed = awaitItem() as WorkOrderDetailUiState.Success
                assertEquals("Mất kết nối. Vui lòng thử lại.", failed.startError)
            }
        }

    @Test
    fun `emits Loading then Empty when the work order does not exist`() =
        runTest {
            val vm = viewModel(detail = null)

            vm.uiState.test {
                assertEquals(WorkOrderDetailUiState.Loading, awaitItem())
                assertEquals(WorkOrderDetailUiState.Empty, awaitItem())
            }
        }

    @Test
    fun `a repair cannot submit until an after photo exists and the note is at least 10 characters`() =
        runTest {
            val vm = viewModel(detail = repairDetail(allowedActions = listOf("complete")))

            vm.uiState.test {
                awaitItem()
                val loaded = awaitItem() as WorkOrderDetailUiState.Success
                assertFalse(loaded.canSubmit())

                vm.onReportNoteChanged("short")
                assertFalse((awaitItem() as WorkOrderDetailUiState.Success).canSubmit())
            }
        }

    @Test
    fun `cached server after evidence allows repair completion while offline`() =
        runTest {
            val server = mockk<WorkOrderEvidenceRepository>()
            val photo = EvidenceItemDto("E-1", "after", "2026-12-03T01:00:00Z", 10.0, 106.0, "/t", "/o")
            coEvery { server.cached(WORK_ORDER_ID) } returns listOf(photo)
            coEvery { server.refresh(WORK_ORDER_ID) } throws IOException("offline")
            val vm =
                viewModel(
                    detail = repairDetail(listOf("complete")),
                    isOnline = false,
                    evidenceRepository = server,
                )
            advanceUntilIdle()
            vm.onReportNoteChanged("Đã thay bóng đèn mới")
            val state = vm.uiState.value as WorkOrderDetailUiState.Success
            assertEquals(1, state.serverAfterEvidenceCount)
            assertTrue(state.canSubmit())
        }

    @Test
    fun `server evidence never replaces the repair note requirement`() {
        val state =
            WorkOrderDetailUiState.Success(
                detail = repairDetail(listOf("complete")),
                serverAfterEvidenceCount = 1,
            )
        assertFalse(state.canSubmit())
        assertTrue(state.copy(reportNote = "Đã thay bóng đèn").canSubmit())
    }

    @Test
    fun `a repair can submit once an after photo exists and the note is long enough`() =
        runTest {
            val evidence =
                LocalWorkOrderEvidenceEntity(
                    clientOpId = "OP-1",
                    workOrderId = WORK_ORDER_ID,
                    kind = "after",
                    filePath = "/data/OP-1.jpg",
                    capturedAt = Instant.parse("2026-10-06T10:00:00Z"),
                    lat = 10.0,
                    lng = 106.0,
                    uploadStatus = "pending",
                )
            val vm = viewModel(detail = repairDetail(allowedActions = listOf("complete")), evidence = evidence)

            vm.uiState.test {
                awaitItem()
                val loaded = awaitItem() as WorkOrderDetailUiState.Success
                assertFalse(loaded.canSubmit())

                vm.onReportNoteChanged("Đã thay bóng đèn mới")
                val withNote = awaitItem() as WorkOrderDetailUiState.Success
                assertTrue(withNote.canSubmit())
            }
        }

    @Test
    fun `an inspection without a photo can submit with a valid note`() =
        runTest {
            val completionRepository = mockk<WorkOrderCompletionRepository>(relaxed = true)
            val vm =
                viewModel(detail = inspectionDetail(emptyList()), completionRepository = completionRepository)

            vm.uiState.test {
                awaitItem()
                awaitItem()
                vm.onReportNoteChanged("Không phát hiện sự cố nào")
                val withNote = awaitItem() as WorkOrderDetailUiState.Success
                assertTrue(withNote.canSubmit())

                vm.submit()
                dispatcher.scheduler.advanceUntilIdle()
                cancelAndIgnoreRemainingEvents()
            }
            coVerify(exactly = 1) { completionRepository.submitCompletion(any(), any(), any(), any(), any()) }
        }

    @Test
    fun `inspection submission requires a trimmed note and accepts only fault_present or fault_absent`() {
        val detail = inspectionDetail(listOf(fault("FAULT-1")))
        val state = WorkOrderDetailUiState.Success(detail = detail, reportNote = "  short  ")
        assertFalse(state.copy(faultOutcomes = mapOf("FAULT-1" to "fault_present")).canSubmit())
        val validNote = state.copy(reportNote = "Đã kiểm tra hiện trường")
        assertFalse(validNote.canSubmit())
        for (outcome in listOf("fault_present", "fault_absent")) {
            assertTrue(validNote.copy(faultOutcomes = mapOf("FAULT-1" to outcome)).canSubmit())
        }
        assertFalse(validNote.copy(faultOutcomes = mapOf("FAULT-1" to "inconclusive")).canSubmit())
    }

    @Test
    fun `an inspection with linked faults cannot submit until every fault has an outcome`() =
        runTest {
            val completionRepository = mockk<WorkOrderCompletionRepository>(relaxed = true)
            val faults = listOf(fault("FAULT-1"), fault("FAULT-2"))
            val vm =
                viewModel(
                    detail = inspectionDetail(faults),
                    completionRepository = completionRepository,
                )

            vm.uiState.test {
                awaitItem()
                awaitItem()
                vm.onReportNoteChanged("Đã kiểm tra tại hiện trường")
                val withNote = awaitItem() as WorkOrderDetailUiState.Success
                assertFalse(withNote.canSubmit())

                vm.onFaultOutcomeSelected("FAULT-1", "fault_present")
                val oneDone = awaitItem() as WorkOrderDetailUiState.Success
                assertFalse(oneDone.canSubmit())

                vm.onFaultOutcomeSelected("FAULT-2", "fault_absent")
                val bothDone = awaitItem() as WorkOrderDetailUiState.Success
                assertTrue(bothDone.canSubmit())

                vm.submit()
                dispatcher.scheduler.advanceUntilIdle()
                cancelAndIgnoreRemainingEvents()
            }
            coVerify {
                completionRepository.submitCompletion(
                    workOrderId = WORK_ORDER_ID,
                    taskKind = "inspection",
                    reportNote = "Đã kiểm tra tại hiện trường",
                    materialsUsed = null,
                    faultOutcomes =
                        listOf(
                            FaultOutcome("FAULT-1", "fault_present"),
                            FaultOutcome("FAULT-2", "fault_absent"),
                        ),
                )
            }
        }

    @Test
    fun `submit writes through the repository even while offline, never blocking on connectivity`() =
        runTest {
            val completionRepository = mockk<WorkOrderCompletionRepository>(relaxed = true)
            val vm =
                viewModel(
                    detail = inspectionDetail(emptyList()),
                    evidence = inspectionPhoto(WORK_ORDER_ID),
                    completionRepository = completionRepository,
                    isOnline = false,
                )

            vm.uiState.test {
                awaitItem()
                awaitItem()
                vm.onReportNoteChanged("Không phát hiện sự cố nào")
                awaitItem()

                vm.submit()
                dispatcher.scheduler.advanceUntilIdle()
                cancelAndIgnoreRemainingEvents()
            }
            coVerify(exactly = 1) { completionRepository.submitCompletion(any(), any(), any(), any(), any()) }
        }

    @Test
    fun `a non-blank reviewNote prefills reportNote and materialsUsed from the previous submission`() =
        runTest {
            val detail =
                repairDetail(reviewNote = "Chưa đủ ảnh sau, bổ sung thêm")
                    .copy(reportNote = "Đã thay bóng đèn", materialsUsed = "1 bóng LED")
            val vm = viewModel(detail = detail)

            vm.uiState.test {
                awaitItem()
                val loaded = awaitItem() as WorkOrderDetailUiState.Success
                assertEquals("Đã thay bóng đèn", loaded.reportNote)
                assertEquals("1 bóng LED", loaded.materialsUsed)
                assertEquals("Chưa đủ ảnh sau, bổ sung thêm", loaded.detail.reviewNote)
            }
        }

    @Test
    fun `syncStatus is null until a local completion row exists`() =
        runTest {
            val vm = viewModel(detail = repairDetail())

            vm.uiState.test {
                awaitItem()
                val loaded = awaitItem() as WorkOrderDetailUiState.Success
                assertNull(loaded.syncStatus())
            }
        }

    @Test
    fun `syncStatus reflects a pending local completion as queued-online or queued-offline`() =
        runTest {
            val pending =
                LocalWorkOrderCompletionEntity(
                    workOrderId = WORK_ORDER_ID,
                    reportNote = "note",
                    materialsUsed = null,
                    faultOutcomesJson = null,
                    clientOpId = "COMP-1",
                    submitStatus = "pending",
                )
            val vm = viewModel(detail = repairDetail(), isOnline = false, completion = pending)

            vm.uiState.test {
                awaitItem()
                val loaded = awaitItem() as WorkOrderDetailUiState.Success
                assertEquals(SyncStatus.QUEUED_OFFLINE, loaded.syncStatus())
            }
        }

    @Test
    fun `a GPS conflict is reconciled even when the cached order is locked`() =
        runTest {
            val repository = mockk<WorkOrderCompletionRepository>()
            coEvery { repository.reconcileEvidenceSubmission(WORK_ORDER_ID) } returns EvidenceReconciliation.Unavailable
            val vm =
                viewModel(
                    detail = poleGpsDetail().copy(allowedActions = emptyList()),
                    completionRepository = repository,
                    completion =
                        LocalWorkOrderCompletionEntity(
                            WORK_ORDER_ID,
                            "Đã đo vị trí cột",
                            null,
                            null,
                            "COMP-1",
                            "conflict",
                        ),
                )
            advanceUntilIdle()
            vm.recoverEvidenceSubmission(replace = false)
            advanceUntilIdle()

            val state = vm.uiState.value as WorkOrderDetailUiState.Success
            assertEquals(EvidenceReconciliation.Unavailable, state.evidenceReconciliation)
            assertEquals("conflict", state.localCompletion?.submitStatus)
            coVerify(exactly = 0) { repository.reopenConflictedEvidenceSubmission(any(), any()) }
        }

    @Test
    fun `a pole_gps_update order loads its pole references once and its measurements reactively`() =
        runTest {
            val poleGpsRepository = mockk<PoleGpsRepository>()
            val measurement =
                PoleMeasurement("P-1", 10.0, 106.0, 3.0, Instant.ofEpochSecond(1), MeasurementSource.DEVICE)
            every { poleGpsRepository.observeMeasurements(WORK_ORDER_ID) } returns flowOf(listOf(measurement))
            every { poleGpsRepository.observeAttachments(WORK_ORDER_ID) } returns flowOf(emptyList())
            coEvery { poleGpsRepository.poleReferences(WORK_ORDER_ID) } returns
                listOf(PoleReference("P-1", 4, 10.0, 106.0))
            coEvery { poleGpsRepository.refreshRoute(WORK_ORDER_ID) } returns Unit
            val vm = viewModel(detail = poleGpsDetail(poleIds = listOf("P-1")), poleGpsRepository = poleGpsRepository)

            vm.uiState.test {
                assertEquals(WorkOrderDetailUiState.Loading, awaitItem())
                val success = awaitItem() as WorkOrderDetailUiState.Success
                assertEquals(listOf("P-1"), success.poleReferences.map { it.poleId })
                assertEquals(1, success.poleMeasurements.size)
            }
        }

    @Test
    fun `a pole_gps_update order refreshes poles from the server before reading pole references`() =
        runTest {
            val poleGpsRepository = mockk<PoleGpsRepository>()
            val poleListRepository = mockk<PoleListRepository>()
            every { poleGpsRepository.observeMeasurements(WORK_ORDER_ID) } returns flowOf(emptyList())
            every { poleGpsRepository.observeAttachments(WORK_ORDER_ID) } returns flowOf(emptyList())
            coEvery { poleGpsRepository.poleReferences(WORK_ORDER_ID) } returns emptyList()
            coEvery { poleGpsRepository.refreshRoute(WORK_ORDER_ID) } returns Unit
            coEvery { poleListRepository.poles(WORK_ORDER_ID) } returns
                Result.success(PoleListResult(emptyList(), isStale = false))
            coEvery { poleListRepository.cachedPoles(WORK_ORDER_ID) } returns emptyList()
            val vm =
                viewModel(
                    detail = poleGpsDetail(),
                    poleGpsRepository = poleGpsRepository,
                    poleListRepository = poleListRepository,
                )

            vm.uiState.test {
                awaitItem()
                awaitItem()
            }

            coVerify { poleListRepository.poles(WORK_ORDER_ID) }
        }

    @Test
    fun `a pole_gps_update order refreshes its route geometry when opened`() =
        runTest {
            val poleGpsRepository = mockk<PoleGpsRepository>(relaxed = true)
            every { poleGpsRepository.observeMeasurements(WORK_ORDER_ID) } returns flowOf(emptyList())
            every { poleGpsRepository.observeAttachments(WORK_ORDER_ID) } returns flowOf(emptyList())
            val vm = viewModel(detail = poleGpsDetail(), poleGpsRepository = poleGpsRepository)
            vm.uiState.test {
                assertEquals(WorkOrderDetailUiState.Loading, awaitItem())
                awaitItem()
                cancelAndIgnoreRemainingEvents()
            }
            coVerify { poleGpsRepository.refreshRoute(WORK_ORDER_ID) }
        }

    @Test
    fun `submit for pole_gps_update delegates atomic staging to the completion repository`() =
        runTest {
            val poleGpsRepository = mockk<PoleGpsRepository>(relaxed = true)
            val completionRepository = mockk<WorkOrderCompletionRepository>(relaxed = true)
            val measurement =
                PoleMeasurement(
                    "P-1",
                    10.0,
                    106.0,
                    3.0,
                    Instant.ofEpochSecond(1),
                    MeasurementSource.DEVICE,
                    photoFilePath = gpsPhotoFiles.newFile().path,
                )
            every { poleGpsRepository.observeMeasurements(WORK_ORDER_ID) } returns flowOf(listOf(measurement))
            every { poleGpsRepository.observeAttachments(WORK_ORDER_ID) } returns flowOf(emptyList())
            coEvery { poleGpsRepository.poleReferences(WORK_ORDER_ID) } returns emptyList()
            coEvery { poleGpsRepository.refreshRoute(WORK_ORDER_ID) } returns Unit
            val vm =
                viewModel(
                    detail = poleGpsDetail(),
                    poleGpsRepository = poleGpsRepository,
                    completionRepository = completionRepository,
                )
            vm.uiState.test {
                awaitItem()
                awaitItem()
            }
            vm.onReportNoteChanged("Đã đo xong các cột được giao")

            vm.submit()
            dispatcher.scheduler.advanceUntilIdle()

            coVerify(exactly = 1) {
                completionRepository.submitCompletion(any(), any(), any(), any(), any())
            }
        }

    @Test
    fun `a survey order saves its pole list on the device once for offline use`() =
        runTest {
            val poleListRepository = mockk<PoleListRepository>(relaxed = true)
            val vm =
                viewModel(detail = repairDetail().copy(taskKind = "survey"), poleListRepository = poleListRepository)

            vm.uiState.test {
                awaitItem()
                awaitItem()
            }

            coVerify(exactly = 1) { poleListRepository.poles(WORK_ORDER_ID) }
        }

    @Test
    fun `canSubmit for pole_gps_update needs a valid note and at least 1 measured pole`() =
        runTest {
            val poleGpsRepository = mockk<PoleGpsRepository>()
            every { poleGpsRepository.observeMeasurements(WORK_ORDER_ID) } returns flowOf(emptyList())
            every { poleGpsRepository.observeAttachments(WORK_ORDER_ID) } returns flowOf(emptyList())
            coEvery { poleGpsRepository.poleReferences(WORK_ORDER_ID) } returns emptyList()
            coEvery { poleGpsRepository.refreshRoute(WORK_ORDER_ID) } returns Unit
            val vm = viewModel(detail = poleGpsDetail(), poleGpsRepository = poleGpsRepository)

            vm.uiState.test {
                awaitItem()
                val empty = awaitItem() as WorkOrderDetailUiState.Success
                assertFalse(empty.canSubmit())
            }
        }

    @Test
    fun `canSubmit for pole_gps_update is true with partial reporting, a single measured pole is enough`() =
        runTest {
            val poleGpsRepository = mockk<PoleGpsRepository>()
            val measurement =
                PoleMeasurement(
                    "P-1",
                    10.0,
                    106.0,
                    3.0,
                    Instant.ofEpochSecond(1),
                    MeasurementSource.DEVICE,
                    photoFilePath = gpsPhotoFiles.newFile().path,
                )
            every { poleGpsRepository.observeMeasurements(WORK_ORDER_ID) } returns flowOf(listOf(measurement))
            every { poleGpsRepository.observeAttachments(WORK_ORDER_ID) } returns flowOf(emptyList())
            coEvery { poleGpsRepository.poleReferences(WORK_ORDER_ID) } returns emptyList()
            coEvery { poleGpsRepository.refreshRoute(WORK_ORDER_ID) } returns Unit
            val vm =
                viewModel(detail = poleGpsDetail(poleIds = listOf("P-1", "P-2")), poleGpsRepository = poleGpsRepository)

            vm.uiState.test {
                awaitItem()
                val success = awaitItem() as WorkOrderDetailUiState.Success
                val valid = success.copy(reportNote = "Đã đo xong 1/2 cột đèn")
                assertTrue(valid.canSubmit())
            }
        }

    @Test
    fun `canSubmit for pole_gps_update is false with a measured pole but no report note`() =
        runTest {
            val poleGpsRepository = mockk<PoleGpsRepository>()
            val measurement =
                PoleMeasurement("P-1", 10.0, 106.0, 3.0, Instant.ofEpochSecond(1), MeasurementSource.DEVICE)
            every { poleGpsRepository.observeMeasurements(WORK_ORDER_ID) } returns flowOf(listOf(measurement))
            every { poleGpsRepository.observeAttachments(WORK_ORDER_ID) } returns flowOf(emptyList())
            coEvery { poleGpsRepository.poleReferences(WORK_ORDER_ID) } returns emptyList()
            coEvery { poleGpsRepository.refreshRoute(WORK_ORDER_ID) } returns Unit
            val vm = viewModel(detail = poleGpsDetail(poleIds = listOf("P-1")), poleGpsRepository = poleGpsRepository)

            vm.uiState.test {
                awaitItem()
                val success = awaitItem() as WorkOrderDetailUiState.Success
                assertEquals("", success.reportNote)
                assertFalse(success.canSubmit())
            }
        }

    @Test
    fun `open GPS order reflects invalidation and replacement by the background worker`() =
        runTest {
            val api = mockk<WorkOrdersApi>()
            val snapshots = mockk<OfflineSnapshotDao>()
            val tokens = mockk<TokenStore>()
            val snapshot = MutableStateFlow<LocalOfflineSnapshotEntity?>(null)
            coEvery { snapshots.get(any()) } answers { snapshot.value?.takeIf { it.key == firstArg<String>() } }
            every { snapshots.observe(any()) } answers {
                val key = firstArg<String>()
                snapshot.map { it?.takeIf { row -> row.key == key } }
            }
            coEvery { snapshots.put(any()) } answers { snapshot.value = firstArg() }
            coEvery { snapshots.remove(any()) } answers { snapshot.value = null }
            val owner = MutableStateFlow<String?>("U-1")
            every { tokens.observeCachedUserId() } returns owner
            coEvery { tokens.cachedUserId() } answers { owner.value }
            coEvery { tokens.identitySessionId() } returns "session"
            val photo = EvidenceItemDto("E-1", "observation", "2026-12-03T01:00:00Z", 10.0, 106.0, "/t", "/o", "P-2")
            coEvery { api.evidence(WORK_ORDER_ID, 1, 100) } returns PagedResultDto(1, 100, 1, listOf(photo))
            val server = RealWorkOrderEvidenceRepository(api, snapshots, tokens)
            val gps = mockk<PoleGpsRepository>(relaxed = true)
            every { gps.observeMeasurements(WORK_ORDER_ID) } returns flowOf(listOf(devicePole, serverPole))
            every { gps.observeAttachments(WORK_ORDER_ID) } returns flowOf(emptyList())
            val vm = viewModel(detail = poleGpsDetail(), poleGpsRepository = gps, evidenceRepository = server)
            advanceUntilIdle()

            assertEquals(setOf("P-2"), (vm.uiState.value as WorkOrderDetailUiState.Success).serverObservationPoleIds)
            server.invalidate(WORK_ORDER_ID)
            advanceUntilIdle()
            assertEquals(listOf("P-2"), (vm.uiState.value as WorkOrderDetailUiState.Success).polesWithUnverifiedPhoto())

            coEvery { api.evidence(WORK_ORDER_ID, 1, 100) } returns PagedResultDto(1, 100, 0, emptyList())
            server.refreshFromServer(WORK_ORDER_ID)
            advanceUntilIdle()
            assertEquals(listOf("P-2"), (vm.uiState.value as WorkOrderDetailUiState.Success).polesMissingPhoto())

            owner.value = "U-2"
            advanceUntilIdle()
            assertEquals(listOf("P-2"), (vm.uiState.value as WorkOrderDetailUiState.Success).polesWithUnverifiedPhoto())
        }

    private fun gpsState(
        measurements: List<PoleMeasurement>,
        evidence: List<LocalWorkOrderEvidenceEntity> = emptyList(),
    ) = WorkOrderDetailUiState.Success(
        detail = poleGpsDetail(poleIds = listOf("P-1", "P-2")),
        localEvidence = evidence,
        reportNote = "Đã đo xong các cột đèn",
        poleMeasurements = measurements,
    )

    @Test
    fun `a fresh measurement cannot reuse a prior photo for its pole`() {
        val state =
            gpsState(
                listOf(devicePole.copy(photoFilePath = null)),
                listOf(previousRoundPhoto("synced").copy(poleId = "P-1")),
            )
        assertEquals(listOf("P-1"), state.polesMissingPhoto())
        assertFalse(state.canSubmit())
    }

    private val devicePole
        get() =
            PoleMeasurement(
                "P-1",
                10.0,
                106.0,
                3.0,
                Instant.ofEpochSecond(1),
                MeasurementSource.DEVICE,
                photoFilePath = gpsPhotoFiles.newFile().path,
            )
    private val serverPole =
        PoleMeasurement("P-2", 11.0, 106.0, 3.0, Instant.ofEpochSecond(1), MeasurementSource.SERVER)

    private fun previousRoundPhoto(status: String) =
        inspectionPhoto(WORK_ORDER_ID).copy(clientOpId = "round-1", poleId = "P-2", uploadStatus = status)

    @Test
    fun `canSubmit for pole_gps_update is false while a previously reported pole has no photo on this device`() {
        val state = gpsState(listOf(devicePole, serverPole))
        assertEquals(listOf("P-2"), state.polesWithUnverifiedPhoto())
        assertFalse(state.canSubmit())
    }

    @Test
    fun `a previously reported pole counts its previous round photo`() {
        val state = gpsState(listOf(devicePole, serverPole), listOf(previousRoundPhoto("synced")))
        assertTrue(state.polesMissingPhoto().isEmpty())
        assertTrue(state.canSubmit())
    }

    @Test
    fun `a rejected photo does not count for its pole`() {
        val state =
            gpsState(listOf(devicePole, serverPole), listOf(previousRoundPhoto("replaceable_error")))
                .copy(serverObservationPoleIds = emptySet())
        assertEquals(listOf("P-2"), state.polesMissingPhoto())
    }

    @Test
    fun `a pole the server reported without a photo blocks submit even with a local photo`() {
        val state =
            gpsState(
                listOf(devicePole.copy(photoMissingOnServer = true), serverPole),
                listOf(previousRoundPhoto("synced"), previousRoundPhoto("synced").copy(poleId = "P-1")),
            )
        assertEquals(listOf("P-1"), state.polesMissingPhoto())
        assertFalse(state.canSubmit())
    }

    @Test
    fun `a pole no longer in the order never blocks submit`() {
        val state = gpsState(listOf(devicePole, serverPole.copy(poleId = "P-9")))
        assertTrue(state.polesMissingPhoto().isEmpty())
    }

    @Test
    fun `retryAttachment delegates to the pole GPS repository with this work order and attachment id`() =
        runTest {
            val poleGpsRepository = mockk<PoleGpsRepository>(relaxed = true)
            every { poleGpsRepository.observeMeasurements(WORK_ORDER_ID) } returns flowOf(emptyList())
            every { poleGpsRepository.observeAttachments(WORK_ORDER_ID) } returns flowOf(emptyList())
            coEvery { poleGpsRepository.poleReferences(WORK_ORDER_ID) } returns emptyList()
            coEvery { poleGpsRepository.refreshRoute(WORK_ORDER_ID) } returns Unit
            val vm = viewModel(detail = poleGpsDetail(), poleGpsRepository = poleGpsRepository)

            vm.retryAttachment("A-1")
            dispatcher.scheduler.advanceUntilIdle()

            coVerify { poleGpsRepository.retryAttachment(WORK_ORDER_ID, "A-1") }
        }

    @Test
    fun `returned GPS order prepares its synced submission for new measurements`() =
        runTest {
            val gps = mockk<PoleGpsRepository>(relaxed = true)
            val reports = mockk<WorkOrderCompletionRepository>(relaxed = true)
            every { gps.observeMeasurements(WORK_ORDER_ID) } returns
                flowOf(
                    listOf(
                        PoleMeasurement(
                            "P-1", 10.0, 106.0, 3.0, Instant.EPOCH, MeasurementSource.DEVICE,
                            photoFilePath = gpsPhotoFiles.newFile().path,
                        ),
                    ),
                )
            every { gps.observeAttachments(WORK_ORDER_ID) } returns flowOf(emptyList())
            val previous = LocalWorkOrderCompletionEntity(WORK_ORDER_ID, "Đã đo tọa độ", null, null, "OLD", "synced")
            val vm =
                viewModel(
                    detail = poleGpsDetail().copy(woStatus = "in_progress", reviewNote = "Đo lại vị trí cột"),
                    poleGpsRepository = gps,
                    completionRepository = reports,
                    completion = previous,
                )
            advanceUntilIdle()
            vm.onReportNoteChanged("Đã đo lại vị trí cột")
            vm.submit()
            advanceUntilIdle()
            coVerify(exactly = 1) { reports.prepareEvidenceRework(WORK_ORDER_ID, "OLD") }
            coVerify(exactly = 1) { reports.submitCompletion(any(), any(), any(), any(), any()) }
        }

    @Test
    fun `prior server measurements alone are not a new partial GPS report`() {
        val state =
            WorkOrderDetailUiState.Success(
                detail = poleGpsDetail(),
                reportNote = "Đã kiểm tra hiện trường",
                poleMeasurements =
                    listOf(
                        PoleMeasurement("P-1", 10.0, 106.0, 3.0, Instant.EPOCH, MeasurementSource.SERVER),
                    ),
            )
        assertFalse(state.canSubmit())
    }

    @Test
    fun `pulling to refresh sends waiting work and shows the latest order without losing typed text`() =
        runTest {
            var calls = 0
            val detailFlow = flow { emit(if (calls++ == 0) repairDetail() else repairDetail(reviewNote = "Chụp lại")) }
            val completionRepository = mockk<WorkOrderCompletionRepository>()
            coJustRun { completionRepository.syncNow() }
            val vm = viewModel(detailFlow, completionRepository = completionRepository)
            dispatcher.scheduler.advanceUntilIdle()
            vm.onReportNoteChanged("Đã thay bóng")

            vm.onPullRefresh()
            assertTrue(vm.isRefreshing.value)
            dispatcher.scheduler.advanceUntilIdle()

            val success = vm.uiState.value as WorkOrderDetailUiState.Success
            assertEquals("Chụp lại", success.detail.reviewNote)
            assertEquals("Đã thay bóng", success.reportNote)
            assertFalse(vm.isRefreshing.value)
            coVerify(exactly = 1) { completionRepository.syncNow() }
        }

    @Test
    fun `refreshing a returned report unlocks a second submission in the same screen`() =
        runTest {
            val initial = repairDetail(allowedActions = listOf("complete")).copy(woStatus = "in_progress")
            var calls = 0
            val details =
                flow {
                    emit(if (calls++ == 0) initial else initial.copy(reviewNote = "Chụp thêm góc rộng"))
                }
            val reports = mockk<WorkOrderCompletionRepository>(relaxed = true)
            val previous = LocalWorkOrderCompletionEntity(WORK_ORDER_ID, "Đã sửa bóng đèn", null, null, "OLD", "synced")
            val vm =
                viewModel(
                    details,
                    completionRepository = reports,
                    evidence = inspectionPhoto(WORK_ORDER_ID).copy(kind = "after"),
                    completion = previous,
                )
            advanceUntilIdle()
            vm.onReportNoteChanged("Đã sửa bóng đèn")
            vm.submit()
            advanceUntilIdle()
            assertTrue((vm.uiState.value as WorkOrderDetailUiState.Success).justSubmitted)

            vm.onPullRefresh()
            advanceUntilIdle()
            val returned = vm.uiState.value as WorkOrderDetailUiState.Success
            assertFalse(returned.justSubmitted)
            assertTrue(isReturnedForRework(returned))
            assertEquals("Đã sửa bóng đèn", returned.reportNote)
            vm.onReportNoteChanged("Đã bổ sung ảnh góc rộng")
            vm.submit()
            advanceUntilIdle()
            coVerify(exactly = 2) { reports.submitCompletion(any(), any(), any(), any(), any()) }
        }

    @Test
    fun `a fresh return observed before sync unlocks when the local report becomes synced`() =
        runTest {
            val initial =
                repairDetail(allowedActions = listOf("complete"), reviewNote = "Chụp lại").copy(
                    woStatus = "in_progress",
                    updatedAt = "2026-12-03T01:00:00Z",
                )
            var calls = 0
            val details =
                flow {
                    emit(if (calls++ == 0) initial else initial.copy(updatedAt = "2026-12-03T02:00:00Z"))
                }
            val previous = LocalWorkOrderCompletionEntity(WORK_ORDER_ID, "Đã sửa bóng đèn", null, null, "OLD", "synced")
            val completions = MutableStateFlow<LocalWorkOrderCompletionEntity?>(previous)
            val reports = mockk<WorkOrderCompletionRepository>(relaxed = true)
            val vm =
                viewModel(
                    details,
                    completionRepository = reports,
                    evidence = inspectionPhoto(WORK_ORDER_ID).copy(kind = "after"),
                )
            every { reports.observeCompletion(WORK_ORDER_ID) } returns completions
            advanceUntilIdle()
            vm.onReportNoteChanged("Đã sửa bóng đèn")
            vm.submit()
            advanceUntilIdle()
            completions.value = previous.copy(clientOpId = "NEW", submitStatus = "pending")
            advanceUntilIdle()

            vm.onPullRefresh()
            advanceUntilIdle()
            assertTrue((vm.uiState.value as WorkOrderDetailUiState.Success).justSubmitted)

            completions.value = completions.value!!.copy(submitStatus = "synced")
            advanceUntilIdle()
            val returned = vm.uiState.value as WorkOrderDetailUiState.Success
            assertFalse(returned.justSubmitted)
            assertTrue(isReturnedForRework(returned))
            assertEquals("Đã sửa bóng đèn", returned.reportNote)
        }

    @Test
    fun `a report that turns into a conflict reloads the order so a cancelled order shows as cancelled`() =
        runTest {
            val initial = repairDetail(allowedActions = listOf("complete")).copy(woStatus = "in_progress")
            var calls = 0
            val details = flow { emit(if (calls++ == 0) initial else initial.copy(woStatus = "cancelled")) }
            val pending = LocalWorkOrderCompletionEntity(WORK_ORDER_ID, "Đã vệ sinh node", null, null, "OP", "pending")
            val completions = MutableStateFlow<LocalWorkOrderCompletionEntity?>(pending)
            val reports = mockk<WorkOrderCompletionRepository>(relaxed = true)
            val vm = viewModel(details, completionRepository = reports)
            every { reports.observeCompletion(WORK_ORDER_ID) } returns completions
            advanceUntilIdle()
            assertEquals("in_progress", (vm.uiState.value as WorkOrderDetailUiState.Success).detail.woStatus)

            completions.value = pending.copy(submitStatus = "conflict")
            advanceUntilIdle()

            assertEquals("cancelled", (vm.uiState.value as WorkOrderDetailUiState.Success).detail.woStatus)
        }

    @Test
    fun `a repeated return requires a fresh revision and a synced local report`() {
        val detail =
            repairDetail(allowedActions = listOf("complete"), reviewNote = "Chụp lại").copy(
                woStatus = "in_progress",
                updatedAt = "2026-12-03T01:00:00Z",
            )
        val completion = LocalWorkOrderCompletionEntity(WORK_ORDER_ID, "Đã sửa bóng đèn", null, null, "OLD", "synced")
        val state = WorkOrderDetailUiState.Success(detail, localCompletion = completion, justSubmitted = true)
        val latest = detail.copy(updatedAt = "2026-12-03T02:00:00Z")
        assertTrue(state.confirmsNewReturn(latest))
        assertFalse(state.confirmsNewReturn(detail))
        assertFalse(state.confirmsNewReturn(latest.copy(isStale = true)))
        assertFalse(state.confirmsNewReturn(latest.copy(allowedActions = emptyList())))
        assertFalse(state.confirmsNewReturn(latest.copy(woStatus = "verified")))
        assertFalse(state.confirmsNewReturn(latest.copy(updatedAt = null)))
        assertFalse(state.copy(localCompletion = completion.copy(submitStatus = "pending")).confirmsNewReturn(latest))
        assertFalse(state.copy(detail = detail.copy(updatedAt = null)).confirmsNewReturn(latest))
    }

    @Test
    fun `a failed pull keeps the order on screen and stops the spinner`() =
        runTest {
            var calls = 0
            val detailFlow =
                flow {
                    if (calls++ > 0) throw IllegalStateException("boom")
                    emit(repairDetail())
                }
            val completionRepository = mockk<WorkOrderCompletionRepository>()
            coJustRun { completionRepository.syncNow() }
            val vm = viewModel(detailFlow, completionRepository = completionRepository)
            dispatcher.scheduler.advanceUntilIdle()

            vm.onPullRefresh()
            dispatcher.scheduler.advanceUntilIdle()

            val success = vm.uiState.value as WorkOrderDetailUiState.Success
            assertEquals(WORK_ORDER_ID, success.detail.workOrderId)
            assertFalse(vm.isRefreshing.value)
        }

    @Test
    fun `a repair order shows the pole code and road name of its faults`() =
        runTest {
            val poleListRepository = mockk<PoleListRepository>()
            coEvery { poleListRepository.cachedPoles(WORK_ORDER_ID) } returns emptyList()
            coEvery { poleListRepository.poles(WORK_ORDER_ID) } returns
                Result.success(
                    PoleListResult(
                        listOf(
                            PoleListItem(
                                "POLE-1", 1, 10.0, 106.0, "on", segmentId = "SEG-1",
                                externalRef = "TB-047", segmentExternalRef = "DX-12", segmentName = "Đường xóm 12",
                            ),
                            PoleListItem(
                                "POLE-9", 2, 10.0, 106.0, "on", segmentId = "SEG-2", segmentName = "Tuyến khác",
                            ),
                        ),
                        isStale = false,
                    ),
                )
            val detail = repairDetail(faults = listOf(fault("F-1").copy(poleId = "POLE-1")))
            val vm = viewModel(detail = detail, poleListRepository = poleListRepository)
            dispatcher.scheduler.advanceUntilIdle()

            val labels = (vm.uiState.value as WorkOrderDetailUiState.Success).poleLabels

            assertEquals("TB-047", labels.poleCodes["POLE-1"])
            assertEquals(listOf("DX-12"), labels.segmentLabels)
        }

    @Test
    fun `an order whose faults have no pole does not fetch the pole list`() =
        runTest {
            val poleListRepository = mockk<PoleListRepository>(relaxed = true)
            val vm =
                viewModel(detail = repairDetail(faults = listOf(fault("F-1"))), poleListRepository = poleListRepository)
            dispatcher.scheduler.advanceUntilIdle()

            assertEquals(OrderPoleLabels(), (vm.uiState.value as WorkOrderDetailUiState.Success).poleLabels)
            coVerify(exactly = 0) { poleListRepository.poles(any()) }
        }
}
