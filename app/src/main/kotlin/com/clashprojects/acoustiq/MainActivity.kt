package com.clashprojects.acoustiq

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {

    private lateinit var audioEngine: NativeAudioEngine
    private lateinit var installerBridge: AppInstallerBridge

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        audioEngine = NativeAudioEngine(this)
        installerBridge = AppInstallerBridge(this)

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = Color(0xFF000000),
                    surface = Color(0xFF101214),
                    primary = Color(0xFF00D2FF),
                    onPrimary = Color(0xFF0F141C),
                    onBackground = Color(0xFFF2F4F7),
                    onSurface = Color(0xFFF2F4F7),
                )
            ) {
                Phase0DiagnosticScreen(
                    audioEngine = audioEngine,
                    installerBridge = installerBridge,
                )
            }
        }
    }
}

private data class DiagnosticSnapshot(
    val engineStatus: NativeAudioEngine.EngineStatus,
    val oboeProbe: InternalDirectStream.Probe?,
    val oboeLoaded: Boolean,
    val versionInfo: AppInstallerBridge.AppVersionInfo,
    val canInstallPackages: Boolean,
)

@Composable
private fun Phase0DiagnosticScreen(
    audioEngine: NativeAudioEngine,
    installerBridge: AppInstallerBridge,
) {
    fun captureSnapshot(): DiagnosticSnapshot = DiagnosticSnapshot(
        engineStatus = audioEngine.getEngineStatus(),
        oboeProbe = InternalDirectStream.probe(),
        oboeLoaded = InternalDirectStream.nativeLoaded,
        versionInfo = installerBridge.getAppVersionInfo(),
        canInstallPackages = installerBridge.canRequestPackageInstalls(),
    )

    var snapshot by remember { mutableStateOf(captureSnapshot()) }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        color = Color.Black,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "AcoustiQ",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFF2F4F7),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Phase 0 Native Diagnostic Shell • Kotlin + Compose",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Normal,
                    color = Color(0xFF98A2B3),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            DiagnosticSection(title = "BUILD") {
                DiagnosticRow("Version", "${snapshot.versionInfo.versionName} (${snapshot.versionInfo.versionCode})")
                DiagnosticRow("Channel", "${BuildConfig.ACOUSTIQ_CHANNEL} • build ${BuildConfig.ACOUSTIQ_BUILD_NUMBER}")
                DiagnosticRow("Device", "${Build.MANUFACTURER} ${Build.MODEL} (API ${Build.VERSION.SDK_INT})")
            }

            DiagnosticSection(title = "OBOE 1.11.2 DIRECT STREAM PROBE") {
                val probe = snapshot.oboeProbe
                DiagnosticRow("Native Library", if (snapshot.oboeLoaded) "Loaded (libacoustiq_audio.so)" else "Unavailable")
                DiagnosticRow("Exclusive MMAP", if (probe?.usable == true) "Supported" else "Shared Fallback")
                DiagnosticRow("Probe Status", probe?.let { "code=${it.status} • mmap=${it.mmap}" } ?: "Null")
                DiagnosticRow("Hardware Rate", probe?.let { "${it.sampleRateHz} Hz • ${it.channelCount} ch" } ?: "—")
                DiagnosticRow("Burst / Capacity", probe?.let { "${it.framesPerBurst} / ${it.bufferCapacityFrames} frames" } ?: "—")
            }

            DiagnosticSection(title = "AUDIO & UPDATER BRIDGES") {
                DiagnosticRow("Default Route", snapshot.engineStatus.defaultDriver)
                DiagnosticRow("USB DAC", if (snapshot.engineStatus.hasUsbDac) snapshot.engineStatus.usbDacName else "Not attached")
                DiagnosticRow("PackageInstaller", if (snapshot.canInstallPackages) "Install permission granted" else "Permission not granted")
            }

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = { snapshot = captureSnapshot() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF00D2FF),
                    contentColor = Color(0xFF0F141C),
                ),
            ) {
                Text(
                    text = "Re-probe Hardware",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun DiagnosticSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF101214), RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            text = title,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
            color = Color(0xFF98A2B3),
        )
        Spacer(modifier = Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun DiagnosticRow(
    label: String,
    value: String,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                fontSize = 13.sp,
                color = Color(0xFF98A2B3),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                color = Color(0xFFF2F4F7),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        HorizontalDivider(color = Color(0x14FFFFFF), thickness = 0.5.dp)
    }
}
