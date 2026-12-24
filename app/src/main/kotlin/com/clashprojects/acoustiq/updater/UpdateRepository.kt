package com.clashprojects.acoustiq.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.clashprojects.acoustiq.AppInstallerBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Checks Clash-Projects/acoustiq GitHub Releases once on launch or on demand,
 * streams APKs to cache with live progress, verifies SHA-256, and hands off to PackageInstaller.
 */
class UpdateRepository(
    context: Context,
    private val installerBridge: AppInstallerBridge = AppInstallerBridge(context),
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _status = MutableStateFlow<UpdateStatus>(UpdateStatus.Idle)
    val status: StateFlow<UpdateStatus> = _status.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _bannerDismissedForTag = MutableStateFlow<String?>(null)
    val bannerDismissedForTag: StateFlow<String?> = _bannerDismissedForTag.asStateFlow()

    private var checkJob: Job? = null
    private var downloadJob: Job? = null
    private var didAutoCheck = false

    val currentVersionInfo: AppInstallerBridge.AppVersionInfo
        get() = installerBridge.getAppVersionInfo()

    fun canRequestPackageInstalls(): Boolean = installerBridge.canRequestPackageInstalls()

    fun openUnknownSourcesSettings() {
        installerBridge.openUnknownSourcesSettings()
    }

    fun checkOnceOnLaunch(channel: UpdateChannel, skippedVersion: String?) {
        if (didAutoCheck) return
        didAutoCheck = true
        checkForUpdates(channel, skippedVersion, silent = true)
    }

    fun checkForUpdates(
        channel: UpdateChannel,
        skippedVersion: String?,
        silent: Boolean = false,
    ) {
        checkJob?.cancel()
        if (!silent) {
            _status.value = UpdateStatus.Checking
        }
        checkJob = scope.launch {
            val result = withContext(Dispatchers.IO) { fetchReleases(channel) }
            result.fold(
                onSuccess = { release ->
                    val current = installerBridge.getAppVersionInfo().versionName
                    val isNewer = release != null && UpdateHelpers.compareVersions(release.version, current) > 0
                    val isSkipped = release != null && !skippedVersion.isNullOrBlank() &&
                        release.tag.equals(skippedVersion, ignoreCase = true)
                    _status.value = when {
                        release != null && isNewer && (!silent || !isSkipped) -> UpdateStatus.Available(release)
                        else -> UpdateStatus.UpToDate
                    }
                    if (!silent && !isNewer) {
                        _actionMessage.value = "You are on the latest version"
                    }
                },
                onFailure = { err ->
                    if (!silent) {
                        _status.value = UpdateStatus.Failed(err.message ?: "Could not check GitHub Releases.")
                    }
                },
            )
        }
    }

    fun downloadUpdate(release: ReleaseInfo) {
        val url = release.apkUrl
        if (url.isNullOrBlank()) {
            openReleasePage(release.htmlUrl)
            return
        }
        downloadJob?.cancel()
        val targetFile = File(installerBridge.getUpdatesCacheDir(), release.apkName ?: "acoustiq-${release.version}.apk")
        _status.value = UpdateStatus.Downloading(release, 0f, 0L, release.apkSizeBytes)

        downloadJob = scope.launch {
            val result = withContext(Dispatchers.IO) {
                streamDownload(url, targetFile) { read, total ->
                    val denom = if (total > 0L) total else release.apkSizeBytes.coerceAtLeast(1L)
                    val frac = (read.toFloat() / denom.toFloat()).coerceIn(0f, 1f)
                    _status.value = UpdateStatus.Downloading(release, frac, read, denom)
                }
            }
            if (!isActive) return@launch
            result.fold(
                onSuccess = { downloaded ->
                    val expectedSha = release.expectedSha256?.takeIf { it.isNotBlank() }
                        ?: release.sha256AssetUrl?.let { shaUrl ->
                            withContext(Dispatchers.IO) { fetchSha256FromAsset(shaUrl) }
                        }
                    if (expectedSha.isNullOrBlank()) {
                        downloaded.delete()
                        _status.value = UpdateStatus.Failed(
                            "Release is missing a SHA-256 checksum. Update stopped for safety.",
                            release,
                        )
                        return@launch
                    }
                    val check = withContext(Dispatchers.IO) {
                        installerBridge.verifyDownloadedApk(downloaded.absolutePath, expectedSha)
                    }
                    if (!check.ok) {
                        downloaded.delete()
                        _status.value = UpdateStatus.Failed(check.error ?: "Checksum check failed.", release)
                        return@launch
                    }
                    _status.value = UpdateStatus.Ready(release, downloaded.absolutePath)
                },
                onFailure = { err ->
                    targetFile.delete()
                    _status.value = UpdateStatus.Failed(err.message ?: "Download failed.", release)
                },
            )
        }
    }

    fun cancelDownload(release: ReleaseInfo) {
        downloadJob?.cancel()
        downloadJob = null
        _status.value = UpdateStatus.Available(release)
    }

    fun installDownloaded(filePath: String, release: ReleaseInfo) {
        if (!installerBridge.canRequestPackageInstalls()) {
            installerBridge.openUnknownSourcesSettings()
            _actionMessage.value = "Allow AcoustiQ to install unknown apps, then tap Install again"
            return
        }
        val result = installerBridge.installApk(filePath)
        result.onFailure { err ->
            _status.value = UpdateStatus.Failed(err.message ?: "Could not start installer.", release)
        }
    }

    fun dismissBanner(tag: String) {
        _bannerDismissedForTag.value = tag
    }

    fun markSkipped() {
        _status.value = UpdateStatus.UpToDate
        _actionMessage.value = "Skipped this release"
    }

    fun openReleasePage(url: String) {
        if (!url.startsWith("https://github.com/")) return
        runCatching {
            appContext.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    private fun fetchReleases(channel: UpdateChannel): Result<ReleaseInfo?> = runCatching {
        val conn = (URL(RELEASES_API_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 12_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "AcoustiQ-Android")
        }
        try {
            if (conn.responseCode !in 200..299) {
                error("GitHub returned HTTP ${conn.responseCode}")
            }
            val raw = conn.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONArray(raw)
            val parsed = ArrayList<ReleaseInfo>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                if (obj.optBoolean("draft", false)) continue
                val tag = obj.optString("tag_name")
                val body = obj.optString("body")
                val assets = obj.optJSONArray("assets")
                var apkName: String? = null
                var apkUrl: String? = null
                var apkSize = 0L
                var sha256AssetUrl: String? = null
                if (assets != null) {
                    for (j in 0 until assets.length()) {
                        val a = assets.getJSONObject(j)
                        val name = a.optString("name")
                        val downloadUrl = a.optString("browser_download_url").takeIf { it.startsWith("https://") }
                        if (apkUrl == null && name.endsWith(".apk", ignoreCase = true)) {
                            apkName = name
                            apkUrl = downloadUrl
                            apkSize = a.optLong("size", 0L)
                        } else if (sha256AssetUrl == null && name.endsWith(".sha256", ignoreCase = true)) {
                            sha256AssetUrl = downloadUrl
                        }
                    }
                }
                parsed += ReleaseInfo(
                    tag = tag,
                    version = UpdateHelpers.normalizeVersion(tag),
                    body = body,
                    htmlUrl = obj.optString("html_url"),
                    isPrerelease = obj.optBoolean("prerelease", false),
                    apkName = apkName,
                    apkUrl = apkUrl,
                    apkSizeBytes = apkSize,
                    expectedSha256 = UpdateHelpers.extractSha256FromText(body),
                    sha256AssetUrl = sha256AssetUrl,
                )
            }
            UpdateHelpers.selectReleaseForChannel(parsed, channel)
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchSha256FromAsset(url: String): String? = runCatching {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("User-Agent", "AcoustiQ-Android-Updater")
        }
        try {
            if (conn.responseCode !in 200..299) return null
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            UpdateHelpers.extractSha256FromText(text)
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private suspend fun streamDownload(
        url: String,
        target: File,
        onProgress: (Long, Long) -> Unit,
    ): Result<File> = runCatching {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("User-Agent", "AcoustiQ-Android")
        }
        try {
            if (conn.responseCode !in 200..299) {
                error("Download returned HTTP ${conn.responseCode}")
            }
            val total = conn.contentLengthLong
            target.parentFile?.mkdirs()
            var copied = 0L
            var lastEmit = 0L
            conn.inputStream.use { input ->
                FileOutputStream(target).use { out ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        copied += n
                        val now = System.currentTimeMillis()
                        if (now - lastEmit >= 120L) {
                            lastEmit = now
                            onProgress(copied, total)
                        }
                    }
                }
            }
            onProgress(copied, total)
            target
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val RELEASES_API_URL = "https://api.github.com/repos/Clash-Projects/acoustiq/releases?per_page=15"
        const val REPO_WEB_URL = "https://github.com/Clash-Projects/acoustiq"
    }
}
