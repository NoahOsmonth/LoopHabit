package com.example.loophabit

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertExists
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LoginScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun loginScreenDisplaysWelcomeBack() {
        composeTestRule
            .onNodeWithText("Welcome Back")
            .assertExists()
    }

    @Test
    fun loginScreenDisplaysSignInPrompt() {
        composeTestRule
            .onNodeWithText("Sign in to track your habits")
            .assertExists()
    }

    @Test
    fun loginScreenHasUsernameField() {
        composeTestRule
            .onNodeWithText("Username or Email")
            .assertExists()
    }

    @Test
    fun loginScreenHasPasswordField() {
        composeTestRule
            .onNodeWithText("Password")
            .assertExists()
    }

    @Test
    fun loginScreenHasLoginButton() {
        composeTestRule
            .onNodeWithText("Login")
            .assertExists()
    }

    @Test
    fun loginScreenHasCreateAccountLink() {
        composeTestRule
            .onNodeWithText("Create Account")
            .assertExists()
    }

    @Test
    fun loginScreenHasForgotPasswordLink() {
        composeTestRule
            .onNodeWithText("Forgot Password?")
            .assertExists()
    }
}