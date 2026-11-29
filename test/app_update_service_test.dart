import 'dart:async';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:flac_toolkit/services/app_update_service.dart';
import 'package:flac_toolkit/services/native_audio_service.dart';
import 'package:flac_toolkit/widgets/release_notes_view.dart';

void main() {
  group('AppUpdateService', () {
    test('uses Clash-Projects official Discord invite URL', () {
      expect(AppUpdateService.discordCommunityUrl, 'https://discord.gg/DmyM2p2fMe');
    });

    test('compares semantic versions accurately', () {
      expect(AppUpdateService.currentVersion, '1.0.0');
      expect(AppUpdateService.isNewerVersion('v1.0.1', '1.0.0'), isTrue);
      expect(AppUpdateService.isNewerVersion('v1.2.0', '1.0.0'), isTrue);
      expect(AppUpdateService.isNewerVersion('1.1.1', '1.1.0'), isTrue);
      expect(AppUpdateService.isNewerVersion('v1.0.0', '1.0.0'), isFalse);
      expect(AppUpdateService.isNewerVersion('0.9.9', '1.0.0'), isFalse);
    });

    test('extracts build numbers and versions from nightly APK names', () {
      expect(AppUpdateService.extractApkBuildNumber('AcoustiQ-v1.0.0-build100.apk'), 100);
      expect(AppUpdateService.extractVersionCandidate('nightly', 'AcoustiQ-v1.0.0-build100.apk'), '1.0.0');
      expect(AppUpdateService.extractVersionCandidate('v1.0.0', null), '1.0.0');
      expect(AppUpdateService.extractApkBuildNumber('AcoustiQ-v1.1.0-build94.apk'), 94);
      expect(AppUpdateService.extractVersionCandidate('nightly', 'AcoustiQ-v1.1.0-build94.apk'), '1.1.0');
      expect(AppUpdateService.extractVersionCandidate('v1.2.0', null), '1.2.0');
    });

    test('prevents nightly self-update loop and gates prereleases by channel', () {
      final digestHex = 'a' * 64;
      final payload = [
        {
          'tag_name': 'v1.0.0',
          'draft': true,
          'prerelease': false,
          'assets': [],
        },
        {
          'tag_name': 'nightly',
          'draft': false,
          'prerelease': true,
          'name': 'AcoustiQ Nightly Build',
          'html_url': 'https://github.com/Clash-Projects/acoustiq/releases/tag/nightly',
          'assets': [
            {
              'name': 'AcoustiQ-v1.0.0-build116.apk',
              'browser_download_url': 'https://example.com/AcoustiQ-v1.0.0-build116.apk',
              'size': 73000000,
              'digest': 'sha256:$digestHex',
            },
            {
              'name': 'AcoustiQ-v1.0.0-build116.apk.sha256',
              'browser_download_url': 'https://example.com/AcoustiQ-v1.0.0-build116.apk.sha256',
              'size': 95,
            },
          ],
        },
      ];

      // Stable builds ignore nightly prereleases by default
      expect(
        AppUpdateService.pickNewerRelease(
          payload,
          currentVersion: '1.0.0',
          currentBuild: 100,
          currentChannel: 'stable',
          includePrereleases: false,
        ),
        isNull,
      );

      // Nightly build116 checking itself returns null (no self-update loop)
      expect(
        AppUpdateService.pickNewerRelease(
          payload,
          currentVersion: '1.0.0',
          currentBuild: 116,
          currentChannel: 'nightly',
        ),
        isNull,
      );

      // Nightly build115 sees build116 as newer with SHA-256 metadata populated
      final picked = AppUpdateService.pickNewerRelease(
        payload,
        currentVersion: '1.0.0',
        currentBuild: 115,
        currentChannel: 'nightly',
      );
      expect(picked, isNotNull);
      expect(picked!.tagName, 'nightly');
      expect(picked.version, '1.0.0');
      expect(picked.apkBuild, 116);
      expect(picked.isPrerelease, isTrue);
      expect(picked.apkSha256, digestHex);
      expect(picked.sha256Url, 'https://example.com/AcoustiQ-v1.0.0-build116.apk.sha256');
      expect(picked.identityKey, '1.0.0+116');
    });

    test('parses SHA-256 digests and companion .sha256 file bodies safely', () {
      final hex = '0123456789abcdef' * 4;
      expect(AppUpdateService.parseSha256Digest('sha256:${hex.toUpperCase()}'), hex);
      expect(AppUpdateService.parseSha256Digest(hex), hex);
      expect(AppUpdateService.parseSha256Digest('md5:1234'), isNull);
      expect(AppUpdateService.parseSha256Digest(null), isNull);

      expect(
        AppUpdateService.parseSha256FileBody('$hex  AcoustiQ-v1.0.0-build116.apk\n'),
        hex,
      );
      expect(AppUpdateService.parseSha256FileBody('not-a-hash'), isNull);
    });

    test('falls back to browser cleanly when release lacks APK URL or on desktop test host', () async {
      final service = AppUpdateService.instance;
      expect(service.installStage, UpdateInstallStage.idle);

      String? openedUrl;
      await service.startInAppUpdate(
        const UpdateInfo(
          version: '1.0.1',
          tagName: 'v1.0.1',
          title: 'AcoustiQ v1.0.1',
          notes: 'Notes',
          releaseUrl: 'https://github.com/Clash-Projects/acoustiq/releases/tag/v1.0.1',
          apkDownloadUrl: null,
        ),
        onBrowserFallback: (url) async {
          openedUrl = url;
        },
      );
      expect(openedUrl, 'https://github.com/Clash-Projects/acoustiq/releases/tag/v1.0.1');

      service.cancelDownload();
      expect(service.installStage, UpdateInstallStage.idle);
    });

    test('sanitizes download exceptions without exposing presigned URLs or JWTs', () {
      final errWithJwt = HttpException(
        'HttpConnection closed while receiving data',
        uri: Uri.parse(
          'https://release-assets.githubusercontent.com/asset?sig=abc&jwt=secret.token.here',
        ),
      );
      final formattedHttp = AppUpdateService.formatDownloadError(errWithJwt);
      expect(formattedHttp, contains('Download interrupted (connection closed)'));
      expect(formattedHttp, isNot(contains('jwt=')));
      expect(formattedHttp, isNot(contains('release-assets.githubusercontent.com')));

      expect(
        AppUpdateService.formatDownloadError(const SocketException('Failed host lookup')),
        contains('Network connection lost'),
      );
      expect(
        AppUpdateService.formatDownloadError(TimeoutException('timed out')),
        contains('Download timed out'),
      );
    });

    test('tracks open sheet state to prevent stacked startup update prompts', () {
      final service = AppUpdateService.instance;
      expect(service.isSheetOpen, isFalse);
      service.setSheetOpen(true);
      expect(service.isSheetOpen, isTrue);
      service.setSheetOpen(false);
      expect(service.isSheetOpen, isFalse);
    });

    test('persists and clears skip-alerts and main-banner dismissals per build', () async {
      SharedPreferences.setMockInitialValues({});
      final service = AppUpdateService.instance;
      const update = UpdateInfo(
        version: '1.0.0',
        tagName: 'nightly',
        title: 'AcoustiQ Nightly Build',
        notes: 'Notes',
        releaseUrl: 'https://github.com/Clash-Projects/acoustiq/releases/tag/nightly',
        apkBuild: 116,
      );

      expect(await service.isVersionDismissed(update), isFalse);
      await service.dismissVersion(update);
      expect(await service.isVersionDismissed(update), isTrue);
      await service.clearDismissedVersion();
      expect(await service.isVersionDismissed(update), isFalse);

      expect(await service.isMainBannerDismissedFor(update), isFalse);
      await service.dismissMainBanner(update);
      expect(await service.isMainBannerDismissedFor(update), isTrue);
    });
  });

  group('ReleaseNotesView markdown parser', () {
    test('parses bold, italic, inline code, links, and strips images cleanly', () {
      final spans = ReleaseNotesView.parseInlineSpans(
        '![banner](https://x.png)Added **Hardware Vol**, *smooth* `UacFeatureVolume` via [GitHub](https://github.com/Clash-Projects/acoustiq).',
      );

      expect(spans.any((s) => s.kind == ReleaseNoteSpanKind.bold && s.text == 'Hardware Vol'), isTrue);
      expect(spans.any((s) => s.kind == ReleaseNoteSpanKind.italic && s.text == 'smooth'), isTrue);
      expect(spans.any((s) => s.kind == ReleaseNoteSpanKind.code && s.text == 'UacFeatureVolume'), isTrue);
      expect(
        spans.any((s) =>
            s.kind == ReleaseNoteSpanKind.link &&
            s.text == 'GitHub' &&
            s.url == 'https://github.com/Clash-Projects/acoustiq'),
        isTrue,
      );
      expect(spans.any((s) => s.text.contains('banner')), isFalse);
    });

    test('normalizes leading and trailing blank lines', () {
      final lines = ReleaseNotesView.normalizeLines('\n\n## Title\n- item 1\n\n');
      expect(lines, ['## Title', '- item 1']);
    });
  });

  group('AudioSignalPath honesty defaults', () {
    test('defaults isBitPerfect to false until USB exclusive is active', () {
      const path = AudioSignalPath();
      expect(path.isBitPerfect, isFalse);
    });
  });
}
