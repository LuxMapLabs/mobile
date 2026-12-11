package com.luxmap.feature.auth.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.luxmap.core.theme.LuxMapTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ForgotPasswordScreenTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun typingAndSendingReachesTheViewModel() {
        val typed = mutableListOf<String>()
        var sent = 0
        rule.setContent {
            LuxMapTheme {
                ForgotPasswordContent(
                    state = ForgotPasswordUiState(),
                    onEmailChanged = { typed += it },
                    onSubmit = { sent++ },
                    onBack = {},
                )
            }
        }
        rule.onNode(hasSetTextAction()).performTextInput("crew@luxmap.local")
        rule.onNodeWithText("Gửi link đặt lại").performClick()
        assertEquals("crew@luxmap.local", typed.last())
        assertEquals(1, sent)
    }

    @Test
    fun errorsAreShown() {
        rule.setContent {
            LuxMapTheme {
                ForgotPasswordContent(
                    state =
                        ForgotPasswordUiState(
                            email = "x",
                            error = "Bạn đã gửi quá nhiều lần. Thử lại sau ít phút.",
                        ),
                    onEmailChanged = {},
                    onSubmit = {},
                    onBack = {},
                )
            }
        }
        rule.onNodeWithText("Bạn đã gửi quá nhiều lần. Thử lại sau ít phút.").assertIsDisplayed()
    }

    @Test
    fun aSentRequestShowsTheConfirmationAndLeadsBackToLogin() {
        var back = 0
        rule.setContent {
            LuxMapTheme {
                ForgotPasswordContent(
                    state = ForgotPasswordUiState(email = "crew@luxmap.local", sent = true),
                    onEmailChanged = {},
                    onSubmit = {},
                    onBack = { back++ },
                )
            }
        }
        rule.onNodeWithText("Đã gửi yêu cầu").assertIsDisplayed()
        rule.onNodeWithText("Quay lại đăng nhập").performClick()
        assertEquals(1, back)
    }
}
