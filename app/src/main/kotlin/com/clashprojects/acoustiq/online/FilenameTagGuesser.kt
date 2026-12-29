package com.clashprojects.acoustiq.online

import com.clashprojects.acoustiq.library.AudioTrack

data class GuessedTags(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val trackNumber: Int? = null,
) {
    val isEmpty: Boolean
        get() = title == null && artist == null && album == null && trackNumber == null
}

/**
 * Pure offline helper that guesses blank metadata fields from paths like
 * `Artist/Album/01 - Title.flac` or `02. Artist - Title.mp3`.
 * Never suggests replacements for fields that already hold real tags.
 */
object FilenameTagGuesser {
    private val GENERIC_FOLDERS = setOf(
        "music", "download", "downloads", "audio", "songs", "songsss",
        "0", "emulated", "storage", "internal storage", "sd card", "new folder",
    )

    private val TRACK_AND_DASH = Regex("""^(\d{1,3})\s*[-._)]\s*(.+)$""")
    private val ARTIST_TITLE_SPLIT = Regex("""^(.+?)\s+-\s+(.+)$""")
    private val DISC_PREFIX = Regex("""^\d{1,2}\s*[-._]\s*(\d{1,2})\s*[-._)]\s*(.+)$""")

    fun guessForTrack(track: AudioTrack): GuessedTags {
        val raw = guessFromPath(track.filePath)
        val hasTitle = track.title.isNotBlank() && !isFilenameLike(track.title, track.filePath)
        val hasArtist = track.artist.isNotBlank() && !track.artist.equals("Unknown Artist", ignoreCase = true)
        val hasAlbum = track.album.isNotBlank() && !track.album.equals("Unknown Album", ignoreCase = true)
        val hasTrackNo = track.trackNumber > 0
        return GuessedTags(
            title = if (!hasTitle) raw.title else null,
            artist = if (!hasArtist) raw.artist else null,
            album = if (!hasAlbum) raw.album else null,
            trackNumber = if (!hasTrackNo) raw.trackNumber else null,
        )
    }

    fun guessFromPath(filePath: String): GuessedTags {
        val normalized = filePath.replace('\\', '/').trim()
        if (normalized.isEmpty() || normalized.startsWith("content://")) return GuessedTags()
        val segments = normalized.split('/').filter { it.isNotBlank() }
        val fileName = segments.lastOrNull() ?: return GuessedTags()
        val stem = fileName.substringBeforeLast('.', fileName).trim()
        if (stem.isEmpty()) return GuessedTags()

        var trackNo: Int? = null
        var rest = stem
        DISC_PREFIX.matchEntire(rest)?.let { m ->
            trackNo = m.groupValues[1].toIntOrNull()?.takeIf { it in 1..999 }
            rest = m.groupValues[2].trim()
        } ?: TRACK_AND_DASH.matchEntire(rest)?.let { m ->
            trackNo = m.groupValues[1].toIntOrNull()?.takeIf { it in 1..999 }
            rest = m.groupValues[2].trim()
        }

        var artist: String? = null
        var title: String? = rest.ifBlank { null }
        ARTIST_TITLE_SPLIT.matchEntire(rest)?.let { m ->
            val left = m.groupValues[1].trim()
            val right = m.groupValues[2].trim()
            if (left.isNotEmpty() && right.isNotEmpty()) {
                artist = left
                title = right
            }
        }

        val parentDir = segments.getOrNull(segments.lastIndex - 1)?.trim()
        val grandParentDir = segments.getOrNull(segments.lastIndex - 2)?.trim()

        val album = parentDir?.takeIf { !isGenericFolder(it) }?.let(::stripYearSuffix)
        if (artist == null && album != null && grandParentDir != null && !isGenericFolder(grandParentDir)) {
            artist = grandParentDir
        }

        return GuessedTags(
            title = title?.replace('_', ' ')?.trim()?.ifBlank { null },
            artist = artist?.replace('_', ' ')?.trim()?.ifBlank { null },
            album = album?.replace('_', ' ')?.trim()?.ifBlank { null },
            trackNumber = trackNo,
        )
    }

    private fun isGenericFolder(name: String): Boolean =
        name.trim().lowercase() in GENERIC_FOLDERS

    private fun stripYearSuffix(albumName: String): String =
        albumName.replace(Regex("""\s*[\[(](19|20)\d{2}[\])]\s*$"""), "").trim()

    private fun isFilenameLike(title: String, filePath: String): Boolean {
        val stem = filePath.replace('\\', '/').substringAfterLast('/').substringBeforeLast('.')
        return title.trim().equals(stem.trim(), ignoreCase = true)
    }
}
