package com.clashprojects.acoustiq.library

import java.util.Locale

/**
 * Normalizes raw Android storage paths (`/storage/emulated/0/...`, `/storage/<UUID>/...`)
 * into clean human-readable volume labels for folder navigation.
 */
object StorageVolumeResolver {

    private val externalVolumeRegex = Regex("""^/storage/([0-9A-Fa-f]{4}-[0-9A-Fa-f]{4})(?:/(.*))?$""")

    fun resolveDisplayPath(rawPath: String): String {
        val clean = rawPath.trimEnd('/')
        if (clean.isEmpty()) return "Internal Storage"
        if (clean == "/storage/emulated/0" || clean == "/sdcard") return "Internal Storage"
        if (clean.startsWith("/storage/emulated/0/")) {
            val rel = clean.removePrefix("/storage/emulated/0/")
            return "Internal Storage / $rel"
        }
        if (clean.startsWith("/sdcard/")) {
            val rel = clean.removePrefix("/sdcard/")
            return "Internal Storage / $rel"
        }
        externalVolumeRegex.matchEntire(clean)?.let { m ->
            val rel = m.groupValues[2]
            return if (rel.isBlank()) "External Storage" else "External Storage / $rel"
        }
        if (clean.lowercase(Locale.US).contains("usb") || clean.lowercase(Locale.US).contains("otg")) {
            return "USB Storage / ${clean.substringAfterLast('/')}"
        }
        return clean.substringAfterLast('/').ifBlank { clean }
    }

    fun resolveFolderTitle(folder: AudioFolder): String {
        val path = folder.path.trimEnd('/')
        return when {
            path == "/storage/emulated/0" || path == "/sdcard" -> "Internal Storage"
            externalVolumeRegex.matches(path) && path.count { it == '/' } == 2 -> "External Storage"
            else -> folder.displayName
        }
    }
}
