package com.clashprojects.acoustiq.online

import android.content.Context
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.LibraryRepository
import com.clashprojects.acoustiq.lyrics.ContainerLyricsReader
import com.clashprojects.acoustiq.lyrics.LyricsDocument
import com.clashprojects.acoustiq.settings.AppSettingsState
import com.clashprojects.acoustiq.ui.components.TrackArtworkLoader
import com.clashprojects.acoustiq.ui.components.toArtworkModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Collections

data class BatchCoverState(
    val isRunning: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val found: Int = 0,
    val missed: Int = 0,
    val summary: String? = null,
)

/**
 * Coordinates optional online fetches with strict offline-by-default gating,
 * Wi-Fi check, negative-hit cooldown, and optional blank-only metadata fill.
 */
object OnlineMediaCoordinator {
    private val inFlightCovers = Collections.synchronizedSet(mutableSetOf<Long>())
    private val inFlightLyrics = Collections.synchronizedSet(mutableSetOf<Long>())
    private val inFlightArtists = Collections.synchronizedSet(mutableSetOf<String>())
    private val batchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var batchJob: Job? = null

    private val _batchCoverState = MutableStateFlow(BatchCoverState())
    val batchCoverState: StateFlow<BatchCoverState> = _batchCoverState.asStateFlow()

    /** Fetches missing covers once per album with polite spacing and live progress. */
    fun startBatchFetchMissingCovers(
        context: Context,
        tracks: List<AudioTrack>,
        settings: AppSettingsState,
    ) {
        if (!settings.onlineMediaEnabled || batchJob?.isActive == true) return
        val appContext = context.applicationContext
        if (!OnlineLookupClient.canUseNetwork(appContext, settings.onlineWifiOnly)) {
            _batchCoverState.value = BatchCoverState(
                summary = if (settings.onlineWifiOnly) "Connect to Wi-Fi to fetch covers" else "No internet connection",
            )
            return
        }
        batchJob = batchScope.launch {
            val missingGroups = tracks
                .groupBy { t ->
                    val alb = t.album.trim().lowercase()
                    val art = t.effectiveAlbumArtist.trim().lowercase()
                    if (alb.isNotEmpty() && alb != "unknown album") "$art::$alb" else "track::${t.id}"
                }
                .values
                .filter { group ->
                    val lead = group.first()
                    !MediaOverrideStore.hasCustomCover(appContext, lead.id) &&
                        !MediaOverrideStore.hasOnlineCover(appContext, lead.id) &&
                        !MediaOverrideStore.missCache(appContext).shouldSkip(MediaOverrideStore.coverMissKey(lead.id)) &&
                        TrackArtworkLoader.extractBytes(appContext, lead.toArtworkModel()) == null
                }

            if (missingGroups.isEmpty()) {
                _batchCoverState.value = BatchCoverState(summary = "All albums already have covers")
                return@launch
            }

            var done = 0
            var found = 0
            var missed = 0
            val total = missingGroups.size
            _batchCoverState.value = BatchCoverState(isRunning = true, done = 0, total = total)

            for (group in missingGroups) {
                if (!OnlineLookupClient.canUseNetwork(appContext, settings.onlineWifiOnly)) {
                    _batchCoverState.value = BatchCoverState(
                        done = done,
                        total = total,
                        found = found,
                        missed = missed,
                        summary = "Paused · Network unavailable",
                    )
                    return@launch
                }
                val lead = group.first()
                val match = OnlineLookupClient.findCover(lead)
                val bytes = match?.let { OnlineLookupClient.downloadBytes(it.imageUrl) }
                if (match != null && bytes != null) {
                    group.forEach { t ->
                        MediaOverrideStore.saveCover(appContext, t.id, bytes, StoredMediaOrigin.ONLINE_FETCHED)
                    }
                    if (settings.expFillMissingInfo) {
                        val repo = LibraryRepository.getInstance(appContext)
                        group.forEach { t ->
                            repo.saveBlankTagOverrides(
                                trackId = t.id,
                                album = match.matchedAlbum,
                                albumArtist = match.matchedAlbumArtist,
                                genre = match.matchedGenre,
                                year = match.matchedYear,
                                trackNumber = match.matchedTrackNumber,
                            )
                        }
                    }
                    found++
                } else {
                    group.forEach { t ->
                        MediaOverrideStore.missCache(appContext).recordMiss(MediaOverrideStore.coverMissKey(t.id))
                    }
                    missed++
                }
                done++
                _batchCoverState.value = BatchCoverState(isRunning = true, done = done, total = total, found = found, missed = missed)
                // Gentle spacing avoids tripping free endpoint rate limits on large libraries.
                if (done < total) delay(250L)
            }

            _batchCoverState.value = BatchCoverState(
                isRunning = false,
                done = done,
                total = total,
                found = found,
                missed = missed,
                summary = "Fetched $found · $missed not found",
            )
        }
    }

    fun stopBatchFetchMissingCovers() {
        batchJob?.cancel()
        batchJob = null
        val cur = _batchCoverState.value
        if (cur.isRunning) {
            _batchCoverState.value = cur.copy(
                isRunning = false,
                summary = "Stopped at ${cur.done} of ${cur.total} · ${cur.found} fetched",
            )
        }
    }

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
            autoFetchLyricsIfMissing(context, track, settings.preferOnlineLyrics)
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
        preferOnline: Boolean,
    ) {
        if (MediaOverrideStore.hasCustomLyrics(context, track.id)) return
        if (MediaOverrideStore.hasOnlineLyrics(context, track.id)) return
        if (!preferOnline) {
            val localDoc = ContainerLyricsReader.loadForTrack(context, track)
            if (localDoc !is LyricsDocument.Empty) return
        }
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

    data class ArtistFetchResult(
        val foundPhoto: Boolean = false,
        val foundBio: Boolean = false,
        val networkBlocked: Boolean = false,
    )

    /** Lazy fetch when opening an artist detail page; respects opt-in, Wi-Fi, and 7-day miss cache. */
    suspend fun fetchArtistExtrasIfAllowed(
        context: Context,
        artistKey: String,
        artistName: String,
        hasUserPhoto: Boolean,
        hasUserBio: Boolean,
        settings: AppSettingsState,
    ) = withContext(Dispatchers.IO) {
        if (!settings.onlineMediaEnabled || !settings.expFetchArtistProfiles) return@withContext
        if (!OnlineLookupClient.canUseNetwork(context, settings.onlineWifiOnly)) return@withContext
        if (!inFlightArtists.add(artistKey)) return@withContext
        try {
            val missCache = MediaOverrideStore.missCache(context)
            if (!hasUserPhoto && MediaOverrideStore.existingOnlineArtistPhoto(context, artistKey) == null) {
                val photoMissKey = MediaOverrideStore.artistPhotoMissKey(artistKey)
                if (!missCache.shouldSkip(photoMissKey)) {
                    val url = OnlineLookupClient.findArtistPhoto(artistName)
                    val bytes = url?.let { OnlineLookupClient.downloadBytes(it) }
                    if (bytes != null) {
                        MediaOverrideStore.saveOnlineArtistPhoto(context, artistKey, bytes)
                    } else {
                        missCache.recordMiss(photoMissKey)
                    }
                }
            }
            if (!hasUserBio && MediaOverrideStore.readOnlineArtistBio(context, artistKey) == null) {
                val bioMissKey = MediaOverrideStore.artistBioMissKey(artistKey)
                if (!missCache.shouldSkip(bioMissKey)) {
                    val bio = OnlineLookupClient.findArtistBio(artistName)
                    if (!bio.isNullOrBlank()) {
                        MediaOverrideStore.saveOnlineArtistBio(context, artistKey, bio)
                    } else {
                        missCache.recordMiss(bioMissKey)
                    }
                }
            }
        } finally {
            inFlightArtists.remove(artistKey)
        }
    }

    /** Manual artist photo + bio fetch from Edit Artist Profile (bypasses miss cooldown). */
    suspend fun searchArtistExtrasInteractive(
        context: Context,
        artistKey: String,
        artistName: String,
        wifiOnly: Boolean,
    ): ArtistFetchResult = withContext(Dispatchers.IO) {
        if (!OnlineLookupClient.canUseNetwork(context, wifiOnly)) {
            return@withContext ArtistFetchResult(networkBlocked = true)
        }
        val photoUrl = OnlineLookupClient.findArtistPhoto(artistName)
        val photoBytes = photoUrl?.let { OnlineLookupClient.downloadBytes(it) }
        val savedPhoto = if (photoBytes != null) {
            MediaOverrideStore.saveOnlineArtistPhoto(context, artistKey, photoBytes)
        } else {
            false
        }
        val bio = OnlineLookupClient.findArtistBio(artistName)
        val savedBio = if (!bio.isNullOrBlank()) {
            MediaOverrideStore.saveOnlineArtistBio(context, artistKey, bio)
        } else {
            false
        }
        ArtistFetchResult(foundPhoto = savedPhoto, foundBio = savedBio)
    }
}
