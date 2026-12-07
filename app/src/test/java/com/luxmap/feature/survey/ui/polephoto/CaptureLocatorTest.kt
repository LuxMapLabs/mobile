package com.luxmap.feature.survey.ui.polephoto

import com.luxmap.core.location.LocationFix
import com.luxmap.core.location.LocationTracker
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.maplibre.android.geometry.LatLng

class CaptureLocatorTest {
    private val here = LatLng(10.85, 106.84)

    @Test
    fun `a fix found while the engineer is still capturing is reused on save`() =
        runTest {
            val tracker = mockk<LocationTracker>()
            coEvery { tracker.locate(any()) } returns LocationFix.Found(here)
            val locator = CaptureLocator(tracker, backgroundScope) { 0L }

            locator.prefetch()
            runCurrent()

            assertEquals(LocationFix.Found(here), locator.await())
            coVerify(exactly = 1) { tracker.locate(any()) }
        }

    @Test
    fun `saving while the first search is still running waits for it instead of starting another`() =
        runTest {
            val tracker = mockk<LocationTracker>()
            coEvery { tracker.locate(any()) } coAnswers {
                delay(15_000)
                LocationFix.Found(here)
            }
            val locator = CaptureLocator(tracker, backgroundScope) { 0L }

            locator.prefetch()

            assertEquals(LocationFix.Found(here), locator.await())
            coVerify(exactly = 1) { tracker.locate(any()) }
        }

    @Test
    fun `a fix older than a minute is not reused`() =
        runTest {
            val tracker = mockk<LocationTracker>()
            val later = LatLng(10.86, 106.85)
            coEvery { tracker.locate(any()) } returnsMany listOf(LocationFix.Found(here), LocationFix.Found(later))
            var now = 0L
            val locator = CaptureLocator(tracker, backgroundScope) { now }

            locator.prefetch()
            runCurrent()
            now = CaptureLocator.MAX_FIX_AGE_MS + 1

            assertEquals(LocationFix.Found(later), locator.await())
        }

    @Test
    fun `the reason a search failed is passed on`() =
        runTest {
            val tracker = mockk<LocationTracker>()
            coEvery { tracker.locate(any()) } returns LocationFix.LocationOff
            val locator = CaptureLocator(tracker, backgroundScope) { 0L }

            assertEquals(LocationFix.LocationOff, locator.await())
        }

    @Test
    fun `a failed search is tried again on the next save`() =
        runTest {
            val tracker = mockk<LocationTracker>()
            coEvery { tracker.locate(any()) } returnsMany listOf(LocationFix.NoSignal, LocationFix.Found(here))
            val locator = CaptureLocator(tracker, backgroundScope) { 0L }

            assertEquals(LocationFix.NoSignal, locator.await())
            assertEquals(LocationFix.Found(here), locator.await())
        }

    @Test
    fun `searches wait up to thirty seconds`() =
        runTest {
            val tracker = mockk<LocationTracker>()
            coEvery { tracker.locate(any()) } returns LocationFix.NoSignal
            val locator = CaptureLocator(tracker, backgroundScope) { 0L }

            locator.await()

            coVerify { tracker.locate(30_000L) }
        }
}
