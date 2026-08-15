package com.rakaa.wear

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Proves the Hilt component actually initializes, not just that the project
 * compiles: @HiltAndroidApp generates code that runs during attachBaseContext,
 * so a broken DI graph fails here, not just at annotation-processing time.
 */
@RunWith(RobolectricTestRunner::class)
class RakaaApplicationTest {
    @Test
    fun `application initializes with its Hilt component wired`() {
        val app = ApplicationProvider.getApplicationContext<RakaaApplication>()

        assertNotNull(app)
    }
}
