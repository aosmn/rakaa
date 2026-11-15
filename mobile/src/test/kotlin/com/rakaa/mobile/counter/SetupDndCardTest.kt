package com.rakaa.mobile.counter

import android.app.NotificationManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import com.rakaa.mobile.LightSensorRule
import com.rakaa.mobile.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/**
 * m8-04/m8-05: Setup asks for DND access until it's granted, its prayer tiles
 * stay disabled until then, and it notices the grant on return from settings.
 */
@RunWith(RobolectricTestRunner::class)
class SetupDndCardTest {
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(LightSensorRule()).around(compose)

    @Test
    fun `without access the card asks for it, and it goes once access is granted and the user returns`() {
        compose.onNodeWithText("Silence your phone").assertIsDisplayed()
        compose.onNodeWithText("Allow Do Not Disturb").assertIsDisplayed()
        compose.onNodeWithContentDescription("Start Fajr, 2 rakaa").assertIsNotEnabled()

        val notifications = compose.activity.getSystemService(NotificationManager::class.java)
        shadowOf(notifications).setNotificationPolicyAccessGranted(true)
        // Away to the system's access page and back.
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()

        compose.onNodeWithText("Silence your phone").assertDoesNotExist()
        compose.onNodeWithContentDescription("Start Fajr, 2 rakaa").assertIsEnabled()
        compose.onNodeWithText("Which prayer?").assertIsDisplayed()
    }
}
