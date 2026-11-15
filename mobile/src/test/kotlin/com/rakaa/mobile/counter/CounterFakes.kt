package com.rakaa.mobile.counter

import androidx.datastore.core.DataStore
import com.rakaa.mobile.dnd.NoDndAccessException
import com.rakaa.mobile.dnd.PhoneDnd
import com.rakaa.wear.detection.light.SpellLog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A light sensor the test drives: [emit] a lux reading to whoever is listening. */
class FakeLightSensor(
    override var isAvailable: Boolean = true,
) : LightSensor {
    private val flow = MutableSharedFlow<Double>(extraBufferCapacity = 64)

    val listening: Boolean get() = flow.subscriptionCount.value > 0

    fun emit(lux: Double) {
        check(flow.tryEmit(lux))
    }

    override fun readings(): Flow<Double> = flow
}

class FakeDnd(
    var granted: Boolean = true,
    var failure: RuntimeException? = null,
) : PhoneDnd {
    var silenced = false
        private set
    val starts = mutableListOf<Int>()

    override fun isAccessGranted() = granted

    override fun start(rakaat: Int) {
        if (!granted) throw NoDndAccessException()
        failure?.let { throw it }
        starts += rakaat
        silenced = true
    }

    override fun stop() {
        silenced = false
    }
}

class FakeHaptics : CounterHaptics {
    var sujoodPulses = 0
    var endPulses = 0

    override fun sujoodPulse() {
        sujoodPulses++
    }

    override fun endPulse() {
        endPulses++
    }
}

class FakeSpellRecorder : SpellRecorder {
    val saved = mutableListOf<SpellLog>()

    override suspend fun save(log: SpellLog) {
        saved += log
    }
}

/**
 * A DataStore in memory: no files, no I/O threads, so a whole prayer runs on
 * the test's virtual clock without racing real I/O.
 */
class InMemoryDataStore<T>(
    initial: T,
) : DataStore<T> {
    private val state = MutableStateFlow(initial)
    private val mutex = Mutex()

    override val data: Flow<T> = state

    override suspend fun updateData(transform: suspend (t: T) -> T): T =
        mutex.withLock {
            transform(state.value).also {
                state.value =
                    it
            }
        }
}
