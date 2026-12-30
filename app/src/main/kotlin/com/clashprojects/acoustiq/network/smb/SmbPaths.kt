package com.clashprojects.acoustiq.network.smb

import com.clashprojects.acoustiq.network.NetworkCleartextPolicy
import com.clashprojects.acoustiq.network.NetworkSharePaths
import java.util.Locale

/**
 * Pure JVM path and host helpers for SMB2/3 shares.
 * Display paths use forward slashes; wire calls convert to backslashes.
 */
object SmbPaths {
    const val DEFAULT_PORT = 445

    fun splitHostPort(raw: String): Pair<String, Int> {
        val cleaned = raw.trim()
            .removePrefix("smb://")
            .removePrefix("\\\\")
            .substringBefore('/')
            .substringBefore('\\')
        if (cleaned.startsWith('[')) {
            val host = cleaned.substringAfter('[').substringBefore(']').lowercase(Locale.ROOT)
            val port = cleaned.substringAfter("]:", "").toIntOrNull()
            return host to validPort(port)
        }
        val colonCount = cleaned.count { it == ':' }
        return if (colonCount == 1) {
            val host = cleaned.substringBefore(':').trim().lowercase(Locale.ROOT)
            val port = cleaned.substringAfter(':').toIntOrNull()
            host to validPort(port)
        } else {
            cleaned.trim().lowercase(Locale.ROOT) to DEFAULT_PORT
        }
    }

    fun checkServer(rawHost: String, shareName: String): String? {
        val (host, _) = splitHostPort(rawHost)
        if (host.isEmpty()) return "Enter a computer or NAS address"
        if (shareName.trim().trim('/', '\\').isEmpty()) return "Enter a share name"
        if (!NetworkCleartextPolicy.isPlainHttpAllowedHost(host)) {
            return "SMB is limited to your local network or private VPN."
        }
        return null
    }

    fun toWirePath(displayPath: String): String =
        NetworkSharePaths.normalizeDisplayPath(displayPath)
            .replace('/', '\\')
            .trim('\\')

    fun joinDisplayPath(parent: String, childName: String): String {
        val cleanParent = NetworkSharePaths.normalizeDisplayPath(parent)
        val cleanChild = childName.trim().trim('/', '\\')
        return when {
            cleanParent.isEmpty() -> cleanChild
            cleanChild.isEmpty() -> cleanParent
            else -> "$cleanParent/$cleanChild"
        }
    }

    fun cleanShareName(raw: String): String =
        raw.trim().trim('/', '\\')

    fun endpointLabel(rawHost: String): String {
        val (host, port) = splitHostPort(rawHost)
        val displayHost = if (':' in host) "[$host]" else host
        return if (port == DEFAULT_PORT) displayHost else "$displayHost:$port"
    }

    private fun validPort(port: Int?): Int =
        if (port != null && port in 1..65535) port else DEFAULT_PORT
}
