import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:shared_preferences/shared_preferences.dart';

enum UpdateStatus {
  idle,
  checking,
  upToDate,
  updateAvailable,
  error,
}

enum UpdateInstallStage {
  idle,
  permissionRequired,
  downloading,
  verifying,
  readyToInstall,
  installing,
  error,
}

class UpdateInfo {
  final String version;
  final String tagName;
  final String title;
  final String notes;
  final String releaseUrl;
  final String? apkDownloadUrl;
  final String? apkFileName;
  final int? apkSizeBytes;
  final String? apkSha256;
  final String? sha256Url;
  final int? apkBuild;
  final bool isPrerelease;
  final DateTime? publishedAt;

  const UpdateInfo({
    required this.version,
    required this.tagName,
    required this.title,
    required this.notes,
    required this.releaseUrl,
    this.apkDownloadUrl,
    this.apkFileName,
    this.apkSizeBytes,
    this.apkSha256,
    this.sha256Url,
    this.apkBuild,
    this.isPrerelease = false,
    this.publishedAt,
  });

  String get identityKey => apkBuild != null ? '$version+$apkBuild' : version;

  String get formattedSize {
    if (apkSizeBytes == null || apkSizeBytes! <= 0) return '';
    final mb = apkSizeBytes! / (1024 * 1024);
    return '${mb.toStringAsFixed(1)} MB';
  }
}

class UpdateCheckResult {
  final UpdateStatus status;
  final UpdateInfo? updateInfo;
  final String message;

  const UpdateCheckResult({
    required this.status,
    this.updateInfo,
    required this.message,
  });
}

class AppUpdateService extends ChangeNotifier {
  static final AppUpdateService instance = AppUpdateService._();
  AppUpdateService._();

  // Application Telemetry & Clash Projects Links
  static const String currentVersion = '1.0.0';
  static const int currentBuild = int.fromEnvironment('ACOUSTIQ_BUILD_NUMBER', defaultValue: 100);
  static const String currentChannel = String.fromEnvironment('ACOUSTIQ_CHANNEL', defaultValue: 'stable');
  static const String _prefDismissedKey = 'acoustiq_dismissed_update_key';
  static const String _prefBannerDismissedKey = 'acoustiq_dismissed_banner_key';
  static const String _prefIncludeNightlyKey = 'acoustiq_include_nightly';
  static const String repoOwner = 'Clash-Projects';
  static const String repoName = 'acoustiq';
  static const String githubRepoUrl = 'https://github.com/Clash-Projects/acoustiq';
  static const String developerProfileUrl = 'https://github.com/Clash-Projects';
  static const String issuesUrl = 'https://github.com/Clash-Projects/acoustiq/issues';
  static const String telegramSupportUrl = 'https://t.me/clashprojects';
  static const String telegramMaterialYouUrl = 'https://t.me/MaterialYouApp';
  static const String discordCommunityUrl = 'https://discord.gg/DmyM2p2fMe';
  static const String lastWaveRepoUrl = 'https://github.com/Clash-Projects/LastWave-Native';
  static const String sernheisePlayStoreUrl = 'https://play.google.com/store/apps/details?id=com.sernheise.app';
  static const String lyricifyPlayStoreUrl = 'https://play.google.com/store/apps/details?id=aman.lyricify';
  static const String sleepTrackerRepoUrl = 'https://github.com/duxtami/SleepTracker';

  static const String _apiEndpoint =
      'https://api.github.com/repos/$repoOwner/$repoName/releases?per_page=10';
  static const MethodChannel _updaterChannel = MethodChannel('acoustiq/app_updater');
  static const EventChannel _updaterEventChannel = EventChannel('acoustiq/app_updater_events');

  UpdateStatus _status = UpdateStatus.idle;
  UpdateInfo? _latestUpdate;
  String _lastErrorMessage = '';
  DateTime? _lastCheckedAt;

  UpdateInstallStage _installStage = UpdateInstallStage.idle;
  double _downloadProgress = 0.0;
  int _downloadedBytes = 0;
  int _totalBytes = 0;
  String _installError = '';
  String? _downloadedApkPath;
  String? _downloadedIdentityKey;
  bool _cancelRequested = false;
  int _downloadSessionId = 0;
  bool _startupCheckDone = false;
  bool _isSheetOpen = false;
  String? _dismissedBannerIdentity;
  HttpClient? _activeDownloadClient;
  StreamSubscription<dynamic>? _installEventSub;

  UpdateStatus get status => _status;
  UpdateInfo? get latestUpdate => _latestUpdate;
  String get lastErrorMessage => _lastErrorMessage;
  DateTime? get lastCheckedAt => _lastCheckedAt;
  bool get isChecking => _status == UpdateStatus.checking;
  bool get hasUpdate => _status == UpdateStatus.updateAvailable && _latestUpdate != null;

  UpdateInstallStage get installStage => _installStage;
  double get downloadProgress => _downloadProgress;
  int get downloadedBytes => _downloadedBytes;
  int get totalBytes => _totalBytes;
  String get installError => _installError;
  bool get isDownloading => _installStage == UpdateInstallStage.downloading;
  bool get isVerifying => _installStage == UpdateInstallStage.verifying;
  bool get isInstalling => _installStage == UpdateInstallStage.installing;
  bool get isReadyToInstall => _installStage == UpdateInstallStage.readyToInstall;
  bool get isSheetOpen => _isSheetOpen;
  bool get isMainBannerDismissed =>
      _latestUpdate != null && _dismissedBannerIdentity == _latestUpdate!.identityKey;

  void setSheetOpen(bool open) {
    _isSheetOpen = open;
  }

  /// Compares semantic version strings (e.g., '1.0.1' > '1.0.0').
  static bool isNewerVersion(String remote, String current) {
    try {
      final cleanRemote = remote.trim().toLowerCase().replaceAll(RegExp(r'^v'), '');
      final cleanCurrent = current.trim().toLowerCase().replaceAll(RegExp(r'^v'), '');

      final rParts = cleanRemote.split('.').map((e) => int.tryParse(e.replaceAll(RegExp(r'[^0-9]'), '')) ?? 0).toList();
      final cParts = cleanCurrent.split('.').map((e) => int.tryParse(e.replaceAll(RegExp(r'[^0-9]'), '')) ?? 0).toList();

      final maxLen = rParts.length > cParts.length ? rParts.length : cParts.length;
      while (rParts.length < maxLen) {
        rParts.add(0);
      }
      while (cParts.length < maxLen) {
        cParts.add(0);
      }

      for (int i = 0; i < maxLen; i++) {
        if (rParts[i] > cParts[i]) return true;
        if (rParts[i] < cParts[i]) return false;
      }
      return false;
    } catch (_) {
      return false;
    }
  }

  /// Extracts numeric build suffix from release APK filenames like `AcoustiQ-v1.1.0-build92.apk`.
  static int? extractApkBuildNumber(String? apkName) {
    if (apkName == null || apkName.isEmpty) return null;
    final match = RegExp(r'build(\d+)', caseSensitive: false).firstMatch(apkName);
    return match != null ? int.tryParse(match.group(1)!) : null;
  }

  /// Extracts semantic version string from tag names (`v1.2.0`) or APK filenames (`AcoustiQ-v1.1.0-build92.apk`).
  static String? extractVersionCandidate(String tagName, String? apkName) {
    final tagMatch = RegExp(r'(\d+(?:\.\d+)+)').firstMatch(tagName);
    if (tagMatch != null) return tagMatch.group(1);
    if (apkName != null) {
      final apkMatch = RegExp(r'v?(\d+(?:\.\d+)+)', caseSensitive: false).firstMatch(apkName);
      if (apkMatch != null) return apkMatch.group(1);
    }
    return null;
  }

  /// Parses a SHA-256 digest string (`sha256:<64 hex>` or `<64 hex>`) into lowercase 64-char hex.
  static String? parseSha256Digest(dynamic rawDigest) {
    if (rawDigest is! String) return null;
    final trimmed = rawDigest.trim().toLowerCase();
    final hex = trimmed.startsWith('sha256:') ? trimmed.substring(7) : trimmed;
    if (RegExp(r'^[0-9a-f]{64}$').hasMatch(hex)) {
      return hex;
    }
    return null;
  }

  /// Parses `.sha256` file content (`<64 hex>  filename.apk` or `<64 hex>`).
  static String? parseSha256FileBody(String body) {
    final match = RegExp(r'\b([0-9a-fA-F]{64})\b').firstMatch(body);
    return match?.group(1)?.toLowerCase();
  }

  /// Formats network/installer errors without leaking presigned download URLs or JWTs.
  static String formatDownloadError(Object error) {
    if (error is SocketException) {
      return 'Network connection lost while downloading update. Check your internet and try again.';
    }
    if (error is HandshakeException) {
      return 'Secure connection failed while downloading update. Check your network and try again.';
    }
    if (error is TimeoutException) {
      return 'Download timed out. Check your internet and try again.';
    }
    if (error is HttpException) {
      final cleaned = error.message
          .replaceAll(RegExp(r',?\s*uri\s*=\s*\S+', caseSensitive: false), '')
          .trim();
      final lower = cleaned.toLowerCase();
      if (lower.contains('connection closed') ||
          lower.contains('connection reset') ||
          lower.contains('broken pipe')) {
        return 'Download interrupted (connection closed). Check your internet and tap Retry Update.';
      }
      return cleaned.isNotEmpty
          ? 'Download failed: $cleaned'
          : 'Download failed due to a connection error.';
    }

    final text = error
        .toString()
        .replaceFirst(RegExp(r'^(Exception|HttpException|ClientException):\s*'), '')
        .replaceAll(RegExp(r',?\s*uri\s*=\s*\S+', caseSensitive: false), '')
        .replaceAll(RegExp(r'https?://\S+'), '<url>')
        .trim();
    final lower = text.toLowerCase();
    if (lower.contains('connection closed while receiving data') ||
        lower.contains('connection reset by peer')) {
      return 'Download interrupted (connection closed). Check your internet and tap Retry Update.';
    }
    if (text.isEmpty) return 'Update download failed.';
    if (text.length > 220) {
      return '${text.substring(0, 217)}...';
    }
    return text;
  }

  /// Parses GitHub `/releases` payload (array or single object) and picks the first newer release.
  static UpdateInfo? pickNewerRelease(
    dynamic payload, {
    String currentVersion = AppUpdateService.currentVersion,
    int currentBuild = AppUpdateService.currentBuild,
    String currentChannel = AppUpdateService.currentChannel,
    bool includePrereleases = false,
  }) {
    final List<Map<String, dynamic>> candidates = [];
    if (payload is List) {
      for (final item in payload) {
        if (item is Map<String, dynamic>) candidates.add(item);
      }
    } else if (payload is Map<String, dynamic>) {
      candidates.add(payload);
    }

    final allowPrereleases = currentChannel.toLowerCase() == 'nightly' || includePrereleases;

    for (final data in candidates) {
      if (data['draft'] == true) continue;
      final isPrerelease = data['prerelease'] == true;
      if (isPrerelease && !allowPrereleases) continue;

      final tagName = (data['tag_name'] as String?) ?? '';
      final releaseTitle = (data['name'] as String?) ?? 'AcoustiQ $tagName';
      final releaseUrl = (data['html_url'] as String?) ?? githubRepoUrl;
      final notes = (data['body'] as String?) ?? 'No release notes provided.';
      final publishedStr = data['published_at'] as String?;
      final publishedAt = publishedStr != null ? DateTime.tryParse(publishedStr) : null;

      String? apkUrl;
      String? apkName;
      int? apkSize;
      String? apkSha256;
      String? sha256Url;
      final assets = data['assets'] as List<dynamic>?;
      if (assets != null) {
        for (final asset in assets) {
          if (asset is Map<String, dynamic>) {
            final name = (asset['name'] as String?) ?? '';
            final lower = name.toLowerCase();
            if (lower.endsWith('.apk') && apkUrl == null) {
              apkUrl = asset['browser_download_url'] as String?;
              apkName = name;
              apkSize = (asset['size'] as num?)?.toInt();
              apkSha256 = parseSha256Digest(asset['digest']);
            } else if (lower.endsWith('.apk.sha256') && sha256Url == null) {
              sha256Url = asset['browser_download_url'] as String?;
            }
          }
        }
      }

      final parsedVersion = extractVersionCandidate(tagName, apkName);
      if (parsedVersion == null) continue;
      final apkBuild = extractApkBuildNumber(apkName);
      final semverNewer = isNewerVersion(parsedVersion, currentVersion);
      final sameVersionNewerBuild = !semverNewer &&
          !isNewerVersion(currentVersion, parsedVersion) &&
          apkBuild != null &&
          apkBuild > currentBuild;

      if (semverNewer || sameVersionNewerBuild) {
        return UpdateInfo(
          version: parsedVersion,
          tagName: tagName,
          title: releaseTitle,
          notes: notes,
          releaseUrl: releaseUrl,
          apkDownloadUrl: apkUrl,
          apkFileName: apkName,
          apkSizeBytes: apkSize,
          apkSha256: apkSha256,
          sha256Url: sha256Url,
          apkBuild: apkBuild,
          isPrerelease: isPrerelease,
          publishedAt: publishedAt,
        );
      }
    }
    return null;
  }

  Future<bool> getIncludeNightly() async {
    final prefs = await SharedPreferences.getInstance();
    return prefs.getBool(_prefIncludeNightlyKey) ?? (currentChannel == 'nightly');
  }

  Future<void> setIncludeNightly(bool enabled) async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setBool(_prefIncludeNightlyKey, enabled);
    notifyListeners();
  }

  Future<bool> isVersionDismissed(UpdateInfo info) async {
    final prefs = await SharedPreferences.getInstance();
    return prefs.getString(_prefDismissedKey) == info.identityKey;
  }

  Future<void> dismissVersion(UpdateInfo info) async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString(_prefDismissedKey, info.identityKey);
    notifyListeners();
  }

  Future<void> clearDismissedVersion() async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.remove(_prefDismissedKey);
    notifyListeners();
  }

  Future<void> dismissMainBanner(UpdateInfo info) async {
    _dismissedBannerIdentity = info.identityKey;
    notifyListeners();
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString(_prefBannerDismissedKey, info.identityKey);
  }

  Future<bool> isMainBannerDismissedFor(UpdateInfo info) async {
    final prefs = await SharedPreferences.getInstance();
    _dismissedBannerIdentity = prefs.getString(_prefBannerDismissedKey);
    return _dismissedBannerIdentity == info.identityKey;
  }

  /// Performs a single silent startup update check per session and returns
  /// the update only if the user hasn't dismissed/skipped that build.
  Future<UpdateInfo?> checkForUpdatesOnStartup() async {
    if (_startupCheckDone) return null;
    _startupCheckDone = true;
    final result = await checkForUpdates(silent: true);
    final update = result.updateInfo;
    if (result.status != UpdateStatus.updateAvailable || update == null) {
      return null;
    }
    if (await isVersionDismissed(update) || _isSheetOpen) {
      return null;
    }
    return update;
  }

  /// Queries GitHub Releases API for latest public or nightly release
  Future<UpdateCheckResult> checkForUpdates({bool silent = false}) async {
    if (_status == UpdateStatus.checking) {
      return UpdateCheckResult(
        status: _status,
        updateInfo: _latestUpdate,
        message: 'Update check already in progress...',
      );
    }

    if (!silent) {
      _status = UpdateStatus.checking;
      _lastErrorMessage = '';
      notifyListeners();
    }

    final client = HttpClient();
    client.connectionTimeout = const Duration(seconds: 8);

    try {
      final request = await client.getUrl(Uri.parse(_apiEndpoint));
      request.headers.set('User-Agent', 'AcoustiQ-Mobile/$currentVersion');
      request.headers.set('Accept', 'application/vnd.github.v3+json');

      final response = await request.close();
      final responseBody = await response.transform(utf8.decoder).join();
      _lastCheckedAt = DateTime.now();

      if (response.statusCode == 200) {
        final decoded = jsonDecode(responseBody);
        final prefs = await SharedPreferences.getInstance();
        _dismissedBannerIdentity = prefs.getString(_prefBannerDismissedKey);
        final includeNightly = await getIncludeNightly();
        final update = pickNewerRelease(
          decoded,
          includePrereleases: includeNightly,
        );

        if (update != null) {
          _latestUpdate = update;
          _status = UpdateStatus.updateAvailable;
          notifyListeners();
          return UpdateCheckResult(
            status: _status,
            updateInfo: update,
            message: 'New version available: ${update.tagName}',
          );
        } else {
          _latestUpdate = null;
          _status = UpdateStatus.upToDate;
          notifyListeners();
          return UpdateCheckResult(
            status: _status,
            message: 'AcoustiQ is up to date (v$currentVersion)',
          );
        }
      } else if (response.statusCode == 404) {
        // Repository has no public releases published yet
        _status = UpdateStatus.upToDate;
        notifyListeners();
        return UpdateCheckResult(
          status: _status,
          message: 'AcoustiQ is on the latest build (v$currentVersion)',
        );
      } else {
        if (silent) {
          _status = _latestUpdate != null ? UpdateStatus.updateAvailable : UpdateStatus.idle;
        } else {
          _status = UpdateStatus.error;
          _lastErrorMessage = 'Server returned HTTP ${response.statusCode}';
        }
        notifyListeners();
        return UpdateCheckResult(
          status: _status,
          updateInfo: _latestUpdate,
          message: 'Unable to check for updates (HTTP ${response.statusCode})',
        );
      }
    } catch (e) {
      if (silent) {
        _status = _latestUpdate != null ? UpdateStatus.updateAvailable : UpdateStatus.idle;
      } else {
        _status = UpdateStatus.error;
        _lastErrorMessage = e.toString();
      }
      notifyListeners();
      return UpdateCheckResult(
        status: _status,
        updateInfo: _latestUpdate,
        message: 'Could not connect to GitHub. Check your network.',
      );
    } finally {
      client.close();
    }
  }

  void _ensureInstallEventsSubscribed() {
    if (_installEventSub != null) return;
    _installEventSub = _updaterEventChannel.receiveBroadcastStream().listen(
      (dynamic event) {
        if (event is! Map) return;
        final status = event['status']?.toString() ?? '';
        final message = event['message']?.toString();
        if (status == 'pending_user_action') {
          _installStage = UpdateInstallStage.installing;
          _installError = '';
        } else if (status == 'success') {
          _installStage = UpdateInstallStage.idle;
          _installError = '';
        } else if (status == 'aborted') {
          _installStage = _downloadedApkPath != null
              ? UpdateInstallStage.readyToInstall
              : UpdateInstallStage.idle;
          _installError = '';
        } else {
          _installStage = UpdateInstallStage.error;
          _installError = message != null && message.isNotEmpty
              ? 'Install failed: $message'
              : 'Install failed';
        }
        notifyListeners();
      },
      onError: (_) {},
    );
  }

  Future<bool> canRequestPackageInstalls() async {
    if (!Platform.isAndroid) return false;
    try {
      return await _updaterChannel.invokeMethod<bool>('canRequestPackageInstalls') ?? false;
    } catch (_) {
      return false;
    }
  }

  Future<void> openUnknownSourcesSettings() async {
    if (!Platform.isAndroid) return;
    try {
      await _updaterChannel.invokeMethod<bool>('openUnknownSourcesSettings');
    } catch (_) {}
  }

  void _resetDownloadToIdle() {
    _installStage = UpdateInstallStage.idle;
    _downloadProgress = 0.0;
    _downloadedBytes = 0;
    _installError = '';
    notifyListeners();
  }

  void _applyDownloadCanceled(File? partFile, int sessionId) {
    if (sessionId != _downloadSessionId) return;
    try {
      if (partFile != null && partFile.existsSync()) partFile.deleteSync();
    } catch (_) {}
    _resetDownloadToIdle();
  }

  void cancelDownload() {
    _cancelRequested = true;
    try {
      _activeDownloadClient?.close(force: true);
    } catch (_) {}
    _activeDownloadClient = null;
    if (_installStage == UpdateInstallStage.downloading) {
      _resetDownloadToIdle();
    }
  }

  void resetInstallState() {
    if (_installStage == UpdateInstallStage.downloading ||
        _installStage == UpdateInstallStage.verifying ||
        _installStage == UpdateInstallStage.installing) {
      return;
    }
    _installStage = UpdateInstallStage.idle;
    _installError = '';
    _downloadProgress = 0.0;
    _downloadedBytes = 0;
    notifyListeners();
  }

  /// Resolves expected SHA-256 digest from GitHub asset metadata or companion `.apk.sha256`.
  Future<String?> _resolveExpectedSha256(UpdateInfo update) async {
    if (update.apkSha256 != null && update.apkSha256!.isNotEmpty) {
      return update.apkSha256;
    }
    final shaUrl = update.sha256Url;
    if (shaUrl == null || shaUrl.isEmpty) return null;

    final client = HttpClient()..connectionTimeout = const Duration(seconds: 8);
    try {
      final request = await client.getUrl(Uri.parse(shaUrl));
      request.headers.set('User-Agent', 'AcoustiQ-Mobile/$currentVersion');
      final response = await request.close();
      if (response.statusCode != 200) return null;
      final body = await response.transform(utf8.decoder).join();
      return parseSha256FileBody(body);
    } catch (_) {
      return null;
    } finally {
      client.close();
    }
  }

  /// Downloads, verifies SHA-256 & package identity, and commits Android PackageInstaller.
  /// Falls back to [onBrowserFallback] when an asset lacks SHA-256 metadata or on non-Android.
  Future<void> startInAppUpdate(
    UpdateInfo update, {
    required Future<void> Function(String url) onBrowserFallback,
  }) async {
    final downloadUrl = update.apkDownloadUrl;
    if (downloadUrl == null || downloadUrl.isEmpty) {
      await onBrowserFallback(update.releaseUrl);
      return;
    }
    if (!Platform.isAndroid) {
      await onBrowserFallback(downloadUrl);
      return;
    }

    if (_installStage == UpdateInstallStage.downloading ||
        _installStage == UpdateInstallStage.verifying ||
        _installStage == UpdateInstallStage.installing) {
      return;
    }

    final allowed = await canRequestPackageInstalls();
    if (!allowed) {
      _installStage = UpdateInstallStage.permissionRequired;
      _installError = 'Allow AcoustiQ to install unknown apps, then tap Update Now again.';
      notifyListeners();
      await openUnknownSourcesSettings();
      return;
    }

    // Re-use verified cached APK if user already downloaded this exact version/build
    if (_installStage == UpdateInstallStage.readyToInstall &&
        _downloadedIdentityKey == update.identityKey &&
        _downloadedApkPath != null &&
        File(_downloadedApkPath!).existsSync()) {
      await _launchPackageInstaller(_downloadedApkPath!);
      return;
    }

    final expectedSha = await _resolveExpectedSha256(update);
    if (expectedSha == null) {
      await onBrowserFallback(downloadUrl);
      return;
    }

    final sessionId = ++_downloadSessionId;
    _cancelRequested = false;
    _installStage = UpdateInstallStage.downloading;
    _downloadProgress = 0.0;
    _downloadedBytes = 0;
    _totalBytes = update.apkSizeBytes ?? 0;
    _installError = '';
    notifyListeners();

    File? partFile;
    final client = HttpClient()..connectionTimeout = const Duration(seconds: 15);
    _activeDownloadClient = client;

    try {
      final cacheDirPath = await _updaterChannel.invokeMethod<String>('getUpdatesCacheDir');
      if (cacheDirPath == null || cacheDirPath.isEmpty) {
        throw Exception('Updates cache directory unavailable');
      }
      final cacheDir = Directory(cacheDirPath);
      if (!cacheDir.existsSync()) cacheDir.createSync(recursive: true);
      for (final entity in cacheDir.listSync()) {
        if (entity is File) {
          try {
            entity.deleteSync();
          } catch (_) {}
        }
      }

      final fileName = (update.apkFileName != null && update.apkFileName!.isNotEmpty)
          ? update.apkFileName!
          : 'AcoustiQ-${update.tagName}.apk';
      partFile = File('${cacheDir.path}/$fileName.part');
      final finalFile = File('${cacheDir.path}/$fileName');

      final request = await client.getUrl(Uri.parse(downloadUrl));
      request.headers.set('User-Agent', 'AcoustiQ-Mobile/$currentVersion');
      final response = await request.close();
      if (response.statusCode != 200) {
        throw Exception('Server returned HTTP ${response.statusCode}');
      }

      final contentLen = response.contentLength;
      final expectedTotal = (update.apkSizeBytes ?? 0) > 0
          ? update.apkSizeBytes!
          : (contentLen > 0 ? contentLen : 0);
      _totalBytes = expectedTotal;

      final sink = partFile.openWrite();
      int received = 0;
      int lastNotifiedPct = -1;
      try {
        await for (final chunk in response) {
          if (_cancelRequested || sessionId != _downloadSessionId) {
            throw const _DownloadCanceledException();
          }
          sink.add(chunk);
          received += chunk.length;
          _downloadedBytes = received;
          if (expectedTotal > 0) {
            _downloadProgress = (received / expectedTotal).clamp(0.0, 1.0);
            final pct = (_downloadProgress * 100).floor();
            if (pct != lastNotifiedPct) {
              lastNotifiedPct = pct;
              notifyListeners();
            }
          }
        }
        await sink.flush();
      } finally {
        await sink.close();
      }

      if (_cancelRequested || sessionId != _downloadSessionId) {
        throw const _DownloadCanceledException();
      }
      if (expectedTotal > 0 && received != expectedTotal) {
        throw Exception('Incomplete download ($received / $expectedTotal bytes)');
      }
      if (sessionId != _downloadSessionId) return;

      _installStage = UpdateInstallStage.verifying;
      _downloadProgress = 1.0;
      notifyListeners();

      final verifyRes = await _updaterChannel.invokeMapMethod<String, dynamic>(
        'verifyDownloadedApk',
        {
          'filePath': partFile.path,
          'expectedSha256': expectedSha,
        },
      );
      if (verifyRes?['ok'] != true) {
        final reason = verifyRes?['error']?.toString() ?? 'APK verification failed';
        throw Exception(reason);
      }

      if (finalFile.existsSync()) finalFile.deleteSync();
      final savedFile = await partFile.rename(finalFile.path);
      _downloadedApkPath = savedFile.path;
      _downloadedIdentityKey = update.identityKey;
      _installStage = UpdateInstallStage.readyToInstall;
      notifyListeners();

      await _launchPackageInstaller(savedFile.path);
    } on _DownloadCanceledException {
      _applyDownloadCanceled(partFile, sessionId);
    } catch (e) {
      if (sessionId != _downloadSessionId) return;
      if (_cancelRequested) {
        _applyDownloadCanceled(partFile, sessionId);
        return;
      }
      try {
        if (partFile != null && partFile.existsSync()) partFile.deleteSync();
      } catch (_) {}
      _installStage = UpdateInstallStage.error;
      _installError = formatDownloadError(e);
      notifyListeners();
    } finally {
      if (sessionId == _downloadSessionId) {
        _activeDownloadClient = null;
      }
      client.close();
    }
  }

  Future<void> _launchPackageInstaller(String apkPath) async {
    _ensureInstallEventsSubscribed();
    _installStage = UpdateInstallStage.installing;
    _installError = '';
    notifyListeners();
    try {
      await _updaterChannel.invokeMethod<bool>('installApk', {'filePath': apkPath});
    } catch (e) {
      _installStage = UpdateInstallStage.error;
      _installError = formatDownloadError(e);
      notifyListeners();
    }
  }
}

class _DownloadCanceledException implements Exception {
  const _DownloadCanceledException();
}
