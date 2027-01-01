package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.ui.screens.auth.AuthScreen
import com.example.ui.theme.IpTvChannelTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuthScreensRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun welcomeAuthScreen_displaysBrandingAndAllPrimaryOptions() {
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                AuthScreen(
                    onAuthSuccess = {},
                    onContinueAsGuest = {},
                    enableAutoSignIn = false
                )
            }
        }

        composeRule.onNodeWithText("IP TV Channel").assertIsDisplayed()
        composeRule.onNodeWithText("Welcome Back").assertIsDisplayed()
        composeRule.onNodeWithText("Sign in to continue watching your favorite channels.").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_all_in_one_card").assertDoesNotExist()
        composeRule.onNodeWithText("All-in-One Entertainment Hub").assertDoesNotExist()
        composeRule.onNodeWithTag("google_sign_in_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("continue_with_email_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("create_account_nav_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("continue_with_phone_button").assertDoesNotExist()
        composeRule.onNodeWithText("Continue with Phone (Optional OTP)").assertDoesNotExist()
        composeRule.onNodeWithText("Phone", substring = true, ignoreCase = true).assertDoesNotExist()
        composeRule.onNodeWithTag("continue_as_guest_button").assertDoesNotExist()
        composeRule.onNodeWithTag("admin_gmail_sign_in_button").assertDoesNotExist()
        composeRule.onNodeWithTag("google_web_sign_in_button").assertDoesNotExist()
        composeRule.onNodeWithTag("no_device_accounts_hint_card").assertDoesNotExist()
        composeRule.onNodeWithText("Created by Jahed").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Est. 2026").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun emailSignInFlow_validatesInputsShowsProviderNoticeAndNavigatesBack() {
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                AuthScreen(
                    onAuthSuccess = {},
                    onContinueAsGuest = {},
                    enableAutoSignIn = false
                )
            }
        }

        composeRule.onNodeWithTag("continue_with_email_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("email_signin_email_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("email_signin_password_input").performScrollTo().assertIsDisplayed()

        // Invalid submit shows inline errors
        composeRule.onNodeWithTag("email_signin_submit_button").performScrollTo().performClick()
        composeRule.onNodeWithText("Please enter your email address.").assertIsDisplayed()
        composeRule.onNodeWithText("Please enter your password.").assertIsDisplayed()

        // Valid non-Gmail email triggers honest Firebase Console notice (no fake auth)
        composeRule.onNodeWithTag("email_signin_email_input").performTextInput("viewer@example.org")
        composeRule.onNodeWithTag("email_signin_password_input").performTextInput("StrongPass1!")
        composeRule.onNodeWithTag("email_signin_toggle_password").performClick()
        composeRule.onNodeWithTag("email_signin_submit_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("auth_provider_info_banner").performScrollTo().assertIsDisplayed()

        // Navigate back to welcome screen
        composeRule.onNodeWithTag("auth_back_to_welcome_button").performScrollTo().performClick()
        composeRule.onNodeWithText("Welcome Back").assertIsDisplayed()
    }

    @Test
    fun createAccountFlow_validatesAllFourFieldsAndShowsStrengthIndicator() {
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                AuthScreen(
                    onAuthSuccess = {},
                    onContinueAsGuest = {},
                    enableAutoSignIn = false
                )
            }
        }

        composeRule.onNodeWithTag("create_account_nav_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("create_account_name_input").performScrollTo().performTextInput("Jahed Hossen")
        composeRule.onNodeWithTag("create_account_email_input").performScrollTo().performTextInput("viewer@example.org")
        composeRule.onNodeWithTag("create_account_password_input").performScrollTo().performTextInput("Strong1!Pass")
        composeRule.onNodeWithText("Password strength: Strong").assertIsDisplayed()
        composeRule.onNodeWithTag("create_account_confirm_password_input").performScrollTo().performTextInput("Mismatch9!")
        composeRule.onNodeWithTag("create_account_toggle_confirm_password").performClick()

        composeRule.onNodeWithTag("create_account_submit_button").performScrollTo().performClick()
        composeRule.onNodeWithText("Passwords do not match.").assertIsDisplayed()
        composeRule.onNodeWithTag("create_account_google_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun authDiagnosticsDialog_displaysRuntimeFieldsAndWebSignInAction() {
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                AuthScreen(
                    onAuthSuccess = {},
                    onContinueAsGuest = {},
                    enableAutoSignIn = false
                )
            }
        }

        composeRule.onNodeWithTag("open_auth_diagnostics_button").performScrollTo().performClick()
        composeRule.onNodeWithText("Google Login Diagnostics").assertIsDisplayed()
        composeRule.onNodeWithText("APK Signing SHA-1").assertIsDisplayed()
        composeRule.onNodeWithTag("diagnostics_web_signin_button").assertIsDisplayed()
        composeRule.onNodeWithTag("diagnostics_copy_button").assertIsDisplayed()
    }

    @Test
    fun forgotPassword_guidesGmailUsersToGoogleAccountRecovery() {
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                AuthScreen(
                    onAuthSuccess = {},
                    onContinueAsGuest = {},
                    enableAutoSignIn = false
                )
            }
        }

        composeRule.onNodeWithTag("continue_with_email_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("email_signin_email_input").performScrollTo().performTextInput("viewer@gmail.com")
        composeRule.onNodeWithTag("forgot_password_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("auth_provider_info_banner").performScrollTo().assertIsDisplayed()
    }
}
