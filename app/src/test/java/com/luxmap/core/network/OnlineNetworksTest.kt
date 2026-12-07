package com.luxmap.core.network

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineNetworksTest {
    @Test
    fun `starts offline until a network becomes available`() {
        val networks = OnlineNetworks<String>()

        assertFalse(networks.isOnline())
        assertTrue(networks.available("wifi"))
    }

    @Test
    fun `losing the only network goes offline even while it is still the active one`() {
        val networks = OnlineNetworks<String>()
        networks.available("wifi")

        assertFalse(networks.lost("wifi"))
    }

    @Test
    fun `stays online while another validated network remains`() {
        val networks = OnlineNetworks<String>()
        networks.available("wifi")
        networks.available("cellular")

        assertTrue(networks.lost("wifi"))
        assertFalse(networks.lost("cellular"))
    }

    @Test
    fun `losing a network that was never available changes nothing`() {
        val networks = OnlineNetworks<String>()
        networks.available("wifi")

        assertTrue(networks.lost("vpn"))
    }

    @Test
    fun `a network can come back after being lost`() {
        val networks = OnlineNetworks<String>()
        networks.available("wifi")
        networks.lost("wifi")

        assertTrue(networks.available("wifi"))
    }
}
