package com.clashprojects.acoustiq.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateHelpersTest {

    private fun release(tag: String, prerelease: Boolean = false) = ReleaseInfo(
        tag = tag,
        version = UpdateHelpers.normalizeVersion(tag),
        body = "## Changes\n- Added **Duplicates** hub\n* Faster `Audit` cache\n" +
            "a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2",
        htmlUrl = "https://github.com/Clash-Projects/acoustiq/releases/tag/$tag",
        isPrerelease = prerelease,
        apkName = "acoustiq.apk",
        apkUrl = "https://github.com/Clash-Projects/acoustiq/releases/download/$tag/acoustiq.apk",
        apkSizeBytes = 18L * 1024L * 1024L,
        expectedSha256 = null,
    )

    @Test
    fun compareVersionsHandlesPrefixesPatchAndPrerelease() {
        assertTrue(UpdateHelpers.compareVersions("v1.2.0", "1.1.9") > 0)
        assertEquals(0, UpdateHelpers.compareVersions("v1.0.0", "1.0.0"))
        assertTrue(UpdateHelpers.compareVersions("1.0.0", "1.0.1") < 0)
        assertTrue(UpdateHelpers.compareVersions("1.2.0-nightly", "1.2.0") < 0)
        assertTrue(UpdateHelpers.compareVersions("1.2.0-nightly", "1.1.9") > 0)
        assertTrue(UpdateHelpers.compareVersions("1.2.0-nightly-10", "1.2.0-nightly-2") > 0)
        assertTrue(UpdateHelpers.compareVersions("1.0.1", "1.0.1-nightly-5") > 0)
    }

    @Test
    fun selectReleaseForChannelFiltersPrereleases() {
        val list = listOf(release("v1.2.0-nightly", prerelease = true), release("v1.1.0", prerelease = false))
        assertEquals("v1.1.0", UpdateHelpers.selectReleaseForChannel(list, UpdateChannel.STABLE)?.tag)
        assertEquals("v1.2.0-nightly", UpdateHelpers.selectReleaseForChannel(list, UpdateChannel.NIGHTLY)?.tag)
        assertNull(UpdateHelpers.selectReleaseForChannel(listOf(release("v1.2.0-nightly", prerelease = true)), UpdateChannel.STABLE))
    }

    @Test
    fun extractSha256AndParseBulletLinesCleanly() {
        val r = release("v1.1.0")
        assertEquals(
            "a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2",
            UpdateHelpers.extractSha256FromText(r.body),
        )
        val bullets = UpdateHelpers.parseBulletLines(r.body)
        assertEquals(listOf("Added Duplicates hub", "Faster Audit cache"), bullets)

        val full = UpdateHelpers.parseReleaseNotes(r.body)
        assertEquals(
            listOf(
                ReleaseNoteLine.Heading("Changes"),
                ReleaseNoteLine.Bullet("Added **Duplicates** hub"),
                ReleaseNoteLine.Bullet("Faster Audit cache"),
            ),
            full,
        )
    }
}
