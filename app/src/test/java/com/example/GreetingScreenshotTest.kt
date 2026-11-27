package com.example

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class GreetingScreenshotTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun greeting_screenshot() {
    composeTestRule.setContent {
      MyApplicationTheme {
        MfaLoginScreen(viewModel = MfaViewModel())
      }
    }

    composeTestRule.onNodeWithTag("email_input").assertExists()
    composeTestRule.onNodeWithTag("password_input").assertExists()
    composeTestRule.onNodeWithTag("pin_input").assertExists()
    composeTestRule.onNodeWithTag("login_button").assertExists()
    composeTestRule.onNodeWithTag("sentinel_demo_showcase_button").assertExists()
    composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/mfa_login.png")
  }
}
