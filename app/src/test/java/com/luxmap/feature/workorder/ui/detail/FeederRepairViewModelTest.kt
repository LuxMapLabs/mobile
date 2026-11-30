package com.luxmap.feature.workorder.ui.detail

import androidx.lifecycle.SavedStateHandle
import com.luxmap.feature.workorder.data.FeederRepair
import com.luxmap.feature.workorder.data.FeederRepairError
import com.luxmap.feature.workorder.data.FeederRepairOutcome
import com.luxmap.feature.workorder.data.FeederRepairRepository
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderCompletionEntity
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FeederRepairViewModelTest {
    @get:Rule val mainRule = DetailMainDispatcherRule()

    private var known = emptyList<FeederRepair>()
    private var options = emptyList<String>()
    private val repository =
        mockk<FeederRepairRepository>(relaxed = true) {
            coEvery { known("W") } answers { known }
            coEvery { options("W") } answers { options }
        }

    private fun create() =
        FeederRepairViewModel(
            SavedStateHandle(mapOf(WorkOrderDetailViewModel.WORK_ORDER_ID_ARG to "W")),
            repository,
        )

    private val open = FeederRepair("FDR-1", "2026-11-27T03:00:00Z", null)

    @Test
    fun `what was saved on the device is shown at once`() =
        runTest(mainRule.dispatcher) {
            known = listOf(open)
            val vm = create()
            advanceUntilIdle()
            assertEquals(listOf(open), vm.uiState.value.repairs)
        }

    @Test
    fun `a single feeder starts without a choice`() =
        runTest(mainRule.dispatcher) {
            coEvery { repository.start("W", null) } answers {
                known = listOf(open)
                FeederRepairOutcome.Saved(open)
            }
            val vm = create()
            vm.start()
            advanceUntilIdle()
            assertEquals(listOf(open), vm.uiState.value.repairs)
            assertNull(vm.uiState.value.choice)
            assertFalse(vm.uiState.value.isSending)
        }

    @Test
    fun `several feeders ask first and send the chosen one`() =
        runTest(mainRule.dispatcher) {
            coEvery { repository.start("W", null) } returns
                FeederRepairOutcome.SelectFeeder(listOf("FDR-1", "FDR-2"))
            coEvery { repository.start("W", "FDR-2") } returns FeederRepairOutcome.Saved(open)
            val vm = create()
            vm.start()
            advanceUntilIdle()
            assertEquals(
                FeederChoice(FeederRepairAction.START, listOf("FDR-1", "FDR-2")),
                vm.uiState.value.choice,
            )
            vm.onFeederChosen("FDR-9")
            advanceUntilIdle()
            coVerify(exactly = 0) { repository.start("W", "FDR-9") }
            vm.onFeederChosen("FDR-2")
            advanceUntilIdle()
            coVerify(exactly = 1) { repository.start("W", "FDR-2") }
            assertNull(vm.uiState.value.choice)
        }

    @Test
    fun `a finish that needs a choice finishes the chosen feeder`() =
        runTest(mainRule.dispatcher) {
            coEvery { repository.finish("W", "FDR-1") } returns
                FeederRepairOutcome.SelectFeeder(listOf("FDR-2"))
            coEvery { repository.finish("W", "FDR-2") } returns FeederRepairOutcome.Saved(open)
            val vm = create()
            vm.finish("FDR-1")
            advanceUntilIdle()
            vm.onFeederChosen("FDR-2")
            advanceUntilIdle()
            coVerify(exactly = 1) { repository.finish("W", "FDR-2") }
            coVerify(exactly = 0) { repository.start(any(), any()) }
        }

    @Test
    fun `dismissing the choice sends nothing`() =
        runTest(mainRule.dispatcher) {
            coEvery { repository.start("W", null) } returns FeederRepairOutcome.SelectFeeder(listOf("FDR-1"))
            val vm = create()
            vm.start()
            advanceUntilIdle()
            vm.dismissChoice()
            vm.onFeederChosen("FDR-1")
            advanceUntilIdle()
            coVerify(exactly = 0) { repository.start("W", "FDR-1") }
        }

    @Test
    fun `another tap while sending is ignored`() =
        runTest(mainRule.dispatcher) {
            val gate = CompletableDeferred<FeederRepairOutcome>()
            coEvery { repository.start("W", null) } coAnswers { gate.await() }
            val vm = create()
            vm.start()
            vm.start()
            vm.finish("FDR-1")
            advanceUntilIdle()
            assertTrue(vm.uiState.value.isSending)
            gate.complete(FeederRepairOutcome.Saved(open))
            advanceUntilIdle()
            coVerify(exactly = 1) { repository.start("W", null) }
            coVerify(exactly = 0) { repository.finish(any(), any()) }
        }

    @Test
    fun `a failure is explained and cleared by the next attempt`() =
        runTest(mainRule.dispatcher) {
            coEvery { repository.start("W", null) } returns
                FeederRepairOutcome.Failed(FeederRepairError.ALREADY_REPAIRING)
            val vm = create()
            vm.start()
            advanceUntilIdle()
            assertEquals("Mạch này đang được sửa trong một lệnh khác.", vm.uiState.value.error)
            coEvery { repository.start("W", null) } returns FeederRepairOutcome.Saved(open)
            vm.start()
            assertNull(vm.uiState.value.error)
        }

    @Test
    fun `another feeder is chosen from the ones not yet repaired`() =
        runTest(mainRule.dispatcher) {
            known = listOf(open)
            options = listOf("FDR-1", "FDR-2", "FDR-3")
            val vm = create()
            advanceUntilIdle()
            vm.startAnother()
            assertEquals(listOf("FDR-2", "FDR-3"), vm.uiState.value.choice!!.feederIds)
        }

    @Test
    fun `an order that is no longer repairable drops its open repair`() =
        runTest(mainRule.dispatcher) {
            known = listOf(open)
            coEvery { repository.forgetOpen("W") } answers { known = emptyList() }
            val vm = create()
            vm.onOrderNoLongerRepairable()
            advanceUntilIdle()
            assertTrue(vm.uiState.value.repairs.isEmpty())
        }

    private fun state(
        kind: String = "repair",
        status: String = "in_progress",
    ) = WorkOrderDetailUiState.Success(DetailViewModelFixture().detail(kind).copy(woStatus = status))

    private fun completion(status: String) = LocalWorkOrderCompletionEntity("W", "Báo cáo", null, null, "C", status)

    @Test
    fun `only a repair order in progress offers feeder repair`() {
        assertEquals(FeederRepairAvailability.AVAILABLE, state().feederRepairAvailability())
        listOf("inspection", "survey", "pole_gps_update").forEach {
            assertEquals(FeederRepairAvailability.HIDDEN, state(kind = it).feederRepairAvailability())
        }
        listOf("assigned", "done", "verified", "cancelled").forEach {
            assertEquals(FeederRepairAvailability.HIDDEN, state(status = it).feederRepairAvailability())
        }
    }

    @Test
    fun `feeder repair waits for the network, the order start and is closed by the report`() {
        val base = state()
        assertEquals(
            FeederRepairAvailability.NEEDS_CONNECTION,
            base.copy(isOnline = false).feederRepairAvailability(),
        )
        assertEquals(
            FeederRepairAvailability.START_NOT_SENT,
            base.copy(detail = base.detail.copy(startPendingSync = true)).feederRepairAvailability(),
        )
        listOf("pending", "failed", "conflict", "synced").forEach {
            assertEquals(
                it,
                FeederRepairAvailability.REPORT_SUBMITTED,
                base.copy(localCompletion = completion(it)).feederRepairAvailability(),
            )
        }
        assertEquals(
            FeederRepairAvailability.AVAILABLE,
            base.copy(localCompletion = completion("draft")).feederRepairAvailability(),
        )
    }

    @Test
    fun `the open repair is dropped once the report is submitted or the order ended`() {
        assertFalse(state().feederRepairClosed())
        assertFalse(state().copy(isOnline = false).feederRepairClosed())
        assertTrue(state().copy(localCompletion = completion("pending")).feederRepairClosed())
        listOf("done", "verified", "cancelled").forEach { assertTrue(state(status = it).feederRepairClosed()) }
        assertFalse(state(kind = "inspection", status = "done").feederRepairClosed())
    }

    @Test
    fun `a returned order can repair its feeder again`() {
        val returned = state().let { it.copy(detail = it.detail.copy(reviewNote = "Sửa lại")) }
        assertEquals(
            FeederRepairAvailability.AVAILABLE,
            returned.copy(localCompletion = completion("synced")).feederRepairAvailability(),
        )
    }
}
