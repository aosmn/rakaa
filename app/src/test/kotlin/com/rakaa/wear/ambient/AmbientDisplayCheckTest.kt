package com.rakaa.wear.ambient

import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AmbientDisplayCheckTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun `ambient_enabled=1 reports enabled`() {
        Settings.Global.putInt(context.contentResolver, "ambient_enabled", 1)

        assertTrue(AmbientDisplayCheck.isEnabled(context))
    }

    @Test
    fun `ambient_enabled=0 reports disabled`() {
        Settings.Global.putInt(context.contentResolver, "ambient_enabled", 0)

        assertFalse(AmbientDisplayCheck.isEnabled(context))
    }

    @Test
    fun `missing key fails open -- reports enabled rather than nagging incorrectly`() {
        // No Settings.Global.putInt call at all -- the key genuinely doesn't exist,
        // the real-world case for an OEM that doesn't use this undocumented key.
        assertTrue(AmbientDisplayCheck.isEnabled(context))
    }
}
