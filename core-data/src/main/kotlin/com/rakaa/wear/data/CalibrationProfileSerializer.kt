package com.rakaa.wear.data

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import com.google.protobuf.InvalidProtocolBufferException
import java.io.InputStream
import java.io.OutputStream

/** Proto DataStore serializer for [CalibrationProfileProto], mirroring [DndStateSerializer]. */
object CalibrationProfileSerializer : Serializer<CalibrationProfileProto> {
    override val defaultValue: CalibrationProfileProto = CalibrationProfileProto.getDefaultInstance()

    override suspend fun readFrom(input: InputStream): CalibrationProfileProto =
        try {
            CalibrationProfileProto.parseFrom(input)
        } catch (exception: InvalidProtocolBufferException) {
            throw CorruptionException("Cannot parse CalibrationProfileProto", exception)
        }

    override suspend fun writeTo(
        t: CalibrationProfileProto,
        output: OutputStream,
    ) {
        t.writeTo(output)
    }
}
