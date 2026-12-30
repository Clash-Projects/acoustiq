package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.network.webdav.WebDavXmlParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import javax.xml.parsers.DocumentBuilder
import javax.xml.parsers.DocumentBuilderFactory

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

    @Test
    fun parsesRcloneResponseWhenOptionalXmlFlagsThrowOnAndroid() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <D:multistatus xmlns:D="DAV:">
              <D:response>
                <D:href>/</D:href>
                <D:propstat>
                  <D:prop>
                    <D:resourcetype><D:collection/></D:resourcetype>
                  </D:prop>
                  <D:status>HTTP/1.1 200 OK</D:status>
                </D:propstat>
              </D:response>
              <D:response>
                <D:href>/Albums/</D:href>
                <D:propstat>
                  <D:prop>
                    <D:resourcetype><D:collection/></D:resourcetype>
                    <D:displayname>Albums</D:displayname>
                  </D:prop>
                  <D:status>HTTP/1.1 200 OK</D:status>
                </D:propstat>
              </D:response>
              <D:response>
                <D:href>/The%20Weeknd%20-%20Starboy%20%28feat.%20Daft%20Punk%29.flac</D:href>
                <D:propstat>
                  <D:prop>
                    <D:resourcetype/>
                    <D:getcontentlength>26948403</D:getcontentlength>
                    <D:getcontenttype>audio/flac</D:getcontenttype>
                  </D:prop>
                  <D:status>HTTP/1.1 200 OK</D:status>
                </D:propstat>
              </D:response>
            </D:multistatus>
        """.trimIndent()

        val delegate = DocumentBuilderFactory.newInstance()
        val androidLikeFactory = object : DocumentBuilderFactory() {
            override fun setXIncludeAware(state: Boolean) {
                throw UnsupportedOperationException("Not supported on Android")
            }

            override fun setExpandEntityReferences(expandEntityRef: Boolean) {
                throw UnsupportedOperationException("Not supported on Android")
            }

            override fun newDocumentBuilder(): DocumentBuilder = delegate.newDocumentBuilder()
            override fun setAttribute(name: String?, value: Any?) = delegate.setAttribute(name, value)
            override fun getAttribute(name: String?): Any? = delegate.getAttribute(name)
            override fun setFeature(name: String?, value: Boolean) = delegate.setFeature(name, value)
            override fun getFeature(name: String?): Boolean = delegate.getFeature(name)
        }

        val entries = WebDavXmlParser.parseMultistatusOrThrow(
            xml = xml,
            dirUrl = "http://192.168.240.1:8080",
            factoryProvider = { androidLikeFactory },
        )
        assertEquals(2, entries.size)
        assertTrue(entries[0].isFolder)
        assertEquals("Albums", entries[0].displayName)
        assertTrue(entries[1].isAudio)
        assertEquals("The Weeknd - Starboy (feat. Daft Punk).flac", entries[1].displayName)
    }
}
