package com.clashprojects.acoustiq.playback

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.net.Uri
import android.os.Binder
import android.os.ParcelFileDescriptor
import com.clashprojects.acoustiq.library.LibraryRepository
import com.clashprojects.acoustiq.online.MediaOverrideStore
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.FileNotFoundException

/**
 * Serves covers by track id to cars and other media browsers, which cannot read the files themselves.
 * Read only, and nothing but cover images can be reached through it.
 */
class ArtworkProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val trackId = uri.lastPathSegment?.toLongOrNull()
        if (mode != "r" || trackId == null) throw FileNotFoundException("No cover at $uri")
        val context = requireNotNull(context)
        val caller = callingPackage.orEmpty()
        if (!context.isTrustedMediaClient(caller, Binder.getCallingUid())) throw SecurityException("Covers are not shared with $caller")
        val folder = File(context.cacheDir, "browser_covers").apply { mkdirs() }
        val file = File(folder, "$trackId.jpg")
        val revFile = File(folder, "$trackId.rev")
        val currentRev = "${MediaOverrideStore.coverRevision(trackId)}_1024"
        val cachedRev = if (revFile.isFile) runCatching { revFile.readText().trim() }.getOrNull() else null
        if (!file.exists() || cachedRev != currentRev) {
            // Binder thread, so waiting here blocks nobody but the caller.
            // Serve up to 1024px from disk so wide tablet media cards fill edge-to-edge without Binder bloat.
            val cover = runBlocking {
                val track = LibraryRepository.getInstance(context).findTrack(trackId)
                PlaybackNotificationManager(context).loadArtwork(track, maxDimPx = BROWSER_ARTWORK_DIM_PX)
            } ?: throw FileNotFoundException("Track $trackId has no cover")
            // Two callers may ask at once, and neither may see half a file.
            val partial = File.createTempFile("cover", null, folder)
            partial.outputStream().use { cover.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            if (!partial.renameTo(file)) partial.delete()
            runCatching { revFile.writeText(currentRev) }
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String = "image/jpeg"
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun update(uri: Uri, values: ContentValues?, s: String?, a: Array<out String>?): Int = 0
    override fun delete(uri: Uri, s: String?, a: Array<out String>?): Int = 0

    companion object {
        private const val BROWSER_ARTWORK_DIM_PX = 1024

        fun uriFor(context: Context, trackId: Long): Uri =
            Uri.parse("content://${context.packageName}.artwork/track/$trackId")

        fun versionedUriFor(context: Context, trackId: Long, revision: Int): Uri =
            uriFor(context, trackId).buildUpon().appendQueryParameter("r", revision.toString()).build()
    }
}
