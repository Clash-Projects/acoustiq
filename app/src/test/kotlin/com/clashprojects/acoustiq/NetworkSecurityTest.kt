package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.network.NetworkCleartextPolicy
import com.clashprojects.acoustiq.network.NetworkShareAuth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkSecurityTest {

    @Test
    fun authHeaderIsScopedToMatchingHostOnly() {
        val header = NetworkShareAuth.basicAuthHeader("ayush", "secret")
        assertNotNull(header)
        assertTrue(NetworkShareAuth.shouldAuthorize("nas.local", "NAS.LOCAL.", header))
        assertFalse(NetworkShareAuth.shouldAuthorize("nas.local", "evil.example.com", header))
        assertFalse(NetworkShareAuth.shouldAuthorize("nas.local", "sub.nas.local", header))
        assertFalse(NetworkShareAuth.shouldAuthorize("nas.local", "nas.local", null))
        assertFalse(NetworkShareAuth.shouldAuthorize("nas.local", "nas.local", " "))
        assertNull(NetworkShareAuth.basicAuthHeader("", ""))
    }

    @Test
    fun redirectsDropAuthAcrossHostsAndRefuseHttpsDowngrade() {
        val sameOrigin = NetworkShareAuth.canFollowRedirect(
            fromScheme = "https", fromHost = "nas.local", fromPort = 443,
            toScheme = "https", toHost = "NAS.LOCAL", toPort = 443,
        )
        assertTrue(sameOrigin.allowed)
        assertTrue(sameOrigin.keepAuth)

        val crossHost = NetworkShareAuth.canFollowRedirect(
            fromScheme = "https", fromHost = "nas.local", fromPort = 443,
            toScheme = "https", toHost = "cdn.other.example", toPort = 443,
        )
        assertTrue(crossHost.allowed)
        assertFalse(crossHost.keepAuth)

        val differentPort = NetworkShareAuth.canFollowRedirect(
            fromScheme = "http", fromHost = "192.168.1.10", fromPort = 8080,
            toScheme = "http", toHost = "192.168.1.10", toPort = 9090,
        )
        assertTrue(differentPort.allowed)
        assertFalse(differentPort.keepAuth)

        val downgrade = NetworkShareAuth.canFollowRedirect(
            fromScheme = "https", fromHost = "nas.local", fromPort = 443,
            toScheme = "http", toHost = "nas.local", toPort = 80,
        )
        assertFalse(downgrade.allowed)
        assertFalse(downgrade.keepAuth)

        val publicHttp = NetworkShareAuth.canFollowRedirect(
            fromScheme = "http", fromHost = "192.168.1.10", fromPort = 8080,
            toScheme = "http", toHost = "8.8.8.8", toPort = 80,
        )
        assertFalse(publicHttp.allowed)
        assertFalse(publicHttp.keepAuth)
    }

    @Test
    fun plainHttpAllowedOnlyOnLoopbackPrivateLanAndLocalNames() {
        listOf(
            "localhost", "127.0.0.1", "::1", "[::1]",
            "192.168.1.10", "10.0.0.5", "172.16.0.1", "172.31.255.4",
            "100.64.0.1", "100.101.102.103",
            "fd12:3456::1", "fc00::1",
            "nas.local", "NAS.LOCAL.",
        ).forEach { host ->
            assertTrue("Expected LAN allowed for $host", NetworkCleartextPolicy.isPlainHttpAllowedHost(host))
        }

        listOf(
            "example.com", "8.8.8.8", "172.32.0.1", "172.15.255.255",
            "169.254.169.254", "fe80::1", "local", ".local",
            "evil.local.example.com", "999.1.1.1", "",
        ).forEach { host ->
            assertFalse("Expected LAN rejected for $host", NetworkCleartextPolicy.isPlainHttpAllowedHost(host))
        }

        assertNull(NetworkCleartextPolicy.checkUrl("http://192.168.1.10:8080/music"))
        assertNull(NetworkCleartextPolicy.checkUrl("https://dav.example.com/music"))
        assertNotNull(NetworkCleartextPolicy.checkUrl("http://dav.example.com/music"))
        assertEquals("Enter an http:// or https:// server address", NetworkCleartextPolicy.checkUrl("ftp://192.168.1.10"))
    }
}
