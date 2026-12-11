package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.library.AudioFormat
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.LibraryFormatFilter
import com.clashprojects.acoustiq.library.LibraryOrganizer
import com.clashprojects.acoustiq.library.LibrarySortOption
import com.clashprojects.acoustiq.library.StorageVolumeResolver
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryOrganizerTest {

    private fun sampleTrack(
        id: Long,
        title: String,
        artist: String = "Artist A",
        albumArtist: String = "",
        album: String = "Album One",
        trackNumber: Int = 1,
        format: AudioFormat = AudioFormat.FLAC,
        sampleRate: Int = 44100,
        bitDepth: Int = 16,
    ): AudioTrack = AudioTrack(
        id = id,
        uri = "content://media/$id",
        filePath = "/storage/emulated/0/Music/$title.${format.name.lowercase()}",
        title = title,
        artist = artist,
        albumArtist = albumArtist,
        album = album,
        trackNumber = trackNumber,
        discNumber = 1,
        durationMs = 200_000L,
        sampleRate = sampleRate,
        bitDepth = bitDepth,
        bitrateKbps = if (format.isLossless) 1000 else 320,
        format = format,
        fileSizeBytes = 10_000_000L,
        dateModified = id * 100L,
        folderPath = "/storage/emulated/0/Music",
    )

    @Test
    fun groupsAlbumsByAlbumAndEffectiveAlbumArtist() {
        val tracks = listOf(
            sampleTrack(1, "Intro", artist = "Guest Feat", albumArtist = "Main Artist", album = "LP1", trackNumber = 1),
            sampleTrack(2, "Track Two", artist = "Main Artist", albumArtist = "Main Artist", album = "LP1", trackNumber = 2, sampleRate = 96000, bitDepth = 24),
            sampleTrack(3, "Single", artist = "Other", albumArtist = "", album = "EP1", format = AudioFormat.MP3),
        )

        val albums = LibraryOrganizer.buildAlbums(tracks)
        assertEquals(2, albums.size)
        val lp1 = albums.first { it.title == "LP1" }
        assertEquals("Main Artist", lp1.albumArtist)
        assertEquals(2, lp1.trackCount)
        assertEquals(96000, lp1.maxSampleRate)
        assertEquals(24, lp1.maxBitDepth)

        val artists = LibraryOrganizer.buildArtists(tracks)
        assertEquals(2, artists.size)
    }

    @Test
    fun filtersAndSortsByQuality() {
        val tracks = listOf(
            sampleTrack(1, "MP3 Track", format = AudioFormat.MP3, sampleRate = 44100, bitDepth = 16),
            sampleTrack(2, "CD FLAC", format = AudioFormat.FLAC, sampleRate = 44100, bitDepth = 16),
            sampleTrack(3, "HiRes FLAC", format = AudioFormat.FLAC, sampleRate = 192000, bitDepth = 24),
        )

        val hiRes = LibraryOrganizer.filterTracks(tracks, LibraryFormatFilter.HI_RES_ONLY)
        assertEquals(listOf("HiRes FLAC"), hiRes.map { it.title })

        val sortedDesc = LibraryOrganizer.sortTracks(tracks, LibrarySortOption.QUALITY, ascending = false)
        assertEquals(listOf("HiRes FLAC", "CD FLAC", "MP3 Track"), sortedDesc.map { it.title })

        val health = LibraryOrganizer.computeHealth(tracks)
        assertEquals(3, health.totalCount)
        assertEquals(2, health.losslessCount)
        assertEquals(1, health.lossyCount)
        assertEquals(1, health.hiResCount)
    }

    @Test
    fun resolvesCleanStorageVolumeLabels() {
        assertEquals("Internal Storage", StorageVolumeResolver.resolveDisplayPath("/storage/emulated/0"))
        assertEquals("Internal Storage / Music/HiRes", StorageVolumeResolver.resolveDisplayPath("/storage/emulated/0/Music/HiRes"))
        assertEquals("External Storage / FLAC", StorageVolumeResolver.resolveDisplayPath("/storage/1A2B-3C4D/FLAC"))
    }
}
