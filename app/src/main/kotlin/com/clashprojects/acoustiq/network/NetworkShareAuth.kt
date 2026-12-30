package com.clashprojects.acoustiq.network

import java.util.Base64
import java.util.Locale

/**
 * Host-scoped HTTP Basic auth helpers. Keeping host matching explicit prevents
 * credentials from leaking when a server redirects to another host or downgrades TLS.
 */
object NetworkShareAuth {

    fun basicAuthHeader(username: String, password: String): String? {
        if (username.isEmpty() && password.isEmpty()) return null
        val raw = "$username:$password".toByteArray(Charsets.UTF_8)
        return "Basic ${Base64.getEncoder().encodeToString(raw)}"
    }

    fun shouldAuthorize(expectedHost: String?, requestHost: String?, header: String?): Boolean {
        if (expectedHost.isNullOrBlank() || requestHost.isNullOrBlank() || header.isNullOrBlank()) {
            return false
        }
        return normalizeHost(expectedHost) == normalizeHost(requestHost)
    }

    fun canFollowRedirect(
        fromScheme: String,
        fromHost: String,
        fromPort: Int,
        toScheme: String,
        toHost: String,
        toPort: Int,
    ): RedirectDecision {
        val fromS = fromScheme.lowercase(Locale.ROOT)
        val toS = toScheme.lowercase(Locale.ROOT)
        if (toS != "http" && toS != "https") {
            return RedirectDecision(allowed = false, keepAuth = false, reason = "Blocked redirect scheme: $toScheme")
        }
        if (fromS == "https" && toS == "http") {
            return RedirectDecision(allowed = false, keepAuth = false, reason = "Refused HTTPS to HTTP redirect")
        }
        if (toS == "http" && !NetworkCleartextPolicy.isPlainHttpAllowedHost(toHost)) {
            return RedirectDecision(allowed = false, keepAuth = false, reason = "Plain HTTP is limited to your local network")
        }
        val sameOrigin = fromS == toS &&
            normalizeHost(fromHost) == normalizeHost(toHost) &&
            effectivePort(fromS, fromPort) == effectivePort(toS, toPort)
        return RedirectDecision(allowed = true, keepAuth = sameOrigin, reason = null)
    }

    fun normalizeHost(raw: String): String =
        raw.trim().removePrefix("[").removeSuffix("]").trimEnd('.').lowercase(Locale.ROOT)

    private fun effectivePort(scheme: String, port: Int): Int = when {
        port > 0 -> port
        scheme == "https" -> 443
        else -> 80
    }

    data class RedirectDecision(
        val allowed: Boolean,
        val keepAuth: Boolean,
        val reason: String?,
    )
}
