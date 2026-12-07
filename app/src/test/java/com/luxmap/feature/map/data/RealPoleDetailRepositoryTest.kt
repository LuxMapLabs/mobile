package com.luxmap.feature.map.data

import app.cash.turbine.test
import com.luxmap.core.network.AssetsApi
import com.luxmap.core.network.MapApi
import com.luxmap.feature.map.data.dto.AssetPoleDetailDto
import com.luxmap.feature.map.data.dto.AssetPoleSummaryDto
import com.luxmap.feature.map.data.dto.PoleDetailCurrentStatusDto
import com.luxmap.feature.map.data.dto.PoleDetailDto
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

private const val POLE_ID = "POLE-1"

private fun httpException(code: Int): HttpException =
    HttpException(Response.error<Any>(code, "".toResponseBody("application/json".toMediaType())))

private fun detailDto() =
    PoleDetailDto(
        poleId = POLE_ID,
        segmentId = null,
        segmentName = null,
        communeId = "COM-001",
        location = null,
        fixture = null,
        currentStatus = PoleDetailCurrentStatusDto(fixtureStatus = "unknown"),
        iotNode = null,
        note = null,
    )

class RealPoleDetailRepositoryTest {
    @Test
    fun `emits the mapped detail when the backend returns 200`() =
        runTest {
            val mapApi = mockk<MapApi>()
            coEvery { mapApi.poleDetail(POLE_ID) } returns detailDto()
            val repository = RealPoleDetailRepository(mapApi, mockk())

            repository.observePoleDetail(POLE_ID).test {
                val detail = awaitItem()
                assertEquals(POLE_ID, detail?.poleId)
                awaitComplete()
            }
        }

    @Test
    fun `emits null on a 404, not an Error`() =
        runTest {
            val mapApi = mockk<MapApi>()
            coEvery { mapApi.poleDetail(POLE_ID) } throws httpException(404)
            val repository = RealPoleDetailRepository(mapApi, mockk())

            repository.observePoleDetail(POLE_ID).test {
                assertNull(awaitItem())
                awaitComplete()
            }
        }

    @Test
    fun `a non-404 HTTP error propagates instead of being treated as not-found`() =
        runTest {
            val mapApi = mockk<MapApi>()
            coEvery { mapApi.poleDetail(POLE_ID) } throws httpException(500)
            val repository = RealPoleDetailRepository(mapApi, mockk())

            repository.observePoleDetail(POLE_ID).test {
                val error = awaitError()
                assertTrue(error is HttpException)
            }
        }

    @Test
    fun `the field code and sensitive flag come from the asset inventory`() =
        runTest {
            val mapApi = mockk<MapApi>()
            coEvery { mapApi.poleDetail(POLE_ID) } returns detailDto()
            val assetsApi = mockk<AssetsApi>()
            coEvery { assetsApi.pole(POLE_ID) } returns
                AssetPoleDetailDto(AssetPoleSummaryDto(externalRef = "TB-047", nearSensitivePoi = true))

            RealPoleDetailRepository(mapApi, assetsApi).observePoleDetail(POLE_ID).test {
                assertEquals(POLE_ID, awaitItem()?.displayCode)
                val detail = awaitItem()
                assertEquals("TB-047", detail?.displayCode)
                assertEquals(true, detail?.nearSensitivePoi)
                awaitComplete()
            }
        }

    @Test
    fun `a failing inventory call still shows the map detail`() =
        runTest {
            val mapApi = mockk<MapApi>()
            coEvery { mapApi.poleDetail(POLE_ID) } returns detailDto()

            RealPoleDetailRepository(mapApi, mockk()).observePoleDetail(POLE_ID).test {
                assertEquals(POLE_ID, awaitItem()?.displayCode)
                awaitComplete()
            }
        }
}
