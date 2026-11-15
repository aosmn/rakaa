package com.rakaa.mobile

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.ExternalResource
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSensor
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/**
 * Real temp-file DataStores for tests, with the two coroutine hazards the
 * watch app's `SettingsRepositoryTest` documents handled once: `Dispatchers.Main`
 * set and reset around each test, and every store on an explicit scope that's
 * cancelled after it, so no DataStore work outlives its test.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DataStoreRule : ExternalResource() {
    private val scope = CoroutineScope(SupervisorJob())

    fun <T> create(serializer: Serializer<T>): DataStore<T> {
        val file = File.createTempFile("datastore_test", ".pb").apply { delete() }
        file.deleteOnExit()
        return DataStoreFactory.create(serializer = serializer, scope = scope, produceFile = { file })
    }

    override fun before() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    override fun after() {
        scope.cancel()
        Dispatchers.resetMain()
    }
}

/**
 * Gives Robolectric's phone a light sensor (it has none by default, which
 * shows the counter's "no light sensor" screen). Order it before the Compose
 * rule, so the sensor exists when the activity launches.
 */
class LightSensorRule(
    private val present: Boolean = true,
) : ExternalResource() {
    override fun before() {
        if (!present) return
        val sensors = ApplicationProvider.getApplicationContext<Context>().getSystemService(SensorManager::class.java)
        shadowOf(sensors).addSensor(ShadowSensor.newInstance(Sensor.TYPE_LIGHT))
    }
}

/** A wall clock tests can move. */
class MutableClock(
    var instant: Instant,
    private val zone: ZoneId = ZoneId.of("Europe/London"),
) : Clock() {
    override fun getZone(): ZoneId = zone

    override fun withZone(zone: ZoneId): Clock = MutableClock(instant, zone)

    override fun instant(): Instant = instant
}
