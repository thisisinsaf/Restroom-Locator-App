package com.restroomfinder.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.restroomfinder.app.data.remote.AuthErrorMapper
import com.restroomfinder.app.ui.auth.LoginFormState
import com.restroomfinder.app.ui.auth.LoginScreen
import com.restroomfinder.app.ui.theme.RestroomFinderTheme
import com.restroomfinder.app.util.AuthValidator.ValidationError
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class LoginScreenUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun loginScreenDisplaysInlineValidationAndGenericErrorBanner() {
        var submitClicked = false

        composeTestRule.setContent {
            RestroomFinderTheme {
                LoginScreen(
                    state = LoginFormState(
                        emailError = ValidationError.IDENTIFIER_REQUIRED,
                        passwordError = ValidationError.PASSWORD_REQUIRED,
                        generalError = AuthErrorMapper.INVALID_CREDENTIALS_MESSAGE
                    ),
                    onEmailChanged = {},
                    onPasswordChanged = {},
                    onSubmitLogin = { submitClicked = true },
                    onForgotPasswordClick = {},
                    onRegisterClick = {},
                    onContinueAsGuestClick = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("login_error_banner").assertIsDisplayed()
        composeTestRule.onNodeWithText(AuthErrorMapper.INVALID_CREDENTIALS_MESSAGE).assertIsDisplayed()
        composeTestRule.onNodeWithTag("login_submit_button").performClick()
        assertTrue(submitClicked)
    }
}
