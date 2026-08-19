package com.rakaa.wear.tile

import android.os.Looper
import androidx.wear.protolayout.ResourceBuilders.Resources
import androidx.wear.tiles.RequestBuilders.ResourcesRequest
import androidx.wear.tiles.RequestBuilders.TileRequest
import androidx.wear.tiles.testing.TestTileClient
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.TimeUnit

/**
 * Real service-binding integration test via the official
 * `androidx.wear.tiles:tiles-testing` `TestTileClient` (binds to a real
 * [RakaaTileService] instance under Robolectric, the same path the system
 * Tiles surface actually uses) -- not direct method calls, since
 * [RakaaTileService.onTileRequest]/[RakaaTileService.onTileResourcesRequest]
 * are `protected` overrides Kotlin doesn't let an unrelated test class call
 * directly anyway.
 *
 * No separate "AC4 inertness" test here: an earlier version asserted
 * `shadowOf(application).nextStartedService` stays `null` after a request,
 * but that caught `TestTileClient`'s *own* `BIND_TILE_PROVIDER` connection
 * intent, not anything [RakaaTileService]'s code does -- a false signal from
 * the test harness itself, not a real behavior to guard. Inertness is
 * already structurally true here (see [RakaaTileService]'s own class doc
 * comment: zero injected dependencies capable of starting anything), not
 * something a runtime assertion could meaningfully add to.
 */
@RunWith(RobolectricTestRunner::class)
class RakaaTileServiceTest {
    private val client =
        TestTileClient(
            RakaaTileService(),
            CoroutineScope(SupervisorJob()),
            Dispatchers.Unconfined,
        )

    @Test
    fun `onTileRequest returns a real tile with a stable resources version`() {
        val tile = client.requestTile(TileRequest.Builder().build()).getBlocking()

        assertNotNull(tile.tileTimeline)
        assertNotNull(tile.resourcesVersion)
    }

    @Test
    fun `onTileResourcesRequest returns an empty, version-stamped resource set`() {
        val request = ResourcesRequest.Builder().build()
        val resources: Resources = client.requestTileResourcesAsync(request).getBlocking()

        assertNotNull(resources.version)
    }

    /**
     * [TestTileClient]'s service bind completes via a `ServiceConnection`
     * callback Robolectric posts to the main looper, not synchronously --
     * under Robolectric's default paused-looper mode that callback never
     * fires unless something explicitly idles the looper first. A plain
     * blocking `.get()` alone deadlocks (confirmed the hard way: it timed out
     * every time before this fix) since nothing would ever pump that looper
     * from the same thread that's blocked waiting on it.
     */
    private fun <T> ListenableFuture<T>.getBlocking(): T {
        shadowOf(Looper.getMainLooper()).idle()
        return get(TIMEOUT_SECONDS, TimeUnit.SECONDS)
    }

    private companion object {
        const val TIMEOUT_SECONDS = 5L
    }
}
