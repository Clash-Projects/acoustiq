package com.clashprojects.acoustiq.network.webdav

import com.clashprojects.acoustiq.network.NetworkEntry
import org.w3c.dom.Element
import java.net.URLDecoder
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Hardened parser for untrusted WebDAV PROPFIND multistatus XML responses.
 * Rejects DOCTYPE declarations and disables external entities/XInclude so a malicious
 * server cannot read local files or blow up memory during parsing.
 */
object WebDavXmlParser {

    fun parseMultistatus(xml: String, dirUrl: String): List<NetworkEntry> {
        if (xml.isBlank()) return emptyList()
        // Reject DOCTYPE up front as defense in depth if a platform parser ignores a feature flag.
        if (xml.contains("<!DOCTYPE", ignoreCase = true) || xml.contains("<!ENTITY", ignoreCase = true)) {
            return emptyList()
        }
        val doc = runCatching {
            hardenedFactory().newDocumentBuilder().parse(xml.byteInputStream(Charsets.UTF_8))
        }.getOrNull() ?: return emptyList()

        val responses = doc.getElementsByTagNameNS("*", "response")
        val out = ArrayList<NetworkEntry>(responses.length)
        for (i in 0 until responses.length) {
            val node = responses.item(i) as? Element ?: continue
            val href = firstChildText(node, "href")?.trim().orEmpty()
            if (href.isEmpty()) continue
            val resolved = resolveHref(dirUrl, href)
            if (isSameUrl(resolved, dirUrl)) continue

            val displayName = firstChildText(node, "displayname")
                ?.trim()
                .orEmpty()
                .ifBlank { decodedLastSegment(resolved) }
            val resourceType = node.getElementsByTagNameNS("*", "resourcetype").item(0) as? Element
            val isFolder = resourceType
                ?.getElementsByTagNameNS("*", "collection")?.length?.let { it > 0 } == true
            val contentType = firstChildText(node, "getcontenttype")?.trim()?.takeIf { it.isNotEmpty() }
            val sizeBytes = firstChildText(node, "getcontentlength")?.trim()?.toLongOrNull() ?: -1L

            out.add(
                NetworkEntry(
                    path = resolved,
                    displayName = displayName,
                    isFolder = isFolder,
                    sizeBytes = sizeBytes,
                    contentType = contentType,
                ),
            )
        }
        return out
    }

    fun resolveHref(baseUrl: String, href: String): String {
        val trimmed = href.trim()
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return trimmed
        }
        val base = baseUrl.trim().trimEnd('/')
        val schemeEnd = base.indexOf("://")
        if (schemeEnd < 0) return trimmed
        val pathStart = base.indexOf('/', schemeEnd + 3)
        val origin = if (pathStart < 0) base else base.substring(0, pathStart)
        return if (trimmed.startsWith('/')) "$origin$trimmed" else "$base/$trimmed"
    }

    private fun hardenedFactory(): DocumentBuilderFactory = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        isXIncludeAware = false
        isExpandEntityReferences = false
        setFeatureSafely(XMLConstants.FEATURE_SECURE_PROCESSING, true)
        setFeatureSafely("http://apache.org/xml/features/disallow-doctype-decl", true)
        setFeatureSafely("http://xml.org/sax/features/external-general-entities", false)
        setFeatureSafely("http://xml.org/sax/features/external-parameter-entities", false)
        setFeatureSafely("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
    }

    private fun DocumentBuilderFactory.setFeatureSafely(feature: String, value: Boolean) {
        runCatching { setFeature(feature, value) }
    }

    private fun firstChildText(element: Element, localName: String): String? =
        element.getElementsByTagNameNS("*", localName).item(0)?.textContent

    private fun isSameUrl(a: String, b: String): Boolean {
        fun norm(u: String) = decodeQuietly(u).trim().trimEnd('/').lowercase()
        return norm(a) == norm(b)
    }

    private fun decodedLastSegment(url: String): String {
        val last = url.trimEnd('/').substringAfterLast('/')
        return decodeQuietly(last)
    }

    private fun decodeQuietly(value: String): String =
        runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
}
