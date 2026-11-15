package com.rakaa.mobile.di

import com.rakaa.mobile.dnd.PhoneDnd
import com.rakaa.mobile.dnd.PhoneDndController
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class DndModule {
    @Binds
    abstract fun bindPhoneDnd(impl: PhoneDndController): PhoneDnd
}
