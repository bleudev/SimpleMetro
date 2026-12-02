package com.bleudev.simplemetro.announcement.client

import com.bleudev.simplemetro.SMetro
import com.bleudev.simplemetro.announcement.AnnouncementResolver
import com.bleudev.simplemetro.audio.effect.AudioPostEffect
import com.bleudev.simplemetro.client.storage.MetroClientStorage
import com.bleudev.simplemetro.config.SMetroInfo
import com.bleudev.simplemetro.config.obj.Announcements
import com.bleudev.simplemetro.util.isModOnServer
import net.fabricmc.api.EnvType
import net.fabricmc.api.Environment
import net.minecraft.client.Minecraft
import net.minecraft.resources.Identifier
import java.nio.file.Files
import java.nio.file.Path

@Environment(EnvType.CLIENT)
object StationAnnouncementClient {
    private var activeSound: AnnouncementSoundInstance? = null

    fun play(dimension: Identifier, event: MetroClientStorage.StationEvent) {
        if (!shouldPlayLocally()) return
        val stationId = when (event.type) {
            Announcements.AnnouncementType.ARRIVAL -> event.stationId
            Announcements.AnnouncementType.DEPARTURE -> event.announcementStationId
        } ?: return
        val (files, effects) = AnnouncementResolver.resolve(SMetroInfo.getInstance(dimension), stationId, event.lineId, event.type)
        playFiles(files, *effects.toTypedArray())
    }

    fun playServer(announcementIds: List<String>,
                   vararg postEffects: AudioPostEffect) {
        if (announcementIds.isEmpty()) stop() else playFiles(announcementIds, *postEffects)
    }

    fun stop() {
        activeSound?.let(Minecraft.getInstance().soundManager::stop)
        activeSound = null
    }

    private fun shouldPlayLocally(): Boolean = !isModOnServer

    private fun playFiles(announcementFiles: List<String>,
                          vararg postEffects: AudioPostEffect) {
        if (announcementFiles.isEmpty()) return

        val directory = SMetroInfo.announcementsDirectory.toAbsolutePath().normalize()
        val paths = ArrayList<Path>(announcementFiles.size)
        for ((index, file) in announcementFiles.withIndex()) {
            val file = directory.resolve(file).normalize()
            if (file.parent != directory || !Files.isRegularFile(file)) {
                SMetro.LOGGER.debug("Station announcement file is missing on the client: {}", file)
                if (index == 0) return
                continue
            }
            paths.add(file)
        }
        if (paths.isEmpty()) return

        try {
            val soundManager = Minecraft.getInstance().soundManager
            val sound = AnnouncementSoundInstance(paths, *postEffects)
            activeSound?.let(soundManager::stop)
            activeSound = sound
            soundManager.play(sound)
        } catch (exception: Exception) {
            SMetro.LOGGER.warn("Could not play station announcement sequence {}", announcementFiles, exception)
        }
    }
}
