package com.luxmap.feature.map.data

import com.luxmap.core.theme.FeederHealth

data class FeederInfo(
    val externalRef: String?,
    val health: FeederHealth?,
    val lamp: FeederPower,
)

data class AssetIndex(
    val poleRefs: Map<String, String>,
    val segmentRefs: Map<String, String>,
    val cabinetRefs: Map<String, String>,
    val feeders: Map<String, FeederInfo>,
)

data class AssetPage<T>(val items: List<T>, val total: Int)

private const val MAX_PAGES = 100

suspend fun <T> fetchAllPages(fetch: suspend (page: Int) -> AssetPage<T>): List<T> {
    val items = mutableListOf<T>()
    for (page in 1..MAX_PAGES) {
        val result = fetch(page)
        items += result.items
        if (result.items.isEmpty() || items.size >= result.total) break
    }
    return items
}

fun GisMapDataset.withAssets(index: AssetIndex): GisMapDataset =
    copy(
        poles = poles.map { it.copy(externalRef = index.poleRefs[it.poleId]) },
        segments = segments.map { it.copy(externalRef = index.segmentRefs[it.segmentId]) },
        cabinets =
            cabinets.map { cabinet ->
                cabinet.copy(
                    externalRef = index.cabinetRefs[cabinet.cabinetId],
                    feeders =
                        cabinet.feeders.map { feeder ->
                            val info = index.feeders[feeder.feederId] ?: return@map feeder
                            feeder.copy(externalRef = info.externalRef, health = info.health, power = info.lamp)
                        },
                )
            },
    )
