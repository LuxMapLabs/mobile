package com.luxmap.feature.map.data

import com.luxmap.core.network.AssetsApi
import com.luxmap.core.network.MapApi
import com.luxmap.core.network.UserApi
import com.luxmap.core.network.errorMessageOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

// map_bounds is null until a System Admin sets a frame for the caller's commune(s) on Web GIS
// (COMMUNE-BBOX, luxmap_backend AuthContracts.cs) — a real, distinct condition from "zero poles
// in a real area", surfaced as its own exception so the ViewModel can show a real explanation.
class MapBoundsUnavailableException : Exception(
    "Khu vực của bạn chưa được thiết lập khung bản đồ trên hệ thống — liên hệ Quản trị viên.",
)

class MapNetworkException(cause: IOException) : IOException("Không có kết nối mạng. Vui lòng kiểm tra lại.", cause)

// Calls the real GET /auth/me (for map_bounds) + GET /map/poles + GET /map/segments — one fixed
// bbox per map open, not a bbox per pan/zoom (FM-15 "Hướng B", see the design spec). Follows the
// same userApi.me() pattern RealHomeRepository/RealProfileRepository
// already use — no shared current-user cache exists in the app, so this is one more fresh call,
// matching the established convention rather than adding new caching infrastructure.
@Singleton
class RealMapRepository
    @Inject
    constructor(
        private val userApi: UserApi,
        private val mapApi: MapApi,
        private val assetsApi: AssetsApi,
    ) : MapRepository {
        override fun observeGisMapDataset(): Flow<GisMapDataset> =
            flow {
                try {
                    val mapBounds = userApi.me().mapBounds ?: throw MapBoundsUnavailableException()
                    val bbox = mapBounds.bbox
                    val bboxParam = "${bbox.minLng},${bbox.minLat},${bbox.maxLng},${bbox.maxLat}"

                    val poles = mapApi.poles(bbox = bboxParam).features.map { it.toPoleMarker() }
                    val segments = mapApi.segments(bbox = bboxParam).features.map { it.toRoadSegmentLine() }
                    val cabinets =
                        optionalLayer { mapApi.cabinets(bbox = bboxParam).features.map { it.toCabinetMarker() } }
                    val communes = optionalLayer { mapApi.communes().features.map { it.toCommuneOutline() } }
                    val center = mapBounds.center.lat to mapBounds.center.lng
                    val gisBbox = GisMapBbox(bbox.minLng, bbox.minLat, bbox.maxLng, bbox.maxLat)
                    val dataset =
                        GisMapDataset(
                            poles = poles,
                            segments = segments,
                            center = center,
                            bbox = gisBbox,
                            cabinets = cabinets,
                            communes = communes,
                        )
                    emit(dataset)
                    loadAssetIndex()?.let { emit(dataset.withAssets(it)) }
                } catch (e: MapBoundsUnavailableException) {
                    throw e
                } catch (e: CancellationException) {
                    throw e
                } catch (e: HttpException) {
                    throw Exception(e.errorMessageOrNull() ?: "Không tải được dữ liệu bản đồ", e)
                } catch (e: IOException) {
                    throw MapNetworkException(e)
                } catch (e: Exception) {
                    throw Exception("Không tải được dữ liệu bản đồ", e)
                }
            }

        override suspend fun cabinetTopology(cabinetId: String): CabinetTopology =
            try {
                mapApi.cabinetTopology(cabinetId).toCabinetTopology()
            } catch (e: HttpException) {
                throw when (e.code()) {
                    404 -> CabinetTopologyException.NotInScope(e)
                    409 -> CabinetTopologyException.PolesWithoutSegment(e)
                    else -> CabinetTopologyException.Failed(e)
                }
            } catch (e: IOException) {
                throw MapNetworkException(e)
            }

        private suspend fun loadAssetIndex(): AssetIndex? =
            coroutineScope {
                val poles =
                    async {
                        assetList {
                                page ->
                            assetsApi.poles(page, PAGE_SIZE).let { AssetPage(it.items, it.total) }
                        }
                    }
                val segments =
                    async {
                        assetList {
                                page ->
                            assetsApi.segments(page, PAGE_SIZE).let { AssetPage(it.items, it.total) }
                        }
                    }
                val cabinets =
                    async {
                        assetList {
                                page ->
                            assetsApi.cabinets(page, PAGE_SIZE).let { AssetPage(it.items, it.total) }
                        }
                    }
                val feeders =
                    async {
                        assetList {
                                page ->
                            assetsApi.feeders(page, PAGE_SIZE).let { AssetPage(it.items, it.total) }
                        }
                    }
                val loaded = listOf(poles.await(), segments.await(), cabinets.await(), feeders.await())
                if (loaded.all { it == null }) {
                    null
                } else {
                    AssetIndex(
                        poleRefs =
                            poles.await().orEmpty().mapNotNull {
                                    p ->
                                p.externalRef?.let { p.poleId to it }
                            }.toMap(),
                        segmentRefs =
                            segments.await().orEmpty().mapNotNull {
                                    s ->
                                s.externalRef?.let { s.segmentId to it }
                            }.toMap(),
                        cabinetRefs =
                            cabinets.await().orEmpty().mapNotNull {
                                    c ->
                                c.externalRef?.let { c.cabinetId to it }
                            }.toMap(),
                        feeders =
                            feeders.await().orEmpty().associate { feeder ->
                                val health = feeder.healthState.toFeederHealth()
                                val lamp = feeder.lampState.toFeederPower()
                                feeder.feederId to FeederInfo(feeder.externalRef, health, lamp)
                            },
                    )
                }
            }

        private suspend fun <T> assetList(fetch: suspend (Int) -> AssetPage<T>): List<T>? =
            try {
                fetchAllPages(fetch)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }

        private suspend fun <T> optionalLayer(load: suspend () -> List<T>): List<T> =
            try {
                load()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
    }

private const val PAGE_SIZE = 200
