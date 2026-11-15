package com.rakaa.mobile.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import com.rakaa.wear.data.CounterHistoryProto
import com.rakaa.wear.data.CounterHistorySerializer
import com.rakaa.wear.data.CounterSettingsProto
import com.rakaa.wear.data.CounterSettingsSerializer
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.time.Clock
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun provideCounterSettingsStore(
        @ApplicationContext context: Context,
    ): DataStore<CounterSettingsProto> =
        DataStoreFactory.create(
            serializer = CounterSettingsSerializer,
            produceFile = { File(context.filesDir, "datastore/counter_settings.pb") },
        )

    @Provides
    @Singleton
    fun provideCounterHistoryStore(
        @ApplicationContext context: Context,
    ): DataStore<CounterHistoryProto> =
        DataStoreFactory.create(
            serializer = CounterHistorySerializer,
            produceFile = { File(context.filesDir, "datastore/counter_history.pb") },
        )

    /** Wall-clock time in the phone's zone: history timestamps and day grouping. */
    @Provides
    fun provideClock(): Clock = Clock.systemDefaultZone()
}
