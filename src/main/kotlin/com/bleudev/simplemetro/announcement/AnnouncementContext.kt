package com.bleudev.simplemetro.announcement

import com.bleudev.simplemetro.config.SMetroInfo
import com.bleudev.simplemetro.config.obj.MetroStation

internal data class AnnouncementContext(val type: Type, val transferLines: List<Int>) {
    val isArrive: Boolean = type == Type.ARRIVE

    enum class Type { ARRIVE, NEXT }

    companion object {
        fun fromStation(type: Type, info: SMetroInfo, station: MetroStation): AnnouncementContext {
            val transfers = station.transfers.toHashSet()
            val lines = info.lines
            val result = hashSetOf<Int>()
            for ((id, _, _, stations) in lines) {
                for (station in stations) {
                    if (station in transfers) {
                        transfers -= station
                        result += id
                    }
                    if (transfers.isEmpty()) break
                }
                if (transfers.isEmpty()) break
            }
            return AnnouncementContext(type, result.toList())
        }
    }
}