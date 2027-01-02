package com.clashprojects.acoustiq.library

import android.content.Context
import android.net.Uri
import com.clashprojects.acoustiq.library.db.ArtistProfileEntity
import com.clashprojects.acoustiq.library.db.LibraryDatabase
import com.clashprojects.acoustiq.library.db.TagOverrideMerger
import com.clashprojects.acoustiq.library.db.TrackTagOverrideEntity
import com.clashprojects.acoustiq.ui.theme.ThemePreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

data class ArtistProfile(
    val artistKey: String,
    val displayName: String,
    val customImageUri: String? = null,
    val bio: String = "",
)

/**
 * Unified single entry point for library data consumed by playback and UI layers.
 */
class LibraryRepository private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val database = LibraryDatabase.getInstance(appContext)
    private val trackDao = database.audioTrackDao()
    private val playlistDao = database.playlistDao()
    private val artistProfileDao = database.artistProfileDao()
    private val tagOverrideDao = database.trackTagOverrideDao()

    private val indexer = MediaStoreIndexer(appContext, trackDao)
    private val playlistRepo = PlaylistRepository(playlistDao, trackDao)
    private val stagingRepo = StagingAreaRepository(appContext) {
        triggerScan()
    }

    val tagOverrides: Flow<Map<Long, TrackTagOverrideEntity>> =
        tagOverrideDao.observeAll().map { rows -> rows.associateBy { it.trackId } }

    val tracks: Flow<List<AudioTrack>> = combine(
        trackDao.observeAllTracks(),
        tagOverrides,
    ) { entities, overrides ->
        entities.map { entity ->
            val domain = entity.toDomain()
            TagOverrideMerger.merge(domain, overrides[domain.id])
        }
    }

    val likedTracks: Flow<List<AudioTrack>> =
        trackDao.observeLikedTracks().map { entities -> entities.map { it.toDomain() } }

    val artistProfiles: Flow<Map<String, ArtistProfile>> =
        artistProfileDao.observeAll().map { rows ->
            rows.associate { row ->
                row.artistKey to ArtistProfile(
                    artistKey = row.artistKey,
                    displayName = row.displayName,
                    customImageUri = row.customImageUri,
                    bio = row.bio,
                )
            }
        }

    val scanState: StateFlow<ScanState> = indexer.scanState

    val folderTree: Flow<List<AudioFolder>> =
        tracks.map { list -> FolderTreeBuilder.build(list) }

    val playlists: Flow<List<Playlist>> = playlistRepo.observePlaylists()

    val safTreeUris: StateFlow<List<Uri>> = stagingRepo.treeUris

    suspend fun findTrack(id: Long): AudioTrack? = withContext(Dispatchers.IO) {
        val raw = trackDao.findById(id)?.toDomain() ?: return@withContext null
        TagOverrideMerger.merge(raw, tagOverrideDao.findByTrackId(id))
    }

    suspend fun findRawTrack(id: Long): AudioTrack? = withContext(Dispatchers.IO) {
        trackDao.findById(id)?.toDomain()
    }

    suspend fun findTagOverride(trackId: Long): TrackTagOverrideEntity? = withContext(Dispatchers.IO) {
        tagOverrideDao.findByTrackId(trackId)
    }

    suspend fun hasTagOverride(trackId: Long): Boolean = withContext(Dispatchers.IO) {
        tagOverrideDao.findByTrackId(trackId)?.isEmpty == false
    }

    suspend fun saveManualTagOverrides(
        trackId: Long,
        title: String,
        artist: String,
        album: String,
        albumArtist: String,
        genre: String,
        year: Int,
        trackNumber: Int,
    ): Boolean = withContext(Dispatchers.IO) {
        val raw = trackDao.findById(trackId)?.toDomain() ?: return@withContext false
        val merged = TagOverrideMerger.buildManualUpdate(
            rawTrack = raw,
            title = title,
            artist = artist,
            album = album,
            albumArtist = albumArtist,
            genre = genre,
            year = year,
            trackNumber = trackNumber,
        )
        if (merged == null) {
            tagOverrideDao.deleteForTrack(trackId)
        } else {
            tagOverrideDao.upsert(merged)
        }
        true
    }

    suspend fun saveBlankTagOverrides(
        trackId: Long,
        title: String? = null,
        artist: String? = null,
        album: String? = null,
        albumArtist: String? = null,
        genre: String? = null,
        year: Int = 0,
        trackNumber: Int = 0,
    ): Boolean = withContext(Dispatchers.IO) {
        val raw = trackDao.findById(trackId)?.toDomain() ?: return@withContext false
        val existing = tagOverrideDao.findByTrackId(trackId)
        val merged = TagOverrideMerger.buildBlankOnlyUpdate(
            track = raw,
            existing = existing,
            newTitle = title,
            newArtist = artist,
            newAlbum = album,
            newAlbumArtist = albumArtist,
            newGenre = genre,
            newYear = year,
            newTrackNumber = trackNumber,
        ) ?: return@withContext false
        tagOverrideDao.upsert(merged)
        true
    }

    suspend fun clearTagOverrides(trackId: Long) = withContext(Dispatchers.IO) {
        tagOverrideDao.deleteForTrack(trackId)
    }

    fun hasAudioPermission(): Boolean = indexer.hasAudioPermission()

    fun requiredAudioPermission(): String = MediaStoreIndexer.requiredAudioPermission()

    fun triggerScan() {
        indexer.triggerScan()
    }

    suspend fun scanNow(): ScanState = indexer.scanNow()

    fun addSafUri(uri: Uri) = stagingRepo.addTreeUri(uri)

    fun removeSafUri(uri: Uri) = stagingRepo.removeTreeUri(uri)

    fun observeTracksByFolder(folderPath: String): Flow<List<AudioTrack>> =
        trackDao.observeTracksByFolder(folderPath).map { entities -> entities.map { it.toDomain() } }

    fun observePlaylistTracks(playlistId: Long): Flow<List<AudioTrack>> =
        playlistRepo.observePlaylistTracks(playlistId)

    suspend fun setTrackLiked(trackId: Long, liked: Boolean) = withContext(Dispatchers.IO) {
        trackDao.setLiked(trackId, liked)
    }

    suspend fun updateTrackDurationIfMissing(trackId: Long, durationMs: Long) = withContext(Dispatchers.IO) {
        if (durationMs > 0L) {
            trackDao.updateDurationIfMissing(trackId, durationMs)
        }
    }

    suspend fun recordListenStats(
        trackId: Long,
        deltaMs: Long,
        incrementPlayCount: Boolean,
        playedAtMs: Long = System.currentTimeMillis(),
    ) = withContext(Dispatchers.IO) {
        if (deltaMs <= 0L && !incrementPlayCount) return@withContext
        trackDao.recordListenStats(
            trackId = trackId,
            deltaMs = deltaMs.coerceAtLeast(0L),
            playIncrement = if (incrementPlayCount) 1 else 0,
            playedAtMs = playedAtMs,
        )
    }

    suspend fun recordTrackSkip(
        trackId: Long,
        playedAtMs: Long = System.currentTimeMillis(),
    ) = withContext(Dispatchers.IO) {
        trackDao.recordSkip(trackId = trackId, playedAtMs = playedAtMs)
    }

    suspend fun saveArtistProfile(
        artistKey: String,
        displayName: String,
        customImageUri: String?,
        bio: String,
    ) = withContext(Dispatchers.IO) {
        artistProfileDao.upsert(
            ArtistProfileEntity(
                artistKey = artistKey,
                displayName = displayName.trim(),
                customImageUri = customImageUri?.takeIf { it.isNotBlank() },
                bio = bio.trim(),
            )
        )
    }

    suspend fun deleteTrackFromLibrary(track: AudioTrack): Boolean = withContext(Dispatchers.IO) {
        var deleted = false
        if (track.filePath.isNotBlank() && !track.filePath.startsWith("content://")) {
            deleted = runCatching { File(track.filePath).delete() }.getOrDefault(false)
        }
        if (!deleted && track.uri.startsWith("content://")) {
            deleted = runCatching {
                appContext.contentResolver.delete(Uri.parse(track.uri), null, null) > 0
            }.getOrDefault(false)
        }
        if (deleted) {
            trackDao.deleteByIds(listOf(track.id))
        }
        deleted
    }

    suspend fun createPlaylist(name: String): Long = playlistRepo.createPlaylist(name)

    suspend fun renamePlaylist(id: Long, name: String) = playlistRepo.renamePlaylist(id, name)

    suspend fun updatePlaylistMetadata(
        id: Long,
        name: String,
        description: String,
        coverUri: String?,
    ) = playlistRepo.updatePlaylistMetadata(id, name, description, coverUri)

    suspend fun deletePlaylist(id: Long) = playlistRepo.deletePlaylist(id)

    suspend fun addTracksToPlaylist(playlistId: Long, trackIds: List<Long>) =
        playlistRepo.addTracks(playlistId, trackIds)

    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) =
        playlistRepo.removeTrack(playlistId, trackId)

    suspend fun reorderPlaylistTrack(playlistId: Long, trackId: Long, newPosition: Int) =
        playlistRepo.reorderTrack(playlistId, trackId, newPosition)

    suspend fun importM3uFile(file: File, playlistName: String? = null): Pair<Long, Int> =
        playlistRepo.importM3uFile(file, playlistName)

    suspend fun importM3uContent(
        content: String,
        baseDir: String?,
        playlistName: String,
    ): Pair<Long, Int> = playlistRepo.importM3uContent(content, baseDir, playlistName)

    suspend fun writeBackup(uri: Uri) = withContext(Dispatchers.IO) {
        fun ref(track: AudioTrack) = LibraryBackup.FileRef(track.filePath, track.fileSizeBytes)
        val allTracks = tracks.first()
        val tracksById = allTracks.associateBy { it.id }
        val touched = allTracks.filter { it.isLiked || it.playCount > 0 || it.skipCount > 0 || it.totalListenedMs > 0L }
        val savedOverrides = tagOverrides.first().values.mapNotNull { ov ->
            if (ov.isEmpty) return@mapNotNull null
            val track = tracksById[ov.trackId] ?: return@mapNotNull null
            LibraryBackup.TagOverrideEntry(
                file = ref(track),
                title = ov.title,
                artist = ov.artist,
                album = ov.album,
                albumArtist = ov.albumArtist,
                genre = ov.genre,
                year = ov.year,
                trackNumber = ov.trackNumber,
                manualFields = ov.manualFields,
            )
        }
        val themePrefs = ThemePreferences(appContext)
        val backup = LibraryBackup(
            tracks = touched.map {
                LibraryBackup.TrackEntry(ref(it), it.isLiked, it.playCount, it.totalListenedMs, it.skipCount, it.lastPlayedAtMs)
            },
            playlists = playlists.first().map { list ->
                LibraryBackup.PlaylistEntry(list.name, list.description, observePlaylistTracks(list.id).first().map(::ref))
            },
            artists = artistProfiles.first().values.toList(),
            settings = LibraryBackup.SettingsSnapshot(
                appearance = themePrefs.exportSnapshot(),
                appSettings = LibraryBackup.dumpPrefs(appContext, PREFS_APP_SETTINGS),
                playerLayout = LibraryBackup.dumpPrefs(appContext, PREFS_PLAYER_LAYOUT),
                dsp = LibraryBackup.dumpPrefs(appContext, PREFS_DSP),
            ),
            tagOverrides = savedOverrides,
        )
        // "wt" also shortens a longer file that is being replaced.
        val output = appContext.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("No access to $uri")
        output.bufferedWriter().use { it.write(backup.toJson()) }
    }

    /** Result of restoring a backup: matched track count, total files in backup, and whether settings were restored. */
    data class RestoreSummary(val foundTracks: Int, val totalTracks: Int, val restoredSettings: Boolean)

    /** Merges a backup into this library and restores saved settings/presets/EQ when present. */
    suspend fun restoreBackup(uri: Uri): RestoreSummary = withContext(Dispatchers.IO + NonCancellable) {
        val input = appContext.contentResolver.openInputStream(uri) ?: throw IOException("No access to $uri")
        val backup = LibraryBackup.fromJson(input.bufferedReader().use { it.readText() })
        val matcher = BackupMatcher(tracks.first())
        for (entry in backup.tracks) {
            val track = matcher.find(entry.file) ?: continue
            trackDao.mergeStats(track.id, entry.liked, entry.plays, entry.listenedMs, entry.skips, entry.lastPlayedAtMs)
        }
        val nowMs = System.currentTimeMillis()
        for (ov in backup.tagOverrides) {
            val track = matcher.find(ov.file) ?: continue
            val entity = TrackTagOverrideEntity(
                trackId = track.id,
                title = ov.title,
                artist = ov.artist,
                album = ov.album,
                albumArtist = ov.albumArtist,
                genre = ov.genre,
                year = ov.year,
                trackNumber = ov.trackNumber,
                manualFields = ov.manualFields,
                updatedAtMs = nowMs,
            )
            if (!entity.isEmpty) {
                tagOverrideDao.upsert(entity)
            }
        }
        val existing = playlists.first().associate { it.name to it.id }.toMutableMap()
        for (list in backup.playlists) {
            val ids = list.files.mapNotNull { matcher.find(it)?.id }
            if (ids.isEmpty() && list.files.isNotEmpty()) continue
            val id = existing[list.name.trim()] ?: createPlaylist(list.name).also { newId ->
                existing[list.name.trim()] = newId
                if (list.description.isNotBlank()) updatePlaylistMetadata(newId, list.name, list.description, coverUri = null)
            }
            addTracksToPlaylist(id, ids)
        }
        val known = artistProfiles.first()
        for (artist in backup.artists) {
            if (artist.artistKey !in known) saveArtistProfile(artist.artistKey, artist.displayName, null, artist.bio)
        }
        val snap = backup.settings
        val restoredSettings = snap != null
        if (snap != null) {
            ThemePreferences(appContext).importSnapshot(snap.appearance)
            LibraryBackup.restorePrefs(appContext, PREFS_APP_SETTINGS, snap.appSettings)
            LibraryBackup.restorePrefs(appContext, PREFS_PLAYER_LAYOUT, snap.playerLayout)
            LibraryBackup.restorePrefs(appContext, PREFS_DSP, snap.dsp)
        }
        val files = (
            backup.tracks.map { it.file } +
                backup.playlists.flatMap { it.files } +
                backup.tagOverrides.map { it.file }
            ).distinct()
        RestoreSummary(files.count { matcher.find(it) != null }, files.size, restoredSettings)
    }

    companion object {
        private const val PREFS_APP_SETTINGS = "acoustiq_settings"
        private const val PREFS_PLAYER_LAYOUT = "acoustiq_player_layout"
        private const val PREFS_DSP = "acoustiq_dsp_prefs"

        @Volatile
        private var instance: LibraryRepository? = null

        fun getInstance(context: Context): LibraryRepository {
            return instance ?: synchronized(this) {
                instance ?: LibraryRepository(context).also { instance = it }
            }
        }
    }
}
