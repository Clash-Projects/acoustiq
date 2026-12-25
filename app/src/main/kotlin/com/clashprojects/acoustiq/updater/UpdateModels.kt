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
    val sha256AssetUrl: String? = null,
)

sealed interface ReleaseNoteLine {
    data class Heading(val text: String) : ReleaseNoteLine
    data class Bullet(val text: String) : ReleaseNoteLine
    data class Paragraph(val text: String) : ReleaseNoteLine
}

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
        val candPre = candNorm.substringAfter('-', "")
        val currPre = currNorm.substringAfter('-', "")
        return when {
            candPre.isEmpty() && currPre.isEmpty() -> 0
            candPre.isEmpty() -> 1
            currPre.isEmpty() -> -1
            else -> comparePrerelease(candPre, currPre)
        }
    }

    private fun comparePrerelease(a: String, b: String): Int {
        val aParts = a.split('.', '-', '_')
        val bParts = b.split('.', '-', '_')
        val count = maxOf(aParts.size, bParts.size)
        for (i in 0 until count) {
            val pa = aParts.getOrNull(i) ?: return -1
            val pb = bParts.getOrNull(i) ?: return 1
            val na = pa.toLongOrNull()
            val nb = pb.toLongOrNull()
            val cmp = when {
                na != null && nb != null -> na.compareTo(nb)
                na != null -> -1
                nb != null -> 1
                else -> pa.compareTo(pb, ignoreCase = true)
            }
            if (cmp != 0) return cmp
        }
        return 0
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

    fun parseReleaseNotes(markdown: String): List<ReleaseNoteLine> {
        if (markdown.isBlank()) return emptyList()
        val result = mutableListOf<ReleaseNoteLine>()
        var inCodeFence = false
        markdown.lineSequence().forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.startsWith("```")) {
                inCodeFence = !inCodeFence
                return@forEach
            }
            if (inCodeFence || trimmed.isEmpty() || trimmed.startsWith("<!--")) return@forEach
            if (trimmed == "---" || trimmed == "***") return@forEach
            if (SHA256_REGEX.matchEntire(trimmed) != null) return@forEach

            when {
                trimmed.startsWith("#") -> {
                    val heading = trimmed.trimStart('#').trim().replace("**", "").replace("`", "")
                    if (heading.isNotEmpty()) result += ReleaseNoteLine.Heading(heading)
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("+ ") -> {
                    val text = trimmed.drop(2).replace("`", "").trim()
                    if (text.isNotEmpty()) result += ReleaseNoteLine.Bullet(text)
                }
                else -> {
                    val text = trimmed.replace("`", "").trim()
                    if (text.isNotEmpty()) result += ReleaseNoteLine.Paragraph(text)
                }
            }
        }
        return result
    }

    fun parseBulletLines(markdown: String, maxLines: Int = 6): List<String> =
        parseReleaseNotes(markdown)
            .filter { it !is ReleaseNoteLine.Heading }
            .map { line ->
                val raw = when (line) {
                    is ReleaseNoteLine.Bullet -> line.text
                    is ReleaseNoteLine.Paragraph -> line.text
                    is ReleaseNoteLine.Heading -> line.text
                }
                raw.replace("**", "").trim()
            }
            .filter { it.isNotEmpty() }
            .take(maxLines)

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MB", mb)
    }
}
