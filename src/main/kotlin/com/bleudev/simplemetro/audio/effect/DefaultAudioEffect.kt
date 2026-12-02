package com.bleudev.simplemetro.audio.effect

import com.bleudev.simplemetro.audio.AudioFileDecoder
import net.minecraft.resources.Identifier

class DefaultAudioEffect(override val identifier: Identifier) : AudioPostEffect {
    override fun apply(bytes: ByteArray, context: AudioFileDecoder.AudioContext): ByteArray {
        return bytes
    }
}