package com.luxmap.feature.workorder.ui.detail

import org.junit.Assert.assertEquals
import org.junit.Test

class CompletionRecoveryActionsTest {
    private fun actions(
        kind: String,
        photos: List<String> = emptyList(),
        missing: Boolean = false,
    ) = completionRecoveryActions(kind, photos, missing)

    @Test
    fun `a failed repair or inspection can be sent again or edited`() {
        val expected = listOf(CompletionRecovery.RESEND, CompletionRecovery.EDIT_REPORT)
        assertEquals(expected, actions("repair", listOf("synced")))
        assertEquals(expected, actions("inspection", listOf("retryable_error")))
        assertEquals(expected, actions("repair", listOf("failed")))
    }

    @Test
    fun `a rejected photo must be replaced first`() {
        val expected = listOf(CompletionRecovery.REPLACE_PHOTOS)
        assertEquals(expected, actions("repair", listOf("synced", "replaceable_error")))
    }

    @Test
    fun `a GPS report can be sent again unless the server lacks a photo`() {
        assertEquals(
            listOf(CompletionRecovery.RESEND, CompletionRecovery.REOPEN_GPS),
            actions("pole_gps_update", listOf("synced")),
        )
        val reopen = listOf(CompletionRecovery.REOPEN_GPS)
        assertEquals(reopen, actions("pole_gps_update", listOf("synced"), missing = true))
        assertEquals(listOf(CompletionRecovery.REOPEN_GPS), actions("pole_gps_update", listOf("replaceable_error")))
    }

    @Test
    fun `a survey can be sent again from the order screen`() {
        assertEquals(listOf(CompletionRecovery.RESEND), actions("survey"))
    }

    @Test
    fun `a conflicting photo is never sent again`() {
        assertEquals(listOf(CompletionRecovery.RECONCILE), actions("repair", listOf("conflict")))
    }

    @Test
    fun `a conflicting report requires reconciliation even when its photos are synced`() {
        for (kind in listOf("repair", "inspection", "pole_gps_update")) {
            assertEquals(
                listOf(CompletionRecovery.RECONCILE),
                completionRecoveryActions(kind, listOf("synced"), false, "conflict"),
            )
        }
    }
}
