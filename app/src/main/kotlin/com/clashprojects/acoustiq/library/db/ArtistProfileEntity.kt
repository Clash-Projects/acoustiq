package com.clashprojects.acoustiq.library.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "artist_profiles")
data class ArtistProfileEntity(
    @PrimaryKey
    @ColumnInfo(name = "artist_key")
    val artistKey: String,
    @ColumnInfo(name = "display_name")
    val displayName: String,
    @ColumnInfo(name = "custom_image_uri")
    val customImageUri: String? = null,
    @ColumnInfo(name = "bio")
    val bio: String = "",
)

@Dao
interface ArtistProfileDao {
    @Query("SELECT * FROM artist_profiles")
    fun observeAll(): Flow<List<ArtistProfileEntity>>

    @Upsert
    suspend fun upsert(profile: ArtistProfileEntity)
}
