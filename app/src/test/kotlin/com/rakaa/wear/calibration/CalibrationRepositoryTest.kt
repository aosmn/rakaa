package com.rakaa.wear.calibration

import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import com.rakaa.wear.data.CalibrationProfileProto
import com.rakaa.wear.data.CalibrationProfileSerializer
import com.rakaa.wear.detection.Orientation
import com.rakaa.wear.detection.defaultCalibrationProfile
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.io.File

/**
 * A real [DataStore] backed by a temp file (no Android/Robolectric needed --
 * `DataStoreFactory.create` is plain Kotlin), the same pattern
 * `DndControllerTest` already established.
 */
class CalibrationRepositoryTest {
    private lateinit var dataStore: DataStore<CalibrationProfileProto>
    private lateinit var repository: CalibrationRepository

    @Before
    fun setUp() {
        val file = File.createTempFile("calibration_profile_test", ".pb")
        file.deleteOnExit()
        dataStore = DataStoreFactory.create(serializer = CalibrationProfileSerializer, produceFile = { file })
        repository = CalibrationRepository(dataStore)
    }

    @Test
    fun `loadProfile returns null when never calibrated`() =
        runTest {
            assertNull(repository.loadProfile())
        }

    @Test
    fun `saveProfile then loadProfile round-trips the user-specific centroids exactly`() =
        runTest {
            val sujood = Orientation(x = 0.1, y = 0.2, z = 0.3)
            val ruku = Orientation(x = 0.4, y = 0.5, z = 0.6)

            repository.saveProfile(sujoodCentroid = sujood, rukuCentroid = ruku)
            val profile = repository.loadProfile()

            assertEquals(sujood, profile?.sujoodCentroid)
            assertEquals(ruku, profile?.rukuCentroid)
        }

    @Test
    fun `a loaded profile still uses the shared default jalsa, lean, and stillness threshold`() =
        runTest {
            repository.saveProfile(
                sujoodCentroid = Orientation(0.1, 0.2, 0.3),
                rukuCentroid = Orientation(0.4, 0.5, 0.6),
            )

            val profile = requireNotNull(repository.loadProfile())

            assertEquals(defaultCalibrationProfile.jalsaCentroid, profile.jalsaCentroid)
            assertEquals(defaultCalibrationProfile.leanCentroid, profile.leanCentroid)
            assertEquals(defaultCalibrationProfile.stillnessVarianceThreshold, profile.stillnessVarianceThreshold, 0.0)
        }

    @Test
    fun `saving a second time overwrites the first, not merges with it`() =
        runTest {
            repository.saveProfile(Orientation(0.1, 0.1, 0.1), Orientation(0.2, 0.2, 0.2))

            val newSujood = Orientation(0.9, 0.9, 0.9)
            val newRuku = Orientation(0.8, 0.8, 0.8)
            repository.saveProfile(newSujood, newRuku)

            val profile = requireNotNull(repository.loadProfile())
            assertEquals(newSujood, profile.sujoodCentroid)
            assertEquals(newRuku, profile.rukuCentroid)
        }
}
