package com.clashprojects.acoustiq.network

import java.io.File

/**
 * Common contract for browsing and fetching tracks from a local network share.
 * Step 1 ships WebDAV; Step 2 (SMB2/3) plugs into the same interface.
 */
interface NetworkShareProvider {
    val type: NetworkShareType

    suspend fun testConnection(config: NetworkShareConfig, password: String): Result<Unit>

    suspend fun listFolder(
        config: NetworkShareConfig,
        password: String,
        folderPath: String,
    ): Result<NetworkListing>

    suspend fun downloadToCache(
        config: NetworkShareConfig,
        password: String,
        entry: NetworkEntry,
        cache: NetworkTrackCache,
        protectPath: String? = null,
        onProgress: ((bytesRead: Long, totalBytes: Long) -> Unit)? = null,
    ): Result<File>

    suspend fun readSmallBytes(
        config: NetworkShareConfig,
        password: String,
        entry: NetworkEntry,
        maxBytes: Long = DEFAULT_SMALL_READ_CAP_BYTES,
    ): Result<ByteArray>

    companion object {
        const val DEFAULT_SMALL_READ_CAP_BYTES: Long = 16L * 1024L * 1024L
    }
}
