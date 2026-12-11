package com.luxmap.feature.workorder.repairfixture.data

import com.luxmap.core.security.TokenStore
import com.luxmap.feature.workorder.data.WorkOrderFixtureChange
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class RealRepairFixtureRepositoryTest {
    private val dao = mockk<RepairFixtureDao>(relaxed = true)
    private val tokens = mockk<TokenStore> { coEvery { cachedUserId() } returns "U" }
    private val repository = RealRepairFixtureRepository(dao, tokens)

    @Test
    fun `saving a declaration stores it for the signed-in user and clears the server error`() =
        runTest {
            val row = slot<LocalRepairFixtureChangeEntity>()
            coEvery { dao.upsert(capture(row)) } returns Unit
            repository.save(
                "WO-1",
                FixtureDeclaration(
                    "P-1",
                    FixtureChangeAction.REPLACED,
                    replacedOn = LocalDate.of(2026, 12, 11),
                    serverErrorCode = "LAMP_CODE_TAKEN",
                ),
            )
            assertEquals("U", row.captured.ownerUserId)
            assertEquals("replaced", row.captured.action)
            assertEquals("2026-12-11", row.captured.replacedOn)
            assertNull(row.captured.serverErrorCode)
        }

    @Test
    fun `seeds declarations from the server report when the device has none`() =
        runTest {
            coEvery { dao.all("U", "WO-1") } returns emptyList()
            repository.seedFromServer("WO-1", listOf(report("P-1", "Thiếu xe nâng")))
            coVerify {
                dao.upsert(match { it.poleId == "P-1" && it.action == "not_fixed" && it.note == "Thiếu xe nâng" })
            }
        }

    @Test
    fun `does not overwrite declarations already on the device`() =
        runTest {
            coEvery { dao.all("U", "WO-1") } returns listOf(entity("P-1"))
            repository.seedFromServer("WO-1", listOf(report("P-1", "x")))
            coVerify(exactly = 0) { dao.upsert(any()) }
        }

    @Test
    fun `server errors are written on the named poles`() =
        runTest {
            repository.markServerErrors("WO-1", "LAMP_CODE_TAKEN", listOf("P-1", "P-2"))
            coVerify { dao.markError("WO-1", listOf("P-1", "P-2"), "LAMP_CODE_TAKEN") }
        }

    @Test
    fun `stored rows come back as declarations with their server error`() =
        runTest {
            coEvery { dao.all("U", "WO-1") } returns listOf(entity("P-1").copy(serverErrorCode = "LAMP_CODE_TAKEN"))
            val declaration = repository.declarations("WO-1").single()
            assertEquals(FixtureChangeAction.REPAIRED_IN_PLACE, declaration.action)
            assertEquals("LAMP_CODE_TAKEN", declaration.serverErrorCode)
        }

    @Test
    fun `nothing is read without a signed-in user`() =
        runTest {
            coEvery { tokens.cachedUserId() } returns null
            assertEquals(emptyList<FixtureDeclaration>(), repository.declarations("WO-1"))
        }

    private fun report(
        poleId: String,
        note: String,
    ) = WorkOrderFixtureChange(
        poleId = poleId,
        action = "not_fixed",
        replacedOn = null,
        manufacturer = null,
        lampModel = null,
        lampCode = null,
        lampWatt = null,
        lampCount = null,
        warrantyMonths = null,
        labelPhotoMissingReason = null,
        note = note,
        newFixtureId = null,
        fixtureMissing = false,
    )

    private fun entity(poleId: String) =
        LocalRepairFixtureChangeEntity(
            ownerUserId = "U",
            workOrderId = "WO-1",
            poleId = poleId,
            action = "repaired_in_place",
            replacedOn = null,
            manufacturer = "",
            lampModel = "",
            lampCode = "",
            lampWatt = null,
            lampCount = null,
            warrantyMonths = null,
            labelPhotoMissingReason = "",
            note = "",
            serverErrorCode = null,
        )
}
