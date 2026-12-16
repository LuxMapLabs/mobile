package com.luxmap.core.ui.components

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class KeyValueColumnsTest {
    @Test
    fun `columns step down with the font scale`() {
        assertEquals(3, keyValueColumns(1.0f, 328.dp))
        assertEquals(2, keyValueColumns(1.3f, 328.dp))
        assertEquals(1, keyValueColumns(1.8f, 328.dp))
        assertEquals(1, keyValueColumns(2.0f, 328.dp))
    }

    @Test
    fun `a cell narrower than 96dp drops a column`() {
        assertEquals(2, keyValueColumns(1.0f, 300.dp))
        assertEquals(1, keyValueColumns(1.0f, 190.dp))
        assertEquals(3, keyValueColumns(1.0f, 312.dp))
    }
}
