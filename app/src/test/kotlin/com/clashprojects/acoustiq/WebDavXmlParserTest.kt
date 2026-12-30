package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.network.webdav.WebDavXmlParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WebDavXmlParserTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val dirUrl = "https://nas.local/music"

    @Test
    fun externalEntityIsNeverResolvedIntoListing() {
        val secretFile = temp.newFile("secret.txt").apply { writeText("LOCAL-SECRET-VALUE") }
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <!DOCTYPE multistatus [ <!ENTITY xxe SYSTEM "${secretFile.toURI()}"> ]>
            <d:multistatus xmlns:d="DAV:">
              <d:response>
                <d:href>/music/track.flac</d:href>
                <d:displayname>&xxe;</d:displayname>
                <d:getcontenttype>audio/flac</d:getcontenttype>
              </d:response>
            </d:multistatus>
        """.trimIndent()

        val entries = WebDavXmlParser.parseMultistatus(xml, dirUrl)
        assertTrue(entries.none { it.displayName.contains("LOCAL-SECRET-VALUE") })
        assertTrue(entries.isEmpty())
    }

    @Test
    fun nestedEntityExpansionIsRejected() {
        val xml = """
            <?xml version="1.0"?>
            <!DOCTYPE expand [
              <!ENTITY a "lol">
              <!ENTITY b "&a;&a;&a;&a;&a;&a;&a;&a;&a;&a;">
              <!ENTITY c "&b;&b;&b;&b;&b;&b;&b;&b;&b;&b;">
            ]>
            <d:multistatus xmlns:d="DAV:">
              <d:response>
                <d:href>/music/song.flac</d:href>
                <d:displayname>&c;</d:displayname>
              </d:response>
            </d:multistatus>
        """.trimIndent()

        assertTrue(WebDavXmlParser.parseMultistatus(xml, dirUrl).isEmpty())
    }

    @Test
    fun parsesNormalMultistatusAndDropsCurrentFolder() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <d:multistatus xmlns:d="DAV:">
              <d:response>
                <d:href>/music/</d:href>
                <d:displayname>music</d:displayname>
                <d:resourcetype><d:collection/></d:resourcetype>
              </d:response>
              <d:response>
                <d:href>/music/Albums/</d:href>
                <d:resourcetype><d:collection/></d:resourcetype>
              </d:response>
              <d:response>
                <d:href>/music/01%20-%20Midnight.flac</d:href>
                <d:getcontenttype>audio/flac</d:getcontenttype>
                <d:getcontentlength>34567890</d:getcontentlength>
              </d:response>
            </d:multistatus>
        """.trimIndent()

        val entries = WebDavXmlParser.parseMultistatus(xml, dirUrl)
        assertEquals(2, entries.size)

        val folder = entries[0]
        assertTrue(folder.isFolder)
        assertEquals("Albums", folder.displayName)
        assertEquals("https://nas.local/music/Albums/", folder.path)

        val file = entries[1]
        assertFalse(file.isFolder)
        assertTrue(file.isAudio)
        assertEquals("01 - Midnight.flac", file.displayName)
        assertEquals(34567890L, file.sizeBytes)
        assertEquals("audio/flac", file.contentType)
    }
}
