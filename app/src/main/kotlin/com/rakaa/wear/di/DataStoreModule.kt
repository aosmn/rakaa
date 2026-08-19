package com.rakaa.wear.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import com.rakaa.wear.data.CalibrationProfileProto
import com.rakaa.wear.data.CalibrationProfileSerializer
import com.rakaa.wear.data.DndState
import com.rakaa.wear.data.DndStateSerializer
import com.rakaa.wear.data.HistoryProto
import com.rakaa.wear.data.HistorySerializer
import com.rakaa.wear.data.SettingsProto
import com.rakaa.wear.data.SettingsSerializer
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataStoreModule {
    @Provides
    @Singleton
    fun provideDndStateStore(
        @ApplicationContext context: Context,
    ): DataStore<DndState> =
        DataStoreFactory.create(
            serializer = DndStateSerializer,
            produceFile = { File(context.filesDir, "datastore/dnd_state.pb") },
        )

    @Provides
    @Singleton
    fun provideCalibrationProfileStore(
        @ApplicationContext context: Context,
    ): DataStore<CalibrationProfileProto> =
        DataStoreFactory.create(
            serializer = CalibrationProfileSerializer,
            produceFile = { File(context.filesDir, "datastore/calibration_profile.pb") },
        )

    @Provides
    @Singleton
    fun provideSettingsStore(
        @ApplicationContext context: Context,
    ): DataStore<SettingsProto> =
        DataStoreFactory.create(
            serializer = SettingsSerializer,
            produceFile = { File(context.filesDir, "datastore/settings.pb") },
        )

    @Provides
    @Singleton
    fun provideHistoryStore(
        @ApplicationContext context: Context,
    ): DataStore<HistoryProto> =
        DataStoreFactory.create(
            serializer = HistorySerializer,
            produceFile = { File(context.filesDir, "datastore/history.pb") },
        )
}
