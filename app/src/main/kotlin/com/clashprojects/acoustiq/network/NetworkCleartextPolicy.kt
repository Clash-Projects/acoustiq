package com.clashprojects.acoustiq.network

import java.util.Locale

/**
 * Limits plain `http://` traffic strictly to this device and private local networks.
 * Public hosts and link-local addresses must use `https://`.
 */
object NetworkCleartextPolicy {

    fun checkUrl(url: String): String? {
        val trimmed = url.trim()
        val scheme = trimmed.substringBefore("://", "").lowercase(Locale.ROOT)
        if (scheme == "https") return null
        if (scheme != "http") return "Enter an http:// or https:// server address"
        val host = extractHost(trimmed) ?: return "Enter a valid server address"
        return if (isPlainHttpAllowedHost(host)) {
            null
        } else {
            "Plain HTTP is only allowed on your local network. Use HTTPS for public servers."
        }
    }

    fun isPlainHttpAllowedHost(rawHost: String): Boolean {
        val host = rawHost.trim().removePrefix("[").removeSuffix("]").substringBefore('%')
            .trimEnd('.').lowercase(Locale.ROOT)
        if (host.isEmpty()) return false
        if (host == "localhost" || host.endsWith(".localhost")) return true

        val ipv4 = parseIpv4(host)
        if (ipv4 != null) {
            val a = ipv4[0]
            val b = ipv4[1]
            if (a == 127) return true
            if (a == 169 && b == 254) return false // Never allow cloud metadata / link-local.
            if (a == 10) return true
            if (a == 172 && b in 16..31) return true
            if (a == 192 && b == 168) return true
            if (a == 100 && b in 64..127) return true // Private VPN ranges (e.g. CGNAT / mesh).
            return false
        }

        if (':' in host) {
            if (host == "::1" || host == "0:0:0:0:0:0:0:1") return true
            val firstGroup = host.substringBefore(':').toIntOrNull(16) ?: return false
            if ((firstGroup and 0xFFC0) == 0xFE80) return false // Link-local IPv6.
            return (firstGroup and 0xFE00) == 0xFC00 // Unique-local IPv6 (fc00::/7).
        }

        // mDNS `.local` names resolve on the local network only; reject bare "local" and multi-domain spoofs.
        if (host.endsWith(".local") && host.length > ".local".length) {
            val labels = host.split('.')
            if (labels.all { it.isNotEmpty() && VALID_LABEL.matches(it) }) {
                return true
            }
        }
        return false
    }

    private fun extractHost(url: String): String? {
        val afterScheme = url.substringAfter("://", "")
        if (afterScheme.isEmpty()) return null
        val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
            .substringAfterLast('@')
        if (authority.isEmpty()) return null
        return if (authority.startsWith('[')) {
            val end = authority.indexOf(']')
            if (end <= 1) null else authority.substring(1, end)
        } else {
            authority.substringBefore(':').takeIf { it.isNotEmpty() }
        }
    }

    private fun parseIpv4(host: String): IntArray? {
        val parts = host.split('.')
        if (parts.size != 4) return null
        val out = IntArray(4)
        for (i in 0 until 4) {
            val p = parts[i]
            if (p.isEmpty() || p.length > 3 || !p.all { it in '0'..'9' }) return null
            val v = p.toIntOrNull() ?: return null
            if (v !in 0..255) return null
            out[i] = v
        }
        return out
    }

    private val VALID_LABEL = Regex("^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$")
}
