package com.bleudev.simplemetro.audio.effect

import com.bleudev.simplemetro.audio.AudioFileDecoder
import com.bleudev.simplemetro.audio.AudioPostEffects
import io.netty.buffer.ByteBuf
import net.minecraft.network.codec.StreamCodec
import net.minecraft.resources.Identifier

interface AudioPostEffect {
    val identifier: Identifier
    fun apply(bytes: ByteArray, context: AudioFileDecoder.AudioContext): ByteArray

    companion object {
        val STREAM_CODEC: StreamCodec<ByteBuf, AudioPostEffect> = StreamCodec.composite(
            Identifier.STREAM_CODEC, AudioPostEffect::identifier,
            AudioPostEffects::getOrDefault,
        )
    }
}