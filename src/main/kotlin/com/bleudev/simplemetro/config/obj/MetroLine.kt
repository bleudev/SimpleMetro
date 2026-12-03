package com.bleudev.simplemetro.config.obj

import io.netty.buffer.ByteBuf
import kotlinx.serialization.Serializable
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec

@Serializable
data class MetroLine(val id: Int, var name: String, var color: Int, var stations: List<Int>, var announcements: Announcements = Announcements(), var looped: Boolean = false) {
    val stationsWithLoop: List<Int> get() {
        val st = stations.toList()
        if (looped && st.size >= 4) {
            // Check for second iteration
            val i = 1 + st.drop(1).indexOf(st.first())
            val st1 = if (i > 0) {
                st.subList(0, i).toMutableList()
            } else {
                st.toMutableList()
            }
            st1.addAll(st)
            return st1
        }
        else {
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
            ByteBufCodecs.BOOL, MetroLine::looped,
            ::MetroLine
        )
    }
}