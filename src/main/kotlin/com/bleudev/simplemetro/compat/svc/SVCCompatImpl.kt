package com.bleudev.simplemetro.compat.svc

import com.bleudev.simplemetro.SMetro
import com.bleudev.simplemetro.audio.AudioFileDecoder
import com.bleudev.simplemetro.audio.AudioFileDecoders
import com.bleudev.simplemetro.audio.effect.AudioPostEffect
import com.bleudev.simplemetro.compat.SVCCompat
import com.bleudev.simplemetro.config.SMetroInfo
import de.maxhenkel.voicechat.api.VoicechatServerApi
import de.maxhenkel.voicechat.api.audiochannel.AudioPlayer
import de.maxhenkel.voicechat.api.audiochannel.StaticAudioChannel
import net.minecraft.server.level.ServerPlayer
import java.nio.file.Files
import java.util.*
import java.util.concurrent.ConcurrentHashMap

class SVCCompatImpl(private val serverApi: VoicechatServerApi) : SVCCompat {
    override fun handleAnnouncements(player: ServerPlayer, files: List<String>,
                                     vararg postEffects: AudioPostEffect): Boolean = playFiles(serverApi, player, files, *postEffects)

    override fun stopAllAnnouncements(player: ServerPlayer) {
        activePlayers.remove(player.uuid)?.let { runCatching { it.stopPlaying() } }
    }

    override fun flushAnnouncementCache() {
        activePlayers.values.forEach { runCatching { it.stopPlaying() } }
        activePlayers.clear()
    }

    companion object {
        private const val ANNOUNCEMENTS_CATEGORY = "announcements"
    }

    private val activePlayers = ConcurrentHashMap<UUID, AudioPlayer>()

    private fun playFiles(
        svc: VoicechatServerApi,
        player: ServerPlayer,
        announcementFiles: List<String>,
        vararg postEffects: AudioPostEffect
    ): Boolean {
        if (announcementFiles.isEmpty()) return false

        val directory = SMetroInfo.announcementsDirectory.toAbsolutePath().normalize()
        val parts = ArrayList<ShortArray>(announcementFiles.size)
        for (announcementFile in announcementFiles) {
            SMetro.LOGGER.info("Attemping to play: $announcementFile")
            val audioFile = directory.resolve(announcementFile).normalize()
            if (audioFile.parent != directory || !Files.isRegularFile(audioFile)) return false
            try {
                parts.add(AudioFileDecoders.decodeShort(audioFile.toFile(), AudioFileDecoder.AudioContext.SERVER, *postEffects))
            } catch (exception: Exception) {
                SMetro.LOGGER.warn("Could not load station announcement '{}'", audioFile, exception)
                return false
            }
        }

        val sampleCount = parts.sumOf { it.size }
        if (sampleCount == 0) return false
        val samples = ShortArray(sampleCount)
        var sampleOffset = 0
        for (part in parts) {
            part.copyInto(samples, sampleOffset)
            sampleOffset += part.size
        }

        val connection = svc.getConnectionOf(player.gameProfile.id) ?: return false
        val channel: StaticAudioChannel = svc.createStaticAudioChannel(UUID.randomUUID()) ?: return false
        channel.addTarget(connection)
        channel.category = ANNOUNCEMENTS_CATEGORY

        val encoder = try {
            svc.createEncoder()
        } catch (exception: Exception) {
            channel.clearTargets()
            SMetro.LOGGER.warn("Could not create Simple Voice Chat encoder", exception)
            return false
        }

        var startedPlayer: AudioPlayer? = null
        return try {
            val audioPlayer = svc.createAudioPlayer(channel, encoder, samples)
            startedPlayer = audioPlayer
            audioPlayer.setOnStopped {
                activePlayers.remove(player.uuid, audioPlayer)
                runCatching { encoder.close() }
                channel.clearTargets()
            }
            activePlayers.put(player.uuid, audioPlayer)?.let { previous ->
                runCatching { previous.stopPlaying() }
            }
            audioPlayer.startPlaying()
            true
        } catch (exception: Exception) {
            SMetro.LOGGER.warn("Could not play station announcement sequence {}", announcementFiles, exception)
            startedPlayer?.let {
                activePlayers.remove(player.uuid, it)
                runCatching { it.stopPlaying() }
            }
            runCatching { encoder.close() }
            channel.clearTargets()
            false
        }
    }
}