package com.luxmap.feature.map.data

import app.cash.turbine.test
import com.luxmap.core.network.AssetsApi
import com.luxmap.core.network.MapApi
import com.luxmap.core.network.UserApi
import com.luxmap.core.theme.FeederHealth
import com.luxmap.feature.auth.data.CommuneBboxDto
import com.luxmap.feature.auth.data.CurrentUserResponseDto
import com.luxmap.feature.auth.data.MapBoundsDto
import com.luxmap.feature.auth.data.MapCenterDto
import com.luxmap.feature.map.data.dto.AssetCabinetPageDto
import com.luxmap.feature.map.data.dto.AssetFeederItemDto
import com.luxmap.feature.map.data.dto.AssetFeederPageDto
import com.luxmap.feature.map.data.dto.AssetPoleItemDto
import com.luxmap.feature.map.data.dto.AssetPolePageDto
import com.luxmap.feature.map.data.dto.AssetSegmentPageDto
import com.luxmap.feature.map.data.dto.CabinetFeatureCollectionDto
import com.luxmap.feature.map.data.dto.CabinetFeatureDto
import com.luxmap.feature.map.data.dto.CabinetFeederDto
import com.luxmap.feature.map.data.dto.CabinetPropertiesDto
import com.luxmap.feature.map.data.dto.CabinetTopologyDto
import com.luxmap.feature.map.data.dto.CommuneFeatureCollectionDto
import com.luxmap.feature.map.data.dto.CommuneFeatureDto
import com.luxmap.feature.map.data.dto.CommunePropertiesDto
import com.luxmap.feature.map.data.dto.MultiPolygonGeometryDto
import com.luxmap.feature.map.data.dto.PoleFeatureCollectionDto
import com.luxmap.feature.map.data.dto.PoleFeatureDto
import com.luxmap.feature.map.data.dto.PoleGeometryDto
import com.luxmap.feature.map.data.dto.PolePropertiesDto
import com.luxmap.feature.map.data.dto.RoadSegmentFeatureCollectionDto
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

private const val USER_ID = "USER-1"
private val BBOX =
    MapBoundsDto(
        bbox = CommuneBboxDto(minLng = 105.8, minLat = 10.5, maxLng = 105.9, maxLat = 10.6),
        center = MapCenterDto(lat = 10.55, lng = 105.85),
    )

class RealMapRepositoryTest {
    private fun repository(
        mapBounds: MapBoundsDto? = BBOX,
        polesResponse: PoleFeatureCollectionDto =
            PoleFeatureCollectionDto(type = "FeatureCollection", features = emptyList()),
        segmentsResponse: RoadSegmentFeatureCollectionDto =
            RoadSegmentFeatureCollectionDto(type = "FeatureCollection", features = emptyList()),
        assetsApi: AssetsApi = mockk(),
    ): Triple<RealMapRepository, UserApi, MapApi> {
        val userApi = mockk<UserApi>()
        coEvery { userApi.me() } returns
            CurrentUserResponseDto(
                userId = USER_ID,
                username = "fe1",
                email = "fe1@luxmap.vn",
                fullName = "Field Engineer 1",
                role = "field_engineer",
                communeIds = listOf("COM-001"),
                communes = emptyList(),
                mapBounds = mapBounds,
            )
        val mapApi = mockk<MapApi>()
        coEvery { mapApi.poles(bbox = "105.8,10.5,105.9,10.6") } returns polesResponse
        coEvery { mapApi.segments(bbox = "105.8,10.5,105.9,10.6") } returns segmentsResponse
        coEvery {
            mapApi.cabinets(bbox = "105.8,10.5,105.9,10.6")
        } returns CabinetFeatureCollectionDto("FeatureCollection", emptyList())
        coEvery { mapApi.communes() } returns CommuneFeatureCollectionDto(emptyList())
        return Triple(RealMapRepository(userApi, mapApi, assetsApi), userApi, mapApi)
    }

    @Test
    fun `when map_bounds is set, calls poles and segments with that exact bbox string`() =
        runTest {
            val pole =
                PoleFeatureDto(
                    type = "Feature",
                    geometry = PoleGeometryDto(type = "Point", coordinates = listOf(105.85, 10.55)),
                    properties =
                        PolePropertiesDto(
                            poleId = "POLE-1",
                            segmentId = "SEG-1",
                            fixtureStatus = "normal",
                            warrantyStatus = "unknown",
                            communeId = "COM-001",
                            openFaultCount = 0,
                            hasIotNode = false,
                            nearSensitivePoi = false,
                        ),
                )
            val (repository, _, _) =
                repository(
                    polesResponse = PoleFeatureCollectionDto(type = "FeatureCollection", features = listOf(pole)),
                )

            repository.observeGisMapDataset().test {
                val dataset = awaitItem()
                assertEquals(1, dataset.poles.size)
                assertEquals("POLE-1", dataset.poles[0].poleId)
                assertEquals(10.55 to 105.85, dataset.center)
                assertEquals(GisMapBbox(minLng = 105.8, minLat = 10.5, maxLng = 105.9, maxLat = 10.6), dataset.bbox)
                awaitComplete()
            }
        }

    @Test
    fun `when map_bounds is null, emits an error instead of calling poles or segments`() =
        runTest {
            val (repository, _, mapApi) = repository(mapBounds = null)

            repository.observeGisMapDataset().test {
                val error = awaitError()
                assertTrue(error is MapBoundsUnavailableException)
            }

            io.mockk.coVerify(exactly = 0) { mapApi.poles(any()) }
        }

    @Test
    fun `a 413 from the poles endpoint surfaces the server's real message`() =
        runTest {
            val userApi = mockk<UserApi>()
            coEvery { userApi.me() } returns
                CurrentUserResponseDto(
                    userId = USER_ID, username = "fe1", email = "fe1@luxmap.vn",
                    fullName = "Field Engineer 1", role = "field_engineer",
                    communeIds = listOf("COM-001"), communes = emptyList(), mapBounds = BBOX,
                )
            val mapApi = mockk<MapApi>()
            val errorBody =
                """
                {"error":{"code":"BBOX_TOO_LARGE",
                "message":"That area holds 2500 poles, more than the 2000 this endpoint serves. Zoom in.",
                "details":{}}}
                """.trimIndent()
            coEvery { mapApi.poles(bbox = "105.8,10.5,105.9,10.6") } throws
                HttpException(Response.error<Any>(413, errorBody.toResponseBody("application/json".toMediaType())))

            val repository = RealMapRepository(userApi, mapApi, mockk())

            repository.observeGisMapDataset().test {
                val error = awaitError()
                assertEquals(
                    "That area holds 2500 poles, more than the 2000 this endpoint serves. Zoom in.",
                    error.message,
                )
            }
        }

    @Test
    fun `an offline IOException surfaces a friendly network message, not the raw exception text`() =
        runTest {
            val (repository, _, mapApi) = repository()
            coEvery { mapApi.poles(bbox = "105.8,10.5,105.9,10.6") } throws
                java.io.IOException("Unable to resolve host \"luxmap.com.vn\": No address associated with hostname")

            repository.observeGisMapDataset().test {
                val error = awaitError()
                assertEquals("Không có kết nối mạng. Vui lòng kiểm tra lại.", error.message)
                assertTrue(error is java.io.IOException)
            }
        }

    private fun cabinetDto() =
        CabinetFeatureDto(
            type = "Feature",
            geometry = PoleGeometryDto(type = "Point", coordinates = listOf(105.85, 10.55)),
            properties = CabinetPropertiesDto(cabinetId = "CAB-1", cabinetName = "Tủ chợ", communeId = "COM-001"),
        )

    private fun httpError(code: Int) =
        HttpException(
            Response.error<Any>(code, "{}".toResponseBody("application/json".toMediaType())),
        )

    @Test
    fun `cabinets and communes are loaded with the same bbox`() =
        runTest {
            val (repository, _, mapApi) = repository()
            coEvery { mapApi.cabinets(bbox = "105.8,10.5,105.9,10.6") } returns
                CabinetFeatureCollectionDto("FeatureCollection", listOf(cabinetDto()))
            coEvery { mapApi.communes() } returns
                CommuneFeatureCollectionDto(
                    listOf(
                        CommuneFeatureDto(
                            MultiPolygonGeometryDto(
                                listOf(listOf(listOf(listOf(105.8, 10.5), listOf(105.9, 10.5), listOf(105.8, 10.5)))),
                            ),
                            CommunePropertiesDto("COM-001", "Phước Hiệp"),
                        ),
                    ),
                )
            repository.observeGisMapDataset().test {
                val dataset = awaitItem()
                assertEquals(listOf("CAB-1"), dataset.cabinets.map { it.cabinetId })
                assertEquals(listOf("COM-001"), dataset.communes.map { it.communeId })
                awaitComplete()
            }
        }

    @Test
    fun `a failing cabinets or communes call still shows the map`() =
        runTest {
            val (repository, _, mapApi) = repository()
            coEvery { mapApi.cabinets(any()) } throws httpError(500)
            coEvery { mapApi.communes() } throws httpError(403)
            repository.observeGisMapDataset().test {
                val dataset = awaitItem()
                assertTrue(dataset.cabinets.isEmpty())
                assertTrue(dataset.communes.isEmpty())
                awaitComplete()
            }
        }

    @Test
    fun `topology errors are classified`() =
        runTest {
            val (repository, _, mapApi) = repository()
            coEvery { mapApi.cabinetTopology("A") } throws httpError(404)
            coEvery { mapApi.cabinetTopology("B") } throws httpError(409)
            coEvery { mapApi.cabinetTopology("C") } throws java.io.IOException("offline")
            coEvery { mapApi.cabinetTopology("D") } throws httpError(500)
            assertTrue(
                runCatching {
                    repository.cabinetTopology(
                        "A",
                    )
                }.exceptionOrNull() is CabinetTopologyException.NotInScope,
            )
            assertTrue(
                runCatching {
                    repository.cabinetTopology(
                        "B",
                    )
                }.exceptionOrNull() is CabinetTopologyException.PolesWithoutSegment,
            )
            assertTrue(runCatching { repository.cabinetTopology("C") }.exceptionOrNull() is MapNetworkException)
            assertTrue(
                runCatching { repository.cabinetTopology("D") }.exceptionOrNull() is CabinetTopologyException.Failed,
            )
        }

    @Test
    fun `topology is mapped`() =
        runTest {
            val (repository, _, mapApi) = repository()
            coEvery { mapApi.cabinetTopology("CAB-1") } returns CabinetTopologyDto(unlocatedPoleCount = 3)
            assertEquals(3, repository.cabinetTopology("CAB-1").unlocatedPoleCount)
        }

    @Test
    fun `emits the map first, then the same map with field codes and feeder health`() =
        runTest {
            val assetsApi = mockk<AssetsApi>()
            coEvery { assetsApi.poles(1, 200) } returns
                AssetPolePageDto(total = 1, items = listOf(AssetPoleItemDto("POLE-1", "POLE-0002")))
            coEvery { assetsApi.segments(1, 200) } returns AssetSegmentPageDto(total = 0, items = emptyList())
            coEvery { assetsApi.cabinets(1, 200) } returns AssetCabinetPageDto(total = 0, items = emptyList())
            coEvery { assetsApi.feeders(1, 200) } returns AssetFeederPageDto(total = 0, items = emptyList())
            val pole =
                PoleFeatureDto(
                    type = "Feature",
                    geometry = PoleGeometryDto(type = "Point", coordinates = listOf(105.85, 10.55)),
                    properties =
                        PolePropertiesDto(
                            poleId = "POLE-1",
                            segmentId = null,
                            fixtureStatus = "normal",
                            warrantyStatus = "unknown",
                            communeId = "COM-001",
                            openFaultCount = 0,
                            hasIotNode = false,
                            nearSensitivePoi = false,
                        ),
                )
            val (repository, _, _) =
                repository(
                    polesResponse = PoleFeatureCollectionDto("FeatureCollection", listOf(pole)),
                    assetsApi = assetsApi,
                )

            repository.observeGisMapDataset().test {
                assertEquals("POLE-1", awaitItem().poles.single().displayCode)
                assertEquals("POLE-0002", awaitItem().poles.single().displayCode)
                awaitComplete()
            }
        }

    @Test
    fun `a failing assets call keeps the first map and completes`() =
        runTest {
            val (repository, _, _) = repository()

            repository.observeGisMapDataset().test {
                awaitItem()
                awaitComplete()
            }
        }

    @Test
    fun `one failing asset list does not cost the others`() =
        runTest {
            val assetsApi = mockk<AssetsApi>()
            coEvery { assetsApi.poles(any(), any()) } throws java.io.IOException("timeout")
            coEvery { assetsApi.segments(1, 200) } returns AssetSegmentPageDto(total = 0, items = emptyList())
            coEvery { assetsApi.cabinets(1, 200) } returns AssetCabinetPageDto(total = 0, items = emptyList())
            coEvery { assetsApi.feeders(1, 200) } returns
                AssetFeederPageDto(
                    total = 1,
                    items = listOf(AssetFeederItemDto("FDR-1", "L1", healthState = "warning", lampState = "on")),
                )
            val cabinet =
                CabinetFeatureDto(
                    type = "Feature",
                    geometry = PoleGeometryDto(type = "Point", coordinates = listOf(105.85, 10.55)),
                    properties =
                        CabinetPropertiesDto(
                            cabinetId = "CAB-1",
                            cabinetName = "Tủ chợ",
                            communeId = "COM-001",
                            feeders = listOf(CabinetFeederDto(feederId = "FDR-1", powerState = "off")),
                        ),
                )
            val (repository, _, mapApi) = repository(assetsApi = assetsApi)
            coEvery { mapApi.cabinets(bbox = "105.8,10.5,105.9,10.6") } returns
                CabinetFeatureCollectionDto("FeatureCollection", listOf(cabinet))

            repository.observeGisMapDataset().test {
                awaitItem()
                val feeder = awaitItem().cabinets.single().feeders.single()
                assertEquals(FeederHealth.WARNING, feeder.health)
                assertEquals(FeederPower.ON, feeder.power)
                awaitComplete()
            }
        }
}
