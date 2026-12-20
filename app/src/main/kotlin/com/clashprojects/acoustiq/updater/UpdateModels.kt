package com.clashprojects.acoustiq.updater

import java.util.Locale

enum class UpdateChannel(val label: String) {
    STABLE("Stable"),
    NIGHTLY("Nightly"),
}

data class ReleaseInfo(
    val tag: String,
    val version: String,
    val body: String,
    val htmlUrl: String,
    val isPrerelease: Boolean,
    val apkName: String?,
    val apkUrl: String?,
    val apkSizeBytes: Long,
    val expectedSha256: String?,
)

sealed interface UpdateStatus {
    data object Idle : UpdateStatus
    data object Checking : UpdateStatus
    data object UpToDate : UpdateStatus
    data class Available(val release: ReleaseInfo) : UpdateStatus
    data class Downloading(val release: ReleaseInfo, val fraction: Float, val bytesRead: Long, val totalBytes: Long) : UpdateStatus
    data class Ready(val release: ReleaseInfo, val filePath: String) : UpdateStatus
    data class Failed(val message: String, val release: ReleaseInfo? = null) : UpdateStatus
}

/**
 * Pure Kotlin helpers for GitHub release filtering, version comparison, and changelog formatting.
 */
object UpdateHelpers {

    private val VERSION_PART_REGEX = Regex("""(\d+)""")
    private val SHA256_REGEX = Regex("""\b([a-fA-F0-9]{64})\b""")

    fun normalizeVersion(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V")

    /**
     * Returns positive if [candidate] is newer than [current], 0 if equal, negative if older.
     * Pre-release tags (e.g. `1.2.0-nightly`) sort below their matching stable release (`1.2.0`).
     */
    fun compareVersions(candidate: String, current: String): Int {
        val candNorm = normalizeVersion(candidate)
        val currNorm = normalizeVersion(current)
        val candCore = VERSION_PART_REGEX.findAll(candNorm.substringBefore('-')).map { it.value.toIntOrNull() ?: 0 }.toList()
        val currCore = VERSION_PART_REGEX.findAll(currNorm.substringBefore('-')).map { it.value.toIntOrNull() ?: 0 }.toList()

        val maxLen = maxOf(candCore.size, currCore.size)
        for (i in 0 until maxLen) {
            val a = candCore.getOrElse(i) { 0 }
            val b = currCore.getOrElse(i) { 0 }
            if (a != b) return a.compareTo(b)
        }
        val candPre = candNorm.contains('-')
        val currPre = currNorm.contains('-')
        return when {
            candPre == currPre -> candNorm.compareTo(currNorm, ignoreCase = true)
            candPre -> -1
            else -> 1
        }
    }

    fun selectReleaseForChannel(
        releases: List<ReleaseInfo>,
        channel: UpdateChannel,
    ): ReleaseInfo? = when (channel) {
        UpdateChannel.STABLE -> releases.firstOrNull { !it.isPrerelease }
        UpdateChannel.NIGHTLY -> releases.firstOrNull()
    }

    fun extractSha256FromText(text: String): String? =
        SHA256_REGEX.find(text)?.groupValues?.getOrNull(1)?.lowercase(Locale.US)

    fun parseBulletLines(markdown: String, maxLines: Int = 6): List<String> {
        if (markdown.isBlank()) return emptyList()
        return markdown.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("<!--") && !it.startsWith("```") }
            .map { line ->
                line.removePrefix("- ")
                    .removePrefix("* ")
                    .removePrefix("+ ")
                    .replace("**", "")
                    .replace("`", "")
                    .trim()
            }
            .filter { it.isNotEmpty() && SHA256_REGEX.matchEntire(it) == null }
            .take(maxLines)
            .toList()
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MB", mb)
    }
}
