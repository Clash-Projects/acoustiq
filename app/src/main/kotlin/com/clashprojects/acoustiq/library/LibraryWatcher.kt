package com.clashprojects.acoustiq.library

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Watches `MediaStore.Audio.Media.EXTERNAL_CONTENT_URI` via [ContentObserver] and triggers
 * an incremental debounced library refresh whenever tracks are added, modified, or removed.
 */
class LibraryWatcher(
    context: Context,
    private val libraryRepository: LibraryRepository,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val appContext = context.applicationContext
    private var debounceJob: Job? = null

    @Volatile
    private var registered = false

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            scheduleRefresh()
        }
    }

    fun start() {
        if (registered) return
        registered = true
        runCatching {
            appContext.contentResolver.registerContentObserver(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                true,
                observer,
            )
        }.onFailure { err ->
            registered = false
            Log.w(TAG, "Unable to register MediaStore observer: ${err.message}")
        }
    }

    fun stop() {
        if (!registered) return
        registered = false
        debounceJob?.cancel()
        runCatching {
            appContext.contentResolver.unregisterContentObserver(observer)
        }
    }

    private fun scheduleRefresh() {
        if (!libraryRepository.hasAudioPermission()) return
        debounceJob?.cancel()
        debounceJob = scope.launch {
            delay(DEBOUNCE_MS)
            Log.i(TAG, "MediaStore change detected — triggering incremental refresh")
            libraryRepository.scanNow()
        }
    }

    companion object {
        private const val TAG = "LibraryWatcher"
        private const val DEBOUNCE_MS = 1_500L
    }
}
