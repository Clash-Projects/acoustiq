package com.clashprojects.acoustiq.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persists user-granted SAF tree URIs (SD cards, OTG storage, custom folders).
 */
class StagingAreaRepository(
    context: Context,
    private val onChanged: () -> Unit = {},
) {
    private val appContext = context.applicationContext
    private val prefs by lazy {
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val _treeUris = MutableStateFlow<List<Uri>>(loadTreeUris())
    val treeUris: StateFlow<List<Uri>> = _treeUris.asStateFlow()

    fun addTreeUri(uri: Uri) {
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }.onFailure { err ->
            Log.w(TAG, "Unable to take persistable URI permission for $uri", err)
        }

        val updated = (_treeUris.value.filterNot { it == uri } + uri)
        saveTreeUris(updated)
        onChanged()
    }

    fun removeTreeUri(uri: Uri) {
        runCatching {
            appContext.contentResolver.releasePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }

        val updated = _treeUris.value.filterNot { it == uri }
        saveTreeUris(updated)
        onChanged()
    }

    fun getTreeUris(): List<Uri> = _treeUris.value

    private fun loadTreeUris(): List<Uri> {
        val raw = prefs.getStringSet(KEY_TREE_URIS, emptySet()).orEmpty()
        return raw.mapNotNull { value -> runCatching { Uri.parse(value) }.getOrNull() }
            .sortedBy { it.toString() }
    }

    private fun saveTreeUris(uris: List<Uri>) {
        prefs.edit()
            .putStringSet(KEY_TREE_URIS, uris.mapTo(LinkedHashSet()) { it.toString() })
            .apply()
        _treeUris.value = uris
    }

    companion object {
        private const val TAG = "StagingAreaRepository"
        private const val PREFS_NAME = "acoustiq_staging_folders"
        private const val KEY_TREE_URIS = "saf_tree_uris"
    }
}
