package com.luxmap.feature.auth.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luxmap.feature.auth.data.AuthRepository
import com.luxmap.feature.auth.data.PasswordResetResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ForgotPasswordUiState(
    val email: String = "",
    val emailError: String? = null,
    val error: String? = null,
    val isSending: Boolean = false,
    val sent: Boolean = false,
)

@HiltViewModel
class ForgotPasswordViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(ForgotPasswordUiState())
        val uiState: StateFlow<ForgotPasswordUiState> = _uiState.asStateFlow()

        fun onEmailChanged(value: String) {
            _uiState.update { it.copy(email = value, emailError = null, error = null) }
        }

        fun submit() {
            val current = _uiState.value
            if (current.isSending) return
            val email = current.email.trim()
            if (!EMAIL_PATTERN.matches(email)) {
                _uiState.update { it.copy(emailError = INVALID_EMAIL_MESSAGE, error = null) }
                return
            }
            _uiState.update { it.copy(isSending = true, emailError = null, error = null) }
            viewModelScope.launch {
                val result = authRepository.requestPasswordReset(email)
                _uiState.update {
                    when (result) {
                        PasswordResetResult.SENT -> it.copy(isSending = false, sent = true)
                        PasswordResetResult.INVALID_EMAIL ->
                            it.copy(
                                isSending = false,
                                emailError = INVALID_EMAIL_MESSAGE,
                            )
                        PasswordResetResult.TOO_MANY_REQUESTS ->
                            it.copy(isSending = false, error = "Bạn đã gửi quá nhiều lần. Thử lại sau ít phút.")
                        PasswordResetResult.NETWORK_ERROR ->
                            it.copy(isSending = false, error = "Không có kết nối mạng. Kiểm tra mạng rồi thử lại.")
                        PasswordResetResult.FAILED ->
                            it.copy(
                                isSending = false,
                                error = "Chưa gửi được yêu cầu. Thử lại sau.",
                            )
                    }
                }
            }
        }

        private companion object {
            val EMAIL_PATTERN = Regex("""^[^@\s]+@[^@\s]+\.[^@\s]+$""")
            const val INVALID_EMAIL_MESSAGE = "Nhập đúng địa chỉ email"
        }
    }
