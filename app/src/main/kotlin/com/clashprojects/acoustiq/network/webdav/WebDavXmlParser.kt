package com.clashprojects.acoustiq.network.webdav

import com.clashprojects.acoustiq.network.NetworkEntry
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.IOException
import java.net.URLDecoder
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Hardened parser for untrusted WebDAV PROPFIND multistatus XML responses.
 * Rejects DOCTYPE declarations and disables external entities/XInclude where supported
 * so Android's built-in parser does not fail on unsupported optional flags.
 */
object WebDavXmlParser {

    fun parseMultistatus(
        xml: String,
        dirUrl: String,
        factoryProvider: () -> DocumentBuilderFactory = { DocumentBuilderFactory.newInstance() },
    ): List<NetworkEntry> = runCatching {
        parseMultistatusOrThrow(xml, dirUrl, factoryProvider)
    }.getOrDefault(emptyList())

    fun parseMultistatusOrThrow(
        xml: String,
        dirUrl: String,
        factoryProvider: () -> DocumentBuilderFactory = { DocumentBuilderFactory.newInstance() },
    ): List<NetworkEntry> {
        if (xml.isBlank()) return emptyList()
        // Reject DOCTYPE up front as defense in depth if a platform parser ignores a feature flag.
        if (xml.contains("<!DOCTYPE", ignoreCase = true) || xml.contains("<!ENTITY", ignoreCase = true)) {
            return emptyList()
        }
        val doc = try {
            hardenedFactory(factoryProvider()).newDocumentBuilder().parse(xml.byteInputStream(Charsets.UTF_8))
        } catch (err: Exception) {
            throw IOException("Could not read folder listing from server: ${err.message ?: "invalid XML"}", err)
        }

        val root = doc.documentElement ?: return emptyList()
        val responseNodes = collectElementsByLocalName(root, "response")
        val out = ArrayList<NetworkEntry>(responseNodes.size)
        for (node in responseNodes) {
            val href = firstDescendantText(node, "href")?.trim().orEmpty()
            if (href.isEmpty()) continue
            val resolved = resolveHref(dirUrl, href)
            if (isSameUrl(resolved, dirUrl)) continue

            val displayName = firstDescendantText(node, "displayname")
                ?.trim()
                .orEmpty()
                .ifBlank { decodedLastSegment(resolved) }
            val resourceType = firstDescendantElement(node, "resourcetype")
            val isFolder = resourceType != null && firstDescendantElement(resourceType, "collection") != null
            val contentType = firstDescendantText(node, "getcontenttype")?.trim()?.takeIf { it.isNotEmpty() }
            val sizeBytes = firstDescendantText(node, "getcontentlength")?.trim()?.toLongOrNull() ?: -1L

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

    private fun hardenedFactory(factory: DocumentBuilderFactory): DocumentBuilderFactory = factory.apply {
        runCatching { isNamespaceAware = true }
        // Android's built-in XML parser throws UnsupportedOperationException on setXIncludeAware.
        runCatching { isXIncludeAware = false }
        runCatching { isExpandEntityReferences = false }
        setFeatureSafely(XMLConstants.FEATURE_SECURE_PROCESSING, true)
        setFeatureSafely("http://apache.org/xml/features/disallow-doctype-decl", true)
        setFeatureSafely("http://xml.org/sax/features/external-general-entities", false)
        setFeatureSafely("http://xml.org/sax/features/external-parameter-entities", false)
        setFeatureSafely("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
    }

    private fun DocumentBuilderFactory.setFeatureSafely(feature: String, value: Boolean) {
        runCatching { setFeature(feature, value) }
    }

    private fun collectElementsByLocalName(root: Element, localName: String): List<Element> {
        val out = ArrayList<Element>()
        fun walk(element: Element) {
            val children = element.childNodes
            for (i in 0 until children.length) {
                val child = children.item(i)
                if (child.nodeType == Node.ELEMENT_NODE && child is Element) {
                    if (localNameOf(child).equals(localName, ignoreCase = true)) {
                        out.add(child)
                    } else {
                        walk(child)
                    }
                }
            }
        }
        if (localNameOf(root).equals(localName, ignoreCase = true)) {
            out.add(root)
        } else {
            walk(root)
        }
        return out
    }

    private fun firstDescendantElement(root: Element, localName: String): Element? {
        val children = root.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child.nodeType == Node.ELEMENT_NODE && child is Element) {
                if (localNameOf(child).equals(localName, ignoreCase = true)) return child
                val nested = firstDescendantElement(child, localName)
                if (nested != null) return nested
            }
        }
        return null
    }

    private fun firstDescendantText(root: Element, localName: String): String? =
        firstDescendantElement(root, localName)?.textContent

    private fun localNameOf(element: Element): String =
        element.localName?.takeIf { it.isNotEmpty() }
            ?: element.nodeName.substringAfter(':')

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
