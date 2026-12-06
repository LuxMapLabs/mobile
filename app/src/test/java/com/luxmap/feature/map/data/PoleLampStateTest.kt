package com.luxmap.feature.map.data

import com.luxmap.core.map.PoleLampState
import com.luxmap.core.theme.AssetCondition
import com.luxmap.core.theme.FeederHealth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PoleLampStateTest {
    @Test
    fun `a normal pole follows its circuit`() {
        assertEquals(PoleLampState.ON, poleLampState(AssetCondition.NORMAL, FeederPower.ON))
        assertEquals(PoleLampState.OFF, poleLampState(AssetCondition.NORMAL, FeederPower.OFF))
        assertEquals(PoleLampState.NORMAL, poleLampState(AssetCondition.NORMAL, FeederPower.UNKNOWN))
    }

    @Test
    fun `dim, out and unknown ignore the circuit`() {
        FeederPower.entries.forEach { power ->
            assertEquals(PoleLampState.DIM, poleLampState(AssetCondition.DIM, power))
            assertEquals(PoleLampState.OUT, poleLampState(AssetCondition.OUT, power))
            assertEquals(PoleLampState.UNKNOWN, poleLampState(AssetCondition.UNKNOWN, power))
        }
    }

    @Test
    fun `wire values parse to power and health`() {
        assertEquals(FeederPower.ON, "on".toFeederPower())
        assertEquals(FeederPower.OFF, "off".toFeederPower())
        assertEquals(FeederPower.UNKNOWN, null.toFeederPower())
        assertEquals(FeederPower.UNKNOWN, "flicker".toFeederPower())
        assertEquals(FeederHealth.OFFLINE, "offline".toFeederHealth())
        assertEquals(FeederHealth.REPAIRING, "repairing".toFeederHealth())
        assertEquals(FeederHealth.UNKNOWN, "unknown".toFeederHealth())
        assertNull(null.toFeederHealth())
        assertNull("other".toFeederHealth())
    }
}
