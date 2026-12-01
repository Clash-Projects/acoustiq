package com.clashprojects.acoustiq.playback

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.queueDataStore by preferencesDataStore(name = "acoustiq_playback_queue")

data class PersistedQueueSnapshot(
    val trackIds: List<Long>,
    val currentIndex: Int,
    val positionMs: Long,
    val shuffleEnabled: Boolean,
    val repeatMode: RepeatMode,
)

/**
 * Persists playback queue state across process death using AndroidX DataStore.
 */
class QueuePreferences(context: Context) {
    private val appContext = context.applicationContext

    suspend fun load(): PersistedQueueSnapshot? {
        val prefs = appContext.queueDataStore.data.first()
        val rawIds = prefs[KEY_TRACK_IDS].orEmpty()
        if (rawIds.isBlank()) return null

        val ids = rawIds.split(',')
            .mapNotNull { it.trim().toLongOrNull() }
        if (ids.isEmpty()) return null

        val idx = (prefs[KEY_CURRENT_INDEX] ?: 0).coerceIn(0, ids.lastIndex)
        val posMs = (prefs[KEY_POSITION_MS] ?: 0L).coerceAtLeast(0L)
        val shuffle = prefs[KEY_SHUFFLE] ?: false
        val repeat = prefs[KEY_REPEAT]
            ?.let { raw -> RepeatMode.entries.firstOrNull { it.name == raw } }
            ?: RepeatMode.OFF

        return PersistedQueueSnapshot(
            trackIds = ids,
            currentIndex = idx,
            positionMs = posMs,
            shuffleEnabled = shuffle,
            repeatMode = repeat,
        )
    }

    suspend fun save(snapshot: PersistedQueueSnapshot) {
        appContext.queueDataStore.edit { prefs ->
            prefs[KEY_TRACK_IDS] = snapshot.trackIds.joinToString(",")
            prefs[KEY_CURRENT_INDEX] = snapshot.currentIndex
            prefs[KEY_POSITION_MS] = snapshot.positionMs
            prefs[KEY_SHUFFLE] = snapshot.shuffleEnabled
            prefs[KEY_REPEAT] = snapshot.repeatMode.name
        }
    }

    companion object {
        private val KEY_TRACK_IDS = stringPreferencesKey("track_ids")
        private val KEY_CURRENT_INDEX = intPreferencesKey("current_index")
        private val KEY_POSITION_MS = longPreferencesKey("position_ms")
        private val KEY_SHUFFLE = booleanPreferencesKey("shuffle_enabled")
        private val KEY_REPEAT = stringPreferencesKey("repeat_mode")
    }
}
