package com.luxmap.core.network

import com.luxmap.core.security.SessionTokens
import com.luxmap.core.security.TokenStore
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertNull
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class TokenAuthenticatorTest {
    private val authApi = mockk<AuthApi>()
    private val tokenStore = mockk<TokenStore>(relaxed = true)

    private fun refreshRejectedWith(code: String) {
        every { tokenStore.currentTokensBlocking() } returns SessionTokens("access", "refresh", 0)
        val body = """{"error":{"code":"$code","message":"m"}}""".toResponseBody("application/json".toMediaType())
        coEvery { authApi.refresh(any()) } throws HttpException(Response.error<Any>(403, body))
        val unauthorized =
            okhttp3.Response
                .Builder()
                .request(Request.Builder().url("http://localhost/").header("Authorization", "Bearer access").build())
                .protocol(Protocol.HTTP_1_1)
                .code(401)
                .message("Unauthorized")
                .build()
        assertNull(TokenAuthenticator(authApi, tokenStore).authenticate(null, unauthorized))
    }

    @Test
    fun `an inactive commune is remembered before the session is cleared`() {
        refreshRejectedWith("COMMUNE_INACTIVE")
        coVerifyOrder {
            tokenStore.markCommuneInactive()
            tokenStore.clear()
        }
    }

    @Test
    fun `another rejection clears the session without the commune notice`() {
        refreshRejectedWith("ACCOUNT_LOCKED")
        coVerify(exactly = 0) { tokenStore.markCommuneInactive() }
        coVerify { tokenStore.clear() }
    }
}
