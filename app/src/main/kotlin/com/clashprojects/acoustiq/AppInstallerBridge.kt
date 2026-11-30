package com.clashprojects.acoustiq

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.io.File
import java.security.MessageDigest
import kotlin.concurrent.thread

/**
 * Native in-app APK verifier and PackageInstaller bridge for AcoustiQ,
 * modeled after LastWave Native (`AppUpdateManager.kt`).
 */
class AppInstallerBridge(context: Context) {

    data class AppVersionInfo(
        val versionName: String,
        val versionCode: Long,
    )

    data class ApkVerificationResult(
        val ok: Boolean,
        val error: String? = null,
    )

    data class InstallEvent(
        val status: String,
        val message: String? = null,
    )

    private val appContext = context.applicationContext

    init {
        // Clean stale downloaded APKs on app startup
        thread(name = "AcoustiQUpdateCleanup") {
            runCatching { File(appContext.cacheDir, "updates").deleteRecursively() }
        }
    }

    fun getAppVersionInfo(): AppVersionInfo {
        val info = runCatching {
            appContext.packageManager.getPackageInfo(appContext.packageName, 0)
        }.getOrNull()
        return AppVersionInfo(
            versionName = info?.versionName ?: "1.0.0",
            versionCode = info?.let { PackageInfoCompat.getLongVersionCode(it) } ?: 100L,
        )
    }

    fun getUpdatesCacheDir(): File = File(appContext.cacheDir, "updates").apply { mkdirs() }

    fun canRequestPackageInstalls(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            appContext.packageManager.canRequestPackageInstalls()
    }

    fun openUnknownSourcesSettings(): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${appContext.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                appContext.startActivity(intent)
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    fun verifyDownloadedApk(filePath: String?, expectedSha256: String?): ApkVerificationResult {
        if (filePath.isNullOrBlank() || expectedSha256.isNullOrBlank()) {
            return ApkVerificationResult(ok = false, error = "Missing APK path or SHA-256 digest")
        }
        return verifyApkFile(File(filePath), expectedSha256)
    }

    fun installApk(filePath: String?): Result<Unit> {
        if (filePath.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("filePath is required"))
        }
        val file = File(filePath)
        if (!file.isFile) {
            return Result.failure(IllegalStateException("APK file not found"))
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !appContext.packageManager.canRequestPackageInstalls()
        ) {
            return Result.failure(SecurityException("Allow AcoustiQ to install unknown apps first"))
        }
        return runCatching { commitPackageInstallerSession(file) }
    }

    private fun verifyApkFile(file: File, expectedSha256: String): ApkVerificationResult {
        if (!file.isFile) {
            return ApkVerificationResult(ok = false, error = "Downloaded APK file not found")
        }
        if (!digestMatches(file, expectedSha256)) {
            return ApkVerificationResult(ok = false, error = "SHA-256 checksum mismatch")
        }
        val archive = runCatching {
            appContext.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
        }.getOrNull()
        if (!isMatchingPackageName(archive?.packageName, appContext.packageName)) {
            return ApkVerificationResult(ok = false, error = "APK package ID does not match AcoustiQ")
        }
        return ApkVerificationResult(ok = true)
    }

    private fun commitPackageInstallerSession(file: File) {
        val archive = runCatching {
            appContext.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
        }.getOrNull()
        require(isMatchingPackageName(archive?.packageName, appContext.packageName)) {
            "APK package ID does not match ${appContext.packageName}"
        }

        val installer = appContext.packageManager.packageInstaller
        var sessionId = -1
        try {
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(appContext.packageName)
                setSize(file.length())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
            }
            sessionId = installer.createSession(params)
            installer.openSession(sessionId).use { session ->
                file.inputStream().use { input ->
                    session.openWrite("base.apk", 0, file.length()).use { out ->
                        input.copyTo(out)
                        session.fsync(out)
                    }
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
                val callback = PendingIntent.getBroadcast(
                    appContext,
                    sessionId,
                    Intent(appContext, UpdateInstallReceiver::class.java),
                    flags,
                )
                session.commit(callback.intentSender)
            }
        } catch (e: Exception) {
            if (sessionId >= 0) runCatching { installer.abandonSession(sessionId) }
            throw e
        }
    }

    companion object {
        private val _installEvents = MutableSharedFlow<InstallEvent>(extraBufferCapacity = 8)
        val installEvents: SharedFlow<InstallEvent> = _installEvents.asSharedFlow()

        internal fun dispatchInstallResult(status: String, message: String?) {
            _installEvents.tryEmit(InstallEvent(status = status, message = message))
        }

        fun normalizeSha256(digest: String?): String? {
            if (digest.isNullOrBlank()) return null
            val trimmed = digest.trim().lowercase()
            val hex = if (trimmed.startsWith("sha256:")) trimmed.removePrefix("sha256:") else trimmed
            return if (Regex("^[0-9a-f]{64}$").matches(hex)) hex else null
        }

        fun digestMatches(file: File, expectedDigest: String?): Boolean {
            if (!file.isFile) return false
            val expected = normalizeSha256(expectedDigest) ?: return false
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().buffered().use { input ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    md.update(buffer, 0, count)
                }
            }
            val actual = md.digest().joinToString("") { "%02x".format(it) }
            return actual.equals(expected, ignoreCase = true)
        }

        fun isMatchingPackageName(archivePackageName: String?, expectedPackageName: String): Boolean {
            return !archivePackageName.isNullOrBlank() && archivePackageName == expectedPackageName
        }
    }
}
