package com.clashprojects.acoustiq.playback

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.clashprojects.acoustiq.LastWaveUsbOutput
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ActiveAudioOutput(
    val route: OutputRoute,
    val label: String,
    val usbDevice: UsbDevice? = null,
    val usbPermissionGranted: Boolean = false,
    val sampleRatesHz: List<Int> = emptyList(),
)

data class OutputDeviceOption(
    val id: Int,
    val route: OutputRoute,
    val label: String,
    val isActive: Boolean,
    val isUsbDirectCapable: Boolean,
    val usbPermissionGranted: Boolean = false,
    val sampleRatesHz: List<Int> = emptyList(),
    val estimatedLatencyMs: Int = 0,
)

/**
 * Monitors live Android audio routes (`AudioDeviceCallback`) and USB Audio peripherals
 * (`UsbManager`) with clean product names for Bluetooth/USB endpoints and neutral names
 * for wired headphones and internal speakers.
 */
class UsbDacMonitor(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val usbManager = appContext.getSystemService(Context.USB_SERVICE) as? UsbManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _activeOutput = MutableStateFlow(probeCurrentOutput())
    val activeOutput: StateFlow<ActiveAudioOutput> = _activeOutput.asStateFlow()

    private val _availableOutputs = MutableStateFlow(probeAvailableOutputs(_activeOutput.value))
    val availableOutputs: StateFlow<List<OutputDeviceOption>> = _availableOutputs.asStateFlow()

    @Volatile
    private var started = false

    private val audioCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshWithSettle()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshWithSettle()
        }
    }

    private val routeReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                UsbManager.ACTION_USB_DEVICE_ATTACHED,
                UsbManager.ACTION_USB_DEVICE_DETACHED,
                AudioManager.ACTION_AUDIO_BECOMING_NOISY,
                AudioManager.ACTION_HEADSET_PLUG,
                AudioManager.ACTION_HDMI_AUDIO_PLUG,
                BluetoothDevice.ACTION_ACL_CONNECTED,
                BluetoothDevice.ACTION_ACL_DISCONNECTED,
                -> refreshWithSettle()
            }
        }
    }

    fun start() {
        if (started) return
        started = true
        audioManager?.registerAudioDeviceCallback(audioCallback, mainHandler)
        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            addAction(AudioManager.ACTION_HEADSET_PLUG)
            addAction(AudioManager.ACTION_HDMI_AUDIO_PLUG)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(routeReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                appContext.registerReceiver(routeReceiver, filter)
            }
        }
        refresh()
    }

    fun stop() {
        if (!started) return
        started = false
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { audioManager?.unregisterAudioDeviceCallback(audioCallback) }
        runCatching { appContext.unregisterReceiver(routeReceiver) }
    }

    fun refreshWithSettle(): ActiveAudioOutput {
        val current = refresh()
        mainHandler.removeCallbacksAndMessages(null)
        // Re-probe after Bluetooth A2DP/USB negotiation settles so active device names stay accurate
        SETTLE_DELAYS_MS.forEach { delayMs ->
            mainHandler.postDelayed({ if (started) refresh() }, delayMs)
        }
        return current
    }

    fun refresh(): ActiveAudioOutput {
        val current = probeCurrentOutput()
        _activeOutput.value = current
        _availableOutputs.value = probeAvailableOutputs(current)
        return current
    }

    companion object {
        private val SETTLE_DELAYS_MS = longArrayOf(350L, 1_200L, 2_500L)

        fun hasBluetoothNamePermission(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.BLUETOOTH_CONNECT,
                ) == PackageManager.PERMISSION_GRANTED
    }

    private fun probeAvailableOutputs(active: ActiveAudioOutput): List<OutputDeviceOption> {
        val devices = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS).orEmpty()
        val usbDev = findUsbAudioDevice()
        val usbPerm = usbDev != null && usbManager?.hasPermission(usbDev) == true
        val options = mutableListOf<OutputDeviceOption>()
        val seenKeys = HashSet<String>()

        if (usbDev != null) {
            val label = usbDev.productName?.takeIf { it.isNotBlank() } ?: "USB DAC"
            val key = "USB::$label"
            seenKeys += key
            options += OutputDeviceOption(
                id = usbDev.deviceId,
                route = OutputRoute.USB_DIRECT,
                label = label,
                isActive = active.route == OutputRoute.USB_DIRECT,
                isUsbDirectCapable = true,
                usbPermissionGranted = usbPerm,
                sampleRatesHz = active.sampleRatesHz,
                estimatedLatencyMs = 20,
            )
        }

        for (dev in devices) {
            val (route, label, latencyMs) = when (dev.type) {
                AudioDeviceInfo.TYPE_USB_DEVICE,
                AudioDeviceInfo.TYPE_USB_HEADSET,
                AudioDeviceInfo.TYPE_USB_ACCESSORY,
                -> Triple(
                    OutputRoute.USB_DIRECT,
                    dev.productName?.toString()?.takeIf { it.isNotBlank() } ?: "USB DAC",
                    20,
                )
                AudioDeviceInfo.TYPE_BLE_HEADSET,
                AudioDeviceInfo.TYPE_BLE_SPEAKER,
                AudioDeviceInfo.TYPE_BLE_BROADCAST,
                -> Triple(
                    OutputRoute.BLUETOOTH_LE,
                    dev.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Bluetooth LE Audio",
                    90,
                )
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> Triple(
                    OutputRoute.BLUETOOTH_A2DP,
                    dev.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Bluetooth Audio",
                    180,
                )
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_LINE_ANALOG,
                -> Triple(OutputRoute.WIRED_HEADSET, "Wired Headphones", 25)
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> Triple(OutputRoute.SPEAKER, "Device Speaker", 30)
                else -> continue
            }
            val key = "${route.name}::$label"
            if (!seenKeys.add(key)) continue
            options += OutputDeviceOption(
                id = dev.id,
                route = route,
                label = label,
                isActive = active.route == route && active.label == label,
                isUsbDirectCapable = route == OutputRoute.USB_DIRECT,
                usbPermissionGranted = if (route == OutputRoute.USB_DIRECT) usbPerm else false,
                sampleRatesHz = dev.sampleRates.toList(),
                estimatedLatencyMs = latencyMs,
            )
        }
        return options
    }

    private fun probeCurrentOutput(): ActiveAudioOutput {
        val devices = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS).orEmpty()
        val usbDev = findUsbAudioDevice()
        val usbPerm = usbDev != null && usbManager?.hasPermission(usbDev) == true

        // Priority mirrors Android's active media routing precedence: USB > BLE > A2DP > Wired > Speaker
        val usbOut = devices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && it.type == AudioDeviceInfo.TYPE_USB_ACCESSORY)
        }
        if (usbDev != null || usbOut != null) {
            val name = usbDev?.productName?.takeIf { it.isNotBlank() }
                ?: usbOut?.productName?.toString()?.takeIf { it.isNotBlank() }
                ?: "USB DAC"
            return ActiveAudioOutput(
                route = OutputRoute.USB_DIRECT,
                label = name,
                usbDevice = usbDev,
                usbPermissionGranted = usbPerm,
                sampleRatesHz = usbOut?.sampleRates?.toList().orEmpty(),
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val bleOut = devices.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER ||
                    it.type == AudioDeviceInfo.TYPE_BLE_BROADCAST
            }
            if (bleOut != null) {
                val name = bleOut.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Bluetooth LE Audio"
                return ActiveAudioOutput(
                    route = OutputRoute.BLUETOOTH_LE,
                    label = name,
                    sampleRatesHz = bleOut.sampleRates.toList(),
                )
            }
        }

        val btOut = devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
        if (btOut != null) {
            val name = btOut.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Bluetooth Audio"
            return ActiveAudioOutput(
                route = OutputRoute.BLUETOOTH_A2DP,
                label = name,
                sampleRatesHz = btOut.sampleRates.toList(),
            )
        }

        val wiredOut = devices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_LINE_ANALOG
        }
        if (wiredOut != null) {
            return ActiveAudioOutput(
                route = OutputRoute.WIRED_HEADSET,
                label = "Wired Headphones",
                sampleRatesHz = wiredOut.sampleRates.toList(),
            )
        }

        val speaker = devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
        return ActiveAudioOutput(
            route = OutputRoute.SPEAKER,
            label = "Device Speaker",
            sampleRatesHz = speaker?.sampleRates?.toList().orEmpty(),
        )
    }

    private fun findUsbAudioDevice(): UsbDevice? {
        val list = usbManager?.deviceList?.values ?: return null
        list.firstOrNull(LastWaveUsbOutput::isUsbAudio)?.let { return it }
        for (device in list) {
            for (i in 0 until device.interfaceCount) {
                if (device.getInterface(i).interfaceClass == UsbConstants.USB_CLASS_AUDIO) {
                    return device
                }
            }
        }
        return null
    }
}
