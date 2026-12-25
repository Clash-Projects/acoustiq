package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.library.AudioFormat
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.LibraryCatalog
import com.clashprojects.acoustiq.library.LibraryOrganizer
import com.clashprojects.acoustiq.library.LibrarySearch
import com.clashprojects.acoustiq.library.ListeningStats
import com.clashprojects.acoustiq.library.SmartCollection
import com.clashprojects.acoustiq.library.buildGenres
import com.clashprojects.acoustiq.settings.AppSettingsPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryBrowseTest {

    private fun track(
        id: Long,
        title: String,
        artist: String,
        genre: String = "",
        plays: Int = 0,
        listenedMs: Long = 0L,
        bitDepth: Int = 16,
    ) = AudioTrack(
        id = id, uri = "content://$id", filePath = "/m/$id.flac", title = title, artist = artist, albumArtist = "",
        album = "$artist LP", trackNumber = id.toInt(), discNumber = 1, durationMs = 200_000L, sampleRate = 44_100,
        bitDepth = bitDepth, bitrateKbps = 900, format = AudioFormat.FLAC, fileSizeBytes = 1L, dateModified = id,
        folderPath = "/m", genre = genre, playCount = plays, totalListenedMs = listenedMs, lastPlayedAtMs = listenedMs,
    )

    private val tracks = listOf(
        track(1, "Glass Coast", "Halden", genre = "Electronic", plays = 2, listenedMs = 400_000L),
        track(2, "Undertow", "Halden", genre = "electronic; Ambient", bitDepth = 24),
        track(3, "Déjà Glass", "Émile Roux", genre = "Ambient", plays = 5, listenedMs = 900_000L),
        track(4, "Don't Wait", "Mara Vale"),
    )
    private val artists = LibraryOrganizer.buildArtists(tracks)
    private val albums = LibraryOrganizer.buildAlbums(tracks)
    private val genres = buildGenres(tracks)
    private val search = LibrarySearch(tracks, artists, albums, genres, emptyList())

    @Test
    fun searchIgnoresAccentsAndApostrophesAndRanksNamesFirst() {
        assertEquals(listOf(1L, 3L), search.find("glass").tracks.map { it.id })
        assertEquals(listOf(3L), search.find("deja").tracks.map { it.id })
        assertEquals("Émile Roux", search.find("emile").artists.single().name)
        assertEquals(listOf(4L), search.find("dont").tracks.map { it.id })
        assertEquals(listOf(2L), search.find("halden under").tracks.map { it.id })
        assertTrue(search.find("  ").isEmpty)
        assertTrue(search.find("zzz").isEmpty)
    }

    @Test
    fun genresMergeCaseAndSplitCombinedTags() {
        assertEquals(listOf("Ambient" to 2, "Electronic" to 2), genres.map { it.name to it.tracks.size })
    }

    @Test
    fun collectionsAndStatsFollowListening() {
        assertEquals(listOf(3L, 1L), SmartCollection.MOST_PLAYED.select(tracks).map { it.id })
        assertEquals(listOf(2L), SmartCollection.HI_RES.select(tracks).map { it.id })
        assertEquals(listOf(2L, 4L), SmartCollection.NEVER_PLAYED.select(tracks).map { it.id })

        val stats = ListeningStats.from(tracks, artists, albums, genres)
        assertEquals(1_300_000L, stats.listenedMs)
        assertEquals(7, stats.plays)
        assertEquals(listOf("Émile Roux", "Halden"), stats.topArtists.map { it.item.name })
    }

    @Test
    fun recentSearchesKeepTheNewestOnTopWithoutRepeats() {
        assertEquals(listOf("Halden", "glass"), AppSettingsPreferences.withRecentSearch(listOf("glass", "halden"), " Halden "))
        assertEquals(listOf("a"), AppSettingsPreferences.withRecentSearch(listOf("a"), " "))
        assertEquals(8, AppSettingsPreferences.withRecentSearch(List(8) { "s$it" }, "new").size)
    }

    @Test
    fun homePicksHoldStillWhilePlayCountsChange() {
        val first = LibraryCatalog.build(tracks, null)
        val played = tracks.map { it.copy(playCount = if (it.id == 4L) 90 else 0) }
        val second = LibraryCatalog.build(played, first)
        assertEquals(first.feed.quickPicks.map { it.id }, second.feed.quickPicks.map { it.id })
        assertEquals(90, second.feed.quickPicks.first { it.id == 4L }.playCount)
    }
}
