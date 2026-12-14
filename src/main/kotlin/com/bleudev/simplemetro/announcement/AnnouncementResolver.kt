package com.bleudev.simplemetro.announcement

import com.bleudev.simplemetro.audio.AudioPostEffects
import com.bleudev.simplemetro.audio.effect.AudioPostEffect
import com.bleudev.simplemetro.config.SMetroInfo
import com.bleudev.simplemetro.config.obj.Announcements
import com.bleudev.simplemetro.util.allNull
import com.bleudev.simplemetro.util.anyNull

object AnnouncementResolver {
    fun resolve(
        info: SMetroInfo,
        stationId: Int,
        lineId: Int?,
        type: Announcements.AnnouncementType,
    ): Pair<List<String>, List<AudioPostEffect>> {
        val station = info.stations.firstOrNull { it.id == stationId } ?: return emptyList<String>() to listOf()
        val line = lineId?.let { id -> info.lines.firstOrNull { it.id == id } }
            ?: info.lines.singleOrNull { stationId in it.stations }

        var stationAnnouncements = station.announcements.get(type)
        if (stationAnnouncements.anyNull()) {
            line?.announcements?.let {
                stationAnnouncements = it.get(type, stationAnnouncements)
            }
        }

        if (stationAnnouncements.allNull()) {
            return emptyList<String>() to listOf()
        }
        val statusAnnouncement = station.announcements.statuses[station.status]
            ?: line?.announcements?.statuses?.get(station.status)

        val effects = arrayListOf<AudioPostEffect>()
        for (e in station.announcements.postEffects) {
            AudioPostEffects.getOrNull(e)?.let {
                effects.add(it)
            }
        }
        if (line != null) {
            for (e in line.announcements.postEffects) {
                AudioPostEffects.getOrNull(e)?.let {
                    effects.add(it)
                }
            }
        }

        return if (statusAnnouncement == null) {
            stationAnnouncements.filterNotNull() to effects.toList()
        } else {
            (stationAnnouncements.filterNotNull() + statusAnnouncement) to effects.toList()
        }
    }
}
