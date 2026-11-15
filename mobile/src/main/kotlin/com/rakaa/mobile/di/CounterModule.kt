package com.rakaa.mobile.di

import com.rakaa.mobile.counter.AndroidLightSensor
import com.rakaa.mobile.counter.CounterClock
import com.rakaa.mobile.counter.CounterHaptics
import com.rakaa.mobile.counter.ElapsedRealtimeCounterClock
import com.rakaa.mobile.counter.FileSpellRecorder
import com.rakaa.mobile.counter.LightSensor
import com.rakaa.mobile.counter.SpellRecorder
import com.rakaa.mobile.counter.VibratorHaptics
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class CounterModule {
    @Binds
    abstract fun bindLightSensor(impl: AndroidLightSensor): LightSensor

    @Binds
    abstract fun bindCounterClock(impl: ElapsedRealtimeCounterClock): CounterClock

    @Binds
    abstract fun bindCounterHaptics(impl: VibratorHaptics): CounterHaptics

    @Binds
    abstract fun bindSpellRecorder(impl: FileSpellRecorder): SpellRecorder
}
