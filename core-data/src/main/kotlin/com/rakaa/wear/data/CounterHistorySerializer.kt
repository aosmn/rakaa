package com.rakaa.wear.data

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import com.google.protobuf.InvalidProtocolBufferException
import java.io.InputStream
import java.io.OutputStream

/** Proto DataStore serializer for [CounterHistoryProto], mirroring [SettingsSerializer]. */
object CounterHistorySerializer : Serializer<CounterHistoryProto> {
    override val defaultValue: CounterHistoryProto = CounterHistoryProto.getDefaultInstance()

    override suspend fun readFrom(input: InputStream): CounterHistoryProto =
        try {
            CounterHistoryProto.parseFrom(input)
        } catch (exception: InvalidProtocolBufferException) {
            throw CorruptionException("Cannot parse CounterHistoryProto", exception)
        }

    override suspend fun writeTo(
        t: CounterHistoryProto,
        output: OutputStream,
    ) {
        t.writeTo(output)
    }
}
