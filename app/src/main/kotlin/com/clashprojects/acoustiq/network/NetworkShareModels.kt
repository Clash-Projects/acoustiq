package com.clashprojects.acoustiq.network

import com.clashprojects.acoustiq.library.AudioFormat
import java.util.Locale

enum class NetworkShareType(val label: String, val signalOriginLabel: String) {
    WEBDAV("WebDAV", "Network (WebDAV)"),
    SMB("SMB", "Network (SMB)"),
}

/**
 * Saved share metadata without secrets; passwords are fetched on demand from [NetworkShareStore].
 */
data class NetworkShareConfig(
    val id: String,
    val name: String,
    val type: NetworkShareType,
    val endpoint: String,
    val basePath: String = "",
    val username: String = "",
    val shareName: String = "",
    val hasPassword: Boolean = false,
)

data class NetworkEntry(
    val path: String,
    val displayName: String,
    val isFolder: Boolean,
    val sizeBytes: Long = -1L,
    val contentType: String? = null,
) {
    val isAudio: Boolean
        get() = !isFolder && NetworkSharePaths.isSupportedAudio(displayName.ifBlank { path })

    val isImage: Boolean
        get() = !isFolder && NetworkSharePaths.isImageFile(displayName.ifBlank { path })
}

data class NetworkListing(
    val currentPath: String,
    val entries: List<NetworkEntry>,
)

object NetworkSharePaths {
    private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")

    fun isSupportedAudio(nameOrPath: String): Boolean {
        val ext = extensionOf(nameOrPath)
        return ext.isNotEmpty() && ext in AudioFormat.SUPPORTED_EXTENSIONS
    }

    fun isImageFile(nameOrPath: String): Boolean {
        val ext = extensionOf(nameOrPath)
        return ext.isNotEmpty() && ext in IMAGE_EXTENSIONS
    }

    fun extensionOf(nameOrPath: String): String {
        val clean = nameOrPath.substringBefore('?').substringBefore('#').trimEnd('/')
        val last = clean.substringAfterLast('/')
        return last.substringAfterLast('.', "").lowercase(Locale.ROOT)
    }

    /** Keeps display paths slash-separated and normalized across WebDAV and future SMB shares. */
    fun normalizeDisplayPath(raw: String): String =
        raw.replace('\\', '/')
            .replace(Regex("/+"), "/")
            .trim('/')
}
