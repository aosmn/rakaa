package com.rakaa.wear.data

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import com.google.protobuf.InvalidProtocolBufferException
import java.io.InputStream
import java.io.OutputStream

/**
 * Proto DataStore serializer for [HistoryProto], mirroring
 * [SettingsSerializer]/[CalibrationProfileSerializer]/[DndStateSerializer].
 */
object HistorySerializer : Serializer<HistoryProto> {
    override val defaultValue: HistoryProto = HistoryProto.getDefaultInstance()

    override suspend fun readFrom(input: InputStream): HistoryProto =
        try {
            HistoryProto.parseFrom(input)
        } catch (exception: InvalidProtocolBufferException) {
            throw CorruptionException("Cannot parse HistoryProto", exception)
        }

    override suspend fun writeTo(
        t: HistoryProto,
        output: OutputStream,
    ) {
        t.writeTo(output)
    }
}
