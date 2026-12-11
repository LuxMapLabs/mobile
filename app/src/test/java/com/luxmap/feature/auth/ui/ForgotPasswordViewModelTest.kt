package com.luxmap.feature.auth.ui

import com.luxmap.feature.auth.data.AuthRepository
import com.luxmap.feature.auth.data.PasswordResetResult
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ForgotPasswordViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val auth = mockk<AuthRepository>()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `an address that is not an email is refused without calling the server`() =
        runTest(dispatcher) {
            val vm = ForgotPasswordViewModel(auth)
            vm.onEmailChanged("crew")
            vm.submit()
            advanceUntilIdle()
            assertEquals("Nhập đúng địa chỉ email", vm.uiState.value.emailError)
            coVerify(exactly = 0) { auth.requestPasswordReset(any()) }
        }

    @Test
    fun `a sent request shows the confirmation`() =
        runTest(dispatcher) {
            coEvery { auth.requestPasswordReset("crew@luxmap.local") } returns PasswordResetResult.SENT
            val vm = ForgotPasswordViewModel(auth)
            vm.onEmailChanged("crew@luxmap.local")
            vm.submit()
            advanceUntilIdle()
            assertTrue(vm.uiState.value.sent)
            assertFalse(vm.uiState.value.isSending)
            assertNull(vm.uiState.value.error)
        }

    @Test
    fun `failures explain what to do`() =
        runTest(dispatcher) {
            val vm = ForgotPasswordViewModel(auth)
            vm.onEmailChanged("crew@luxmap.local")
            mapOf(
                PasswordResetResult.NETWORK_ERROR to "Không có kết nối mạng. Kiểm tra mạng rồi thử lại.",
                PasswordResetResult.TOO_MANY_REQUESTS to "Bạn đã gửi quá nhiều lần. Thử lại sau ít phút.",
                PasswordResetResult.INVALID_EMAIL to "Nhập đúng địa chỉ email",
                PasswordResetResult.FAILED to "Chưa gửi được yêu cầu. Thử lại sau.",
            ).forEach { (result, message) ->
                coEvery { auth.requestPasswordReset(any()) } returns result
                vm.submit()
                advanceUntilIdle()
                assertFalse(vm.uiState.value.sent)
                assertEquals(message, vm.uiState.value.error ?: vm.uiState.value.emailError)
            }
        }

    @Test
    fun `editing the address clears the previous error`() =
        runTest(dispatcher) {
            val vm = ForgotPasswordViewModel(auth)
            vm.onEmailChanged("x")
            vm.submit()
            vm.onEmailChanged("crew@luxmap.local")
            assertNull(vm.uiState.value.emailError)
        }
}
