package com.clashprojects.acoustiq.forensics

import kotlin.math.abs
import kotlin.math.roundToInt

data class DuplicateItem(
    val info: FlacInfo,
    val isAcoustiqPick: Boolean,
    val isUserKept: Boolean,
    val reason: String,
    val qualityTitle: String,
    val advantages: List<String> = emptyList(),
    val disadvantages: List<String> = emptyList(),
)

data class DuplicateGroup(
    val key: String,
    val title: String,
    val artist: String,
    val items: List<DuplicateItem>,
    val wastedMb: Float,
    val isMd5Identical: Boolean = false,
    val isAllFake: Boolean = false,
    val acoustiqPickPath: String,
    val userKeepPath: String,
) {
    fun withUserSelection(targetPath: String): DuplicateGroup {
        val updatedItems = items.map { item ->
            item.copy(isUserKept = item.info.filePath == targetPath)
        }
        var newWasted = 0.0
        for (item in updatedItems) {
            if (!item.isUserKept) newWasted += item.info.fileSizeMb
        }
        return copy(
            items = updatedItems,
            wastedMb = ((newWasted * 100.0).roundToInt() / 100.0).toFloat(),
            userKeepPath = targetPath,
        )
    }
}

/**
 * 2-stage duplicate detector (pure Kotlin, zero Android dependencies):
 * 1. Exact bit-identical `STREAMINFO` MD5 hash matching.
 * 2. Normalized metadata matching clustered within `<= 4.0s` duration tolerance to prevent
 *    false positives across Studio vs Live/Extended editions.
 */
object DuplicateDetector {

    private val NOISE_TAG_REGEX = Regex(
        """[\(\[\{](official\s*(audio|video|lyric\s*video)?|audio|remastered|remaster)[\)\]\}]""",
    )
    private val FEAT_REGEX = Regex("""\b(feat\.?|ft\.?)\b.*""")
    private val PUNCT_REGEX = Regex("""[^\w\s]""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")
    private val FLAC_EXT_REGEX = Regex("""\.flac$""", RegexOption.IGNORE_CASE)

    fun normalize(text: String): String {
        if (text.isEmpty()) return ""
        var t = text.lowercase().trim()
        t = NOISE_TAG_REGEX.replace(t, "")
        t = FEAT_REGEX.replace(t, "")
        t = PUNCT_REGEX.replace(t, "")
        return MULTI_SPACE_REGEX.replace(t, " ").trim()
    }

    fun findDuplicates(tracks: List<FlacInfo>): List<DuplicateGroup> {
        val validTracks = tracks.filter { it.error == null }
        val result = mutableListOf<DuplicateGroup>()
        val processedPaths = HashSet<String>()

        // Stage 1: Exact FLAC STREAMINFO MD5 match
        val md5Map = LinkedHashMap<String, MutableList<FlacInfo>>()
        for (track in validTracks) {
            val md5 = track.audioMd5
            if (!md5.isNullOrEmpty() && md5.length == 32) {
                md5Map.getOrPut(md5) { mutableListOf() }.add(track)
            }
        }
        for ((md5, list) in md5Map) {
            if (list.size > 1) {
                result += buildGroup(key = "md5_$md5", list = list, isMd5 = true)
                for (t in list) processedPaths.add(t.filePath)
            }
        }

        // Stage 2: Normalized metadata + duration tolerance clustering (<= 4.0s)
        val metaMap = LinkedHashMap<String, MutableList<FlacInfo>>()
        for (track in validTracks) {
            if (track.filePath in processedPaths) continue

            val normArtist = normalize(track.artist)
            val normTitle = normalize(track.title)

            val key = if (normTitle.isNotEmpty() && normArtist.isNotEmpty() && normArtist != "unknown artist") {
                "$normArtist - $normTitle"
            } else {
                normalize(FLAC_EXT_REGEX.replace(track.fileName, ""))
            }
            metaMap.getOrPut(key) { mutableListOf() }.add(track)
        }

        for ((key, list) in metaMap) {
            if (list.size <= 1) continue

            val clusters = mutableListOf<MutableList<FlacInfo>>()
            for (track in list) {
                var placed = false
                for (cluster in clusters) {
                    val ref = cluster.first()
                    val durationDiff = abs(track.durationSec - ref.durationSec)
                    if (track.durationSec > 0.0 && ref.durationSec > 0.0 && durationDiff <= 4.0) {
                        cluster.add(track)
                        placed = true
                        break
                    }
                }
                if (!placed) {
                    clusters.add(mutableListOf(track))
                }
            }

            clusters.forEachIndexed { idx, cluster ->
                if (cluster.size > 1) {
                    val groupKey = if (clusters.size > 1) "${key}_cluster$idx" else key
                    result += buildGroup(key = groupKey, list = cluster, isMd5 = false)
                }
            }
        }

        return result
    }

    private fun calculateVectorScore(t: FlacInfo, isMd5: Boolean, smallestFile: FlacInfo?): Double {
        var score = 0.0

        // 1. Lossless Purity (0 - 1000 base pts)
        score += if (t.status != ForensicStatus.UNTESTED && t.score > 0) {
            t.score * 10.0
        } else {
            500.0
        }

        // 2. Bit depth
        score += when {
            t.bitDepth >= 24 -> 150.0
            t.bitDepth >= 20 -> 50.0
            else -> 0.0
        }

        // 3. Sample rate
        score += when {
            t.sampleRate >= 88200 -> 150.0
            t.sampleRate >= 48000 -> 30.0
            else -> 0.0
        }

        // 4. Embedded metadata
        if (t.hasLyrics) score += 60.0
        if (t.hasCover) score += 40.0

        // 5. Compression efficiency
        score += if (isMd5 && smallestFile != null && t.filePath == smallestFile.filePath) {
            80.0
        } else {
            t.bitrateKbps / 100.0
        }

        return score
    }

    private fun buildGroup(
        key: String,
        list: List<FlacInfo>,
        isMd5: Boolean,
    ): DuplicateGroup {
        val smallestInMd5 = if (isMd5 && list.isNotEmpty()) {
            list.minByOrNull { it.fileSizeMb }
        } else {
            null
        }
        val firstSize = list.firstOrNull()?.fileSizeMb ?: 0f
        val allSameSize = isMd5 && list.all { abs(it.fileSizeMb - firstSize) < 0.05f }

        val sorted = list
            .map { track -> track to calculateVectorScore(track, isMd5, smallestInMd5) }
            .sortedWith { a, b ->
                val diff = b.second.compareTo(a.second)
                if (abs(b.second - a.second) > 0.001 && diff != 0) diff
                else a.first.fileSizeMb.compareTo(b.first.fileSizeMb)
            }
            .map { it.first }

        val best = sorted.first()
        val allFake = list.all { it.status == ForensicStatus.FAKE || (it.score in 1..49) }

        val items = ArrayList<DuplicateItem>(sorted.size)
        var wasted = 0.0

        sorted.forEachIndexed { index, item ->
            val isPick = index == 0
            if (!isPick) wasted += item.fileSizeMb

            val qualityTitle = when {
                item.status == ForensicStatus.FAKE || (item.score in 1..49) -> "Lossy Transcode"
                item.bitDepth >= 24 || item.sampleRate >= 88200 -> "Lossless Studio Master"
                else -> "Lossless CD Quality"
            }

            val otherTracks = sorted.filter { it.filePath != item.filePath }
            val otherLacksLyrics = otherTracks.any { !it.hasLyrics }

            val advantages = buildList {
                if (isPick) {
                    if (isMd5) {
                        if (allSameSize) {
                            add("Bit-identical audio waveform (MD5 match)")
                            add("Primary collection master")
                        } else {
                            val diff = if (otherTracks.isNotEmpty()) otherTracks.first().fileSizeMb - item.fileSizeMb else 0f
                            if (diff > 0.05f) add("Saves ${formatOneDecimal(diff)} MB with identical waveform")
                            add("100% bit-identical stream")
                        }
                    } else {
                        if (item.hasLyrics && otherLacksLyrics) add("Contains Synced Lyrics (.lrc)")
                        if (item.score >= 80 && otherTracks.any { it.score in 1..49 }) {
                            add("Genuine Lossless (${item.score}% purity)")
                        }
                        val maxOtherBitDepth = otherTracks.maxOfOrNull { it.bitDepth } ?: 0
                        if (item.bitDepth > maxOtherBitDepth) add("${item.bitDepth}-bit Studio Master container")
                        val maxOtherRate = otherTracks.maxOfOrNull { it.sampleRate } ?: 0
                        if (item.sampleRate > maxOtherRate) {
                            add("${formatOneDecimal(item.sampleRate / 1000f)} kHz High-Res sampling")
                        }
                        if (item.hasCover && otherTracks.any { !it.hasCover }) add("High-Res embedded artwork")
                    }
                }
            }

            val disadvantages = buildList {
                if (!isPick) {
                    if (isMd5) {
                        if (allSameSize) {
                            add("Bit-identical clone of primary file")
                            add("${formatOneDecimal(item.fileSizeMb)} MB redundant storage")
                        } else {
                            val extra = item.fileSizeMb - best.fileSizeMb
                            if (extra > 0.05f) add("Uses ${formatOneDecimal(extra)} MB extra storage")
                            add("Redundant bit-identical audio")
                        }
                    } else {
                        if (!item.hasLyrics && best.hasLyrics) add("Missing Synced Lyrics (.lrc)")
                        if (item.score in 1 until best.score) add("Lower purity (${item.score}% vs ${best.score}%)")
                        if (item.bitDepth < best.bitDepth) add("Lower bit depth (${item.bitDepth}-bit vs ${best.bitDepth}-bit)")
                        if (item.sampleRate < best.sampleRate) {
                            add("Lower sample rate (${formatOneDecimal(item.sampleRate / 1000f)}k vs ${formatOneDecimal(best.sampleRate / 1000f)}k)")
                        }
                        if (!item.hasCover && best.hasCover) add("Missing album artwork")
                    }
                }
            }

            val reason = when {
                isPick && isMd5 -> {
                    if (allSameSize) "Primary library master · 100% bit-identical"
                    else {
                        val diff = if (otherTracks.isNotEmpty()) otherTracks.first().fileSizeMb - item.fileSizeMb else 0f
                        if (diff > 0.05f) "Saves ${formatOneDecimal(diff)} MB · 100% bit-identical"
                        else "Optimal compression · 100% bit-identical"
                    }
                }
                isPick && allFake -> "Space-saving transcode · Identical audio cutoff"
                isPick && item.hasLyrics && otherLacksLyrics -> "Preserves synced lyrics (.lrc) and metadata"
                isPick && item.status == ForensicStatus.GENUINE && otherTracks.any { it.status == ForensicStatus.FAKE } ->
                    "Genuine Lossless (${item.score}% purity) · Full studio harmonics"
                isPick && otherTracks.isNotEmpty() && item.bitDepth > otherTracks.first().bitDepth ->
                    "Studio Master (${item.bitDepth}-bit container)"
                isPick && otherTracks.isNotEmpty() && item.sampleRate > otherTracks.first().sampleRate ->
                    "High-Res sampling (${formatOneDecimal(item.sampleRate / 1000f)} kHz)"
                isPick -> "Highest quality master and metadata"
                isMd5 -> {
                    if (allSameSize) "Bit-identical clone (${formatOneDecimal(item.fileSizeMb)} MB redundant)"
                    else {
                        val extra = item.fileSizeMb - best.fileSizeMb
                        if (extra > 0.05f) "Bit-identical clone · ${formatOneDecimal(extra)} MB extra storage"
                        else "Bit-identical clone (${formatOneDecimal(item.fileSizeMb)} MB redundant)"
                    }
                }
                !item.hasLyrics && best.hasLyrics -> "Missing synced lyrics (.lrc)"
                item.score in 1 until best.score -> "Lower purity (${item.score}% vs ${best.score}%) · Lossy transcode"
                best.bitDepth > item.bitDepth -> "Lower bit depth (${item.bitDepth}-bit vs ${best.bitDepth}-bit)"
                best.sampleRate > item.sampleRate ->
                    "Lower sample rate (${formatOneDecimal(item.sampleRate / 1000f)}k vs ${formatOneDecimal(best.sampleRate / 1000f)}k)"
                else -> "Redundant copy (${formatOneDecimal(item.fileSizeMb)} MB redundant)"
            }

            items += DuplicateItem(
                info = item,
                isAcoustiqPick = isPick,
                isUserKept = isPick,
                reason = reason,
                qualityTitle = qualityTitle,
                advantages = advantages,
                disadvantages = disadvantages,
            )
        }

        return DuplicateGroup(
            key = key,
            title = best.title.ifEmpty { best.fileName },
            artist = best.artist.ifEmpty { "Unknown Artist" },
            items = items,
            wastedMb = ((wasted * 100.0).roundToInt() / 100.0).toFloat(),
            isMd5Identical = isMd5,
            isAllFake = allFake,
            acoustiqPickPath = best.filePath,
            userKeepPath = best.filePath,
        )
    }

    private fun formatOneDecimal(value: Float): String {
        val tenths = (value * 10f).roundToInt()
        val whole = tenths / 10
        val frac = abs(tenths % 10)
        return "$whole.$frac"
    }
}
