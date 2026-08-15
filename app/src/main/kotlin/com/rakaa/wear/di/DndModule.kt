package com.rakaa.wear.di

import com.rakaa.wear.dnd.InterruptionFilterAccess
import com.rakaa.wear.dnd.RealInterruptionFilterAccess
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DndModule {
    @Binds
    @Singleton
    abstract fun bindInterruptionFilterAccess(impl: RealInterruptionFilterAccess): InterruptionFilterAccess
}
