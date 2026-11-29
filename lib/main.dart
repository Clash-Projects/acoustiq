import 'dart:ui';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:permission_handler/permission_handler.dart';
import 'models/app_settings.dart';
import 'screens/inspect_screen.dart';
import 'screens/audit_screen.dart';
import 'screens/duplicates_screen.dart';
import 'screens/settings_screen.dart';
import 'screens/splash_screen.dart';
import 'services/app_update_service.dart';
import 'ui/theme/colors.dart';
import 'widgets/ambient_wallpaper.dart';
import 'widgets/audiophile_mini_player.dart';
import 'widgets/bounded_scroll_physics.dart';
import 'widgets/liquid_lens_dock.dart';
import 'widgets/update_available_sheet.dart';

void main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await appState.init();
  SystemChrome.setSystemUIOverlayStyle(
    const SystemUiOverlayStyle(
      statusBarColor: Colors.transparent,
      statusBarIconBrightness: Brightness.light,
      systemNavigationBarColor: Colors.black,
      systemNavigationBarIconBrightness: Brightness.light,
    ),
  );
  runApp(const AcoustiQApp());
}

class AcoustiQApp extends StatelessWidget {
  const AcoustiQApp({super.key});

  @override
  Widget build(BuildContext context) {
    return AnimatedBuilder(
      animation: appState,
      builder: (context, _) {
        final isDark = appState.isCurrentDark(context);
        final bg = appState.getBgColor(context);

        SystemChrome.setSystemUIOverlayStyle(
          SystemUiOverlayStyle(
            statusBarColor: Colors.transparent,
            statusBarIconBrightness: isDark ? Brightness.light : Brightness.dark,
            systemNavigationBarColor: bg,
            systemNavigationBarIconBrightness: isDark ? Brightness.light : Brightness.dark,
          ),
        );

        return MaterialApp(
          title: 'AcoustiQ',
          debugShowCheckedModeBanner: false,
          scrollBehavior: const AppScrollBehavior(),
          themeMode: appState.themeMode == 'light'
              ? ThemeMode.light
              : (appState.themeMode == 'dark' ? ThemeMode.dark : ThemeMode.system),
          theme: ThemeData(
            fontFamily: appState.fontFamily,
            textTheme: ThemeData.light().textTheme.apply(fontFamily: appState.fontFamily),
            brightness: Brightness.light,
            scaffoldBackgroundColor: AppColors.lightCanvas,
            colorScheme: const ColorScheme.light(
              primary: AppColors.accentPrimary,
              secondary: AppColors.genuineEmerald,
              surface: AppColors.lightSurface,
            ),
          ),
          darkTheme: ThemeData(
            fontFamily: appState.fontFamily,
            textTheme: ThemeData.dark().textTheme.apply(fontFamily: appState.fontFamily),
            brightness: Brightness.dark,
            scaffoldBackgroundColor: bg,
            colorScheme: ColorScheme.dark(
              primary: AppColors.accentPrimary,
              secondary: AppColors.genuineEmerald,
              surface: AppColors.surfaceContainer,
            ),
          ),
          home: const AcoustiQSplashScreen(),
        );
      },
    );
  }
}

class MainShell extends StatefulWidget {
  const MainShell({super.key});

  @override
  State<MainShell> createState() => _MainShellState();
}

class _MainShellState extends State<MainShell> {
  int _currentIndex = 0;

  final List<Widget> _screens = const [
    InspectScreen(),
    AuditScreen(),
    DuplicatesScreen(),
    SettingsScreen(),
  ];

  @override
  void initState() {
    super.initState();
    _initStartupFlow();
  }

  Future<void> _initStartupFlow() async {
    await _requestPermissions().timeout(
      const Duration(seconds: 4),
      onTimeout: () {},
    );
    if (!mounted) return;
    await Future<void>.delayed(const Duration(milliseconds: 500));
    if (!mounted) return;
    final update = await AppUpdateService.instance.checkForUpdatesOnStartup();
    if (!mounted || update == null) return;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) {
        showUpdateAvailableSheet(context, update);
      }
    });
  }

  Future<void> _requestPermissions() async {
    try {
      await [
        Permission.storage,
        Permission.audio,
        Permission.manageExternalStorage,
      ].request();
    } catch (_) {}
  }

  @override
  Widget build(BuildContext context) {
    return AnimatedBuilder(
      animation: appState,
      builder: (context, _) {
        final isDark = appState.isCurrentDark(context);
        final bg = appState.getBgColor(context);

        SystemChrome.setSystemUIOverlayStyle(
          SystemUiOverlayStyle(
            statusBarColor: Colors.transparent,
            statusBarIconBrightness: isDark ? Brightness.light : Brightness.dark,
            systemNavigationBarColor: bg,
            systemNavigationBarIconBrightness: isDark ? Brightness.light : Brightness.dark,
          ),
        );

        return Scaffold(
          backgroundColor: Colors.transparent,
          body: Stack(
            children: [
              // 0. Ambient Glass Wallpaper & Environment Engine
              const Positioned.fill(
                child: AmbientWallpaperView(),
              ),

              // 1. Full Screen Responsive Workspace (Centered on tablet/desktop)
              Positioned.fill(
                child: Center(
                  child: ConstrainedBox(
                    constraints: const BoxConstraints(maxWidth: 860),
                    child: DefaultTextStyle(
                      style: TextStyle(fontFamily: appState.fontFamily),
                      child: IndexedStack(
                        index: _currentIndex,
                        children: _screens,
                      ),
                    ),
                  ),
                ),
              ),

              // 1.5 Soft Bottom Scrim behind Floating Dock (prevents scrolled items peeking under dock)
              Positioned(
                left: 0,
                right: 0,
                bottom: 0,
                height: 112,
                child: IgnorePointer(
                  child: DecoratedBox(
                    decoration: BoxDecoration(
                      gradient: LinearGradient(
                        begin: Alignment.topCenter,
                        end: Alignment.bottomCenter,
                        colors: [
                          appState.getBgColor(context).withValues(alpha: 0.0),
                          appState.getBgColor(context).withValues(alpha: 0.72),
                          appState.getBgColor(context).withValues(alpha: 0.94),
                        ],
                        stops: const [0.0, 0.55, 1.0],
                      ),
                    ),
                  ),
                ),
              ),

              // 2. Floating Audiophile MiniPlayer & Liquid Lens Navigation Dock
              Positioned(
                left: 0,
                right: 0,
                bottom: 20,
                child: SafeArea(
                  top: false,
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      const AudiophileMiniPlayer(),
                      LiquidLensNavBar(
                        currentIndex: _currentIndex,
                        onTabSelected: (index) {
                          appState.setActiveTabIndex(index);
                          setState(() => _currentIndex = index);
                        },
                      ),
                    ],
                  ),
                ),
              ),
            ],
          ),
        );
      },
    );
  }
}

/// Universal Mouse, Touch & Trackpad Scroll Behavior with Multi-Touch Protection
/// Enables fluid mouse click-and-drag scrolling, mouse wheel navigation,
/// stylus gestures, and enforces BoundedBouncingScrollPhysics globally.
class AppScrollBehavior extends MaterialScrollBehavior {
  const AppScrollBehavior();

  @override
  ScrollPhysics getScrollPhysics(BuildContext context) =>
      const BoundedBouncingScrollPhysics();

  @override
  Set<PointerDeviceKind> get dragDevices => {
    PointerDeviceKind.touch,
    PointerDeviceKind.mouse,
    PointerDeviceKind.trackpad,
    PointerDeviceKind.stylus,
    PointerDeviceKind.unknown,
  };
}
