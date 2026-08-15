package com.rakaa.wear.di

import com.rakaa.wear.detection.Clock
import com.rakaa.wear.detection.ElapsedRealtimeClock
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object ClockModule {
    @Provides
    @Singleton
    fun provideClock(): Clock = ElapsedRealtimeClock()
}
