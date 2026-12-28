package com.clashprojects.acoustiq

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.playback.PlaybackController
import com.clashprojects.acoustiq.ui.components.TrackArtworkLoader
import com.clashprojects.acoustiq.ui.components.toArtworkModel
import com.clashprojects.acoustiq.ui.shell.AcoustiQAppShell
import com.clashprojects.acoustiq.ui.theme.AcoustiQPaletteResolver
import com.clashprojects.acoustiq.ui.theme.AcoustiQTheme
import com.clashprojects.acoustiq.ui.theme.AppearanceState
import com.clashprojects.acoustiq.ui.theme.ThemePreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private lateinit var playbackController: PlaybackController
    private lateinit var themePreferences: ThemePreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DebugLogBuffer.install(this)
        enableEdgeToEdge()

        playbackController = PlaybackController.getInstance(this)
        themePreferences = ThemePreferences(this)

        // Not again after a rotation or a return from recents, which hand the same intent back.
        if (savedInstanceState == null) playOpenedFile(intent)

        setContent {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            LaunchedEffect(Unit) {
                themePreferences.migrateDefaultAccentToMonochrome()
            }
            val appearance by themePreferences.appearanceFlow
                .collectAsStateWithLifecycle(initialValue = AppearanceState())
            val currentTrack by playbackController.currentTrack.collectAsStateWithLifecycle()

            var hasAudioPermission by remember {
                mutableStateOf(playbackController.libraryRepository.hasAudioPermission())
            }
            var coverSeedColor by remember { mutableStateOf<Color?>(null) }

            val audioPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
            ) { granted ->
                hasAudioPermission = playbackController.libraryRepository.hasAudioPermission()
                if (granted) {
                    playbackController.libraryRepository.triggerScan()
                }
            }

            val safTreeLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocumentTree(),
            ) { uri ->
                if (uri != null) {
                    runCatching {
                        contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION,
                        )
                    }
                    playbackController.libraryRepository.addSafUri(uri)
                }
            }

            val inspectFileLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument(),
            ) { uri ->
                if (uri != null) {
                    val track = playbackController.inspectRepository.buildTrackFromUri(uri)
                    playbackController.inspectRepository.inspectTrack(track)
                }
            }

            var pendingPlayRequest by remember { mutableStateOf<Triple<List<AudioTrack>, Int, Boolean>?>(null) }
            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
            ) { _ ->
                pendingPlayRequest?.let { (tracks, idx, shuffle) ->
                    pendingPlayRequest = null
                    playbackController.playAll(tracks, startIndex = idx, shuffle = shuffle)
                }
            }

            val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
            ) { granted ->
                if (granted) {
                    playbackController.refreshAudioOutputs()
                }
            }

            LaunchedEffect(hasAudioPermission) {
                if (hasAudioPermission) {
                    playbackController.libraryRepository.triggerScan()
                }
            }

            LaunchedEffect(currentTrack?.id, appearance.dynamicTintEnabled) {
                coverSeedColor = if (appearance.dynamicTintEnabled && currentTrack != null) {
                    loadCoverSwatch(context, currentTrack)
                } else {
                    null
                }
            }

            AcoustiQTheme(
                appearanceState = appearance,
                coverSeedColor = coverSeedColor,
            ) {
                AcoustiQAppShell(
                    controller = playbackController,
                    appearance = appearance,
                    hasAudioPermission = hasAudioPermission,
                    onSelectThemeMode = { mode ->
                        scope.launch { themePreferences.setThemeMode(mode) }
                    },
                    onSelectAccent = { accent ->
                        scope.launch { themePreferences.setAccentPreset(accent) }
                    },
                    onSelectGlassMode = { mode ->
                        scope.launch { themePreferences.setGlassMode(mode) }
                    },
                    onSelectAppFont = { font ->
                        scope.launch { themePreferences.setAppFont(font) }
                    },
                    onToggleProgressiveBlur = { enabled ->
                        scope.launch { themePreferences.setProgressiveBlurEnabled(enabled) }
                    },
                    onToggleAutoFoldDock = { enabled ->
                        scope.launch { themePreferences.setAutoFoldDock(enabled) }
                    },
                    onToggleDynamicTint = { enabled ->
                        scope.launch { themePreferences.setDynamicTintEnabled(enabled) }
                    },
                    onSelectPlayerBackgroundMode = { mode ->
                        scope.launch { themePreferences.setPlayerBackgroundMode(mode) }
                    },
                    onChangeLyricsFontScale = { scale ->
                        scope.launch { themePreferences.setLyricsFontScale(scale) }
                    },
                    onChangeLyricsCentered = { centered ->
                        scope.launch { themePreferences.setLyricsCentered(centered) }
                    },
                    onChangeLyricsStyle = { style ->
                        scope.launch { themePreferences.setLyricsStyle(style) }
                    },
                    onRequestBluetoothPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                            ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.BLUETOOTH_CONNECT,
                            ) != PackageManager.PERMISSION_GRANTED
                        ) {
                            bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        }
                    },
                    onScanOrGrantAudio = {
                        hasAudioPermission = playbackController.libraryRepository.hasAudioPermission()
                        if (hasAudioPermission) {
                            playbackController.libraryRepository.triggerScan()
                        } else {
                            audioPermissionLauncher.launch(
                                playbackController.libraryRepository.requiredAudioPermission(),
                            )
                        }
                    },
                    onOpenSystemFiles = {
                        safTreeLauncher.launch(null)
                    },
                    onOpenInspectSystemFiles = {
                        inspectFileLauncher.launch(arrayOf("audio/*"))
                    },
                    onPlayTracks = { list, index, shuffle ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS,
                            ) != PackageManager.PERMISSION_GRANTED
                        ) {
                            pendingPlayRequest = Triple(list, index, shuffle)
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            playbackController.playAll(list, startIndex = index, shuffle = shuffle)
                        }
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        playOpenedFile(intent)
    }

    private fun playOpenedFile(intent: Intent?) {
        val fromRecents = (intent?.flags ?: 0) and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        val uri = intent?.takeIf { it.action == Intent.ACTION_VIEW && !fromRecents }?.data ?: return
        playbackController.playExternal(uri)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val handled = when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> playbackController.handleHardwareVolumeKey(+1)
            KeyEvent.KEYCODE_VOLUME_DOWN -> playbackController.handleHardwareVolumeKey(-1)
            else -> false
        }
        return if (handled) true else super.onKeyDown(keyCode, event)
    }

    private suspend fun loadCoverSwatch(
        context: android.content.Context,
        track: AudioTrack?,
    ): Color? {
        if (track == null) return null
        return withContext(Dispatchers.IO) {
            val bytes = TrackArtworkLoader.extractBytes(context, track.toArtworkModel()) ?: return@withContext null
            val bitmap: Bitmap? = runCatching {
                val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            }.getOrNull()
            AcoustiQPaletteResolver.extractCoverSeedColor(bitmap)
        }
    }
}
