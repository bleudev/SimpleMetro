package com.bleudev.simplemetro.compat

import com.bleudev.simplemetro.audio.effect.AudioPostEffect
import net.minecraft.server.level.ServerPlayer

interface SVCCompat {
    fun handleAnnouncements(player: ServerPlayer, files: List<String>,
                            vararg postEffects: AudioPostEffect): Boolean
    fun stopAllAnnouncements(player: ServerPlayer)
    fun flushAnnouncementCache()
}