package com.clashprojects.acoustiq.network.smb

import com.clashprojects.acoustiq.network.NetworkEntry
import com.clashprojects.acoustiq.network.NetworkListing
import com.clashprojects.acoustiq.network.NetworkShareConfig
import com.clashprojects.acoustiq.network.NetworkSharePaths
import com.clashprojects.acoustiq.network.NetworkShareProvider
import com.clashprojects.acoustiq.network.NetworkShareType
import com.clashprojects.acoustiq.network.NetworkTrackCache
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.connection.Connection
import com.hierynomus.smbj.session.Session
import com.hierynomus.smbj.share.DiskShare
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.EnumSet
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * SMB2/3 client built on smbj 0.15.0 (SMB1 is never used).
 * Each saved server owns a pooled connection that is dropped on edit or removal.
 */
class SmbProvider : NetworkShareProvider {

    override val type: NetworkShareType = NetworkShareType.SMB

    private data class PooledSession(
        val fingerprint: String,
        val client: SMBClient,
        val connection: Connection,
        val session: Session,
        val share: DiskShare,
    ) {
        fun closeQuietly() {
            runCatching { share.close() }
            runCatching { session.close() }
            runCatching { connection.close() }
            runCatching { client.close() }
        }
    }

    private val sessions = HashMap<String, PooledSession>()

    @Synchronized
    fun invalidate(shareId: String) {
        sessions.remove(shareId)?.closeQuietly()
    }

    @Synchronized
    fun invalidateAll() {
        sessions.values.forEach { it.closeQuietly() }
        sessions.clear()
    }

    override suspend fun testConnection(config: NetworkShareConfig, password: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                SmbPaths.checkServer(config.endpoint, config.shareName)?.let { throw IOException(it) }
                withShare(config, password) { diskShare ->
                    diskShare.list(SmbPaths.toWirePath(config.basePath))
                }
                Unit
            }
        }

    override suspend fun listFolder(
        config: NetworkShareConfig,
        password: String,
        folderPath: String,
    ): Result<NetworkListing> = withContext(Dispatchers.IO) {
        runCatching {
            SmbPaths.checkServer(config.endpoint, config.shareName)?.let { throw IOException(it) }
            val normalizedFolder = NetworkSharePaths.normalizeDisplayPath(folderPath)
            val wireDir = SmbPaths.toWirePath(normalizedFolder)
            val rawEntries = withShare(config, password) { diskShare ->
                diskShare.list(wireDir).mapNotNull { info ->
                    val name = info.fileName
                    if (name == "." || name == "..") return@mapNotNull null
                    val isFolder = (info.fileAttributes and FileAttributes.FILE_ATTRIBUTE_DIRECTORY.value) != 0L
                    NetworkEntry(
                        path = SmbPaths.joinDisplayPath(normalizedFolder, name),
                        displayName = name,
                        isFolder = isFolder,
                        sizeBytes = if (isFolder) -1L else info.endOfFile,
                    )
                }
            }
            val folderCover = rawEntries.firstOrNull { !it.isFolder && NetworkSharePaths.isFolderCoverName(it.displayName) }
            val visible = rawEntries
                .filter { it.isFolder || it.isAudio }
                .sortedWith(compareBy<NetworkEntry>({ !it.isFolder }, { it.displayName.lowercase(Locale.ROOT) }))
            NetworkListing(currentPath = normalizedFolder, entries = visible, folderCover = folderCover)
        }
    }

    override suspend fun downloadToCache(
        config: NetworkShareConfig,
        password: String,
        entry: NetworkEntry,
        cache: NetworkTrackCache,
        protectPath: String?,
        onProgress: ((bytesRead: Long, totalBytes: Long) -> Unit)?,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            cache.getCachedIfReady(config.id, entry.path, entry.displayName)?.let { return@runCatching it }
            SmbPaths.checkServer(config.endpoint, config.shareName)?.let { throw IOException(it) }
            withShare(config, password) { diskShare ->
                val remote = openReadOnly(diskShare, entry.path)
                try {
                    val length = runCatching { remote.length }.getOrDefault(entry.sizeBytes)
                    val stream = SmbBoundedInputStream(remote, length, DOWNLOAD_BUFFER_BYTES)
                    stream.use { input ->
                        cache.writeStream(
                            shareId = config.id,
                            remotePath = entry.path,
                            fileNameHint = entry.displayName,
                            input = input,
                            expectedBytes = length,
                            protectPath = protectPath,
                            onProgress = onProgress,
                        )
                    }
                } finally {
                    runCatching { remote.close() }
                }
            }
        }
    }

    override suspend fun readSmallBytes(
        config: NetworkShareConfig,
        password: String,
        entry: NetworkEntry,
        maxBytes: Long,
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            SmbPaths.checkServer(config.endpoint, config.shareName)?.let { throw IOException(it) }
            withShare(config, password) { diskShare ->
                val remote = openReadOnly(diskShare, entry.path)
                try {
                    val length = runCatching { remote.length }.getOrDefault(-1L)
                    if (length > maxBytes) throw IOException("File is too large to read in memory")
                    val out = ByteArrayOutputStream(
                        length.takeIf { it > 0L }?.coerceAtMost(maxBytes)?.toInt() ?: 8192,
                    )
                    val chunk = ByteArray(64 * 1024)
                    var offset = 0L
                    while (length < 0L || offset < length) {
                        val read = remote.read(chunk, offset, 0, chunk.size)
                        if (read <= 0) break
                        offset += read
                        if (offset > maxBytes) throw IOException("File is too large to read in memory")
                        out.write(chunk, 0, read)
                    }
                    out.toByteArray()
                } finally {
                    runCatching { remote.close() }
                }
            }
        }
    }

    override suspend fun readByteRange(
        config: NetworkShareConfig,
        password: String,
        entry: NetworkEntry,
        offset: Long,
        length: Int,
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            if (length <= 0 || offset < 0L) return@runCatching ByteArray(0)
            SmbPaths.checkServer(config.endpoint, config.shareName)?.let { throw IOException(it) }
            withShare(config, password) { diskShare ->
                val remote = openReadOnly(diskShare, entry.path)
                try {
                    val fileLength = runCatching { remote.length }.getOrDefault(-1L)
                    val targetLength = if (fileLength >= 0L) {
                        minOf(length.toLong(), (fileLength - offset).coerceAtLeast(0L)).toInt()
                    } else {
                        length
                    }
                    if (targetLength <= 0) return@withShare ByteArray(0)
                    val buf = ByteArray(targetLength)
                    var written = 0
                    var pos = offset
                    while (written < targetLength) {
                        val read = remote.read(buf, pos, written, targetLength - written)
                        if (read <= 0) break
                        written += read
                        pos += read
                    }
                    if (written == buf.size) buf else buf.copyOf(written)
                } finally {
                    runCatching { remote.close() }
                }
            }
        }
    }

    private fun <T> withShare(
        config: NetworkShareConfig,
        password: String,
        block: (DiskShare) -> T,
    ): T {
        return try {
            block(getOrOpenShare(config, password))
        } catch (_: IOException) {
            // Retry once only on dropped sockets; auth/status failures fail fast to avoid lockouts.
            invalidate(config.id)
            block(getOrOpenShare(config, password))
        }
    }

    @Synchronized
    private fun getOrOpenShare(config: NetworkShareConfig, password: String): DiskShare {
        val (host, port) = SmbPaths.splitHostPort(config.endpoint)
        val shareName = SmbPaths.cleanShareName(config.shareName)
        val fingerprint = "$host:$port|$shareName|${config.username}|${password.hashCode()}"
        val existing = sessions[config.id]
        if (existing != null && existing.fingerprint == fingerprint && existing.connection.isConnected) {
            return existing.share
        }
        existing?.closeQuietly()
        sessions.remove(config.id)

        val smbConfig = SmbConfig.builder()
            .withTimeout(20, TimeUnit.SECONDS)
            .withReadTimeout(30, TimeUnit.SECONDS)
            .withWriteTimeout(30, TimeUnit.SECONDS)
            .withTransactTimeout(30, TimeUnit.SECONDS)
            .build()
        val client = SMBClient(smbConfig)
        try {
            val connection = client.connect(host, port)
            val session = connection.authenticate(authFor(config.username, password))
            val diskShare = session.connectShare(shareName) as? DiskShare
                ?: throw IOException("\"$shareName\" is not a file share")
            sessions[config.id] = PooledSession(fingerprint, client, connection, session, diskShare)
            return diskShare
        } catch (err: Throwable) {
            runCatching { client.close() }
            throw err
        }
    }

    private fun openReadOnly(diskShare: DiskShare, displayPath: String): com.hierynomus.smbj.share.File =
        diskShare.openFile(
            SmbPaths.toWirePath(displayPath),
            EnumSet.of(AccessMask.GENERIC_READ),
            null,
            SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OPEN,
            null,
        )

    /**
     * Use guest() instead of anonymous() for blank credentials because smbj 0.15
     * crashes on Samba SMB3 sessions when no session key is produced.
     */
    internal fun authFor(username: String, password: String): AuthenticationContext =
        if (username.isBlank() && password.isBlank()) {
            AuthenticationContext.guest()
        } else {
            AuthenticationContext(username.trim(), password.toCharArray(), "")
        }

    /** Bounds reads to the server-reported length so EOF never returns stray bytes. */
    private class SmbBoundedInputStream(
        private val file: com.hierynomus.smbj.share.File,
        private val knownLength: Long,
        bufferSize: Int,
    ) : InputStream() {
        private val buf = ByteArray(bufferSize)
        private var bufPos = 0
        private var bufCount = 0
        private var fileOffset = 0L

        override fun read(): Int {
            val single = ByteArray(1)
            val n = read(single, 0, 1)
            return if (n <= 0) -1 else single[0].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len <= 0) return 0
            if (bufPos >= bufCount) {
                if (knownLength >= 0L && fileOffset >= knownLength) return -1
                val maxRead = if (knownLength >= 0L) {
                    minOf(buf.size.toLong(), knownLength - fileOffset).toInt()
                } else {
                    buf.size
                }
                if (maxRead <= 0) return -1
                val read = file.read(buf, fileOffset, 0, maxRead)
                if (read <= 0) return -1
                fileOffset += read
                bufPos = 0
                bufCount = read
            }
            val copy = minOf(len, bufCount - bufPos)
            System.arraycopy(buf, bufPos, b, off, copy)
            bufPos += copy
            return copy
        }
    }

    companion object {
        private const val DOWNLOAD_BUFFER_BYTES = 1024 * 1024
    }
}
