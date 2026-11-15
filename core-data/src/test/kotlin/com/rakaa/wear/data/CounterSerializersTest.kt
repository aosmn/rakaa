package com.rakaa.wear.data

import androidx.datastore.core.CorruptionException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class CounterSerializersTest {
    @Test
    fun `counter settings round-trip, including an explicit false dim_screen`() =
        runTest {
            val settings =
                counterSettingsProto {
                    sensitivityPercent = 35
                    minSujoodMillis = 1_200
                    learnFirstRakaa = true
                    vibration = CounterVibrationProto.COUNTER_VIBRATION_EACH_SUJOOD
                    dimScreen = false
                    travelling = true
                    otherRakaat = 8
                    tipSeen = true
                }
            val read = roundTrip(settings, CounterSettingsSerializer::writeTo, CounterSettingsSerializer::readFrom)
            assertEquals(settings, read)
            assertEquals(true, read.hasDimScreen())
        }

    @Test
    fun `fresh counter settings leave dim_screen unset, so the default can apply`() {
        assertFalse(CounterSettingsSerializer.defaultValue.hasDimScreen())
        assertEquals(CounterVibrationProto.COUNTER_VIBRATION_OFF, CounterSettingsSerializer.defaultValue.vibration)
    }

    @Test
    fun `counter history round-trips in order`() =
        runTest {
            val history =
                counterHistoryProto {
                    entries +=
                        counterEntryProto {
                            id = "b"
                            prayer = CounterPrayerProto.COUNTER_PRAYER_ISHA
                            sujood = 7
                            detected = 8
                        }
                    entries +=
                        counterEntryProto {
                            id = "a"
                            prayer = CounterPrayerProto.COUNTER_PRAYER_FAJR
                            sujood = 4
                            detected = 4
                        }
                }
            val read = roundTrip(history, CounterHistorySerializer::writeTo, CounterHistorySerializer::readFrom)
            assertEquals(history, read)
        }

    @Test(expected = CorruptionException::class)
    fun `unreadable history bytes are a corruption, not a crash elsewhere`() =
        runTest {
            // Field 1 with wire type 7, which doesn't exist.
            CounterHistorySerializer.readFrom(ByteArrayInputStream(byteArrayOf(0x0F)))
        }

    private suspend fun <T> roundTrip(
        value: T,
        write: suspend (T, java.io.OutputStream) -> Unit,
        read: suspend (java.io.InputStream) -> T,
    ): T {
        val out = ByteArrayOutputStream()
        write(value, out)
        return read(ByteArrayInputStream(out.toByteArray()))
    }
}
