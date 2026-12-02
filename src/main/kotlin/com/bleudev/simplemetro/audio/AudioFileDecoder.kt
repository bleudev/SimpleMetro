package com.bleudev.simplemetro.audio

import java.io.File
import javax.sound.sampled.AudioFormat

interface AudioFileDecoder {
    fun canDecode(input: File): Boolean
    fun priority(): Int
    fun decode(input: File, context: AudioContext): ByteArray

    enum class AudioContext(val channels: Int) {
        CLIENT(channels = 2),
        SERVER(channels = 1);
    }

    companion object {
        internal const val SAMPLE_RATE = 48_000

        internal fun defaultAudioFormat(channels: Int) = AudioFormat(
            AudioFormat.Encoding.PCM_SIGNED,
            SAMPLE_RATE.toFloat(),
            16,
            channels,
            channels * 2,
            48_000f,
            false,
        )
    }
}