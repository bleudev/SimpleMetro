package com.bleudev.simplemetro.announcement

import com.bleudev.simplemetro.audio.effect.AudioPostEffect
import com.bleudev.simplemetro.compat.ModCompat
import net.minecraft.server.level.ServerPlayer
import java.util.*
import java.util.concurrent.ConcurrentHashMap

object AnnouncementTransportState {
    private val SVCPlayers = ConcurrentHashMap.newKeySet<UUID>()

    fun updateSVCPlayers(players: Collection<UUID>) {
        if (!ModCompat.SVC.present) return
        SVCPlayers.clear()
        SVCPlayers.addAll(players)
    }

    fun canPlayFor(playerId: UUID): Boolean = ModCompat.SVC.present && playerId in SVCPlayers

    fun playWithSVC(player: ServerPlayer, announcementFiles: List<String>,
                    vararg postEffects: AudioPostEffect): Boolean {
        if (announcementFiles.isEmpty()) return false
        if (!canPlayFor(player.uuid) || !ModCompat.SVC.present) return false
        return runCatching { ModCompat.SVC.get().handleAnnouncements(player, announcementFiles, *postEffects) }.getOrDefault(false)
    }

    fun stop(player: ServerPlayer) {
        if (ModCompat.SVC.present) {
            runCatching { ModCompat.SVC.get().stopAllAnnouncements(player) }
        }
    }

    fun reset() {
        ModCompat.SVC { flushAnnouncementCache() }
        ModCompat.SVC.reset()
        SVCPlayers.clear()
    }
}
