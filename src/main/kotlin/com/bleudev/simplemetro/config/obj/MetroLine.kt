package com.bleudev.simplemetro.config.obj

import io.netty.buffer.ByteBuf
import kotlinx.serialization.Serializable
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec

@Serializable
data class MetroLine(val id: Int, var name: String, var color: Int, var stations: List<Int>, var announcements: Announcements = Announcements()) {
    val stationsWithLoop: List<Int> get() {
        val st = stations.toList()
        if (st.size >= 4 && st.first() == st.last()) {
            val st2 = st.dropLast(1)
            val st3 = st2.toMutableList()
            st3.addAll(st2)
            return st3
        } else {
            return st
        }
    }

    companion object {
        val STREAM_CODEC: StreamCodec<RegistryFriendlyByteBuf, MetroLine> = StreamCodec.composite(
            ByteBufCodecs.INT, MetroLine::id,
            ByteBufCodecs.STRING_UTF8, MetroLine::name,
            ByteBufCodecs.INT, MetroLine::color,
            ByteBufCodecs.list<ByteBuf, Int>().apply(ByteBufCodecs.INT), MetroLine::stations,
            Announcements.STREAM_CODEC, MetroLine::announcements,
            ::MetroLine
        )
    }
}