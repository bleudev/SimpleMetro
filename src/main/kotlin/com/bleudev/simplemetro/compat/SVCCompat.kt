package com.bleudev.simplemetro.compat

import net.minecraft.server.level.ServerPlayer

interface SVCCompat {
    fun handleAnnouncements(player: ServerPlayer, files: List<String>): Boolean
    fun stopAllAnnouncements(player: ServerPlayer)
    fun flushAnnouncementCache()
}