package com.luxmap.feature.map.ui

import com.luxmap.core.map.PoleLampState
import org.junit.Assert.assertEquals
import org.junit.Test

class MapLabelsTest {
    @Test
    fun `lamp labels match the web`() {
        assertEquals(
            listOf("Đang bật", "Đang tắt", "Đang bật", "Đèn mờ", "Hỏng", "Chưa quét"),
            PoleLampState.entries.map { it.label() },
        )
    }

    @Test
    fun `filter labels match the web pills`() {
        assertEquals(
            listOf("Bình thường", "Đèn mờ", "Hỏng", "Chưa quét"),
            MAP_STATUS_ORDER.map { it.filterLabel() },
        )
    }

    @Test
    fun `the legend lists the five web states in order`() {
        assertEquals(
            listOf(
                PoleLampState.NORMAL,
                PoleLampState.OFF,
                PoleLampState.DIM,
                PoleLampState.OUT,
                PoleLampState.UNKNOWN,
            ),
            MAP_LAMP_LEGEND,
        )
    }
}
