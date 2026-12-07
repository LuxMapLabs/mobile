package com.luxmap.feature.workorder.data.sync

import com.luxmap.core.network.WorkOrdersApi
import com.luxmap.core.sync.SyncOpResult
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class StartWorkOrderSyncHandlerTest {
    private suspend fun startAnswering(code: Int): SyncOpResult {
        val api = mockk<WorkOrdersApi>()
        coEvery { api.start("WO-1") } throws HttpException(Response.error<Any>(code, "".toResponseBody(null)))
        return StartWorkOrderSyncHandler(api).handle("""{"work_order_id":"WO-1"}""")
    }

    @Test
    fun `an ended session or rate limiting does not fail the start`() =
        runTest {
            assertEquals(SyncOpResult.Unavailable, startAnswering(401))
            assertEquals(SyncOpResult.Unavailable, startAnswering(429))
        }

    @Test
    fun `a start the server refuses still fails`() =
        runTest { assertEquals(SyncOpResult.Failed("HTTP 403"), startAnswering(403)) }
}
