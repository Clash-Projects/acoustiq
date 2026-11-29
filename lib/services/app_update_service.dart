import 'dart:convert';
import 'dart:io';
import 'package:flutter/foundation.dart';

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
    this.publishedAt,
  });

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
  static const int currentBuild = 100;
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

  /// Parses GitHub `/releases` payload (array or single object) and picks the first newer release.
  static UpdateInfo? pickNewerRelease(
    dynamic payload, {
    String currentVersion = AppUpdateService.currentVersion,
    int currentBuild = AppUpdateService.currentBuild,
  }) {
    final List<Map<String, dynamic>> candidates = [];
    if (payload is List) {
      for (final item in payload) {
        if (item is Map<String, dynamic>) candidates.add(item);
      }
    } else if (payload is Map<String, dynamic>) {
      candidates.add(payload);
    }

    for (final data in candidates) {
      if (data['draft'] == true) continue;
      final tagName = (data['tag_name'] as String?) ?? '';
      final releaseTitle = (data['name'] as String?) ?? 'AcoustiQ $tagName';
      final releaseUrl = (data['html_url'] as String?) ?? githubRepoUrl;
      final notes = (data['body'] as String?) ?? 'No release notes provided.';
      final publishedStr = data['published_at'] as String?;
      final publishedAt = publishedStr != null ? DateTime.tryParse(publishedStr) : null;

      String? apkUrl;
      String? apkName;
      int? apkSize;
      final assets = data['assets'] as List<dynamic>?;
      if (assets != null) {
        for (final asset in assets) {
          if (asset is Map<String, dynamic>) {
            final name = (asset['name'] as String?) ?? '';
            if (name.toLowerCase().endsWith('.apk')) {
              apkUrl = asset['browser_download_url'] as String?;
              apkName = name;
              apkSize = asset['size'] as int?;
              break;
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
          publishedAt: publishedAt,
        );
      }
    }
    return null;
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
        final update = pickNewerRelease(decoded);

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
