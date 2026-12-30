package com.clashprojects.acoustiq.network

import android.content.Context
import com.clashprojects.acoustiq.network.smb.SmbProvider
import com.clashprojects.acoustiq.network.webdav.WebDavProvider
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/**
 * Coordinates saved shares, provider lookup, and the bounded local temp cache.
 * Zero LAN scanning runs on init or launch.
 */
class NetworkShareManager(context: Context) {
    private val appContext = context.applicationContext
    val store = NetworkShareStore(appContext)
    val cache = NetworkTrackCache.fromCacheDir(appContext.cacheDir)
    val coverLoader = NetworkCoverLoader(appContext, this)
    val shares: StateFlow<List<NetworkShareConfig>> = store.shares

    private val webDavProvider = WebDavProvider()
    private val smbProvider = SmbProvider()

    fun providerFor(type: NetworkShareType): NetworkShareProvider = when (type) {
        NetworkShareType.WEBDAV -> webDavProvider
        NetworkShareType.SMB -> smbProvider
    }

    fun invalidateShare(shareId: String) {
        smbProvider.invalidate(shareId)
    }

    suspend fun testConnection(config: NetworkShareConfig, password: String): Result<Unit> =
        providerFor(config.type).testConnection(config, password)

    suspend fun listFolder(config: NetworkShareConfig, folderPath: String): Result<NetworkListing> {
        val password = store.getPassword(config.id)
        return providerFor(config.type).listFolder(config, password, folderPath)
    }

    suspend fun downloadTrack(
        config: NetworkShareConfig,
        entry: NetworkEntry,
        protectPath: String? = null,
        onProgress: ((bytesRead: Long, totalBytes: Long) -> Unit)? = null,
    ): Result<File> {
        val password = store.getPassword(config.id)
        return providerFor(config.type).downloadToCache(config, password, entry, cache, protectPath, onProgress)
    }

    fun clearCache(protectPath: String? = null): Long =
        cache.clearAll(protectPath) + coverLoader.clearCache()
}
