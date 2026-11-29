import 'dart:convert';
import 'dart:io';
import 'package:flutter/foundation.dart';
import 'package:shared_preferences/shared_preferences.dart';

enum UpdateStatus {
  idle,
  checking,
  upToDate,
  updateAvailable,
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

  UpdateStatus _status = UpdateStatus.idle;
  UpdateInfo? _latestUpdate;
  String _lastErrorMessage = '';
  DateTime? _lastCheckedAt;

  UpdateStatus get status => _status;
  UpdateInfo? get latestUpdate => _latestUpdate;
  String get lastErrorMessage => _lastErrorMessage;
  DateTime? get lastCheckedAt => _lastCheckedAt;
  bool get isChecking => _status == UpdateStatus.checking;
  bool get hasUpdate => _status == UpdateStatus.updateAvailable && _latestUpdate != null;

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

  /// Queries GitHub Releases API for latest public or nightly release
  Future<UpdateCheckResult> checkForUpdates() async {
    if (_status == UpdateStatus.checking) {
      return UpdateCheckResult(
        status: _status,
        updateInfo: _latestUpdate,
        message: 'Update check already in progress...',
      );
    }

    _status = UpdateStatus.checking;
    _lastErrorMessage = '';
    notifyListeners();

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
        _status = UpdateStatus.error;
        _lastErrorMessage = 'Server returned HTTP ${response.statusCode}';
        notifyListeners();
        return UpdateCheckResult(
          status: _status,
          message: 'Unable to check for updates (HTTP ${response.statusCode})',
        );
      }
    } catch (e) {
      _status = UpdateStatus.error;
      _lastErrorMessage = e.toString();
      notifyListeners();
      return UpdateCheckResult(
        status: _status,
        message: 'Could not connect to GitHub. Check your network.',
      );
    } finally {
      client.close();
    }
  }
}
