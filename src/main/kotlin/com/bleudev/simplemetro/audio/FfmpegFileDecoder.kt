package com.bleudev.simplemetro.audio

import com.bleudev.simplemetro.SMetro
import kotlinx.io.IOException
import java.io.File
import java.nio.file.Files
import java.time.Duration

internal class FfmpegFileDecoder(private val ffmpegPath: File, private val alwaysPrefer: Boolean = false) : AudioFileDecoder {
    override fun canDecode(input: File): Boolean {
        return true // Too risky, but hey. That's ffmpeg!
    }

    override fun priority(): Int {
        if (alwaysPrefer) return Int.MAX_VALUE // Always prefer
        return 0 // If there's better decoder, use it.
    }

    override fun decode(
        input: File,
        context: AudioFileDecoder.AudioContext
    ): ByteArray {
        SMetro.LOGGER.info("Decoding $input with ffmpeg file decoder")
        // Use FFMPEG to convert any audio file to raw file
        val output = Files.createTempFile("smetro_ffmpeg", ".raw")
        runCommand(COMMAND.format(ffmpegPath, input, output))

        // Read resulting raw file
        val bytes = Files.readAllBytes(output)

        // Delete temp file
        Files.deleteIfExists(output)

        return bytes
    }

    private fun runCommand(command: String) {
        val os = System.getProperty("os.name").lowercase()
        val builder =
        if ("win" in os)
             ProcessBuilder("cmd.exe", "/c", command) // Windows
        else ProcessBuilder("sh", "-c", command) // Unix like systems
        builder.redirectOutput(ProcessBuilder.Redirect.DISCARD)
        val p = builder.start()
        if (!p.waitFor(Duration.ofSeconds(30))) {
            p.destroyForcibly()
            throw IOException("Ffmpeg process timed out")
        }
        p.exitValue().let { code ->
            if (code != 0) {
                throw IOException("Ffmpeg failed with exit code $code")
            }
        }
    }

    override fun equals(other: Any?): Boolean {
        return other is FfmpegFileDecoder && this.ffmpegPath == other.ffmpegPath
    }

    override fun hashCode(): Int {
        return ffmpegPath.hashCode()
    }

    companion object {
        private const val COMMAND = "%s -i %s -f s16le -c:a pcm_s16le -y %s"
    }
}