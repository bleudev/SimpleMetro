package com.bleudev.simplemetro.audio.effect

import com.bleudev.simplemetro.audio.AudioFileDecoder
import net.minecraft.resources.Identifier
import kotlin.math.*

internal class AudioTelephoneEffect(override val identifier: Identifier) : AudioPostEffect {
    private class State {
        var z1 = 0.0
        var z2 = 0.0
    }

    private class Biquad(
        private val b0: Double,
        private val b1: Double,
        private val b2: Double,
        private val a1: Double,
        private val a2: Double,
    ) {
        fun process(input: Double, state: State): Double {
            val output = b0 * input + state.z1

            state.z1 = b1 * input - a1 * output + state.z2
            state.z2 = b2 * input - a2 * output

            return output
        }

        companion object {
            fun create(
                cutoff: Double,
                sampleRate: Double,
                highPass: Boolean,
            ): Biquad {
                val omega = 2.0 * PI * cutoff / sampleRate
                val c = cos(omega)
                val s = sin(omega)
                val alpha = s / (2.0 * (1.0 / sqrt(2.0)))

                val b0: Double
                val b1: Double
                val b2: Double

                if (highPass) {
                    b0 = (1.0 + c) / 2.0
                    b1 = -(1.0 + c)
                    b2 = (1.0 + c) / 2.0
                } else {
                    b0 = (1.0 - c) / 2.0
                    b1 = 1.0 - c
                    b2 = (1.0 - c) / 2.0
                }

                val a0 = 1.0 + alpha
                val a1 = -2.0 * c
                val a2 = 1.0 - alpha

                return Biquad(
                    b0 / a0,
                    b1 / a0,
                    b2 / a0,
                    a1 / a0,
                    a2 / a0,
                )
            }
        }
    }
    override fun apply(bytes: ByteArray, context: AudioFileDecoder.AudioContext): ByteArray {
        val channels = context.channels
        require(channels in 1..2)
        require(bytes.size % (channels * 2) == 0)

        val highPass = Biquad.create(LOW_CUTOFF, SAMPLE_RATE, true)
        val lowPass = Biquad.create(HIGH_CUTOFF, SAMPLE_RATE, false)

        // Each channel needs independent filter state.
        val highStates = Array(channels) { State() }
        val lowStates = Array(channels) { State() }

        val output = bytes.copyOf()

        for (frame in 0 until bytes.size / (channels * 2)) {
            for (channel in 0 until channels) {
                val offset = (frame * channels + channel) * 2

                // Read signed 16-bit little-endian PCM.
                val sample = (
                        (bytes[offset].toInt() and 0xFF) or
                                (bytes[offset + 1].toInt() shl 8)
                        ).toShort()

                var value = sample.toInt() / 32768.0

                value = highPass.process(value, highStates[channel])
                value = lowPass.process(value, lowStates[channel])

                val result = (value * 32768.0)
                    .roundToInt()
                    .coerceIn(-32768, 32767)

                // Write signed 16-bit little-endian PCM.
                output[offset] = result.toByte()
                output[offset + 1] = (result shr 8).toByte()
            }
        }

        return output
    }

    companion object {
        private const val SAMPLE_RATE = 48_000.0
        private const val LOW_CUTOFF = 300.0
        private const val HIGH_CUTOFF = 3_400.0
    }
}