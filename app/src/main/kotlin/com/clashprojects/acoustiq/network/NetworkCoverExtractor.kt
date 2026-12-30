package com.clashprojects.acoustiq.network

/**
 * Extracts embedded artwork bytes from the front prefix of FLAC or MP3 files so network
 * thumbnails can load via small HTTP byte-range reads instead of full-track downloads.
 */
object NetworkCoverExtractor {

    fun extractEmbeddedCover(prefix: ByteArray): ByteArray? {
        if (prefix.size < 16) return null
        return when {
            isFlac(prefix) -> extractFromFlacPrefix(prefix)
            isId3v2(prefix) -> extractFromId3Prefix(prefix)
            else -> null
        }?.takeIf { it.size >= 128 }
    }

    private fun isFlac(data: ByteArray): Boolean =
        data[0] == 'f'.code.toByte() &&
            data[1] == 'L'.code.toByte() &&
            data[2] == 'a'.code.toByte() &&
            data[3] == 'C'.code.toByte()

    private fun isId3v2(data: ByteArray): Boolean =
        data[0] == 'I'.code.toByte() &&
            data[1] == 'D'.code.toByte() &&
            data[2] == '3'.code.toByte()

    private fun extractFromFlacPrefix(data: ByteArray): ByteArray? {
        var pos = 4
        while (pos + 4 <= data.size) {
            val header = data[pos].toInt() and 0xFF
            val isLast = (header and 0x80) != 0
            val type = header and 0x7F
            val length = ((data[pos + 1].toInt() and 0xFF) shl 16) or
                ((data[pos + 2].toInt() and 0xFF) shl 8) or
                (data[pos + 3].toInt() and 0xFF)
            pos += 4
            if (length < 0 || pos + length > data.size) return null
            if (type == 6) {
                parseFlacPictureBlock(data, pos, length)?.let { return it }
            }
            pos += length
            if (isLast) break
        }
        return null
    }

    private fun parseFlacPictureBlock(data: ByteArray, start: Int, length: Int): ByteArray? {
        val end = start + length
        var pos = start + 4 // picture type
        if (pos + 4 > end) return null
        val mimeLen = readU32BE(data, pos)
        pos += 4 + mimeLen
        if (mimeLen < 0 || pos + 4 > end) return null
        val descLen = readU32BE(data, pos)
        pos += 4 + descLen + 16 // width, height, depth, colors
        if (descLen < 0 || pos + 4 > end) return null
        val imgLen = readU32BE(data, pos)
        pos += 4
        if (imgLen <= 0 || pos + imgLen > end) return null
        return data.copyOfRange(pos, pos + imgLen)
    }

    private fun extractFromId3Prefix(data: ByteArray): ByteArray? {
        if (data.size < 10) return null
        val major = data[3].toInt() and 0xFF
        val flags = data[5].toInt() and 0xFF
        val tagSize = readSyncSafe(data, 6)
        val tagEnd = minOf(data.size, 10 + tagSize)
        var pos = 10
        if ((flags and 0x40) != 0 && pos + 4 <= tagEnd) {
            val extSize = if (major == 4) readSyncSafe(data, pos) else readU32BE(data, pos)
            pos += extSize
        }
        while (pos + 10 <= tagEnd) {
            if (data[pos] == 0.toByte()) break
            val frameId = String(data, pos, 4, Charsets.ISO_8859_1)
            val frameSize = if (major == 4) readSyncSafe(data, pos + 4) else readU32BE(data, pos + 4)
            pos += 10
            if (frameSize <= 0 || pos + frameSize > tagEnd) return null
            if (frameId == "APIC") {
                parseApicFrame(data, pos, frameSize)?.let { return it }
            }
            pos += frameSize
        }
        return null
    }

    private fun parseApicFrame(data: ByteArray, start: Int, length: Int): ByteArray? {
        val end = start + length
        if (start + 4 >= end) return null
        val encoding = data[start].toInt() and 0xFF
        var pos = start + 1
        // Skip null-terminated MIME string.
        while (pos < end && data[pos] != 0.toByte()) pos++
        pos += 2 // null terminator + picture type byte
        if (pos >= end) return null
        // Skip null-terminated description (double-null for UTF-16).
        if (encoding == 1 || encoding == 2) {
            while (pos + 1 < end && !(data[pos] == 0.toByte() && data[pos + 1] == 0.toByte())) pos += 2
            pos += 2
        } else {
            while (pos < end && data[pos] != 0.toByte()) pos++
            pos += 1
        }
        if (pos >= end) return null
        return data.copyOfRange(pos, end)
    }

    private fun readU32BE(data: ByteArray, offset: Int): Int =
        ((data[offset].toInt() and 0xFF) shl 24) or
            ((data[offset + 1].toInt() and 0xFF) shl 16) or
            ((data[offset + 2].toInt() and 0xFF) shl 8) or
            (data[offset + 3].toInt() and 0xFF)

    private fun readSyncSafe(data: ByteArray, offset: Int): Int =
        ((data[offset].toInt() and 0x7F) shl 21) or
            ((data[offset + 1].toInt() and 0x7F) shl 14) or
            ((data[offset + 2].toInt() and 0x7F) shl 7) or
            (data[offset + 3].toInt() and 0x7F)
}
