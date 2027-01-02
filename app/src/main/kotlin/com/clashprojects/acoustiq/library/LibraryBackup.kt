package com.clashprojects.acoustiq.library

import android.content.Context
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Everything a rescan cannot bring back: likes, history, playlists, artist notes, settings, presets, and EQ. */
data class LibraryBackup(
    val tracks: List<TrackEntry>,
    val playlists: List<PlaylistEntry>,
    val artists: List<ArtistProfile>,
    val settings: SettingsSnapshot? = null,
    val tagOverrides: List<TagOverrideEntry> = emptyList(),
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

    data class TagOverrideEntry(
        val file: FileRef,
        val title: String? = null,
        val artist: String? = null,
        val album: String? = null,
        val albumArtist: String? = null,
        val genre: String? = null,
        val year: Int = 0,
        val trackNumber: Int = 0,
        val manualFields: Int = 0,
    )

    data class PlaylistEntry(val name: String, val description: String, val files: List<FileRef>)

    /** Type-preserving snapshots of appearance, app settings, player layout/presets, and DSP preferences. */
    data class SettingsSnapshot(
        val appearance: Map<String, Any> = emptyMap(),
        val appSettings: Map<String, Any> = emptyMap(),
        val playerLayout: Map<String, Any> = emptyMap(),
        val dsp: Map<String, Any> = emptyMap(),
    )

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
        .put(
            "tagOverrides",
            tagOverrides.toJsonArray { ov ->
                ov.file.toJson()
                    .apply {
                        ov.title?.let { put("title", it) }
                        ov.artist?.let { put("artist", it) }
                        ov.album?.let { put("album", it) }
                        ov.albumArtist?.let { put("albumArtist", it) }
                        ov.genre?.let { put("genre", it) }
                    }
                    .put("year", ov.year)
                    .put("trackNumber", ov.trackNumber)
                    .put("manualFields", ov.manualFields)
            },
        )
        .apply {
            settings?.let { snap ->
                put(
                    "settings",
                    JSONObject()
                        .put("appearance", encodeTypedMap(snap.appearance))
                        .put("appSettings", encodeTypedMap(snap.appSettings))
                        .put("playerLayout", encodeTypedMap(snap.playerLayout))
                        .put("dsp", encodeTypedMap(snap.dsp)),
                )
            }
        }
        .toString()

    companion object {
        private const val FORMAT = "acoustiq-library"
        private const val VERSION = 3

        /** @throws IllegalArgumentException with a message for the user when [text] is not a backup. */
        fun fromJson(text: String): LibraryBackup = try {
            val root = JSONObject(text)
            require(root.optString("format") == FORMAT) { "This file is not an AcoustiQ backup" }
            require(root.optInt("version") <= VERSION) { "This backup needs a newer version of AcoustiQ" }
            val settingsObj = root.optJSONObject("settings")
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
                settings = settingsObj?.let { s ->
                    SettingsSnapshot(
                        appearance = decodeTypedMap(s.optJSONObject("appearance")),
                        appSettings = decodeTypedMap(s.optJSONObject("appSettings")),
                        playerLayout = decodeTypedMap(s.optJSONObject("playerLayout")),
                        dsp = decodeTypedMap(s.optJSONObject("dsp")),
                    )
                },
                tagOverrides = root.objects("tagOverrides").map { o ->
                    TagOverrideEntry(
                        file = o.toFileRef(),
                        title = o.optNullableString("title"),
                        artist = o.optNullableString("artist"),
                        album = o.optNullableString("album"),
                        albumArtist = o.optNullableString("albumArtist"),
                        genre = o.optNullableString("genre"),
                        year = o.optInt("year").coerceAtLeast(0),
                        trackNumber = o.optInt("trackNumber").coerceAtLeast(0),
                        manualFields = o.optInt("manualFields").coerceAtLeast(0),
                    )
                },
            )
        } catch (e: JSONException) {
            throw IllegalArgumentException("This file is not an AcoustiQ backup", e)
        }

        fun dumpPrefs(context: Context, prefsName: String): Map<String, Any> {
            val raw = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE).all
            return buildMap {
                for ((key, value) in raw) {
                    if (value != null) put(key, if (value is Set<*>) value.filterIsInstance<String>().toSet() else value)
                }
            }
        }

        fun restorePrefs(context: Context, prefsName: String, values: Map<String, Any>) {
            if (values.isEmpty()) return
            val editor = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE).edit()
            for ((key, value) in values) {
                when (value) {
                    is Boolean -> editor.putBoolean(key, value)
                    is Int -> editor.putInt(key, value)
                    is Long -> editor.putLong(key, value)
                    is Float -> editor.putFloat(key, value)
                    is String -> editor.putString(key, value)
                    is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
                }
            }
            // Synchronous commit guarantees reloaded preference flows see the restored values immediately.
            editor.commit()
        }

        internal fun encodeTypedMap(map: Map<String, Any>): JSONObject = JSONObject().also { obj ->
            for ((key, value) in map) {
                val entry = JSONObject()
                when (value) {
                    is Boolean -> entry.put("t", "b").put("v", value)
                    is Int -> entry.put("t", "i").put("v", value)
                    is Long -> entry.put("t", "l").put("v", value)
                    is Float -> entry.put("t", "f").put("v", value.toDouble())
                    is String -> entry.put("t", "s").put("v", value)
                    is Set<*> -> entry.put("t", "ss").put("v", JSONArray(value.filterIsInstance<String>()))
                    else -> continue
                }
                obj.put(key, entry)
            }
        }

        internal fun decodeTypedMap(obj: JSONObject?): Map<String, Any> {
            if (obj == null) return emptyMap()
            return buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val entry = obj.optJSONObject(key) ?: continue
                    when (entry.optString("t")) {
                        "b" -> put(key, entry.optBoolean("v"))
                        "i" -> put(key, entry.optInt("v"))
                        "l" -> put(key, entry.optLong("v"))
                        "f" -> put(key, entry.optDouble("v").toFloat())
                        "s" -> put(key, entry.optString("v"))
                        "ss" -> {
                            val arr = entry.optJSONArray("v") ?: continue
                            val set = buildSet {
                                for (i in 0 until arr.length()) add(arr.optString(i))
                            }
                            put(key, set)
                        }
                    }
                }
            }
        }

        private fun FileRef.toJson() = JSONObject().put("path", path).put("size", size)
        private fun JSONObject.toFileRef() = FileRef(optString("path"), optLong("size"))
        private fun JSONObject.optNullableString(name: String): String? =
            if (has(name) && !isNull(name)) optString(name) else null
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
