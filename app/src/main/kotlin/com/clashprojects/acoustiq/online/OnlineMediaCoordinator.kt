package com.clashprojects.acoustiq.online

import android.content.Context
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.LibraryRepository
import com.clashprojects.acoustiq.lyrics.ContainerLyricsReader
import com.clashprojects.acoustiq.lyrics.LyricsDocument
import com.clashprojects.acoustiq.settings.AppSettingsState
import com.clashprojects.acoustiq.ui.components.TrackArtworkLoader
import com.clashprojects.acoustiq.ui.components.toArtworkModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Collections

/**
 * Coordinates optional online fetches with strict offline-by-default gating,
 * Wi-Fi check, negative-hit cooldown, and optional blank-only metadata fill.
 */
object OnlineMediaCoordinator {
    private val inFlightCovers = Collections.synchronizedSet(mutableSetOf<Long>())
    private val inFlightLyrics = Collections.synchronizedSet(mutableSetOf<Long>())

    suspend fun autoFetchForTrackIfAllowed(
        context: Context,
        track: AudioTrack,
        settings: AppSettingsState,
    ) = withContext(Dispatchers.IO) {
        if (!settings.onlineMediaEnabled) return@withContext
        if (!OnlineLookupClient.canUseNetwork(context, settings.onlineWifiOnly)) return@withContext

        if (settings.autoFetchCovers) {
            autoFetchCoverIfMissing(context, track, settings.expFillMissingInfo)
        }
        if (settings.autoFetchLyrics) {
            autoFetchLyricsIfMissing(context, track)
        }
    }

    private suspend fun autoFetchCoverIfMissing(
        context: Context,
        track: AudioTrack,
        fillBlankMetadata: Boolean,
    ) {
        if (MediaOverrideStore.hasCustomCover(context, track.id)) return
        if (MediaOverrideStore.hasOnlineCover(context, track.id)) return
        val existingBytes = TrackArtworkLoader.extractBytes(context, track.toArtworkModel())
        if (existingBytes != null) return
        val missKey = MediaOverrideStore.coverMissKey(track.id)
        if (MediaOverrideStore.missCache(context).shouldSkip(missKey)) return
        if (!inFlightCovers.add(track.id)) return
        try {
            val match = OnlineLookupClient.findCover(track)
            if (match == null) {
                MediaOverrideStore.missCache(context).recordMiss(missKey)
                return
            }
            val imageBytes = OnlineLookupClient.downloadBytes(match.imageUrl)
            if (imageBytes == null) {
                MediaOverrideStore.missCache(context).recordMiss(missKey)
                return
            }
            MediaOverrideStore.saveCover(context, track.id, imageBytes, StoredMediaOrigin.ONLINE_FETCHED)
            if (fillBlankMetadata) {
                LibraryRepository.getInstance(context).saveBlankTagOverrides(
                    trackId = track.id,
                    album = match.matchedAlbum,
                    albumArtist = match.matchedAlbumArtist,
                    genre = match.matchedGenre,
                    year = match.matchedYear,
                    trackNumber = match.matchedTrackNumber,
                )
            }
        } finally {
            inFlightCovers.remove(track.id)
        }
    }

    private suspend fun autoFetchLyricsIfMissing(
        context: Context,
        track: AudioTrack,
    ) {
        if (MediaOverrideStore.hasCustomLyrics(context, track.id)) return
        if (MediaOverrideStore.hasOnlineLyrics(context, track.id)) return
        val localDoc = ContainerLyricsReader.loadForTrack(context, track)
        if (localDoc !is LyricsDocument.Empty) return
        val missKey = MediaOverrideStore.lyricsMissKey(track.id)
        if (MediaOverrideStore.missCache(context).shouldSkip(missKey)) return
        if (!inFlightLyrics.add(track.id)) return
        try {
            val match = OnlineLookupClient.findLyrics(track)
            if (match == null) {
                MediaOverrideStore.missCache(context).recordMiss(missKey)
                return
            }
            MediaOverrideStore.saveLyrics(context, track.id, match.text, StoredMediaOrigin.ONLINE_FETCHED)
        } finally {
            inFlightLyrics.remove(track.id)
        }
    }

    data class CoverSearchResult(
        val match: OnlineCoverMatch,
        val bytes: ByteArray,
    )

    /** Manual lookup invoked from the Cover & lyrics sheet (bypasses miss cooldown). */
    suspend fun searchCoverInteractive(
        context: Context,
        track: AudioTrack,
        wifiOnly: Boolean,
    ): CoverSearchResult? = withContext(Dispatchers.IO) {
        if (!OnlineLookupClient.canUseNetwork(context, wifiOnly)) return@withContext null
        val match = OnlineLookupClient.findCover(track) ?: return@withContext null
        val bytes = OnlineLookupClient.downloadBytes(match.imageUrl) ?: return@withContext null
        CoverSearchResult(match = match, bytes = bytes)
    }

    /** Manual lyrics lookup returning all matches for the Cover & lyrics sheet (bypasses miss cooldown). */
    suspend fun searchAllLyricsInteractive(
        context: Context,
        track: AudioTrack,
        wifiOnly: Boolean,
    ): List<OnlineLyricsMatch> = withContext(Dispatchers.IO) {
        if (!OnlineLookupClient.canUseNetwork(context, wifiOnly)) return@withContext emptyList()
        OnlineLookupClient.findAllLyrics(track)
    }
}
