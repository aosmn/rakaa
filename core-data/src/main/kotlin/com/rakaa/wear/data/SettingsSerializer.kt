package com.rakaa.wear.data

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import com.google.protobuf.InvalidProtocolBufferException
import java.io.InputStream
import java.io.OutputStream

/** Proto DataStore serializer for [SettingsProto], mirroring [DndStateSerializer]/[CalibrationProfileSerializer]. */
object SettingsSerializer : Serializer<SettingsProto> {
    override val defaultValue: SettingsProto = SettingsProto.getDefaultInstance()

    override suspend fun readFrom(input: InputStream): SettingsProto =
        try {
            SettingsProto.parseFrom(input)
        } catch (exception: InvalidProtocolBufferException) {
            throw CorruptionException("Cannot parse SettingsProto", exception)
        }

    override suspend fun writeTo(
        t: SettingsProto,
        output: OutputStream,
    ) {
        t.writeTo(output)
    }
}
