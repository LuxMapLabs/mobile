package com.luxmap.core.network

internal class OnlineNetworks<T : Any> {
    private val networks = mutableSetOf<T>()

    @Synchronized
    fun isOnline(): Boolean = networks.isNotEmpty()

    @Synchronized
    fun available(network: T): Boolean {
        networks += network
        return networks.isNotEmpty()
    }

    @Synchronized
    fun lost(network: T): Boolean {
        networks -= network
        return networks.isNotEmpty()
    }
}
