package com.luxmap.core.sync

import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.FileNotFoundException
import java.io.IOException
import java.net.SocketTimeoutException

class SyncErrorsTest {
    private fun http(code: Int) = HttpException(Response.error<Any>(code, "".toResponseBody(null)))

    @Test
    fun `an unreachable server, an ended session and rate limiting do not cost an attempt`() {
        listOf(401, 408, 429, 502, 503, 504).forEach {
            assertEquals("HTTP $it", SyncOpResult.Unavailable, http(it).toSyncResult())
        }
        assertEquals(SyncOpResult.Unavailable, IOException("reset").toSyncResult())
        assertEquals(SyncOpResult.Unavailable, SocketTimeoutException().toSyncResult())
    }

    @Test
    fun `errors that can be caused by the op itself still cost an attempt`() {
        assertEquals(SyncOpResult.RetryLater, http(500).toSyncResult())
        assertEquals(SyncOpResult.RetryLater, http(422).toSyncResult())
        assertEquals(SyncOpResult.RetryLater, FileNotFoundException("photo").toSyncResult())
    }
}
