package com.rakaa.mobile.setup

import android.app.NotificationManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import com.rakaa.mobile.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** m8-04: Setup asks for DND access until it's granted, and notices the grant on return from settings. */
@RunWith(RobolectricTestRunner::class)
class SetupDndCardTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun `without access the card asks for it, and it goes once access is granted and the user returns`() {
        compose.onNodeWithText("Silence your phone").assertIsDisplayed()
        compose.onNodeWithText("Allow Do Not Disturb").assertIsDisplayed()

        val notifications = compose.activity.getSystemService(NotificationManager::class.java)
        shadowOf(notifications).setNotificationPolicyAccessGranted(true)
        // Away to the system's access page and back.
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()

        compose.onNodeWithText("Silence your phone").assertDoesNotExist()
        compose.onNodeWithText("Rakaa counter").assertIsDisplayed()
    }
}
