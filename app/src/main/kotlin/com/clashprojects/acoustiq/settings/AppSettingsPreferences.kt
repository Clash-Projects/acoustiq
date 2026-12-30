package com.clashprojects.acoustiq.settings

import android.content.Context
import com.clashprojects.acoustiq.updater.UpdateChannel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppSettingsState(
    val autoWatchFolders: Boolean = true,
    val keepPlayingWhenClosed: Boolean = true,
    val restoreQueueOnOpen: Boolean = true,
    val pauseWhenUnplugged: Boolean = true,
    val usbDirectEnabled: Boolean = true,
    val hardwareVolumeKeysEnabled: Boolean = true,
    val updateChannel: UpdateChannel = UpdateChannel.STABLE,
    val skippedUpdateTag: String? = null,
    val excludedFolders: Set<String> = emptySet(),
    val recentSearches: List<String> = emptyList(),
    val startupTab: String = "HOME",
    val albumGridColumns: Int = 0,
    val onlineMediaEnabled: Boolean = false,
    val autoFetchCovers: Boolean = true,
    val autoFetchLyrics: Boolean = true,
    val onlineWifiOnly: Boolean = true,
    val preferOnlineLyrics: Boolean = false,
    val expFillMissingInfo: Boolean = false,
    val expOfferHiResCovers: Boolean = false,
    val expFetchArtistProfiles: Boolean = false,
    val expFilenameTagGuesser: Boolean = false,
)

/**
 * Lightweight SharedPreferences store for Library, Playback, USB DAC, and Updater settings.
 */
class AppSettingsPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(readState())
    val state: StateFlow<AppSettingsState> = _state.asStateFlow()

    fun reload() {
        _state.value = readState()
    }

    private fun readState(): AppSettingsState {
        val channelName = prefs.getString(KEY_UPDATE_CHANNEL, UpdateChannel.STABLE.name)
        val channel = UpdateChannel.entries.firstOrNull { it.name == channelName } ?: UpdateChannel.STABLE
        return AppSettingsState(
            autoWatchFolders = prefs.getBoolean(KEY_AUTO_WATCH, true),
            keepPlayingWhenClosed = prefs.getBoolean(KEY_KEEP_PLAYING, true),
            restoreQueueOnOpen = prefs.getBoolean(KEY_RESTORE_QUEUE, true),
            pauseWhenUnplugged = prefs.getBoolean(KEY_PAUSE_UNPLUGGED, true),
            usbDirectEnabled = prefs.getBoolean(KEY_USB_DIRECT, true),
            hardwareVolumeKeysEnabled = prefs.getBoolean(KEY_HW_VOL_KEYS, true),
            updateChannel = channel,
            skippedUpdateTag = prefs.getString(KEY_SKIPPED_TAG, null),
            excludedFolders = prefs.getStringSet(KEY_EXCLUDED_FOLDERS, emptySet())?.toSet() ?: emptySet(),
            recentSearches = prefs.getString(KEY_RECENT_SEARCHES, null)?.split('\n')?.filter { it.isNotBlank() }.orEmpty(),
            startupTab = prefs.getString(KEY_STARTUP_TAB, "HOME") ?: "HOME",
            albumGridColumns = prefs.getInt(KEY_ALBUM_GRID_COLUMNS, 0),
            onlineMediaEnabled = prefs.getBoolean(KEY_ONLINE_MEDIA, false),
            autoFetchCovers = prefs.getBoolean(KEY_AUTO_FETCH_COVERS, true),
            autoFetchLyrics = prefs.getBoolean(KEY_AUTO_FETCH_LYRICS, true),
            onlineWifiOnly = prefs.getBoolean(KEY_ONLINE_WIFI_ONLY, true),
            preferOnlineLyrics = prefs.getBoolean(KEY_PREFER_ONLINE_LYRICS, false),
            expFillMissingInfo = prefs.getBoolean(KEY_EXP_FILL_INFO, false),
            expOfferHiResCovers = prefs.getBoolean(KEY_EXP_HIRES_COVERS, false),
            expFetchArtistProfiles = prefs.getBoolean(KEY_EXP_FETCH_ARTIST_PROFILES, false),
            expFilenameTagGuesser = prefs.getBoolean(KEY_EXP_FILENAME_GUESSER, false),
        )
    }

    private fun update(transform: (AppSettingsState) -> AppSettingsState, save: () -> Unit) {
        save()
        _state.value = transform(_state.value)
    }

    fun setAutoWatchFolders(enabled: Boolean) = update(
        transform = { it.copy(autoWatchFolders = enabled) },
        save = { prefs.edit().putBoolean(KEY_AUTO_WATCH, enabled).apply() },
    )

    fun setKeepPlayingWhenClosed(enabled: Boolean) = update(
        transform = { it.copy(keepPlayingWhenClosed = enabled) },
        save = { prefs.edit().putBoolean(KEY_KEEP_PLAYING, enabled).apply() },
    )

    fun setRestoreQueueOnOpen(enabled: Boolean) = update(
        transform = { it.copy(restoreQueueOnOpen = enabled) },
        save = { prefs.edit().putBoolean(KEY_RESTORE_QUEUE, enabled).apply() },
    )

    fun setPauseWhenUnplugged(enabled: Boolean) = update(
        transform = { it.copy(pauseWhenUnplugged = enabled) },
        save = { prefs.edit().putBoolean(KEY_PAUSE_UNPLUGGED, enabled).apply() },
    )

    fun setUsbDirectEnabled(enabled: Boolean) = update(
        transform = { it.copy(usbDirectEnabled = enabled) },
        save = { prefs.edit().putBoolean(KEY_USB_DIRECT, enabled).apply() },
    )

    fun setHardwareVolumeKeysEnabled(enabled: Boolean) = update(
        transform = { it.copy(hardwareVolumeKeysEnabled = enabled) },
        save = { prefs.edit().putBoolean(KEY_HW_VOL_KEYS, enabled).apply() },
    )

    fun setUpdateChannel(channel: UpdateChannel) = update(
        transform = { it.copy(updateChannel = channel) },
        save = { prefs.edit().putString(KEY_UPDATE_CHANNEL, channel.name).apply() },
    )

    fun setSkippedUpdateTag(tag: String?) = update(
        transform = { it.copy(skippedUpdateTag = tag) },
        save = {
            if (tag.isNullOrBlank()) prefs.edit().remove(KEY_SKIPPED_TAG).apply()
            else prefs.edit().putString(KEY_SKIPPED_TAG, tag).apply()
        },
    )

    fun toggleExcludedFolder(folderPath: String) {
        val normalized = folderPath.trimEnd('/').ifEmpty { "/" }
        val current = _state.value.excludedFolders
        val updated = if (normalized in current) current - normalized else current + normalized
        update(
            transform = { it.copy(excludedFolders = updated) },
            save = { prefs.edit().putStringSet(KEY_EXCLUDED_FOLDERS, updated).apply() },
        )
    }

    fun clearExcludedFolders() = update(
        transform = { it.copy(excludedFolders = emptySet()) },
        save = { prefs.edit().remove(KEY_EXCLUDED_FOLDERS).apply() },
    )

    /** Puts [query] on top of the recent searches. */
    fun addRecentSearch(query: String) {
        val updated = withRecentSearch(_state.value.recentSearches, query)
        update(
            transform = { it.copy(recentSearches = updated) },
            save = { prefs.edit().putString(KEY_RECENT_SEARCHES, updated.joinToString("\n")).apply() },
        )
    }

    fun setStartupTab(tabName: String) = update(
        transform = { it.copy(startupTab = tabName) },
        // Synchronous commit ensures the new start tab hits disk before a restart exits the process.
        save = { prefs.edit().putString(KEY_STARTUP_TAB, tabName).commit() },
    )

    fun setAlbumGridColumns(columns: Int) = update(
        transform = { it.copy(albumGridColumns = columns) },
        save = { prefs.edit().putInt(KEY_ALBUM_GRID_COLUMNS, columns).apply() },
    )

    fun setOnlineMediaEnabled(enabled: Boolean) = update(
        transform = { it.copy(onlineMediaEnabled = enabled) },
        save = { prefs.edit().putBoolean(KEY_ONLINE_MEDIA, enabled).apply() },
    )

    fun setAutoFetchCovers(enabled: Boolean) = update(
        transform = { it.copy(autoFetchCovers = enabled) },
        save = { prefs.edit().putBoolean(KEY_AUTO_FETCH_COVERS, enabled).apply() },
    )

    fun setAutoFetchLyrics(enabled: Boolean) = update(
        transform = { it.copy(autoFetchLyrics = enabled) },
        save = { prefs.edit().putBoolean(KEY_AUTO_FETCH_LYRICS, enabled).apply() },
    )

    fun setOnlineWifiOnly(enabled: Boolean) = update(
        transform = { it.copy(onlineWifiOnly = enabled) },
        save = { prefs.edit().putBoolean(KEY_ONLINE_WIFI_ONLY, enabled).apply() },
    )

    fun setPreferOnlineLyrics(preferOnline: Boolean) = update(
        transform = { it.copy(preferOnlineLyrics = preferOnline) },
        save = { prefs.edit().putBoolean(KEY_PREFER_ONLINE_LYRICS, preferOnline).apply() },
    )

    fun setExpFillMissingInfo(enabled: Boolean) = update(
        transform = { it.copy(expFillMissingInfo = enabled) },
        save = { prefs.edit().putBoolean(KEY_EXP_FILL_INFO, enabled).apply() },
    )

    fun setExpOfferHiResCovers(enabled: Boolean) = update(
        transform = { it.copy(expOfferHiResCovers = enabled) },
        save = { prefs.edit().putBoolean(KEY_EXP_HIRES_COVERS, enabled).apply() },
    )

    fun setExpFetchArtistProfiles(enabled: Boolean) = update(
        transform = { it.copy(expFetchArtistProfiles = enabled) },
        save = { prefs.edit().putBoolean(KEY_EXP_FETCH_ARTIST_PROFILES, enabled).apply() },
    )

    fun setExpFilenameTagGuesser(enabled: Boolean) = update(
        transform = { it.copy(expFilenameTagGuesser = enabled) },
        save = { prefs.edit().putBoolean(KEY_EXP_FILENAME_GUESSER, enabled).apply() },
    )

    fun clearRecentSearches() = update(
        transform = { it.copy(recentSearches = emptyList()) },
        save = { prefs.edit().remove(KEY_RECENT_SEARCHES).apply() },
    )

    companion object {
        private const val PREFS_NAME = "acoustiq_settings"
        private const val KEY_AUTO_WATCH = "auto_watch_folders"
        private const val KEY_KEEP_PLAYING = "keep_playing_closed"
        private const val KEY_RESTORE_QUEUE = "restore_queue_open"
        private const val KEY_PAUSE_UNPLUGGED = "pause_unplugged"
        private const val KEY_USB_DIRECT = "usb_direct_enabled"
        private const val KEY_HW_VOL_KEYS = "hardware_vol_keys"
        private const val KEY_UPDATE_CHANNEL = "update_channel"
        private const val KEY_SKIPPED_TAG = "skipped_update_tag"
        private const val KEY_EXCLUDED_FOLDERS = "excluded_folders"
        private const val KEY_RECENT_SEARCHES = "recent_searches"
        private const val KEY_STARTUP_TAB = "startup_tab"
        private const val KEY_ALBUM_GRID_COLUMNS = "album_grid_columns"
        private const val KEY_ONLINE_MEDIA = "online_media_enabled"
        private const val KEY_AUTO_FETCH_COVERS = "online_auto_fetch_covers"
        private const val KEY_AUTO_FETCH_LYRICS = "online_auto_fetch_lyrics"
        private const val KEY_ONLINE_WIFI_ONLY = "online_wifi_only"
        private const val KEY_PREFER_ONLINE_LYRICS = "online_prefer_lyrics"
        private const val KEY_EXP_FILL_INFO = "exp_fill_missing_info"
        private const val KEY_EXP_HIRES_COVERS = "exp_offer_hires_covers"
        private const val KEY_EXP_FETCH_ARTIST_PROFILES = "exp_fetch_artist_profiles"
        private const val KEY_EXP_FILENAME_GUESSER = "exp_filename_tag_guesser"
        private const val MAX_RECENT_SEARCHES = 8

        fun withRecentSearch(current: List<String>, query: String): List<String> {
            val search = query.replace('\n', ' ').trim()
            if (search.isEmpty()) return current
            return (listOf(search) + current.filterNot { it.equals(search, ignoreCase = true) }).take(MAX_RECENT_SEARCHES)
        }

        /** Matches exact parent folder so excluding `/Download` never hides `/Download/LastWave`. */
        fun isPathExcluded(filePath: String, excludedFolders: Set<String>): Boolean {
            if (excludedFolders.isEmpty()) return false
            val parent = java.io.File(filePath).parent?.trimEnd('/') ?: "/"
            return parent in excludedFolders
        }
    }
}
