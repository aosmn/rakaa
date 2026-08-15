package com.rakaa.wear.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import com.rakaa.wear.data.DndState
import com.rakaa.wear.data.DndStateSerializer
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
}
