package com.bleudev.simplemetro.audio

import com.bleudev.simplemetro.SMetro
import com.bleudev.simplemetro.audio.AudioFileDecoder.Companion.defaultAudioFormat
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.sound.sampled.AudioSystem

internal object WavFileDecoder : AudioFileDecoder {
    override fun canDecode(input: File): Boolean {
        return input.extension == "wav"
    }

    override fun priority(): Int = 999 // If there's any more universal decoder we'll use this one, it's always better

    override fun decode(input: File, context: AudioFileDecoder.AudioContext): ShortArray {
        SMetro.LOGGER.info("Decoding $input with wav file decoder")
        val samples = AudioSystem.getAudioInputStream(input).use { source ->
            val channels = source.format.channels
            if (channels !in 1..8) {
                throw IOException("Unsupported WAV channel count: $channels")
            }
            val frameSize = channels * 2
            val targetFormat = defaultAudioFormat(channels)
            AudioSystem.getAudioInputStream(targetFormat, source).use { converted ->
                val bytes = converted.readAllBytes()
                val usableBytes = bytes.size - (bytes.size % frameSize)
                if (usableBytes == 0) throw IOException("WAV file contains no audio samples")

                val interleaved = ShortArray(usableBytes / 2)
                ByteBuffer.wrap(bytes, 0, usableBytes)
                    .order(ByteOrder.LITTLE_ENDIAN)
                    .asShortBuffer()
                    .get(interleaved)

                if (channels == 1) {
                    interleaved
                } else {
                    ShortArray(interleaved.size / channels) { frame ->
                        var sum = 0L
                        for (channel in 0 until channels) {
                            sum += interleaved[frame * channels + channel].toLong()
                        }
                        (sum / channels).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    }
                }
            }
        }
        return samples
    }

    override fun equals(other: Any?): Boolean {
        return other is WavFileDecoder
    }
}