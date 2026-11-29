package com.clashprojects.acoustiq

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.pm.PackageInfoCompat
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import java.io.File
import java.security.MessageDigest
import kotlin.concurrent.thread

/**
 * Native in-app APK verifier and PackageInstaller bridge for AcoustiQ,
 * modeled after LastWave Native (`AppUpdateManager.kt`).
 */
class AppInstallerBridge(private val context: Context) :
    MethodChannel.MethodCallHandler,
    EventChannel.StreamHandler {

    private val appContext = context.applicationContext

    init {
        synchronized(eventLock) {
            activeEventSink = null
        }
        // Clean stale downloaded APKs on app startup
        thread(name = "AcoustiQUpdateCleanup") {
            runCatching { File(appContext.cacheDir, "updates").deleteRecursively() }
        }
    }

    override fun onListen(arguments: Any?, events: EventChannel.EventSink?) {
        synchronized(eventLock) {
            activeEventSink = events
        }
    }

    override fun onCancel(arguments: Any?) {
        synchronized(eventLock) {
            activeEventSink = null
        }
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "getAppVersionInfo" -> {
                val info = runCatching {
                    appContext.packageManager.getPackageInfo(appContext.packageName, 0)
                }.getOrNull()
                result.success(
                    mapOf(
                        "versionName" to (info?.versionName ?: "1.0.0"),
                        "versionCode" to (info?.let { PackageInfoCompat.getLongVersionCode(it) } ?: 100L),
                    )
                )
            }
            "getUpdatesCacheDir" -> {
                val dir = File(appContext.cacheDir, "updates").apply { mkdirs() }
                result.success(dir.absolutePath)
            }
            "canRequestPackageInstalls" -> {
                val allowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                    appContext.packageManager.canRequestPackageInstalls()
                result.success(allowed)
            }
            "openUnknownSourcesSettings" -> {
                val opened = runCatching {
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
                result.success(opened)
            }
            "verifyDownloadedApk" -> {
                val filePath = call.argument<String>("filePath")
                val expectedSha256 = call.argument<String>("expectedSha256")
                if (filePath.isNullOrBlank() || expectedSha256.isNullOrBlank()) {
                    result.success(mapOf("ok" to false, "error" to "Missing APK path or SHA-256 digest"))
                    return
                }
                thread(name = "AcoustiQApkVerify") {
                    val verification = verifyApkFile(File(filePath), expectedSha256)
                    mainHandler.post { result.success(verification) }
                }
            }
            "installApk" -> {
                val filePath = call.argument<String>("filePath")
                if (filePath.isNullOrBlank()) {
                    result.error("INVALID_ARGS", "filePath is required", null)
                    return
                }
                val file = File(filePath)
                if (!file.isFile) {
                    result.error("FILE_NOT_FOUND", "APK file not found", null)
                    return
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                    !appContext.packageManager.canRequestPackageInstalls()
                ) {
                    result.error("PERMISSION_REQUIRED", "Allow AcoustiQ to install unknown apps first", null)
                    return
                }
                thread(name = "AcoustiQPackageInstaller") {
                    val outcome = runCatching { commitPackageInstallerSession(file) }
                    mainHandler.post {
                        outcome.onSuccess {
                            result.success(true)
                        }.onFailure { err ->
                            result.error("INSTALL_FAILED", err.message ?: "PackageInstaller session failed", null)
                        }
                    }
                }
            }
            else -> result.notImplemented()
        }
    }

    private fun verifyApkFile(file: File, expectedSha256: String): Map<String, Any?> {
        if (!file.isFile) {
            return mapOf("ok" to false, "error" to "Downloaded APK file not found")
        }
        if (!digestMatches(file, expectedSha256)) {
            return mapOf("ok" to false, "error" to "SHA-256 checksum mismatch")
        }
        val archive = runCatching {
            appContext.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
        }.getOrNull()
        if (!isMatchingPackageName(archive?.packageName, appContext.packageName)) {
            return mapOf("ok" to false, "error" to "APK package ID does not match AcoustiQ")
        }
        return mapOf("ok" to true)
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
        const val METHOD_CHANNEL_NAME = "acoustiq/app_updater"
        const val EVENT_CHANNEL_NAME = "acoustiq/app_updater_events"

        private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
        private val eventLock = Any()
        @Volatile private var activeEventSink: EventChannel.EventSink? = null

        internal fun dispatchInstallResult(status: String, message: String?) {
            val payload = mapOf(
                "status" to status,
                "message" to message,
            )
            mainHandler.post {
                synchronized(eventLock) {
                    activeEventSink?.success(payload)
                }
            }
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
