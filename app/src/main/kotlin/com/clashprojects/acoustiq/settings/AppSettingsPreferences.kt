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
