package com.rakaa.wear.data

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import com.google.protobuf.InvalidProtocolBufferException
import java.io.InputStream
import java.io.OutputStream

/** Proto DataStore serializer for [DndState] (PLAN.md §4: "Storage: Proto DataStore"). */
object DndStateSerializer : Serializer<DndState> {
    override val defaultValue: DndState = DndState.getDefaultInstance()

    override suspend fun readFrom(input: InputStream): DndState =
        try {
            DndState.parseFrom(input)
        } catch (exception: InvalidProtocolBufferException) {
            throw CorruptionException("Cannot parse DndState proto", exception)
        }

    override suspend fun writeTo(
        t: DndState,
        output: OutputStream,
    ) {
        t.writeTo(output)
    }
}
