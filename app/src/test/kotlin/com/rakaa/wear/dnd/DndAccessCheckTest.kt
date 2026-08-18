package com.rakaa.wear.dnd

import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class DndAccessCheckTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val notificationManager = context.getSystemService(NotificationManager::class.java)

    @Test
    fun `access granted reports true`() {
        shadowOf(notificationManager).setNotificationPolicyAccessGranted(true)

        assertTrue(DndAccessCheck.isGranted(context))
    }

    @Test
    fun `access not granted reports false`() {
        shadowOf(notificationManager).setNotificationPolicyAccessGranted(false)

        assertFalse(DndAccessCheck.isGranted(context))
    }
}
