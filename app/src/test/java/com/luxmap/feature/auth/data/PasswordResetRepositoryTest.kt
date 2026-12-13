package com.luxmap.feature.auth.data

import com.luxmap.core.network.AuthApi
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.Response
import java.io.IOException

class PasswordResetRepositoryTest {
    private val auth = mockk<AuthApi>()
    private val repository =
        RealAuthRepository(auth, mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true))

    private fun error(code: Int) = Response.error<Unit>(code, "{}".toResponseBody("application/json".toMediaType()))

    @Test
    fun `an accepted request is reported as sent and the email is trimmed`() =
        runTest {
            coEvery { auth.forgotPassword(any()) } returns Response.success(202, Unit)
            assertEquals(PasswordResetResult.SENT, repository.requestPasswordReset("  crew@luxmap.local "))
            coVerify { auth.forgotPassword(ForgotPasswordRequestDto("crew@luxmap.local")) }
        }

    @Test
    fun `too many requests is told apart`() =
        runTest {
            coEvery { auth.forgotPassword(any()) } returns error(429)
            assertEquals(PasswordResetResult.TOO_MANY_REQUESTS, repository.requestPasswordReset("a@b.vn"))
        }

    @Test
    fun `a rejected address is reported as invalid`() =
        runTest {
            coEvery { auth.forgotPassword(any()) } returns error(400)
            assertEquals(PasswordResetResult.INVALID_EMAIL, repository.requestPasswordReset("a@b.vn"))
        }

    @Test
    fun `no connection is reported as a network error`() =
        runTest {
            coEvery { auth.forgotPassword(any()) } throws IOException("offline")
            assertEquals(PasswordResetResult.NETWORK_ERROR, repository.requestPasswordReset("a@b.vn"))
        }

    @Test
    fun `other server errors are a generic failure`() =
        runTest {
            coEvery { auth.forgotPassword(any()) } returns error(500)
            assertEquals(PasswordResetResult.FAILED, repository.requestPasswordReset("a@b.vn"))
        }
}
