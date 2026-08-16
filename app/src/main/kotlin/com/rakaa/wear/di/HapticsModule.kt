package com.rakaa.wear.di

import com.rakaa.wear.haptics.RealVibratorAccess
import com.rakaa.wear.haptics.VibratorAccess
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class HapticsModule {
    @Binds
    @Singleton
    abstract fun bindVibratorAccess(impl: RealVibratorAccess): VibratorAccess
}
