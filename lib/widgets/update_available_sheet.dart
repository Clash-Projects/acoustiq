import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import '../models/app_settings.dart';
import '../services/app_update_service.dart';
import '../services/app_url_launcher.dart';
import '../ui/theme/colors.dart';
import 'glass_surface.dart';
import 'luminous_feedback.dart';
import 'release_notes_view.dart';

/// Displays the Frosted Glass In-App Update Sheet with formatted Markdown release notes
/// and LastWave-style streaming download + SHA-256 verification + PackageInstaller install.
void showUpdateAvailableSheet(BuildContext context, UpdateInfo update) {
  final updater = AppUpdateService.instance;
  if (updater.isSheetOpen) return;

  if (appState.hapticsEnabled) {
    HapticFeedback.mediumImpact();
  }

  updater.setSheetOpen(true);
  showModalBottomSheet(
    context: context,
    backgroundColor: Colors.transparent,
    isScrollControlled: true,
    builder: (ctx) => UpdateAvailableSheet(update: update),
  ).whenComplete(() => updater.setSheetOpen(false));
}

class UpdateAvailableSheet extends StatefulWidget {
  final UpdateInfo update;

  const UpdateAvailableSheet({super.key, required this.update});

  @override
  State<UpdateAvailableSheet> createState() => _UpdateAvailableSheetState();
}

class _UpdateAvailableSheetState extends State<UpdateAvailableSheet> {
  bool _skipThisVersion = false;
  final AppUpdateService _updater = AppUpdateService.instance;

  @override
  void initState() {
    super.initState();
    _updater.isVersionDismissed(widget.update).then((dismissed) {
      if (mounted && dismissed != _skipThisVersion) {
        setState(() => _skipThisVersion = dismissed);
      }
    });
  }

  String _formatBytes(int bytes) {
    if (bytes <= 0) return '';
    final mb = bytes / (1024 * 1024);
    return '${mb.toStringAsFixed(1)} MB';
  }

  Future<void> _toggleSkipVersion(UpdateInfo update, bool skip) async {
    setState(() => _skipThisVersion = skip);
    if (skip) {
      await _updater.dismissVersion(update);
    } else {
      await _updater.clearDismissedVersion();
    }
  }

  Future<void> _handlePrimaryAction() async {
    if (appState.hapticsEnabled) HapticFeedback.mediumImpact();
    if (_updater.isDownloading) {
      _updater.cancelDownload();
      return;
    }
    await _updater.startInAppUpdate(
      widget.update,
      onBrowserFallback: (url) async {
        if (mounted) {
          await AppUrlLauncher.openUrl(context, url);
        }
      },
    );
  }

  @override
  Widget build(BuildContext context) {
    final isDark = appState.isCurrentDark(context);
    final textColor = isDark ? Colors.white : AppColors.lightTextPrimary;
    final subTextColor = isDark ? const Color(0xFF94A3B8) : AppColors.lightTextSecondary;
    final accent = appState.getAccentColor(context);
    final screenHeight = MediaQuery.of(context).size.height;
    final update = widget.update;

    return ListenableBuilder(
      listenable: _updater,
      builder: (context, _) {
        final stage = _updater.installStage;
        final isDownloading = stage == UpdateInstallStage.downloading;
        final isVerifying = stage == UpdateInstallStage.verifying;
        final isInstalling = stage == UpdateInstallStage.installing;
        final isReady = stage == UpdateInstallStage.readyToInstall;
        final isPermissionNeeded = stage == UpdateInstallStage.permissionRequired;
        final hasError = stage == UpdateInstallStage.error || isPermissionNeeded;
        final pct = (_updater.downloadProgress * 100).round().clamp(0, 100);

        String ctaLabel;
        IconData ctaIcon;
        if (isDownloading) {
          ctaLabel = 'Cancel Download ($pct%)';
          ctaIcon = Icons.close_rounded;
        } else if (isVerifying) {
          ctaLabel = 'Verifying SHA-256...';
          ctaIcon = Icons.verified_user_rounded;
        } else if (isInstalling) {
          ctaLabel = 'Installing...';
          ctaIcon = Icons.system_update_rounded;
        } else if (isReady) {
          ctaLabel = 'Install Update';
          ctaIcon = Icons.install_mobile_rounded;
        } else if (isPermissionNeeded) {
          ctaLabel = 'Grant Install Permission & Retry';
          ctaIcon = Icons.admin_panel_settings_rounded;
        } else if (stage == UpdateInstallStage.error) {
          ctaLabel = 'Retry Update';
          ctaIcon = Icons.refresh_rounded;
        } else {
          final sizeSuffix = update.formattedSize.isNotEmpty ? ' (${update.formattedSize})' : '';
          ctaLabel = 'Update Now$sizeSuffix';
          ctaIcon = Icons.download_rounded;
        }

        final bool busyNonCancelable = isVerifying || isInstalling;

        return Container(
          constraints: BoxConstraints(maxHeight: screenHeight * 0.88),
          decoration: BoxDecoration(
            color: isDark
                ? (appState.amoledMode ? const Color(0xFF0A0C0E) : const Color(0xFF14171C))
                : Colors.white,
            borderRadius: const BorderRadius.vertical(top: Radius.circular(28)),
            border: Border.all(
              color: isDark ? const Color(0x33FFFFFF) : const Color(0x18000000),
              width: 0.8,
            ),
          ),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              // Drag Handle
              Center(
                child: Container(
                  margin: const EdgeInsets.only(top: 10, bottom: 8),
                  width: 36,
                  height: 4,
                  decoration: BoxDecoration(
                    color: isDark ? const Color(0x40FFFFFF) : const Color(0x28000000),
                    borderRadius: BorderRadius.circular(2),
                  ),
                ),
              ),

              // Header
              Padding(
                padding: const EdgeInsets.fromLTRB(20, 6, 16, 12),
                child: Row(
                  children: [
                    Container(
                      width: 44,
                      height: 44,
                      decoration: BoxDecoration(
                        gradient: LinearGradient(
                          begin: Alignment.topLeft,
                          end: Alignment.bottomRight,
                          colors: [
                            accent.withValues(alpha: 0.30),
                            accent.withValues(alpha: 0.10),
                          ],
                        ),
                        borderRadius: BorderRadius.circular(14),
                        border: Border.all(
                          color: accent.withValues(alpha: 0.50),
                          width: 1,
                        ),
                      ),
                      child: Icon(
                        Icons.rocket_launch_rounded,
                        color: accent,
                        size: 24,
                      ),
                    ),
                    const SizedBox(width: 14),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Row(
                            children: [
                              Text(
                                'Update Available',
                                style: TextStyle(
                                  fontSize: 18,
                                  fontWeight: FontWeight.w700,
                                  color: textColor,
                                  letterSpacing: -0.3,
                                ),
                              ),
                              const SizedBox(width: 8),
                              Container(
                                padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 2),
                                decoration: BoxDecoration(
                                  color: accent.withValues(alpha: 0.18),
                                  borderRadius: BorderRadius.circular(6),
                                ),
                                child: Text(
                                  update.tagName,
                                  style: TextStyle(
                                    fontFamily: 'JetBrainsMono',
                                    fontSize: 11,
                                    fontWeight: FontWeight.w700,
                                    color: accent,
                                  ),
                                ),
                              ),
                            ],
                          ),
                          const SizedBox(height: 3),
                          Text(
                            'v${AppUpdateService.currentVersion}  →  ${update.tagName}',
                            style: TextStyle(
                              fontSize: 12.5,
                              fontWeight: FontWeight.w500,
                              color: subTextColor,
                            ),
                          ),
                        ],
                      ),
                    ),
                    IconButton(
                      onPressed: () {
                        if (isDownloading) _updater.cancelDownload();
                        Navigator.of(context).pop();
                      },
                      icon: Icon(
                        Icons.close_rounded,
                        color: subTextColor,
                        size: 22,
                      ),
                    ),
                  ],
                ),
              ),

              const Divider(height: 1, thickness: 0.6),

              // Release Details & Formatted Markdown Notes
              Flexible(
                child: SingleChildScrollView(
                  padding: const EdgeInsets.symmetric(horizontal: 20, vertical: 16),
                  physics: const BouncingScrollPhysics(),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      // Title card
                      Container(
                        width: double.infinity,
                        padding: const EdgeInsets.all(14),
                        decoration: BoxDecoration(
                          color: isDark ? const Color(0x18FFFFFF) : const Color(0x0A000000),
                          borderRadius: BorderRadius.circular(16),
                          border: Border.all(
                            color: isDark ? const Color(0x1FFFFFFF) : const Color(0x10000000),
                            width: 0.8,
                          ),
                        ),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              update.title,
                              style: TextStyle(
                                fontSize: 15,
                                fontWeight: FontWeight.w600,
                                color: textColor,
                              ),
                            ),
                            if (update.formattedSize.isNotEmpty || update.publishedAt != null) ...[
                              const SizedBox(height: 6),
                              Row(
                                children: [
                                  if (update.formattedSize.isNotEmpty) ...[
                                    Icon(Icons.download_rounded, size: 14, color: subTextColor),
                                    const SizedBox(width: 4),
                                    Text(
                                      update.formattedSize,
                                      style: TextStyle(
                                        fontFamily: 'JetBrainsMono',
                                        fontSize: 11,
                                        color: subTextColor,
                                      ),
                                    ),
                                    const SizedBox(width: 12),
                                  ],
                                  if (update.publishedAt != null) ...[
                                    Icon(Icons.calendar_today_rounded, size: 13, color: subTextColor),
                                    const SizedBox(width: 4),
                                    Text(
                                      '${update.publishedAt!.day}/${update.publishedAt!.month}/${update.publishedAt!.year}',
                                      style: TextStyle(
                                        fontSize: 11,
                                        color: subTextColor,
                                      ),
                                    ),
                                  ],
                                ],
                              ),
                            ],
                          ],
                        ),
                      ),

                      const SizedBox(height: 16),

                      // What's New Header
                      Text(
                        "WHAT'S NEW",
                        style: TextStyle(
                          fontFamily: 'JetBrainsMono',
                          fontSize: 11,
                          fontWeight: FontWeight.w700,
                          letterSpacing: 0.8,
                          color: accent,
                        ),
                      ),
                      const SizedBox(height: 8),

                      // Formatted Markdown Release Notes
                      Container(
                        width: double.infinity,
                        padding: const EdgeInsets.all(14),
                        decoration: BoxDecoration(
                          color: isDark ? const Color(0x10FFFFFF) : const Color(0x06000000),
                          borderRadius: BorderRadius.circular(14),
                          border: Border.all(
                            color: isDark ? const Color(0x12FFFFFF) : const Color(0x0A000000),
                            width: 0.8,
                          ),
                        ),
                        child: ReleaseNotesView(
                          markdown: update.notes,
                          textColor: textColor,
                          subTextColor: subTextColor,
                          accentColor: accent,
                          isDark: isDark,
                        ),
                      ),
                    ],
                  ),
                ),
              ),

              const Divider(height: 1, thickness: 0.6),

              // Actions & Live Progress Dock
              Padding(
                padding: const EdgeInsets.fromLTRB(20, 12, 20, 22),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    if (isDownloading || isVerifying || isInstalling) ...[
                      Row(
                        mainAxisAlignment: MainAxisAlignment.spaceBetween,
                        children: [
                          Text(
                            isVerifying
                                ? 'Verifying SHA-256 signature...'
                                : (isInstalling ? 'Preparing system installer...' : 'Downloading APK...'),
                            style: TextStyle(
                              fontSize: 12,
                              fontWeight: FontWeight.w600,
                              color: textColor,
                            ),
                          ),
                          if (isDownloading && _updater.totalBytes > 0)
                            Text(
                              '${_formatBytes(_updater.downloadedBytes)} / ${_formatBytes(_updater.totalBytes)}',
                              style: TextStyle(
                                fontFamily: 'JetBrainsMono',
                                fontSize: 11,
                                color: subTextColor,
                              ),
                            ),
                        ],
                      ),
                      const SizedBox(height: 8),
                      ClipRRect(
                        borderRadius: BorderRadius.circular(6),
                        child: LinearProgressIndicator(
                          value: (isVerifying || isInstalling) ? null : _updater.downloadProgress,
                          minHeight: 6,
                          backgroundColor: isDark ? const Color(0x22FFFFFF) : const Color(0x14000000),
                          valueColor: AlwaysStoppedAnimation<Color>(accent),
                        ),
                      ),
                      const SizedBox(height: 12),
                    ],

                    if (hasError && _updater.installError.isNotEmpty) ...[
                      Container(
                        margin: const EdgeInsets.only(bottom: 10),
                        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 9),
                        decoration: BoxDecoration(
                          color: (isPermissionNeeded ? accent : const Color(0xFFEF4444))
                              .withValues(alpha: isDark ? 0.16 : 0.10),
                          borderRadius: BorderRadius.circular(12),
                          border: Border.all(
                            color: (isPermissionNeeded ? accent : const Color(0xFFEF4444))
                                .withValues(alpha: 0.40),
                            width: 0.8,
                          ),
                        ),
                        child: Text(
                          _updater.installError,
                          style: TextStyle(
                            fontSize: 12,
                            color: isPermissionNeeded ? accent : const Color(0xFFF87171),
                            fontWeight: FontWeight.w500,
                          ),
                        ),
                      ),
                    ],

                    if (update.apkDownloadUrl != null) ...[
                      LuminousFeedback(
                        onTap: busyNonCancelable ? null : _handlePrimaryAction,
                        borderRadius: BorderRadius.circular(16),
                        child: GlassSurface(
                          style: GlassStyle.frosted,
                          borderRadius: BorderRadius.circular(16),
                          tintColor: (isDownloading ? const Color(0xFFEF4444) : accent)
                              .withValues(alpha: 0.25),
                          padding: const EdgeInsets.symmetric(vertical: 14),
                          child: Row(
                            mainAxisAlignment: MainAxisAlignment.center,
                            children: [
                              Icon(
                                ctaIcon,
                                color: isDownloading ? const Color(0xFFF87171) : accent,
                                size: 20,
                              ),
                              const SizedBox(width: 8),
                              Text(
                                ctaLabel,
                                style: TextStyle(
                                  fontSize: 14.5,
                                  fontWeight: FontWeight.w700,
                                  color: isDownloading ? const Color(0xFFF87171) : accent,
                                ),
                              ),
                            ],
                          ),
                        ),
                      ),
                      const SizedBox(height: 8),
                    ],

                    // Skip this version toggle
                    InkWell(
                      borderRadius: BorderRadius.circular(10),
                      onTap: () => _toggleSkipVersion(update, !_skipThisVersion),
                      child: Padding(
                        padding: const EdgeInsets.symmetric(vertical: 4),
                        child: Row(
                          children: [
                            SizedBox(
                              width: 24,
                              height: 24,
                              child: Checkbox(
                                value: _skipThisVersion,
                                activeColor: accent,
                                onChanged: (val) =>
                                    _toggleSkipVersion(update, val ?? false),
                              ),
                            ),
                            const SizedBox(width: 8),
                            Text(
                              "Skip alerts for this version",
                              style: TextStyle(fontSize: 12.5, color: subTextColor),
                            ),
                          ],
                        ),
                      ),
                    ),

                    const SizedBox(height: 6),

                    Row(
                      children: [
                        Expanded(
                          child: LuminousFeedback(
                            onTap: () {
                              if (appState.hapticsEnabled) HapticFeedback.selectionClick();
                              AppUrlLauncher.openUrl(context, update.releaseUrl);
                            },
                            borderRadius: BorderRadius.circular(14),
                            child: Container(
                              padding: const EdgeInsets.symmetric(vertical: 12),
                              decoration: BoxDecoration(
                                color: isDark ? const Color(0x20FFFFFF) : const Color(0x10000000),
                                borderRadius: BorderRadius.circular(14),
                                border: Border.all(
                                  color: isDark ? const Color(0x25FFFFFF) : const Color(0x18000000),
                                  width: 0.8,
                                ),
                              ),
                              child: Row(
                                mainAxisAlignment: MainAxisAlignment.center,
                                children: [
                                  Icon(Icons.open_in_new_rounded, size: 16, color: textColor),
                                  const SizedBox(width: 6),
                                  Text(
                                    'View on GitHub',
                                    style: TextStyle(
                                      fontSize: 13,
                                      fontWeight: FontWeight.w600,
                                      color: textColor,
                                    ),
                                  ),
                                ],
                              ),
                            ),
                          ),
                        ),
                        const SizedBox(width: 10),
                        LuminousFeedback(
                          onTap: () {
                            if (isDownloading) _updater.cancelDownload();
                            Navigator.of(context).pop();
                          },
                          borderRadius: BorderRadius.circular(14),
                          child: Container(
                            padding: const EdgeInsets.symmetric(horizontal: 18, vertical: 12),
                            decoration: BoxDecoration(
                              color: Colors.transparent,
                              borderRadius: BorderRadius.circular(14),
                            ),
                            child: Text(
                              'Later',
                              style: TextStyle(
                                fontSize: 13,
                                fontWeight: FontWeight.w500,
                                color: subTextColor,
                              ),
                            ),
                          ),
                        ),
                      ],
                    ),
                  ],
                ),
              ),
            ],
          ),
        );
      },
    );
  }
}

/// Prominent LastWave-style banner card surfaced in Settings whenever a new
/// AcoustiQ release is available (including live progress / ready states).
class UpdateAvailableBannerCard extends StatelessWidget {
  final EdgeInsetsGeometry margin;
  final bool showDismissButton;

  const UpdateAvailableBannerCard({
    super.key,
    this.margin = EdgeInsets.zero,
    this.showDismissButton = false,
  });

  @override
  Widget build(BuildContext context) {
    final updater = AppUpdateService.instance;
    return ListenableBuilder(
      listenable: updater,
      builder: (context, _) {
        final update = updater.latestUpdate;
        if (!updater.hasUpdate || update == null) {
          return const SizedBox.shrink();
        }
        if (showDismissButton && updater.isMainBannerDismissed) {
          return const SizedBox.shrink();
        }

        final isDark = appState.isCurrentDark(context);
        final textColor = isDark ? Colors.white : AppColors.lightTextPrimary;
        final subTextColor = isDark ? const Color(0xFF94A3B8) : AppColors.lightTextSecondary;
        final accent = appState.getAccentColor(context);

        String title = 'Update Available!';
        String cta = 'Update';
        if (updater.isDownloading) {
          final pct = (updater.downloadProgress * 100).round().clamp(0, 100);
          title = 'Downloading Update ($pct%)';
          cta = 'View';
        } else if (updater.isVerifying) {
          title = 'Verifying Update...';
          cta = 'View';
        } else if (updater.isReadyToInstall) {
          title = 'Update Ready to Install';
          cta = 'Install';
        } else if (updater.isInstalling) {
          title = 'Installing Update...';
          cta = 'View';
        } else if (updater.installStage == UpdateInstallStage.error) {
          title = 'Update Interrupted';
          cta = 'Retry';
        }

        final sizeLabel = (update.apkSizeBytes != null && update.apkSizeBytes! > 0)
            ? ' • ${(update.apkSizeBytes! / (1024 * 1024)).toStringAsFixed(1)} MB'
            : '';
        final versionLabel = update.apkBuild != null
            ? 'v${update.version} (build ${update.apkBuild})$sizeLabel'
            : '${update.tagName}$sizeLabel';

        return Padding(
          padding: margin,
          child: LuminousFeedback(
            onTap: () {
              if (appState.hapticsEnabled) HapticFeedback.selectionClick();
              showUpdateAvailableSheet(context, update);
            },
            borderRadius: BorderRadius.circular(24),
            child: GlassSurface(
              borderRadius: BorderRadius.circular(24),
              tintColor: accent.withValues(alpha: isDark ? 0.16 : 0.10),
              padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 14),
              child: Row(
                children: [
                  Container(
                    width: 44,
                    height: 44,
                    decoration: BoxDecoration(
                      color: accent.withValues(alpha: isDark ? 0.24 : 0.16),
                      shape: BoxShape.circle,
                    ),
                    child: Icon(
                      Icons.system_update_rounded,
                      color: accent,
                      size: 22,
                    ),
                  ),
                  const SizedBox(width: 14),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Text(
                          title,
                          style: TextStyle(
                            fontSize: 15,
                            fontWeight: FontWeight.w700,
                            color: textColor,
                          ),
                        ),
                        const SizedBox(height: 2),
                        Text(
                          '$versionLabel is ready',
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: TextStyle(
                            fontSize: 12,
                            fontWeight: FontWeight.w500,
                            color: subTextColor,
                          ),
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(width: 10),
                  Container(
                    padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 8),
                    decoration: BoxDecoration(
                      color: accent,
                      borderRadius: BorderRadius.circular(14),
                    ),
                    child: Text(
                      cta,
                      style: const TextStyle(
                        fontSize: 12,
                        fontWeight: FontWeight.w700,
                        color: Colors.white,
                      ),
                    ),
                  ),
                  if (showDismissButton) ...[
                    const SizedBox(width: 8),
                    GestureDetector(
                      behavior: HitTestBehavior.opaque,
                      onTap: () {
                        if (appState.hapticsEnabled) {
                          HapticFeedback.lightImpact();
                        }
                        updater.dismissMainBanner(update);
                      },
                      child: Tooltip(
                        message: 'Dismiss banner',
                        child: Container(
                          width: 30,
                          height: 30,
                          decoration: BoxDecoration(
                            color: subTextColor.withValues(alpha: 0.14),
                            shape: BoxShape.circle,
                          ),
                          child: Icon(
                            Icons.close_rounded,
                            size: 16,
                            color: subTextColor,
                          ),
                        ),
                      ),
                    ),
                  ],
                ],
              ),
            ),
          ),
        );
      },
    );
  }
}
