package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.library.AudioFormat
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.OfflineRecommendationEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineRecommendationEngineTest {

    private fun track(
        id: Long,
        title: String,
        artist: String,
        album: String = "Album",
        format: AudioFormat = AudioFormat.FLAC,
        sampleRate: Int = 44_100,
        bitDepth: Int = 16,
        isLiked: Boolean = false,
        playCount: Int = 0,
        totalListenedMs: Long = 0L,
        skipCount: Int = 0,
        lastPlayedAtMs: Long = 0L,
        genre: String = "",
        year: Int = 0,
    ) = AudioTrack(
        id = id,
        uri = "content://media/external/audio/media/$id",
        filePath = "/storage/emulated/0/Music/$id.${format.label.lowercase()}",
        title = title,
        artist = artist,
        albumArtist = artist,
        album = album,
        trackNumber = id.toInt(),
        discNumber = 1,
        durationMs = 210_000L,
        sampleRate = sampleRate,
        bitDepth = bitDepth,
        bitrateKbps = if (format.isLossless) 950 else 320,
        format = format,
        fileSizeBytes = 12_000_000L,
        dateModified = 1_700_000_000L + id,
        folderPath = "/storage/emulated/0/Music",
        isLiked = isLiked,
        playCount = playCount,
        totalListenedMs = totalListenedMs,
        skipCount = skipCount,
        lastPlayedAtMs = lastPlayedAtMs,
        genre = genre,
        year = year,
    )

    @Test
    fun emptyLibraryProducesEmptyFeed() {
        val feed = OfflineRecommendationEngine.buildHomeFeed(emptyList())
        assertTrue(feed.quickPicks.isEmpty())
        assertTrue(feed.becauseArtistTracks.isEmpty())
        assertTrue(feed.forgottenGems.isEmpty())
    }

    @Test
    fun preferLosslessDuplicatesSelectsFlacOverMp3() {
        val mp3 = track(1L, "Echoes", "Pink Floyd", format = AudioFormat.MP3)
        val flac = track(2L, "Echoes", "Pink Floyd", format = AudioFormat.FLAC, bitDepth = 24, sampleRate = 96_000)
        val other = track(3L, "Time", "Pink Floyd", format = AudioFormat.FLAC)

        val feed = OfflineRecommendationEngine.buildHomeFeed(listOf(mp3, flac, other))
        val echoesMatches = feed.quickPicks.filter { it.title == "Echoes" }
        assertEquals(1, echoesMatches.size)
        assertEquals(2L, echoesMatches.first().id)
    }

    @Test
    fun likedAndListenedTrackOutscoresFrequentlySkippedTrack() {
        val now = 1_750_000_000_000L
        val loved = track(
            id = 1L,
            title = "Midnight",
            artist = "Artist A",
            isLiked = true,
            playCount = 5,
            totalListenedMs = 600_000L,
            lastPlayedAtMs = now - 86_400_000L,
        )
        val skipped = track(
            id = 2L,
            title = "Intro",
            artist = "Artist B",
            playCount = 0,
            skipCount = 4,
        )
        val recentCooldown = track(
            id = 3L,
            title = "Just Played",
            artist = "Artist C",
            playCount = 1,
            lastPlayedAtMs = now - 60_000L,
        )

        val sLoved = OfflineRecommendationEngine.scoreTrack(loved, emptyMap(), emptyMap(), nowMs = now)
        val sSkipped = OfflineRecommendationEngine.scoreTrack(skipped, emptyMap(), emptyMap(), nowMs = now)
        val sRecent = OfflineRecommendationEngine.scoreTrack(recentCooldown, emptyMap(), emptyMap(), nowMs = now)

        assertTrue(sLoved > sSkipped)
        assertTrue(sLoved > sRecent)
    }

    @Test
    fun quickPicksRespectsArtistDiversityCap() {
        val tracks = (1..8).map { idx ->
            track(
                id = idx.toLong(),
                title = "Song $idx",
                artist = if (idx <= 5) "Frequent Artist" else "Other Artist $idx",
                playCount = 5,
                isLiked = idx <= 5,
            )
        }
        val feed = OfflineRecommendationEngine.buildHomeFeed(tracks)
        val frequentCount = feed.quickPicks.count { it.artist == "Frequent Artist" }
        assertTrue(frequentCount <= 2)
    }

    @Test
    fun becauseYouListenToStaysAnchoredOnListeningHistoryAcrossTrackChanges() {
        val now = 1_750_000_000_000L
        val fav1 = track(1L, "Fav 1", "Top History Artist", playCount = 8, totalListenedMs = 900_000L, isLiked = true)
        val fav2 = track(2L, "Fav 2", "Top History Artist", playCount = 4, totalListenedMs = 400_000L)
        val other = track(3L, "Other", "Random Current Artist", playCount = 0)

        val feedIdle = OfflineRecommendationEngine.buildHomeFeed(listOf(fav1, fav2, other), currentTrack = null, nowMs = now)
        val feedPlayingOther = OfflineRecommendationEngine.buildHomeFeed(listOf(fav1, fav2, other), currentTrack = other, nowMs = now)

        assertEquals("Top History Artist", feedIdle.becauseArtistName)
        assertEquals("Top History Artist", feedPlayingOther.becauseArtistName)
    }

    @Test
    fun upNextMixMatchesCollaborationsAndExcludesSeed() {
        val seed = track(1L, "Seed Track", "Artist X, Artist Y", genre = "Indie", year = 2023)
        val collab = track(2L, "Collab", "Artist Y", genre = "Indie", year = 2022)
        val distant = track(3L, "Unrelated", "Artist Z", genre = "Classical", year = 1991)

        val mix = OfflineRecommendationEngine.buildUpNextMix(seed, listOf(seed, collab, distant))
        assertFalse(mix.any { it.id == seed.id })
        assertEquals(collab.id, mix.first().id)
    }

    @Test
    fun fourteenDayPlayHistoryDecayFavorsRecentPlaysOverStalePlays() {
        val now = 1_750_000_000_000L
        val recent = track(
            id = 1L,
            title = "Recent Play",
            artist = "Artist A",
            playCount = 4,
            totalListenedMs = 480_000L,
            lastPlayedAtMs = now - 2L * 86_400_000L,
        )
        val stale = track(
            id = 2L,
            title = "Old Play",
            artist = "Artist B",
            playCount = 4,
            totalListenedMs = 480_000L,
            lastPlayedAtMs = now - 25L * 86_400_000L,
        )
        val sRecent = OfflineRecommendationEngine.scoreTrack(recent, emptyMap(), emptyMap(), nowMs = now)
        val sStale = OfflineRecommendationEngine.scoreTrack(stale, emptyMap(), emptyMap(), nowMs = now)
        assertTrue(sRecent > sStale)
    }

    @Test
    fun artistWithThreeSkipsGetsCooldownAndSkipsAnchor() {
        val now = 1_750_000_000_000L
        val skipped1 = track(1L, "Skip 1", "Skipped Artist", playCount = 3, skipCount = 2)
        val skipped2 = track(2L, "Skip 2", "Skipped Artist", playCount = 2, skipCount = 1)
        val steady = track(3L, "Steady", "Reliable Artist", playCount = 3, totalListenedMs = 300_000L)

        val feed = OfflineRecommendationEngine.buildHomeFeed(listOf(skipped1, skipped2, steady), nowMs = now)
        assertEquals("Reliable Artist", feed.becauseArtistName)
    }

    @Test
    fun dailyMixRotatesAcrossDifferentDays() {
        val day1 = 1_750_000_000_000L
        val day2 = day1 + 86_400_000L
        val library = (1..20).map { i ->
            track(i.toLong(), "Track $i", "Artist $i", playCount = (i % 5) + 1)
        }
        val feed1 = OfflineRecommendationEngine.buildHomeFeed(library, nowMs = day1)
        val feed2 = OfflineRecommendationEngine.buildHomeFeed(library, nowMs = day2)
        assertTrue(feed1.dailyMix.isNotEmpty())
        assertFalse(feed1.dailyMix.map { it.id } == feed2.dailyMix.map { it.id })
    }
}
