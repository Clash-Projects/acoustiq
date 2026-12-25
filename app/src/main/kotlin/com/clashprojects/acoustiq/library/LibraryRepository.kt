package com.clashprojects.acoustiq.library

import android.content.Context
import android.net.Uri
import com.clashprojects.acoustiq.library.db.ArtistProfileEntity
import com.clashprojects.acoustiq.library.db.LibraryDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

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

    private val indexer = MediaStoreIndexer(appContext, trackDao)
    private val playlistRepo = PlaylistRepository(playlistDao, trackDao)
    private val stagingRepo = StagingAreaRepository(appContext) {
        triggerScan()
    }

    val tracks: Flow<List<AudioTrack>> =
        trackDao.observeAllTracks().map { entities -> entities.map { it.toDomain() } }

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

    suspend fun findTrack(id: Long): AudioTrack? = withContext(Dispatchers.IO) { trackDao.findById(id)?.toDomain() }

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

    companion object {
        @Volatile
        private var instance: LibraryRepository? = null

        fun getInstance(context: Context): LibraryRepository {
            return instance ?: synchronized(this) {
                instance ?: LibraryRepository(context).also { instance = it }
            }
        }
    }
}
