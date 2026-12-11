package com.clashprojects.acoustiq.library.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class PlaylistSummaryRow(
    @ColumnInfo(name = "id") val id: Long,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "cover_uri") val coverUri: String?,
    @ColumnInfo(name = "description") val description: String,
    @ColumnInfo(name = "track_count") val trackCount: Int,
)

@Dao
interface PlaylistDao {

    @Query("SELECT * FROM playlists ORDER BY updated_at DESC, id DESC")
    fun observeAllPlaylists(): Flow<List<PlaylistEntity>>

    @Query(
        """
        SELECT p.id, p.name, p.created_at, p.updated_at, p.cover_uri, p.description, COUNT(pt.track_id) AS track_count
        FROM playlists p
        LEFT JOIN playlist_tracks pt ON p.id = pt.playlist_id
        GROUP BY p.id
        ORDER BY p.updated_at DESC, p.id DESC
        """
    )
    fun observePlaylistSummaries(): Flow<List<PlaylistSummaryRow>>

    @Query(
        """
        SELECT t.* FROM audio_tracks t
        INNER JOIN playlist_tracks pt ON t.id = pt.track_id
        WHERE pt.playlist_id = :playlistId
        ORDER BY pt.position ASC
        """
    )
    fun observePlaylistTracks(playlistId: Long): Flow<List<AudioTrackEntity>>

    @Query("SELECT * FROM playlist_tracks WHERE playlist_id = :playlistId ORDER BY position ASC")
    suspend fun getPlaylistTrackRefs(playlistId: Long): List<PlaylistTrackEntity>

    @Insert
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name, updated_at = :updatedAt WHERE id = :id")
    suspend fun updatePlaylistName(id: Long, name: String, updatedAt: Long)

    @Query("UPDATE playlists SET name = :name, description = :description, cover_uri = :coverUri, updated_at = :updatedAt WHERE id = :id")
    suspend fun updatePlaylistMetadata(
        id: Long,
        name: String,
        description: String,
        coverUri: String?,
        updatedAt: Long,
    )

    @Query("UPDATE playlists SET updated_at = :updatedAt WHERE id = :id")
    suspend fun touchPlaylist(id: Long, updatedAt: Long)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: Long)

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_tracks WHERE playlist_id = :playlistId")
    suspend fun getMaxPosition(playlistId: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPlaylistTracks(items: List<PlaylistTrackEntity>)

    @Query("DELETE FROM playlist_tracks WHERE playlist_id = :playlistId AND track_id = :trackId")
    suspend fun deletePlaylistTrack(playlistId: Long, trackId: Long)

    @Query("UPDATE playlist_tracks SET position = :position WHERE playlist_id = :playlistId AND track_id = :trackId")
    suspend fun updateTrackPosition(playlistId: Long, trackId: Long, position: Int)

    @Transaction
    suspend fun createPlaylist(name: String, nowSeconds: Long = System.currentTimeMillis() / 1000L): Long {
        return insertPlaylist(
            PlaylistEntity(
                name = name.trim(),
                createdAt = nowSeconds,
                updatedAt = nowSeconds,
            )
        )
    }

    @Transaction
    suspend fun renamePlaylist(id: Long, name: String, nowSeconds: Long = System.currentTimeMillis() / 1000L) {
        updatePlaylistName(id = id, name = name.trim(), updatedAt = nowSeconds)
    }

    @Transaction
    suspend fun addTracksToPlaylist(
        playlistId: Long,
        trackIds: List<Long>,
        nowSeconds: Long = System.currentTimeMillis() / 1000L,
    ) {
        if (trackIds.isEmpty()) return
        val existingIds = getPlaylistTrackRefs(playlistId).mapTo(HashSet()) { it.trackId }
        var nextPos = getMaxPosition(playlistId) + 1
        val newEntries = trackIds
            .distinct()
            .filterNot { it in existingIds }
            .map { trackId ->
                PlaylistTrackEntity(
                    playlistId = playlistId,
                    trackId = trackId,
                    position = nextPos++,
                )
            }
        if (newEntries.isNotEmpty()) {
            insertPlaylistTracks(newEntries)
            touchPlaylist(playlistId, nowSeconds)
        }
    }

    @Transaction
    suspend fun removeTrackFromPlaylist(
        playlistId: Long,
        trackId: Long,
        nowSeconds: Long = System.currentTimeMillis() / 1000L,
    ) {
        deletePlaylistTrack(playlistId, trackId)
        val remaining = getPlaylistTrackRefs(playlistId)
        remaining.forEachIndexed { index, entry ->
            if (entry.position != index) {
                updateTrackPosition(playlistId, entry.trackId, index)
            }
        }
        touchPlaylist(playlistId, nowSeconds)
    }

    @Transaction
    suspend fun reorderTrack(
        playlistId: Long,
        trackId: Long,
        newPosition: Int,
        nowSeconds: Long = System.currentTimeMillis() / 1000L,
    ) {
        val ordered = getPlaylistTrackRefs(playlistId).toMutableList()
        val currentIdx = ordered.indexOfFirst { it.trackId == trackId }
        if (currentIdx == -1) return

        val clampedTarget = newPosition.coerceIn(0, ordered.lastIndex)
        if (currentIdx == clampedTarget) return

        val moved = ordered.removeAt(currentIdx)
        ordered.add(clampedTarget, moved)

        ordered.forEachIndexed { index, entry ->
            if (entry.position != index) {
                updateTrackPosition(playlistId, entry.trackId, index)
            }
        }
        touchPlaylist(playlistId, nowSeconds)
    }
}
