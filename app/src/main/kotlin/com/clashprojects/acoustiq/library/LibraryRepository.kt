package com.clashprojects.acoustiq.library

import android.content.Context
import android.net.Uri
import com.clashprojects.acoustiq.library.db.LibraryDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import java.io.File

/**
 * Unified single entry point for library data consumed by playback and UI layers.
 */
class LibraryRepository private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val database = LibraryDatabase.getInstance(appContext)
    private val trackDao = database.audioTrackDao()
    private val playlistDao = database.playlistDao()

    private val indexer = MediaStoreIndexer(appContext, trackDao)
    private val playlistRepo = PlaylistRepository(playlistDao, trackDao)
    private val stagingRepo = StagingAreaRepository(appContext) {
        triggerScan()
    }

    val tracks: Flow<List<AudioTrack>> =
        trackDao.observeAllTracks().map { entities -> entities.map { it.toDomain() } }

    val scanState: StateFlow<ScanState> = indexer.scanState

    val folderTree: Flow<List<AudioFolder>> =
        tracks.map { list -> FolderTreeBuilder.build(list) }

    val playlists: Flow<List<Playlist>> = playlistRepo.observePlaylists()

    val safTreeUris: StateFlow<List<Uri>> = stagingRepo.treeUris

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

    suspend fun createPlaylist(name: String): Long = playlistRepo.createPlaylist(name)

    suspend fun renamePlaylist(id: Long, name: String) = playlistRepo.renamePlaylist(id, name)

    suspend fun deletePlaylist(id: Long) = playlistRepo.deletePlaylist(id)

    suspend fun addTracksToPlaylist(playlistId: Long, trackIds: List<Long>) =
        playlistRepo.addTracks(playlistId, trackIds)

    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) =
        playlistRepo.removeTrack(playlistId, trackId)

    suspend fun reorderPlaylistTrack(playlistId: Long, trackId: Long, newPosition: Int) =
        playlistRepo.reorderTrack(playlistId, trackId, newPosition)

    suspend fun importM3uFile(file: File, playlistName: String? = null): Pair<Long, Int> =
        playlistRepo.importM3uFile(file, playlistName)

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
