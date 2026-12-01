package com.clashprojects.acoustiq.library

/**
 * In-memory directory node built from indexed [AudioTrack] paths.
 *
 * Uses [String] URIs so tree construction and sorting remain 100% pure Kotlin.
 */
data class AudioFolder(
    val path: String,
    val displayName: String,
    val trackCount: Int,
    val totalTrackCount: Int = trackCount,
    val artworkUri: String? = null,
    val subFolders: List<AudioFolder> = emptyList(),
)

/**
 * Builds a clean hierarchical folder tree from indexed [AudioTrack] entries without I/O.
 *
 * Empty single-child path prefixes (such as `/storage/emulated/0`) are collapsed so users
 * land directly on folders that actually contain audio or branch into audio subfolders.
 */
object FolderTreeBuilder {

    private class MutableNode(
        val path: String,
        val name: String,
        var directTrackCount: Int = 0,
        var artworkUri: String? = null,
        val children: LinkedHashMap<String, MutableNode> = linkedMapOf(),
    )

    fun build(tracks: List<AudioTrack>): List<AudioFolder> {
        if (tracks.isEmpty()) return emptyList()

        val root = MutableNode(path = "", name = "")

        for (track in tracks) {
            val cleanFolder = normalizeFolderPath(track.folderPath)
            if (cleanFolder.isBlank()) continue

            val segments = cleanFolder.trimStart('/').split('/').filter { it.isNotEmpty() }
            if (segments.isEmpty()) continue

            var current = root
            val pathAcc = StringBuilder(if (cleanFolder.startsWith("/")) "/" else "")

            segments.forEachIndexed { index, segment ->
                if (index > 0 || pathAcc.isEmpty() || !pathAcc.endsWith("/")) {
                    if (pathAcc.isNotEmpty() && !pathAcc.endsWith("/")) pathAcc.append('/')
                }
                pathAcc.append(segment)
                val fullPath = pathAcc.toString()
                current = current.children.getOrPut(segment) {
                    MutableNode(path = fullPath, name = segment)
                }
            }

            current.directTrackCount += 1
            if (current.artworkUri == null) {
                current.artworkUri = track.artworkUri
            }
        }

        return root.children.values
            .flatMap { compressAndFreeze(it) }
            .sortedBy { it.displayName.lowercase() }
    }

    private fun compressAndFreeze(node: MutableNode): List<AudioFolder> {
        val frozenChildren = node.children.values
            .flatMap { compressAndFreeze(it) }
            .sortedBy { it.displayName.lowercase() }

        // Collapse boilerplate empty single-child ancestors (/storage -> /emulated -> /0).
        if (node.directTrackCount == 0 && frozenChildren.size == 1) {
            return frozenChildren
        }

        // Skip empty nodes with zero audio descendants.
        val totalCount = node.directTrackCount + frozenChildren.sumOf { it.totalTrackCount }
        if (totalCount == 0) return emptyList()

        val fallbackArtwork = node.artworkUri ?: frozenChildren.firstNotNullOfOrNull { it.artworkUri }

        return listOf(
            AudioFolder(
                path = node.path,
                displayName = node.name.ifBlank { node.path },
                trackCount = node.directTrackCount,
                totalTrackCount = totalCount,
                artworkUri = fallbackArtwork,
                subFolders = frozenChildren,
            )
        )
    }

    internal fun normalizeFolderPath(path: String): String {
        return path.replace('\\', '/').trim().trimEnd('/')
    }
}
