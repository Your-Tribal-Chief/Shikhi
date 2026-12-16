package com.shikhi.education

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Smoke test on a real emulator: the app starts (Hilt, Firebase, Room initialise), shows the
 * Bangla login screen, validates empty input and opens registration.
 */
@RunWith(AndroidJUnit4::class)
class LaunchSmokeTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun str(id: Int) = rule.activity.getString(id)

    private fun waitForText(text: String, timeoutMs: Long = 30_000) {
        rule.waitUntil(timeoutMs) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun appStartsInBanglaShowsLoginValidatesAndOpensRegistration() {
        waitForText(str(R.string.login_title))
        // Default language is Bangla regardless of the emulator's English locale.
        assertTrue(str(R.string.login_title).any { it in 'ঀ'..'৿' })

        rule.onNodeWithText(str(R.string.action_login)).performClick()
        waitForText(str(R.string.v_required), 5_000)

        rule.onNodeWithText(str(R.string.action_register)).performClick()
        waitForText(str(R.string.register_title), 5_000)
        rule.onNodeWithText(str(R.string.field_class)).assertExists()
    }
}
