package com.clashprojects.acoustiq.library

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Everything about the library that a rescan cannot bring back: likes, listening history, playlists, artist notes. */
data class LibraryBackup(
    val tracks: List<TrackEntry>,
    val playlists: List<PlaylistEntry>,
    val artists: List<ArtistProfile>,
) {
    /** A file as it was on the old device. Ids are useless there, so path and size identify it. */
    data class FileRef(val path: String, val size: Long)

    data class TrackEntry(
        val file: FileRef,
        val liked: Boolean,
        val plays: Int,
        val listenedMs: Long,
        val skips: Int,
        val lastPlayedAtMs: Long,
    )

    data class PlaylistEntry(val name: String, val description: String, val files: List<FileRef>)

    fun toJson(): String = JSONObject()
        .put("format", FORMAT)
        .put("version", VERSION)
        .put(
            "tracks",
            tracks.toJsonArray { entry ->
                entry.file.toJson()
                    .put("liked", entry.liked)
                    .put("plays", entry.plays)
                    .put("listenedMs", entry.listenedMs)
                    .put("skips", entry.skips)
                    .put("lastPlayedAtMs", entry.lastPlayedAtMs)
            },
        )
        .put(
            "playlists",
            playlists.toJsonArray { list ->
                JSONObject()
                    .put("name", list.name)
                    .put("description", list.description)
                    .put("files", list.files.toJsonArray { it.toJson() })
            },
        )
        .put(
            "artists",
            artists.toJsonArray { artist ->
                JSONObject().put("key", artist.artistKey).put("name", artist.displayName).put("bio", artist.bio)
            },
        )
        .toString()

    companion object {
        private const val FORMAT = "acoustiq-library"
        private const val VERSION = 1

        /** @throws IllegalArgumentException with a message for the user when [text] is not a backup. */
        fun fromJson(text: String): LibraryBackup = try {
            val root = JSONObject(text)
            require(root.optString("format") == FORMAT) { "This file is not an AcoustiQ backup" }
            require(root.optInt("version") <= VERSION) { "This backup needs a newer version of AcoustiQ" }
            LibraryBackup(
                tracks = root.objects("tracks").map { o ->
                    TrackEntry(
                        file = o.toFileRef(),
                        liked = o.optBoolean("liked"),
                        plays = o.optInt("plays").coerceAtLeast(0),
                        listenedMs = o.optLong("listenedMs").coerceAtLeast(0L),
                        skips = o.optInt("skips").coerceAtLeast(0),
                        lastPlayedAtMs = o.optLong("lastPlayedAtMs").coerceAtLeast(0L),
                    )
                },
                playlists = root.objects("playlists").map { o ->
                    PlaylistEntry(o.optString("name"), o.optString("description"), o.objects("files").map { it.toFileRef() })
                }.filter { it.name.isNotBlank() },
                artists = root.objects("artists").map { o ->
                    ArtistProfile(artistKey = o.optString("key"), displayName = o.optString("name"), bio = o.optString("bio"))
                }.filter { it.artistKey.isNotBlank() },
            )
        } catch (e: JSONException) {
            throw IllegalArgumentException("This file is not an AcoustiQ backup", e)
        }

        private fun FileRef.toJson() = JSONObject().put("path", path).put("size", size)
        private fun JSONObject.toFileRef() = FileRef(optString("path"), optLong("size"))
        private fun JSONObject.objects(name: String): List<JSONObject> {
            val array = optJSONArray(name) ?: return emptyList()
            return (0 until array.length()).mapNotNull(array::optJSONObject)
        }
        private fun <T> List<T>.toJsonArray(transform: (T) -> JSONObject) =
            JSONArray().also { array -> forEach { array.put(transform(it)) } }
    }
}

/** Finds the files of a backup in today's library, also after they moved to another folder or device. */
class BackupMatcher(library: List<AudioTrack>) {
    private val byPath = library.associateBy { it.filePath }
    private val byNameAndSize = library.groupBy { nameOf(it.filePath) to it.fileSizeBytes }

    /** The same path wins. Otherwise name and size must fit exactly one file, because a wrong match is worse than none. */
    fun find(file: LibraryBackup.FileRef): AudioTrack? =
        byPath[file.path] ?: byNameAndSize[nameOf(file.path) to file.size]?.singleOrNull()

    private fun nameOf(path: String) = path.substringAfterLast('/')
}
