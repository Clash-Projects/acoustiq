package com.clashprojects.acoustiq.library

import android.os.Environment
import java.io.File
import java.util.Locale

data class DirectoryEntry(
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val audioFileCount: Int = 0,
    val subFolderCount: Int = 0,
)

data class DirectoryListing(
    val currentPath: String,
    val displayTitle: String,
    val parentPath: String?,
    val entries: List<DirectoryEntry>,
    val canRead: Boolean,
)

/**
 * In-app filesystem directory navigator for browsing local music folders and `.m3u`/`.m3u8`
 * playlists without immediately dropping users into the Android system picker.
 */
object DirectoryBrowser {

    private val audioExtensions = setOf(
        "flac", "wav", "alac", "aiff", "aif", "mp3", "m4a", "aac", "opus", "ogg", "dsf", "dff", "wv",
    )

    fun defaultRootPath(): String {
        val ext = Environment.getExternalStorageDirectory()
        return ext?.absolutePath?.takeIf { File(it).isDirectory } ?: "/storage/emulated/0"
    }

    fun listDirectory(
        path: String = defaultRootPath(),
        includePlaylists: Boolean = true,
    ): DirectoryListing {
        val dir = File(path)
        val rootPath = defaultRootPath()
        val parent = dir.parentFile?.absolutePath?.takeIf {
            it.startsWith("/storage") && it.length >= rootPath.length
        }

        if (!dir.isDirectory || !dir.canRead()) {
            return DirectoryListing(
                currentPath = dir.absolutePath,
                displayTitle = StorageVolumeResolver.resolveDisplayPath(dir.absolutePath),
                parentPath = parent,
                entries = emptyList(),
                canRead = false,
            )
        }

        val children = dir.listFiles().orEmpty()
            .filter { !it.name.startsWith(".") }

        val folders = children
            .filter { it.isDirectory && it.canRead() && !it.name.equals("Android", ignoreCase = true) }
            .sortedBy { it.name.lowercase(Locale.US) }
            .mapNotNull { sub ->
                val subFiles = sub.listFiles().orEmpty()
                val audioCount = subFiles.count { f ->
                    f.isFile && isRelevantFile(f, includePlaylists)
                }
                val relevantSubDirs = subFiles.count { f ->
                    f.isDirectory &&
                        !f.name.startsWith(".") &&
                        f.canRead() &&
                        containsRelevantContent(f, includePlaylists, maxDepth = 2)
                }
                if (audioCount == 0 && relevantSubDirs == 0) {
                    null
                } else {
                    DirectoryEntry(
                        path = sub.absolutePath,
                        name = sub.name,
                        isDirectory = true,
                        audioFileCount = audioCount,
                        subFolderCount = relevantSubDirs,
                    )
                }
            }

        val files = children
            .filter { f -> f.isFile && isRelevantFile(f, includePlaylists) }
            .sortedBy { it.name.lowercase(Locale.US) }
            .map { file ->
                DirectoryEntry(
                    path = file.absolutePath,
                    name = file.name,
                    isDirectory = false,
                )
            }

        return DirectoryListing(
            currentPath = dir.absolutePath,
            displayTitle = StorageVolumeResolver.resolveDisplayPath(dir.absolutePath),
            parentPath = parent,
            entries = folders + files,
            canRead = true,
        )
    }

    private fun isRelevantFile(file: File, includePlaylists: Boolean): Boolean {
        val ext = file.extension.lowercase(Locale.US)
        return ext in audioExtensions || (includePlaylists && (ext == "m3u" || ext == "m3u8"))
    }

    private fun containsRelevantContent(dir: File, includePlaylists: Boolean, maxDepth: Int): Boolean {
        if (!dir.isDirectory || !dir.canRead() || dir.name.startsWith(".")) return false
        val children = dir.listFiles() ?: return false
        if (children.any { it.isFile && isRelevantFile(it, includePlaylists) }) return true
        if (maxDepth <= 0) return false
        return children.any { sub ->
            sub.isDirectory &&
                !sub.name.startsWith(".") &&
                containsRelevantContent(sub, includePlaylists, maxDepth - 1)
        }
    }
}
