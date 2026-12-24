package com.clashprojects.acoustiq.library

import com.clashprojects.acoustiq.library.db.AudioTrackDao
import com.clashprojects.acoustiq.library.db.PlaylistDao
import com.clashprojects.acoustiq.library.db.PlaylistSummaryRow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File

data class Playlist(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val trackCount: Int,
    val coverUri: String? = null,
    val description: String = "",
)

data class M3uEntry(
    val resolvedPath: String,
    val title: String?,
    val durationSec: Int?,
)

/**
 * Manages user playlists and `.m3u` / `.m3u8` imports.
 */
class PlaylistRepository(
    private val playlistDao: PlaylistDao,
    private val trackDao: AudioTrackDao,
) {

    fun observePlaylists(): Flow<List<Playlist>> =
        playlistDao.observePlaylistSummaries().map { rows -> rows.map { it.toDomain() } }

    fun observePlaylistTracks(playlistId: Long): Flow<List<AudioTrack>> =
        playlistDao.observePlaylistTracks(playlistId).map { entities -> entities.map { it.toDomain() } }

    suspend fun createPlaylist(name: String): Long {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Playlist name cannot be empty" }
        return playlistDao.createPlaylist(cleanName)
    }

    suspend fun renamePlaylist(id: Long, newName: String) {
        val cleanName = newName.trim()
        require(cleanName.isNotEmpty()) { "Playlist name cannot be empty" }
        playlistDao.renamePlaylist(id = id, name = cleanName)
    }

    suspend fun updatePlaylistMetadata(
        id: Long,
        newName: String,
        description: String,
        coverUri: String?,
        nowSeconds: Long = System.currentTimeMillis() / 1000L,
    ) {
        val cleanName = newName.trim()
        require(cleanName.isNotEmpty()) { "Playlist name cannot be empty" }
        playlistDao.updatePlaylistMetadata(
            id = id,
            name = cleanName,
            description = description.trim(),
            coverUri = coverUri?.takeIf { it.isNotBlank() },
            updatedAt = nowSeconds,
        )
    }

    suspend fun deletePlaylist(id: Long) {
        playlistDao.deletePlaylist(id)
    }

    suspend fun addTracks(playlistId: Long, trackIds: List<Long>) {
        playlistDao.addTracksToPlaylist(playlistId, trackIds)
    }

    suspend fun removeTrack(playlistId: Long, trackId: Long) {
        playlistDao.removeTrackFromPlaylist(playlistId, trackId)
    }

    suspend fun reorderTrack(playlistId: Long, trackId: Long, newPosition: Int) {
        playlistDao.reorderTrack(playlistId, trackId, newPosition)
    }

    /**
     * Parses an `.m3u` / `.m3u8` file and creates a playlist matching indexed tracks by file path.
     *
     * Returns `(playlistId, matchedTrackCount)`. Returns `-1L to 0` when nothing matches so we
     * never leave silent empty playlists behind.
     */
    suspend fun importM3uFile(m3uFile: File, playlistName: String? = null): Pair<Long, Int> {
        val content = m3uFile.readText(Charsets.UTF_8)
        val name = playlistName?.trim()?.takeIf { it.isNotEmpty() }
            ?: m3uFile.nameWithoutExtension.ifBlank { "Imported Playlist" }
        return importM3uContent(
            content = content,
            baseDir = m3uFile.parentFile?.absolutePath,
            playlistName = name,
        )
    }

    /**
     * Parses `.m3u` / `.m3u8` text (works for both local files and Android SAF `content://` URIs).
     * Matches tracks by canonical path first, then `parent/filename`, then unique filename.
     */
    suspend fun importM3uContent(
        content: String,
        baseDir: String?,
        playlistName: String,
    ): Pair<Long, Int> {
        val entries = M3uParser.parse(content = content, baseDir = baseDir)
        if (entries.isEmpty()) return -1L to 0

        val allTracks = trackDao.getAllTracksOnce()
        val byExactPath = allTracks.associateBy { normalizePath(it.filePath) }
        val byParentAndName = allTracks.groupBy { pathTailKey(it.filePath, segments = 2) }
        val byFileName = allTracks.groupBy { File(it.filePath.replace('\\', '/')).name.lowercase() }

        val matchedIds = entries.mapNotNull { entry ->
            val normalized = normalizePath(entry.resolvedPath)
            byExactPath[normalized]?.id
                ?: byParentAndName[pathTailKey(entry.resolvedPath, segments = 2)]
                    ?.singleOrNull()?.id
                ?: byFileName[File(entry.resolvedPath.replace('\\', '/')).name.lowercase()]
                    ?.singleOrNull()?.id
        }.distinct()

        if (matchedIds.isEmpty()) return -1L to 0

        val name = playlistName.trim().ifBlank { "Imported Playlist" }
        val playlistId = createPlaylist(name)
        addTracks(playlistId, matchedIds)
        return playlistId to matchedIds.size
    }

    private fun PlaylistSummaryRow.toDomain(): Playlist = Playlist(
        id = id,
        name = name,
        createdAt = createdAt,
        updatedAt = updatedAt,
        trackCount = trackCount,
        coverUri = coverUri,
        description = description,
    )

    private fun normalizePath(path: String): String =
        File(path.replace('\\', '/')).canonicalPathIfPossible()

    private fun pathTailKey(path: String, segments: Int): String {
        val parts = path.replace('\\', '/').split('/').filter { it.isNotBlank() }
        return parts.takeLast(segments).joinToString("/").lowercase()
    }

    private fun File.canonicalPathIfPossible(): String =
        runCatching { canonicalPath }.getOrDefault(absolutePath)
}

/**
 * Pure Kotlin `.m3u` / `.m3u8` parser (no Android dependencies).
 */
object M3uParser {
    private val EXTINF_REGEX = Regex("""^#EXTINF:\s*(-?\d+)\s*,(.*)$""")

    fun parse(content: String, baseDir: String?): List<M3uEntry> {
        if (content.isBlank()) return emptyList()

        val entries = mutableListOf<M3uEntry>()
        var pendingDuration: Int? = null
        var pendingTitle: String? = null

        val normalizedBase = baseDir?.replace('\\', '/')?.trimEnd('/')

        content.lineSequence().forEach { rawLine ->
            val line = rawLine.trim().removePrefix("\uFEFF")
            if (line.isEmpty()) return@forEach

            if (line.startsWith("#")) {
                val match = EXTINF_REGEX.matchEntire(line)
                if (match != null) {
                    pendingDuration = match.groupValues[1].toIntOrNull()?.takeIf { it >= 0 }
                    pendingTitle = match.groupValues[2].trim().ifEmpty { null }
                }
                return@forEach
            }

            val resolved = resolvePath(rawPath = line, baseDir = normalizedBase)
            entries += M3uEntry(
                resolvedPath = resolved,
                title = pendingTitle,
                durationSec = pendingDuration,
            )
            pendingDuration = null
            pendingTitle = null
        }

        return entries
    }

    internal fun resolvePath(rawPath: String, baseDir: String?): String {
        val cleaned = rawPath.replace('\\', '/').trim()
        val unescapedUri = if (cleaned.startsWith("file://", ignoreCase = true)) {
            cleaned.removePrefix("file://").removePrefix("FILE://")
        } else {
            cleaned
        }
        val decoded = if ('%' in unescapedUri) {
            runCatching {
                java.net.URLDecoder.decode(unescapedUri.replace("+", "%2B"), "UTF-8")
            }.getOrDefault(unescapedUri)
        } else {
            unescapedUri
        }

        if (decoded.startsWith("/") || decoded.contains("://")) {
            return normalizeDotSegments(decoded)
        }

        val combined = if (!baseDir.isNullOrBlank()) {
            "$baseDir/$decoded"
        } else {
            decoded
        }
        return normalizeDotSegments(combined)
    }

    private fun normalizeDotSegments(path: String): String {
        if (path.contains("://")) return path
        val isAbsolute = path.startsWith("/")
        val parts = ArrayDeque<String>()
        for (segment in path.split('/')) {
            when (segment) {
                "", "." -> Unit
                ".." -> if (parts.isNotEmpty() && parts.last() != "..") parts.removeLast() else if (!isAbsolute) parts.addLast(segment)
                else -> parts.addLast(segment)
            }
        }
        val joined = parts.joinToString("/")
        return if (isAbsolute) "/$joined" else joined
    }
}
