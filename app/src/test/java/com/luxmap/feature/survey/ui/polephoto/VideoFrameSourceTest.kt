package com.luxmap.feature.survey.ui.polephoto

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoFrameSourceTest {
    private val url = "http://localhost:5141/api/v1/work-orders/WO-1/pole-photos/PPH-1/thumbnail"

    @Test
    fun `nothing is shown while the local file is still being read`() {
        assertEquals(VideoFrameSource.LOADING, videoFrameSource(null, url, remoteFrameFailed = false))
    }

    @Test
    fun `a frame read from the clip on the phone comes first`() {
        assertEquals(VideoFrameSource.LOCAL, videoFrameSource(true, url, remoteFrameFailed = false))
    }

    @Test
    fun `a clip already uploaded and deleted from the phone shows the server frame`() {
        assertEquals(VideoFrameSource.REMOTE, videoFrameSource(false, url, remoteFrameFailed = false))
    }

    @Test
    fun `no local clip and no usable server frame falls back to the camera icon`() {
        assertEquals(VideoFrameSource.NONE, videoFrameSource(false, null, remoteFrameFailed = false))
        assertEquals(VideoFrameSource.NONE, videoFrameSource(false, url, remoteFrameFailed = true))
    }
}
