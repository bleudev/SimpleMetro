package com.bleudev.simplemetro.util

import com.bleudev.simplemetro.audio.AudioFileDecoders
import com.bleudev.simplemetro.config.SMetroInfo.Companion.announcementsDirectory
import java.nio.file.Files

internal class SuggestionContextImpl(override val announcementFiles: List<String> = listOf()) : SuggestionContext {
    companion object {
        fun create(): SuggestionContext {
            val dir = announcementsDirectory
            val annFiles = arrayListOf<String>()
            if (!Files.exists(dir)) {
                Files.createDirectories(dir)
            }
            for (path in Files.walk(dir)) {
                val f = path.toFile()
                if (f.isFile && AudioFileDecoders.canDecode(f)) {
                    annFiles.add(f.toRelativeString(dir.toFile()))
                }
            }

            return SuggestionContextImpl(annFiles.toList())
        }
    }
}