package com.luxmap.feature.workorder.ui.detail

import com.luxmap.feature.workorder.data.WorkOrderFixtureChange
import com.luxmap.feature.workorder.repairfixture.data.FixtureChangeAction
import com.luxmap.feature.workorder.repairfixture.data.FixtureDeclaration
import io.mockk.coVerify
import io.mockk.every
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RepairFixtureViewModelTest {
    @get:Rule
    val main = DetailMainDispatcherRule()

    private val report =
        WorkOrderFixtureChange(
            poleId = "P-1",
            action = "not_fixed",
            replacedOn = null,
            manufacturer = null,
            lampModel = null,
            lampCode = null,
            lampWatt = null,
            lampCount = null,
            warrantyMonths = null,
            labelPhotoMissingReason = null,
            note = "Thiếu xe nâng",
            newFixtureId = null,
            fixtureMissing = false,
        )

    @Test
    fun `seeds declarations from the server report when the device has none`() =
        runTest {
            val fixture = DetailViewModelFixture()
            fixture.create(fixture.detail("repair").copy(fixtureChanges = listOf(report)))
            advanceUntilIdle()
            coVerify { fixture.repairFixtures.seedFromServer("W", listOf(report)) }
        }

    @Test
    fun `saving a declaration goes through the repository`() =
        runTest {
            val fixture = DetailViewModelFixture()
            val vm = fixture.create(fixture.detail("repair"))
            advanceUntilIdle()
            val declaration = FixtureDeclaration("P-1", FixtureChangeAction.REPAIRED_IN_PLACE)
            vm.saveFixtureDeclaration(declaration)
            advanceUntilIdle()
            coVerify { fixture.repairFixtures.save("W", declaration) }
        }

    @Test
    fun `stored declarations reach the screen state`() =
        runTest {
            val fixture = DetailViewModelFixture()
            val declaration = FixtureDeclaration("P-1", FixtureChangeAction.NOT_FIXED, note = "x")
            every { fixture.repairFixtures.observe("W") } returns flowOf(listOf(declaration))
            val vm = fixture.create(fixture.detail("repair"))
            advanceUntilIdle()
            assertEquals(listOf(declaration), vm.success.fixtureDeclarations)
        }

    @Test
    fun `a report still waiting to be sent keeps the drafts on the device`() =
        runTest {
            val fixture = DetailViewModelFixture()
            fixture.completion.value =
                com.luxmap.feature.workorder.data.entity.LocalWorkOrderCompletionEntity(
                    "W",
                    "Đã thay bộ đèn",
                    null,
                    null,
                    "C-1",
                    "failed",
                )
            fixture.create(fixture.detail("repair").copy(fixtureChanges = listOf(report)))
            advanceUntilIdle()
            coVerify(exactly = 0) { fixture.repairFixtures.seedFromServer(any(), any()) }
        }
}
