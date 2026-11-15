package com.rakaa.mobile

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The app shell: the real Hilt application and activity launch and land on Setup. */
@RunWith(RobolectricTestRunner::class)
class MainActivityTest {
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(LightSensorRule()).around(compose)

    @Test
    fun `launches on the setup screen`() {
        compose.onNodeWithText("Rakaa counter").assertIsDisplayed()
        compose.onNodeWithText("Which prayer?").assertExists() // below the fold on a small screen
        compose.onNodeWithText("This counter is only a reminder", substring = true).assertIsDisplayed()
    }
}

/** m8-05: a phone with no light sensor says so instead of offering prayers it can't count. */
@RunWith(RobolectricTestRunner::class)
class NoLightSensorTest {
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(LightSensorRule(present = false)).around(compose)

    @Test
    fun `a phone without a light sensor is told why the counter can't work`() {
        compose.onNodeWithText("doesn't have a light sensor", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Which prayer?").assertDoesNotExist()
    }
}
