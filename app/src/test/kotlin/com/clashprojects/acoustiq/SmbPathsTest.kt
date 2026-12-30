package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.network.smb.SmbPaths
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SmbPathsTest {

    @Test
    fun parsesHostPortAndIpv6Formats() {
        assertEquals("192.168.1.10" to 445, SmbPaths.splitHostPort("192.168.1.10"))
        assertEquals("192.168.1.10" to 1445, SmbPaths.splitHostPort("192.168.1.10:1445"))
        assertEquals("nas.local" to 445, SmbPaths.splitHostPort("smb://NAS.LOCAL/Music"))
        assertEquals("fileserver" to 445, SmbPaths.splitHostPort("\\\\FileServer\\Audio"))
        assertEquals("fd12::1" to 4450, SmbPaths.splitHostPort("[fd12::1]:4450"))
        assertEquals("192.168.1.10" to 445, SmbPaths.splitHostPort("192.168.1.10:99999"))
    }

    @Test
    fun convertsDisplayPathsToWireBackslashes() {
        assertEquals("", SmbPaths.toWirePath("/"))
        assertEquals("Artists\\Albums\\01.flac", SmbPaths.toWirePath("/Artists//Albums/01.flac"))
        assertEquals("Music/FLAC", SmbPaths.joinDisplayPath("Music", "/FLAC/"))
        assertEquals("FLAC", SmbPaths.cleanShareName("/FLAC\\"))
    }

    @Test
    fun blocksPublicHostsAndRequiresShareName() {
        assertNull(SmbPaths.checkServer("192.168.1.10", "Music"))
        assertNull(SmbPaths.checkServer("nas.local", "Audio"))
        assertNull(SmbPaths.checkServer("100.101.102.103", "FLAC"))
        assertNotNull(SmbPaths.checkServer("8.8.8.8", "Music"))
        assertNotNull(SmbPaths.checkServer("files.example.com", "Music"))
        assertNotNull(SmbPaths.checkServer("192.168.1.10", "  "))
    }
}
