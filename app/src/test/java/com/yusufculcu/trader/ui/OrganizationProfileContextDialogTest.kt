package com.yusufculcu.trader.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OrganizationProfileContextDialogTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun previewRequiresAnExplicitShareAction() {
        var shared = false
        var dismissed = false
        composeRule.setContent {
            MaterialTheme {
                OrganizationProfileContextDialog(
                    text = "# Trader task context\n[SOURCE_SUPPORTED] Company · Capabilities",
                    onDismiss = { dismissed = true },
                    onShare = { shared = true }
                )
            }
        }

        composeRule.onNodeWithText("Evidence-backed profile context").assertExists()
        composeRule.onNodeWithText("Only supported, current, same-company facts are included.", substring = true).assertExists()
        composeRule.onNodeWithText("Share").performClick()
        composeRule.runOnIdle { assertTrue(shared) }
        composeRule.onNodeWithText("Close").performClick()
        composeRule.runOnIdle { assertTrue(dismissed) }
    }
}
