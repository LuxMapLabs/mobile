package com.luxmap.core.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class MediaOriginTest {
    @Test
    fun `an ISO 6709 location is read with both signs`() {
        assertEquals(10.97 to 106.49, parseIso6709("+10.9700+106.4900/"))
        assertEquals(-33.5 to -70.6, parseIso6709("-33.5000-070.6000/"))
        assertEquals(10.97 to 106.49, parseIso6709(" +10.97+106.49+012.3/ "))
    }

    @Test
    fun `a missing, malformed or impossible location is ignored`() {
        assertNull(parseIso6709(null))
        assertNull(parseIso6709(""))
        assertNull(parseIso6709("somewhere"))
        assertNull(parseIso6709("+95.0000+106.4900/"))
        assertNull(parseIso6709("+10.0000+190.0000/"))
    }

    @Test
    fun `a location at 0,0 is treated as unknown`() {
        assertNull(validLocationOrNull(0.0, 0.0))
        assertNull(parseIso6709("+0.0000+0.0000/"))
        assertEquals(0.0 to 106.0, validLocationOrNull(0.0, 106.0))
    }

    @Test
    fun `a video creation date is read as UTC`() {
        assertEquals(Instant.parse("2026-12-01T10:30:00Z"), parseVideoDate("20261201T103000.000Z"))
        assertEquals(Instant.parse("2026-12-01T10:30:00Z"), parseVideoDate("20261201T103000Z"))
    }

    @Test
    fun `a missing or malformed video date is ignored`() {
        assertNull(parseVideoDate(null))
        assertNull(parseVideoDate(""))
        assertNull(parseVideoDate("yesterday"))
    }

    @Test
    fun `a clip that never recorded its creation date has no date, not 1 January 1904`() {
        assertNull(parseVideoDate("19040101T000000.000Z"))
        assertNull(parseVideoDate("19040101T000000Z"))
    }

    @Test
    fun `an origin has a location only when both parts are present`() {
        assertEquals(true, MediaOrigin(10.0, 106.0, null).hasLocation)
        assertEquals(false, MediaOrigin(10.0, null, null).hasLocation)
        assertEquals(false, MediaOrigin(null, null, Instant.EPOCH).hasLocation)
    }

    private val now = Instant.parse("2026-12-02T10:00:00Z")

    @Test
    fun `a recent recording time is usable for a video`() {
        assertEquals(true, now.minusSeconds(60).isUsableVideoCaptureTime(now))
        assertEquals(true, now.minus(java.time.Duration.ofDays(5)).isUsableVideoCaptureTime(now))
        assertEquals(true, now.isUsableVideoCaptureTime(now))
    }

    @Test
    fun `a recording time older than six days or in the future is not usable`() {
        assertEquals(false, now.minus(java.time.Duration.ofDays(6)).minusSeconds(1).isUsableVideoCaptureTime(now))
        assertEquals(false, now.minus(java.time.Duration.ofDays(30)).isUsableVideoCaptureTime(now))
        assertEquals(false, now.plusSeconds(1).isUsableVideoCaptureTime(now))
        assertEquals(false, now.plus(java.time.Duration.ofHours(7)).isUsableVideoCaptureTime(now))
    }
}
