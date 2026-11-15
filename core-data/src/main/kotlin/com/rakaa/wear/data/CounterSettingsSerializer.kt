package com.rakaa.wear.data

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import com.google.protobuf.InvalidProtocolBufferException
import java.io.InputStream
import java.io.OutputStream

/** Proto DataStore serializer for [CounterSettingsProto], mirroring [SettingsSerializer]. */
object CounterSettingsSerializer : Serializer<CounterSettingsProto> {
    override val defaultValue: CounterSettingsProto = CounterSettingsProto.getDefaultInstance()

    override suspend fun readFrom(input: InputStream): CounterSettingsProto =
        try {
            CounterSettingsProto.parseFrom(input)
        } catch (exception: InvalidProtocolBufferException) {
            throw CorruptionException("Cannot parse CounterSettingsProto", exception)
        }

    override suspend fun writeTo(
        t: CounterSettingsProto,
        output: OutputStream,
    ) {
        t.writeTo(output)
    }
}
