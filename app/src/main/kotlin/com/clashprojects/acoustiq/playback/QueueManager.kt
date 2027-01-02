package com.clashprojects.acoustiq.playback

import com.clashprojects.acoustiq.library.AudioTrack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.random.Random

enum class RepeatMode {
    OFF,
    ALL,
    ONE,
}

data class QueueState(
    val items: List<AudioTrack> = emptyList(),
    val currentIndex: Int = -1,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val shuffleOrder: List<Int> = emptyList(),
) {
    val currentTrack: AudioTrack?
        get() = items.getOrNull(currentIndex)

    fun effectiveOrder(): List<Int> =
        if (shuffleEnabled && shuffleOrder.size == items.size) shuffleOrder else items.indices.toList()

    fun nextTrackPreview(): AudioTrack? {
        val nextIdx = computeNextIndex(userSkipped = false) ?: return null
        return items.getOrNull(nextIdx)
    }

    internal fun computeNextIndex(userSkipped: Boolean): Int? {
        if (items.isEmpty() || currentIndex !in items.indices) return null
        if (!userSkipped && repeatMode == RepeatMode.ONE) return currentIndex

        val order = effectiveOrder()
        val posInOrder = order.indexOf(currentIndex).takeIf { it >= 0 } ?: 0
        val nextPos = posInOrder + 1

        return when {
            nextPos < order.size -> order[nextPos]
            repeatMode == RepeatMode.ALL || (userSkipped && repeatMode == RepeatMode.ONE && order.size > 1) ->
                order.first()
            else -> null
        }
    }

    internal fun computePreviousIndex(): Int? {
        if (items.isEmpty() || currentIndex !in items.indices) return null
        val order = effectiveOrder()
        val posInOrder = order.indexOf(currentIndex).takeIf { it >= 0 } ?: 0
        val prevPos = posInOrder - 1
        return when {
            prevPos >= 0 -> order[prevPos]
            repeatMode == RepeatMode.ALL -> order.last()
            else -> order.first()
        }
    }
}

/**
 * Pure thread-safe playback queue state machine (zero Android dependencies).
 *
 * When shuffle is toggled on, the currently playing track is pinned at index `0` of [shuffleOrder]
 * via a deterministic-injectable Fisher-Yates permutation so enabling shuffle never jumps tracks.
 */
class QueueManager(
    private val random: Random = Random.Default,
) {
    private val lock = Any()
    private val _state = MutableStateFlow(QueueState())
    val state: StateFlow<QueueState> = _state.asStateFlow()

    fun setQueue(
        tracks: List<AudioTrack>,
        startIndex: Int = 0,
        shuffle: Boolean = _state.value.shuffleEnabled,
        repeatMode: RepeatMode = _state.value.repeatMode,
    ): AudioTrack? = synchronized(lock) {
        if (tracks.isEmpty()) {
            _state.value = QueueState(shuffleEnabled = shuffle, repeatMode = repeatMode)
            return null
        }
        val safeStart = if (startIndex < 0 && shuffle) {
            random.nextInt(tracks.size)
        } else {
            startIndex.coerceIn(0, tracks.lastIndex)
        }
        val order = if (shuffle) buildShuffleOrder(tracks.size, safeStart) else emptyList()
        _state.value = QueueState(
            items = tracks.toList(),
            currentIndex = safeStart,
            shuffleEnabled = shuffle,
            repeatMode = repeatMode,
            shuffleOrder = order,
        )
        _state.value.currentTrack
    }

    fun next(userSkipped: Boolean = true): AudioTrack? = synchronized(lock) {
        val current = _state.value
        val targetIdx = current.computeNextIndex(userSkipped = userSkipped) ?: return null
        _state.value = current.copy(currentIndex = targetIdx)
        _state.value.currentTrack
    }

    /**
     * Rewinds to start of track if [positionMs] > 3000 ms, otherwise steps to previous track.
     * Returns `(trackToPlay, shouldRestartSameTrack)`.
     */
    fun previous(positionMs: Long): Pair<AudioTrack?, Boolean> = synchronized(lock) {
        val current = _state.value
        val active = current.currentTrack ?: return null to false
        if (positionMs > REWIND_THRESHOLD_MS) {
            return active to true
        }
        val targetIdx = current.computePreviousIndex() ?: return active to true
        _state.value = current.copy(currentIndex = targetIdx)
        _state.value.currentTrack to false
    }

    fun jumpToIndex(index: Int): AudioTrack? = synchronized(lock) {
        val current = _state.value
        if (index !in current.items.indices) return null
        _state.value = current.copy(currentIndex = index)
        _state.value.currentTrack
    }

    fun toggleShuffle(): Boolean = synchronized(lock) {
        val current = _state.value
        val nextShuffle = !current.shuffleEnabled
        val newOrder = if (nextShuffle && current.items.isNotEmpty()) {
            buildShuffleOrder(current.items.size, current.currentIndex.coerceAtLeast(0))
        } else {
            emptyList()
        }
        _state.value = current.copy(shuffleEnabled = nextShuffle, shuffleOrder = newOrder)
        nextShuffle
    }

    fun cycleRepeatMode(): RepeatMode = synchronized(lock) {
        val nextMode = when (_state.value.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        _state.value = _state.value.copy(repeatMode = nextMode)
        nextMode
    }

    /** Moves a track between two positions of the order on screen, which is the shuffle order while shuffled. */
    fun moveTrack(fromIndex: Int, toIndex: Int) {
        synchronized(lock) {
        val current = _state.value
        if (fromIndex !in current.items.indices || toIndex !in current.items.indices || fromIndex == toIndex) {
            return
        }
        if (current.shuffleEnabled) {
            val order = current.effectiveOrder().toMutableList()
            order.add(toIndex, order.removeAt(fromIndex))
            _state.value = current.copy(shuffleOrder = order)
            return
        }
        val mutable = current.items.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)

        val newCurrent = when (current.currentIndex) {
            fromIndex -> toIndex
            in minOf(fromIndex, toIndex)..maxOf(fromIndex, toIndex) ->
                if (fromIndex < toIndex) current.currentIndex - 1 else current.currentIndex + 1
            else -> current.currentIndex
        }
        _state.value = current.copy(items = mutable, currentIndex = newCurrent)
        }
    }

    fun removeTrackAt(index: Int): AudioTrack? = synchronized(lock) {
        val current = _state.value
        if (index !in current.items.indices) return current.currentTrack
        val mutable = current.items.toMutableList()
        mutable.removeAt(index)

        if (mutable.isEmpty()) {
            _state.value = QueueState(
                shuffleEnabled = current.shuffleEnabled,
                repeatMode = current.repeatMode,
            )
            return null
        }

        val newOrder = current.shuffleOrder.filter { it != index }.map { if (it > index) it - 1 else it }
        val newCurrent = when {
            index < current.currentIndex -> current.currentIndex - 1
            index > current.currentIndex -> current.currentIndex
            newOrder.isEmpty() -> index.coerceAtMost(mutable.lastIndex)
            // Shuffled: the removed track's successor in shuffle order now sits at its old position.
            else -> newOrder[current.shuffleOrder.indexOf(index).coerceIn(0, newOrder.lastIndex)]
        }
        _state.value = current.copy(
            items = mutable,
            currentIndex = newCurrent,
            shuffleOrder = newOrder,
        )
        _state.value.currentTrack
    }

    fun enqueueNext(track: AudioTrack) {
        synchronized(lock) {
        val current = _state.value
        if (current.items.isEmpty()) {
            setQueue(listOf(track), 0)
            return
        }
        val insertIdx = (current.currentIndex + 1).coerceIn(0, current.items.size)
        val mutable = current.items.toMutableList().apply { add(insertIdx, track) }
        val newOrder = current.shuffleOrder.flatMap { slot ->
            val shifted = if (slot >= insertIdx) slot + 1 else slot
            if (slot == current.currentIndex) listOf(shifted, insertIdx) else listOf(shifted)
        }
        _state.value = current.copy(items = mutable, shuffleOrder = newOrder)
        }
    }

    fun enqueueEnd(track: AudioTrack) {
        synchronized(lock) {
        val current = _state.value
        if (current.items.isEmpty()) {
            setQueue(listOf(track), 0)
            return
        }
        val mutable = current.items + track
        val newOrder = if (current.shuffleEnabled) {
            current.shuffleOrder + mutable.lastIndex
        } else {
            emptyList()
        }
        _state.value = current.copy(items = mutable, shuffleOrder = newOrder)
        }
    }

    fun updateTrackLiked(trackId: Long, isLiked: Boolean) {
        synchronized(lock) {
            val current = _state.value
            if (current.items.none { it.id == trackId }) return
            val updated = current.items.map { item ->
                if (item.id == trackId) item.copy(isLiked = isLiked) else item
            }
            _state.value = current.copy(items = updated)
        }
    }

    /** Swaps a temporary network entry in place for its real indexed library track without interrupting playback. */
    fun replaceTrack(oldId: Long, replacement: AudioTrack) {
        synchronized(lock) {
            val current = _state.value
            if (current.items.none { it.id == oldId }) return
            val updated = current.items.map { item ->
                if (item.id == oldId) replacement else item
            }
            _state.value = current.copy(items = updated)
        }
    }

    /** Refreshes metadata for matching queued tracks without changing queue order or playback state. */
    fun refreshTracks(tracksById: Map<Long, AudioTrack>) {
        synchronized(lock) {
            val current = _state.value
            if (current.items.isEmpty() || tracksById.isEmpty()) return
            var changed = false
            val updated = current.items.map { item ->
                val next = tracksById[item.id]
                if (next != null && next != item) {
                    changed = true
                    if (next.durationMs <= 0L && item.durationMs > 0L) next.copy(durationMs = item.durationMs) else next
                } else {
                    item
                }
            }
            if (changed) _state.value = current.copy(items = updated)
        }
    }

    private fun buildShuffleOrder(size: Int, anchorIndex: Int): List<Int> {
        if (size <= 0) return emptyList()
        val safeAnchor = anchorIndex.coerceIn(0, size - 1)
        val remaining = (0 until size).filter { it != safeAnchor }.toMutableList()
        // Fisher-Yates shuffle
        for (i in remaining.lastIndex downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = remaining[i]
            remaining[i] = remaining[j]
            remaining[j] = tmp
        }
        return buildList(size) {
            add(safeAnchor)
            addAll(remaining)
        }
    }

    companion object {
        const val REWIND_THRESHOLD_MS = 3_000L
    }
}
