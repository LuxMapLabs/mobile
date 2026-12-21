package com.luxmap.feature.map.data

import com.luxmap.core.map.PoleLampState
import com.luxmap.core.theme.AssetCondition
import com.luxmap.feature.map.data.dto.PoleAssetPhotoDto
import com.luxmap.feature.map.data.dto.PoleDetailCurrentStatusDto
import com.luxmap.feature.map.data.dto.PoleDetailDto
import com.luxmap.feature.map.data.dto.PoleDetailFixtureDto
import com.luxmap.feature.map.data.dto.PoleDetailIotNodeDto
import com.luxmap.feature.map.data.dto.PoleDetailLocationDto
import com.luxmap.feature.map.data.dto.PoleDetailLuminanceBaselineDto
import com.luxmap.feature.map.data.dto.PoleDetailLuminancePointDto
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun minimalDto() =
    PoleDetailDto(
        poleId = "POLE-1",
        segmentId = null,
        segmentName = null,
        communeId = "COM-001",
        location = null,
        fixture = null,
        currentStatus = PoleDetailCurrentStatusDto(fixtureStatus = "unknown"),
        iotNode = null,
        note = null,
    )

class PoleDetailMappingTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `maps a pole with no location, no fixture and no iot node to all-null fields`() {
        val detail = minimalDto().toPoleDetail()

        assertNull(detail.lat)
        assertNull(detail.lng)
        assertNull(detail.fixtureType)
        assertNull(detail.fixtureId)
        assertNull(detail.manufacturer)
        assertNull(detail.powerSource)
        assertNull(detail.lampWatt)
        assertNull(detail.warrantyExpiry)
        assertTrue(!detail.hasIotNode)
        assertNull(detail.iotNodeStatus)
        assertEquals(AssetCondition.UNKNOWN, detail.fixtureStatus)
    }

    @Test
    fun `maps a fully populated pole`() {
        val dto =
            minimalDto().copy(
                location = PoleDetailLocationDto(lat = 10.97, lng = 106.49),
                fixture =
                    PoleDetailFixtureDto(
                        fixtureType = "led_road_lamp",
                        powerSource = "grid",
                        lampWatt = 100,
                        installDate = "2022-03-24",
                        warrantyExpiry = "2024-03-24",
                        fixtureId = "FIX-0005",
                        manufacturer = "Rạng Đông",
                    ),
                currentStatus =
                    PoleDetailCurrentStatusDto(
                        fixtureStatus = "normal",
                        sourceChannel = "repair",
                        workOrderId = "WO-0018",
                    ),
                iotNode =
                    PoleDetailIotNodeDto(
                        nodeId = "NODE-1",
                        nodeStatus = "online",
                        lastReportAt = "2026-08-20T06:00:00Z",
                    ),
                note = "Cột gần quán tạp hoá",
            )

        val detail = dto.toPoleDetail()

        assertEquals(10.97, detail.lat!!, 0.0)
        assertEquals(106.49, detail.lng!!, 0.0)
        assertEquals("led_road_lamp", detail.fixtureType)
        assertEquals(100, detail.lampWatt)
        assertEquals("FIX-0005", detail.fixtureId)
        assertEquals("repair", detail.sourceChannel)
        assertEquals("WO-0018", detail.statusWorkOrderId)
        assertEquals("Rạng Đông", detail.manufacturer)
        assertEquals(AssetCondition.NORMAL, detail.fixtureStatus)
        assertTrue(detail.hasIotNode)
        assertEquals("online", detail.iotNodeStatus)
        assertEquals("Cột gần quán tạp hoá", detail.note)
    }

    @Test
    fun `keeps a null baseline_ratio null on each luminance point instead of defaulting it`() {
        val dto =
            minimalDto().copy(
                luminanceHistory =
                    listOf(
                        PoleDetailLuminancePointDto(
                            observedAt = "2026-08-19T20:00:00Z",
                            baselineRatio = null,
                            classifiedAs = "unknown",
                        ),
                    ),
            )

        val detail = dto.toPoleDetail()

        assertNull(detail.luminanceHistory.single().baselineRatio)
    }

    @Test
    fun `maps the luminance_baseline dim_threshold_ratio`() {
        val dto =
            minimalDto().copy(
                luminanceBaseline = PoleDetailLuminanceBaselineDto(dimThresholdRatio = 0.7),
            )

        assertEquals(0.7, dto.toPoleDetail().dimThresholdRatio!!, 0.0)
    }

    @Test
    fun `maps a null or missing luminance_baseline to a null dim threshold`() {
        assertNull(minimalDto().copy(luminanceBaseline = null).toPoleDetail().dimThresholdRatio)
        assertNull(minimalDto().toPoleDetail().dimThresholdRatio)
    }

    @Test
    fun `maps a luminance_baseline without dim_threshold_ratio to a null dim threshold`() {
        val dto = minimalDto().copy(luminanceBaseline = PoleDetailLuminanceBaselineDto())

        assertNull(dto.toPoleDetail().dimThresholdRatio)
    }

    @Test
    fun `decodes dim_threshold_ratio from luminance_baseline`() {
        val dto =
            json.decodeFromString<PoleDetailDto>(
                """
                {"pole_id":"POLE-1","commune_id":"COM-001",
                 "current_status":{"fixture_status":"unknown"},
                 "luminance_baseline":{"dim_threshold_ratio":0.7}}
                """.trimIndent(),
            )

        assertEquals(0.7, dto.toPoleDetail().dimThresholdRatio!!, 0.0)
    }

    @Test
    fun `decodes null and missing luminance_baseline as null`() {
        val withNull =
            json.decodeFromString<PoleDetailDto>(
                """
                {"pole_id":"POLE-1","commune_id":"COM-001",
                 "current_status":{"fixture_status":"unknown"},
                 "luminance_baseline":null}
                """.trimIndent(),
            )
        val missing =
            json.decodeFromString<PoleDetailDto>(
                """
                {"pole_id":"POLE-1","commune_id":"COM-001",
                 "current_status":{"fixture_status":"unknown"}}
                """.trimIndent(),
            )

        assertNull(withNull.toPoleDetail().dimThresholdRatio)
        assertNull(missing.toPoleDetail().dimThresholdRatio)
    }

    @Test
    fun `circuit, lamp count, lifetime and asset photos are mapped`() {
        val dto =
            minimalDto().copy(
                powerState = "off",
                fixture =
                    PoleDetailFixtureDto(
                        fixtureType = "led_road_lamp",
                        powerSource = "grid",
                        lampWatt = 60,
                        installDate = "2024-03-18",
                        lampCount = 2,
                        ratedLifetimeHours = 50_000.0,
                        totalOnHours = 51_250.0,
                        remainingLifetimeHours = -1_250.0,
                    ),
                currentStatus = PoleDetailCurrentStatusDto(fixtureStatus = "normal"),
                assetPhotos =
                    listOf(
                        PoleAssetPhotoDto(
                            photoId = "APH-1",
                            createdAt = "2026-11-25T10:00:00Z",
                            thumbnailUrl = "/api/v1/assets/poles/POLE-1/photos/APH-1/thumbnail",
                        ),
                    ),
            )

        val detail = dto.toPoleDetail()

        assertEquals(PoleLampState.OFF, detail.lampState)
        assertEquals(2, detail.lampCount)
        assertEquals("Quá tuổi thọ 1.250 giờ", detail.lifetimeAlert)
        assertEquals("APH-1", detail.assetPhotos.single().photoId)
        assertTrue(
            detail.assetPhotos.single().thumbnailUrl.endsWith("/api/v1/assets/poles/POLE-1/photos/APH-1/thumbnail"),
        )
        assertEquals(detail.assetPhotos.single().thumbnailUrl, detail.assetPhotos.single().originalUrl)
    }

    @Test
    fun `asset photos keep the original url and the cover flag`() {
        val dto =
            minimalDto().copy(
                assetPhotos =
                    listOf(
                        PoleAssetPhotoDto(
                            photoId = "APH-1",
                            createdAt = "2026-11-25T10:00:00Z",
                            thumbnailUrl = "/api/v1/assets/poles/POLE-1/photos/APH-1/thumbnail",
                            originalUrl = "/api/v1/assets/poles/POLE-1/photos/APH-1/original",
                            isCover = true,
                        ),
                    ),
            )

        val photo = dto.toPoleDetail().assetPhotos.single()

        assertTrue(photo.originalUrl.endsWith("/api/v1/assets/poles/POLE-1/photos/APH-1/original"))
        assertTrue(photo.isCover)
    }

    @Test
    fun `the main photo is the chosen cover, else the newest`() {
        val old = PoleAssetPhoto("APH-1", "2026-12-01T00:00:00Z", "t1")
        val newer = PoleAssetPhoto("APH-2", "2026-12-02T00:00:00Z", "t2")
        val newest = PoleAssetPhoto("APH-3", "2026-12-03T00:00:00Z", "t3")

        assertEquals("APH-3", listOf(old, newer, newest).mainPhoto()?.photoId)
        assertEquals("APH-1", listOf(old.copy(isCover = true), newer, newest).mainPhoto()?.photoId)
        assertNull(emptyList<PoleAssetPhoto>().mainPhoto())
        assertEquals(listOf("APH-3", "APH-2", "APH-1"), listOf(old, newer, newest).newestFirst().map { it.photoId })
    }
}
