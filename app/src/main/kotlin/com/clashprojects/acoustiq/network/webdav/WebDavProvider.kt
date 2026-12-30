package com.clashprojects.acoustiq.network.webdav

import com.clashprojects.acoustiq.network.NetworkCleartextPolicy
import com.clashprojects.acoustiq.network.NetworkEntry
import com.clashprojects.acoustiq.network.NetworkListing
import com.clashprojects.acoustiq.network.NetworkShareAuth
import com.clashprojects.acoustiq.network.NetworkShareConfig
import com.clashprojects.acoustiq.network.NetworkSharePaths
import com.clashprojects.acoustiq.network.NetworkShareProvider
import com.clashprojects.acoustiq.network.NetworkShareType
import com.clashprojects.acoustiq.network.NetworkTrackCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Direct OkHttp WebDAV client using PROPFIND Depth: 1 for browsing.
 * Redirects are followed manually so Authorization never leaks to another host
 * and plain HTTP never leaves private/local networks.
 */
class WebDavProvider(
    private val client: OkHttpClient = defaultClient(),
) : NetworkShareProvider {

    override val type: NetworkShareType = NetworkShareType.WEBDAV

    override suspend fun testConnection(config: NetworkShareConfig, password: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val rootUrl = buildFolderUrl(config, config.basePath)
                validateUrl(rootUrl)
                val auth = NetworkShareAuth.basicAuthHeader(config.username, password)
                executeWithSafeRedirects(
                    initialUrl = rootUrl,
                    originHost = rootUrl.toHttpUrlOrNull()?.host,
                    authHeader = auth,
                    method = "PROPFIND",
                    depth = "0",
                    body = PROPFIND_BODY,
                ).use { response ->
                    if (response.code !in 200..299 && response.code != 207) {
                        throw IOException(friendlyHttpError(response.code))
                    }
                }
            }
        }

    override suspend fun listFolder(
        config: NetworkShareConfig,
        password: String,
        folderPath: String,
    ): Result<NetworkListing> = withContext(Dispatchers.IO) {
        runCatching {
            val targetUrl = if (folderPath.startsWith("http://", true) || folderPath.startsWith("https://", true)) {
                folderPath
            } else {
                buildFolderUrl(config, folderPath)
            }
            validateUrl(targetUrl)
            val auth = NetworkShareAuth.basicAuthHeader(config.username, password)
            val entries = executeWithSafeRedirects(
                initialUrl = targetUrl,
                originHost = config.endpoint.toHttpUrlOrNull()?.host ?: targetUrl.toHttpUrlOrNull()?.host,
                authHeader = auth,
                method = "PROPFIND",
                depth = "1",
                body = PROPFIND_BODY,
            ).use { response ->
                if (response.code != 207 && response.code !in 200..299) {
                    throw IOException(friendlyHttpError(response.code))
                }
                val xml = response.body?.string().orEmpty()
                WebDavXmlParser.parseMultistatusOrThrow(xml, targetUrl)
            }

            val folderCover = entries.firstOrNull { !it.isFolder && NetworkSharePaths.isFolderCoverName(it.displayName) }
            val visible = entries
                .filter { it.isFolder || it.isAudio }
                .sortedWith(compareBy<NetworkEntry>({ !it.isFolder }, { it.displayName.lowercase(Locale.ROOT) }))
            NetworkListing(currentPath = targetUrl, entries = visible, folderCover = folderCover)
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
            validateUrl(entry.path)
            val auth = NetworkShareAuth.basicAuthHeader(config.username, password)
            executeWithSafeRedirects(
                initialUrl = entry.path,
                originHost = config.endpoint.toHttpUrlOrNull()?.host ?: entry.path.toHttpUrlOrNull()?.host,
                authHeader = auth,
                method = "GET",
            ).use { response ->
                if (response.code !in 200..299) {
                    throw IOException(friendlyHttpError(response.code))
                }
                val body = response.body ?: throw IOException("Empty response from server")
                val expected = body.contentLength().takeIf { it > 0L } ?: entry.sizeBytes
                body.byteStream().use { input ->
                    cache.writeStream(
                        shareId = config.id,
                        remotePath = entry.path,
                        fileNameHint = entry.displayName,
                        input = input,
                        expectedBytes = expected,
                        protectPath = protectPath,
                        onProgress = onProgress,
                    )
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
            validateUrl(entry.path)
            val auth = NetworkShareAuth.basicAuthHeader(config.username, password)
            executeWithSafeRedirects(
                initialUrl = entry.path,
                originHost = config.endpoint.toHttpUrlOrNull()?.host ?: entry.path.toHttpUrlOrNull()?.host,
                authHeader = auth,
                method = "GET",
            ).use { response ->
                if (response.code !in 200..299) {
                    throw IOException(friendlyHttpError(response.code))
                }
                val body = response.body ?: throw IOException("Empty response from server")
                val declared = body.contentLength()
                if (declared > maxBytes) throw IOException("File is too large to read in memory")
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0L
                body.byteStream().use { input ->
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > maxBytes) throw IOException("File is too large to read in memory")
                        out.write(buf, 0, read)
                    }
                }
                out.toByteArray()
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
            validateUrl(entry.path)
            val auth = NetworkShareAuth.basicAuthHeader(config.username, password)
            val end = offset + length - 1L
            executeWithSafeRedirects(
                initialUrl = entry.path,
                originHost = config.endpoint.toHttpUrlOrNull()?.host ?: entry.path.toHttpUrlOrNull()?.host,
                authHeader = auth,
                method = "GET",
                extraHeaders = mapOf("Range" to "bytes=$offset-$end"),
            ).use { response ->
                if (response.code != 206 && response.code != 200) {
                    throw IOException(friendlyHttpError(response.code))
                }
                if (response.code == 200 && offset > 0L) return@runCatching ByteArray(0)
                val body = response.body ?: return@runCatching ByteArray(0)
                val out = ByteArrayOutputStream(length.coerceAtMost(64 * 1024))
                val buf = ByteArray(16 * 1024)
                var remaining = length
                body.byteStream().use { input ->
                    while (remaining > 0) {
                        val read = input.read(buf, 0, minOf(buf.size, remaining))
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        remaining -= read
                    }
                }
                out.toByteArray()
            }
        }
    }

    private fun executeWithSafeRedirects(
        initialUrl: String,
        originHost: String?,
        authHeader: String?,
        method: String,
        depth: String? = null,
        body: okhttp3.RequestBody? = null,
        extraHeaders: Map<String, String> = emptyMap(),
    ): Response {
        var currentUrl = initialUrl.toHttpUrlOrNull() ?: throw IOException("Enter a valid http:// or https:// URL")
        var keepAuth = NetworkShareAuth.shouldAuthorize(originHost, currentUrl.host, authHeader)
        for (hop in 0..MAX_REDIRECTS) {
            NetworkCleartextPolicy.checkUrl(currentUrl.toString())?.let { throw IOException(it) }
            val builder = Request.Builder().url(currentUrl)
            if (depth != null) builder.header("Depth", depth)
            extraHeaders.forEach { (k, v) -> builder.header(k, v) }
            if (keepAuth && authHeader != null && NetworkShareAuth.shouldAuthorize(originHost, currentUrl.host, authHeader)) {
                builder.header("Authorization", authHeader)
            }
            builder.method(method, body)
            val response = client.newCall(builder.build()).execute()
            if (response.code !in REDIRECT_CODES) return response

            val location = response.header("Location")
            response.close()
            if (location.isNullOrBlank()) throw IOException("Server sent an empty redirect")
            val nextUrl: HttpUrl = currentUrl.resolve(location)
                ?: throw IOException("Server sent an invalid redirect URL")
            val decision = NetworkShareAuth.canFollowRedirect(
                fromScheme = currentUrl.scheme,
                fromHost = currentUrl.host,
                fromPort = currentUrl.port,
                toScheme = nextUrl.scheme,
                toHost = nextUrl.host,
                toPort = nextUrl.port,
            )
            if (!decision.allowed) throw IOException(decision.reason ?: "Redirect blocked")
            keepAuth = keepAuth && decision.keepAuth
            currentUrl = nextUrl
        }
        throw IOException("Too many redirects from server")
    }

    private fun buildFolderUrl(config: NetworkShareConfig, relativePath: String): String {
        val base = config.endpoint.trim().trimEnd('/')
        val clean = NetworkSharePaths.normalizeDisplayPath(relativePath)
        return if (clean.isEmpty()) base else "$base/$clean"
    }

    private fun validateUrl(url: String) {
        val refusal = NetworkCleartextPolicy.checkUrl(url)
        if (refusal != null) throw IOException(refusal)
    }

    private fun friendlyHttpError(code: Int): String = when (code) {
        401, 403 -> "Sign-in failed ($code). Check username and password."
        404 -> "Folder or file not found (404)"
        405 -> "Server does not allow WebDAV folder listing (405)"
        else -> "Server replied with error $code"
    }

    companion object {
        private const val MAX_REDIRECTS = 5
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
        private val PROPFIND_BODY = """<?xml version="1.0" encoding="utf-8"?>
<d:propfind xmlns:d="DAV:">
  <d:prop>
    <d:displayname/>
    <d:resourcetype/>
    <d:getcontenttype/>
    <d:getcontentlength/>
  </d:prop>
</d:propfind>
""".trimIndent().toRequestBody("application/xml; charset=utf-8".toMediaType())

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}
