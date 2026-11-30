package com.clashprojects.acoustiq

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.security.MessageDigest

class AppInstallerBridgeTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun normalizeSha256_acceptsPrefixedAndRaw64HexStrings() {
        val hex = "a1b2c3d4" .repeat(8)
        assertEquals(hex, AppInstallerBridge.normalizeSha256("sha256:$hex"))
        assertEquals(hex, AppInstallerBridge.normalizeSha256("  SHA256:${hex.uppercase()}  "))
        assertEquals(hex, AppInstallerBridge.normalizeSha256(hex))

        assertNull(AppInstallerBridge.normalizeSha256(null))
        assertNull(AppInstallerBridge.normalizeSha256(""))
        assertNull(AppInstallerBridge.normalizeSha256("sha256:short"))
        assertNull(AppInstallerBridge.normalizeSha256("md5:$hex"))
    }

    @Test
    fun digestMatches_verifiesRealFileSha256AndRejectsTampering() {
        val apkFile = tempFolder.newFile("test-update.apk")
        val payload = "AcoustiQ signed release bytes".toByteArray()
        apkFile.writeBytes(payload)

        val expectedHex = MessageDigest.getInstance("SHA-256")
            .digest(payload)
            .joinToString("") { "%02x".format(it) }

        assertTrue(AppInstallerBridge.digestMatches(apkFile, "sha256:$expectedHex"))
        assertTrue(AppInstallerBridge.digestMatches(apkFile, expectedHex.uppercase()))
        assertFalse(AppInstallerBridge.digestMatches(apkFile, "sha256:${"0".repeat(64)}"))
        assertFalse(AppInstallerBridge.digestMatches(tempFolder.root.resolve("missing.apk"), expectedHex))
    }

    @Test
    fun isMatchingPackageName_enforcesExactPackageIdentity() {
        assertTrue(AppInstallerBridge.isMatchingPackageName("com.clashprojects.acoustiq", "com.clashprojects.acoustiq"))
        assertFalse(AppInstallerBridge.isMatchingPackageName("com.example.other", "com.clashprojects.acoustiq"))
        assertFalse(AppInstallerBridge.isMatchingPackageName(null, "com.clashprojects.acoustiq"))
        assertFalse(AppInstallerBridge.isMatchingPackageName("", "com.clashprojects.acoustiq"))
    }
}
