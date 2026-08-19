package com.rakaa.wear.tile

import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders.Resources
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders.ResourcesRequest
import androidx.wear.tiles.RequestBuilders.TileRequest
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture
import com.rakaa.wear.MainActivity
import com.rakaa.wear.detection.PrayerType
import com.rakaa.wear.navigation.EXTRA_TILE_PRAYER_TYPE
import com.rakaa.wear.ui.screens.displayName
import java.time.LocalTime

/**
 * Quick-start tile (m5-05, `DESIGN-WEAROS.md` §2 "Start — two taps or fewer
 * from the watch face"): shows the time-of-day-inferred likely prayer
 * ([inferLikelyPrayerType]); a single tap launches [MainActivity] with
 * [EXTRA_TILE_PRAYER_TYPE] set, which `RakaaNavHost` reads to land directly
 * on that prayer's Session route. `SessionViewModel.init` is what actually
 * starts `SessionService` once that route is reached -- the exact same path
 * a Start-screen prayer chip already uses, not a separate one this class
 * invents.
 *
 * No injected dependencies (no Hilt) -- every request is answered
 * synchronously from the current wall-clock time and the app's own package
 * name, both already available on `this` (a `Service`/`Context`). No
 * DataStore read, no coroutine, no listener left running between requests --
 * satisfies AC4 ("remains inert... when no session is active") by
 * construction, not an explicit no-op guard bolted on afterward.
 */
class RakaaTileService : TileService() {
    override fun onTileRequest(requestParams: TileRequest): ListenableFuture<TileBuilders.Tile> {
        val prayerType = inferLikelyPrayerType(LocalTime.now())
        val tile =
            TileBuilders.Tile
                .Builder()
                .setResourcesVersion(RESOURCES_VERSION)
                .setTileTimeline(
                    TimelineBuilders.Timeline
                        .Builder()
                        .addTimelineEntry(
                            TimelineBuilders.TimelineEntry
                                .Builder()
                                .setLayout(
                                    LayoutElementBuilders.Layout
                                        .Builder()
                                        .setRoot(rootLayout(prayerType))
                                        .build(),
                                ).build(),
                        ).build(),
                ).build()
        return immediateFuture(tile)
    }

    /** No image resources used (text-only tile) -- an empty, version-stamped set is the whole answer. */
    override fun onTileResourcesRequest(requestParams: ResourcesRequest): ListenableFuture<Resources> {
        val resources = Resources.Builder().setVersion(RESOURCES_VERSION).build()
        return immediateFuture(resources)
    }

    /**
     * App label ("Rakaa") over the inferred prayer name, the whole tile
     * clickable as one target -- `DESIGN-WEAROS.md`'s "single tap starts"
     * doesn't call for a separate visible button.
     */
    private fun rootLayout(prayerType: PrayerType): LayoutElementBuilders.LayoutElement {
        val clickable =
            ModifiersBuilders.Clickable
                .Builder()
                .setId(CLICKABLE_ID)
                .setOnClick(
                    ActionBuilders.LaunchAction
                        .Builder()
                        .setAndroidActivity(
                            ActionBuilders.AndroidActivity
                                .Builder()
                                .setPackageName(packageName)
                                .setClassName(MainActivity::class.java.name)
                                .addKeyToExtraMapping(
                                    EXTRA_TILE_PRAYER_TYPE,
                                    ActionBuilders.AndroidStringExtra
                                        .Builder()
                                        .setValue(prayerType.name)
                                        .build(),
                                ).build(),
                        ).build(),
                ).build()

        return LayoutElementBuilders.Column
            .Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setModifiers(
                ModifiersBuilders.Modifiers
                    .Builder()
                    .setClickable(clickable)
                    .build(),
            ).addContent(
                LayoutElementBuilders.Text
                    .Builder()
                    .setText(APP_LABEL)
                    .setFontStyle(
                        LayoutElementBuilders.FontStyle
                            .Builder()
                            .setSize(sp(LABEL_FONT_SIZE_SP))
                            .setColor(argb(LABEL_COLOR))
                            .build(),
                    ).build(),
            ).addContent(
                LayoutElementBuilders.Text
                    .Builder()
                    .setText(prayerType.displayName())
                    .setFontStyle(
                        LayoutElementBuilders.FontStyle
                            .Builder()
                            .setSize(sp(PRAYER_FONT_SIZE_SP))
                            .setWeight(LayoutElementBuilders.FONT_WEIGHT_BOLD)
                            .setColor(argb(PRAYER_COLOR))
                            .build(),
                    ).build(),
            ).build()
    }

    private companion object {
        const val CLICKABLE_ID = "start_session"

        // Bumped only if the tile's own resources (currently none -- text-only)
        // ever change; unrelated to the layout content itself, which is always
        // rebuilt fresh from the current time in onTileRequest regardless.
        const val RESOURCES_VERSION = "1"

        const val APP_LABEL = "Rakaa"
        const val LABEL_FONT_SIZE_SP = 14f
        const val PRAYER_FONT_SIZE_SP = 26f

        // RakaaTheme's own onBackground/primary hex values -- kept as separate
        // literals here rather than a shared reference, since ProtoLayout's
        // ColorBuilders takes a plain packed ARGB Int, not a Compose Color;
        // matches RakaaTheme.kt's own hex-literal style.
        const val LABEL_COLOR = 0xFFE5E5E5.toInt()
        const val PRAYER_COLOR = 0xFFE8C782.toInt()
    }
}

/**
 * Every response here is already computed by the time [TileService]'s
 * abstract methods need to return one -- no real async work, so this just
 * wraps an already-known [value] as a [ListenableFuture], the plain-AndroidX
 * way (`androidx.concurrent:concurrent-futures`, no full Guava dependency
 * pulled in just for `Futures.immediateFuture`).
 */
private fun <T> immediateFuture(value: T): ListenableFuture<T> =
    CallbackToFutureAdapter.getFuture { completer ->
        completer.set(value)
        "RakaaTileService.immediateFuture"
    }
