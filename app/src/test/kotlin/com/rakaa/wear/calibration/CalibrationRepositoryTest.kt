package com.rakaa.wear.calibration

import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import com.rakaa.wear.data.CalibrationProfileProto
import com.rakaa.wear.data.CalibrationProfileSerializer
import com.rakaa.wear.data.calibrationProfileProto
import com.rakaa.wear.data.orientationProto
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
    fun `saveProfile then loadProfile round-trips sujood, ruku, and jalsa exactly`() =
        runTest {
            val sujood = Orientation(x = 0.1, y = 0.2, z = 0.3)
            val ruku = Orientation(x = 0.4, y = 0.5, z = 0.6)
            val jalsa = Orientation(x = 0.7, y = 0.8, z = 0.9)

            repository.saveProfile(sujoodCentroid = sujood, rukuCentroid = ruku, jalsaCentroid = jalsa)
            val profile = repository.loadProfile()

            assertEquals(sujood, profile?.sujoodCentroid)
            assertEquals(ruku, profile?.rukuCentroid)
            assertEquals(jalsa, profile?.jalsaCentroid)
        }

    @Test
    fun `a loaded profile never carries a lean centroid, and uses the shared default stillness threshold`() =
        runTest {
            // m7-02: leanCentroid is always null on a loaded profile -- the wizard never
            // captures one, and no default centroid is substituted in its place (see this
            // class's own doc comment for why that changed from the pre-m7-02 design).
            repository.saveProfile(
                sujoodCentroid = Orientation(0.1, 0.2, 0.3),
                rukuCentroid = Orientation(0.4, 0.5, 0.6),
                jalsaCentroid = Orientation(0.7, 0.8, 0.9),
            )

            val profile = requireNotNull(repository.loadProfile())

            assertNull(profile.leanCentroid)
            assertEquals(defaultCalibrationProfile.stillnessVarianceThreshold, profile.stillnessVarianceThreshold, 0.0)
        }

    @Test
    fun `saving a second time overwrites the first, not merges with it`() =
        runTest {
            repository.saveProfile(Orientation(0.1, 0.1, 0.1), Orientation(0.2, 0.2, 0.2), Orientation(0.3, 0.3, 0.3))

            val newSujood = Orientation(0.9, 0.9, 0.9)
            val newRuku = Orientation(0.8, 0.8, 0.8)
            val newJalsa = Orientation(0.7, 0.7, 0.7)
            repository.saveProfile(newSujood, newRuku, newJalsa)

            val profile = requireNotNull(repository.loadProfile())
            assertEquals(newSujood, profile.sujoodCentroid)
            assertEquals(newRuku, profile.rukuCentroid)
            assertEquals(newJalsa, profile.jalsaCentroid)
        }

    @Test
    fun `loadProfile returns null for an old-format profile that predates jalsa capture`() =
        runTest {
            // Simulates a real pre-m7-02 profile: sujood+ruku+recordedAt set (the m5-01
            // shape), no jalsa_centroid at all -- written directly against the DataStore
            // rather than through saveProfile(), which can no longer produce this shape.
            dataStore.updateData {
                calibrationProfileProto {
                    sujoodCentroid =
                        orientationProto {
                            x = 0.1
                            y = 0.2
                            z = 0.3
                        }
                    rukuCentroid =
                        orientationProto {
                            x = 0.4
                            y = 0.5
                            z = 0.6
                        }
                    recordedAtEpochMillis = 1_755_000_000_000L
                }
            }

            assertNull(repository.loadProfile())
        }
}
