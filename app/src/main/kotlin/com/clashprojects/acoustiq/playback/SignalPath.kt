package com.clashprojects.acoustiq.playback

import android.media.AudioManager

const val EM_DASH = "—"

enum class OutputRoute(val displayName: String) {
    USB_DIRECT("USB Direct (UAC)"),
    OBOE_MMAP("AAudio Exclusive (MMAP)"),
    AUDIOTRACK_MIXER("AudioTrack Mixer"),
    BLUETOOTH_A2DP("Bluetooth (A2DP)"),
    BLUETOOTH_LE("Bluetooth LE Audio"),
    WIRED_HEADSET("Wired Headphones"),
    SPEAKER("Device Speaker"),
    UNKNOWN("Unknown Output"),
}

enum class SignalPathVerdict(val label: String) {
    BIT_PERFECT("Bit-Perfect"),
    DIRECT_TO_HAL("Direct to HAL"),
    MIXED_OR_LOSSY("Mixed / Processed"),
}

enum class StageState {
    PASSED,
    ACTIVE,
    BYPASSED,
    LOSSY,
    UNKNOWN,
}

enum class SignalStageKind {
    SOURCE,
    DECODER,
    AUDIO_XRAY,
    RESAMPLER,
    DSP,
    GAIN_VOLUME,
    TRANSPORT,
    OUTPUT,
}

data class SignalStage(
    val kind: SignalStageKind,
    val title: String,
    val value: String,
    val detail: String,
    val state: StageState,
)

/**
 * Pure snapshot input for [SignalPathEvaluator]. Uses primitives so it is 100% JVM unit-testable.
 */
data class SignalPathInput(
    val sourceFormatLabel: String? = null,
    val sourceOriginLabel: String? = null,
    val sourceRateHz: Int = 0,
    val sourceBitDepth: Int = 0,
    val channelCount: Int = 2,
    val isLosslessSource: Boolean = false,
    val isAuditUpscaledSuspect: Boolean = false,
    val decoderName: String? = null,
    val decodedEncodingLabel: String? = null,
    val outputRateHz: Int = 0,
    val outputBitDepth: Int = 0,
    val route: OutputRoute = OutputRoute.SPEAKER,
    val driverLabel: String? = null,
    val endpointLabel: String? = null,
    val isUsbDirectActive: Boolean = false,
    val isUsbClockMatched: Boolean = false,
    val isUsbHardwareVolume: Boolean = false,
    val isOboeMmapActive: Boolean = false,
    val isResampled: Boolean = false,
    val dspActive: Boolean = false,
    val dspSummary: String? = null,
    val appGain: Float = 1.0f,
    val systemVolume: Int = -1,
    val systemVolumeMax: Int = -1,
    val systemVolumeFixed: Boolean = false,
    val xRayMetrics: AudioXRayMetrics? = null,
)

data class SignalPathReport(
    val verdict: SignalPathVerdict,
    val isBitPerfect: Boolean,
    val directToHal: Boolean,
    val route: OutputRoute,
    val driverLabel: String,
    val endpointLabel: String,
    val sourceFormatLabel: String,
    val sourceOriginLabel: String? = null,
    val outputRateHz: Int,
    val outputBitDepth: Int,
    val hardwareVolumeActive: Boolean,
    val isResampled: Boolean,
    val isUpscaledSuspect: Boolean,
    val stages: List<SignalStage>,
) {
    companion object {
        fun idle(): SignalPathReport = SignalPathEvaluator.evaluate(SignalPathInput())
    }
}

/**
 * Evaluates an honest end-to-end audio signal chain.
 *
 * Rules:
 * 1. Unknown telemetry always renders [EM_DASH] rather than invented numbers.
 * 2. [SignalPathVerdict.BIT_PERFECT] requires USB Direct exclusive output with clock lock,
 *    no resampling, no active DSP/EQ, unity app gain, and non-upscaled lossless source.
 * 3. Internal Oboe MMAP bypasses Android's mixer -> [SignalPathVerdict.DIRECT_TO_HAL], NOT Bit-Perfect,
 *    because post-HAL vendor DSP cannot be audited from userspace.
 * 4. Bluetooth A2DP/LE and AudioTrack mixer paths are always [SignalPathVerdict.MIXED_OR_LOSSY].
 */
object SignalPathEvaluator {

    fun evaluate(input: SignalPathInput): SignalPathReport {
        val srcKnown = input.sourceRateHz > 0 && !input.sourceFormatLabel.isNullOrBlank()
        val rateKnown = input.outputRateHz > 0
        val resampled = input.isResampled ||
            (input.sourceRateHz > 0 && input.outputRateHz > 0 && input.sourceRateHz != input.outputRateHz)

        val isBluetooth = input.route == OutputRoute.BLUETOOTH_A2DP || input.route == OutputRoute.BLUETOOTH_LE
        val unityAppGain = input.appGain >= 0.99f
        val xRayPadded24 = input.xRayMetrics?.isPadded16Bit == true
        val suspectUpscale = input.isAuditUpscaledSuspect || xRayPadded24

        // Software volume scaling alters PCM samples, so Bit-Perfect requires verified hardware volume.
        val bitPerfect = input.isUsbDirectActive &&
            input.isUsbClockMatched &&
            input.isUsbHardwareVolume &&
            !resampled &&
            !input.dspActive &&
            unityAppGain &&
            !isBluetooth &&
            input.isLosslessSource &&
            !suspectUpscale

        val directToHal = !bitPerfect &&
            input.isOboeMmapActive &&
            !isBluetooth &&
            !resampled &&
            !input.dspActive &&
            unityAppGain

        val verdict = when {
            bitPerfect -> SignalPathVerdict.BIT_PERFECT
            directToHal -> SignalPathVerdict.DIRECT_TO_HAL
            else -> SignalPathVerdict.MIXED_OR_LOSSY
        }

        val stages = buildList {
            // 1. Source
            add(
                SignalStage(
                    kind = SignalStageKind.SOURCE,
                    title = "Source",
                    value = if (srcKnown) {
                        val depthPart = if (input.sourceBitDepth > 0) "${input.sourceBitDepth}-bit · " else ""
                        "${input.sourceFormatLabel} · $depthPart${formatRateKhz(input.sourceRateHz)}"
                    } else {
                        EM_DASH
                    },
                    detail = buildString {
                        if (!input.sourceOriginLabel.isNullOrBlank()) {
                            append(input.sourceOriginLabel)
                            if (srcKnown) append(" · ")
                        }
                        append(
                            when {
                                !srcKnown -> "No active audio stream"
                                input.isAuditUpscaledSuspect -> "Upscaled from lossy source"
                                input.isLosslessSource -> "${input.channelCount} ch lossless"
                                else -> "${input.channelCount} ch lossy"
                            },
                        )
                    },
                    state = when {
                        !srcKnown -> StageState.UNKNOWN
                        input.isAuditUpscaledSuspect -> StageState.LOSSY
                        input.isLosslessSource -> StageState.PASSED
                        else -> StageState.LOSSY
                    },
                )
            )

            // 2. Decoder
            add(
                SignalStage(
                    kind = SignalStageKind.DECODER,
                    title = "Decoder",
                    value = input.decoderName?.takeIf { it.isNotBlank() } ?: EM_DASH,
                    detail = input.decodedEncodingLabel?.takeIf { it.isNotBlank() }
                        ?: "Encoding unknown",
                    state = if (input.decoderName.isNullOrBlank()) StageState.UNKNOWN else StageState.PASSED,
                )
            )

            // 3. Live PCM Bit Depth Check
            val xray = input.xRayMetrics
            add(
                SignalStage(
                    kind = SignalStageKind.AUDIO_XRAY,
                    title = "Bit Check",
                    value = when {
                        xray == null -> EM_DASH
                        xray.hasMeasuredSamples && xray.isPadded16Bit -> "Padded 16-bit"
                        xray.hasMeasuredSamples -> "True ${xray.effectiveBitDepth}-bit PCM"
                        xray.hasDynamicsSample -> "16-bit PCM"
                        else -> EM_DASH
                    },
                    detail = when {
                        xray == null || (!xray.hasMeasuredSamples && !xray.hasDynamicsSample) ->
                            "Checking audio depth"
                        xray.hasMeasuredSamples && xray.isPadded16Bit ->
                            "16-bit audio padded into 24-bit"
                        xray.hasMeasuredSamples ->
                            "Real ${xray.effectiveBitDepth}-bit detail (${formatOneDecimal(xray.crestFactorDb)} dB range)"
                        else ->
                            "Standard 16-bit audio (${formatOneDecimal(xray.crestFactorDb)} dB range)"
                    },
                    state = when {
                        xray == null || (!xray.hasMeasuredSamples && !xray.hasDynamicsSample) -> StageState.UNKNOWN
                        xray.isPadded16Bit -> StageState.LOSSY
                        xray.hasMeasuredSamples -> StageState.PASSED
                        else -> StageState.ACTIVE
                    },
                )
            )

            // 4. Resampler
            add(
                SignalStage(
                    kind = SignalStageKind.RESAMPLER,
                    title = "Resampler",
                    value = when {
                        !srcKnown || !rateKnown -> EM_DASH
                        !resampled -> "Bypassed (${formatRateKhz(input.outputRateHz)})"
                        else -> "${formatRateKhz(input.sourceRateHz)} → ${formatRateKhz(input.outputRateHz)}"
                    },
                    detail = when {
                        !srcKnown || !rateKnown -> "Rate match unknown"
                        !resampled -> "Sample rate matches output"
                        else -> "Sample rate conversion active"
                    },
                    state = when {
                        !srcKnown || !rateKnown -> StageState.UNKNOWN
                        !resampled -> StageState.BYPASSED
                        else -> StageState.LOSSY
                    },
                )
            )

            // 5. DSP Chain
            add(
                SignalStage(
                    kind = SignalStageKind.DSP,
                    title = "DSP",
                    value = if (input.dspActive) (input.dspSummary ?: "Active") else "Bypassed",
                    detail = if (input.dspActive) {
                        "EQ or effects active"
                    } else {
                        "No EQ, ReplayGain, or crossfeed applied"
                    },
                    state = if (input.dspActive) StageState.ACTIVE else StageState.BYPASSED,
                )
            )

            // 6. Gain & System Volume
            val sysVolKnown = input.systemVolume >= 0 && input.systemVolumeMax > 0
            val sysVolAtMax = sysVolKnown && input.systemVolume >= input.systemVolumeMax
            val volValue = when {
                input.isUsbDirectActive && input.isUsbHardwareVolume -> "USB HW Volume"
                !unityAppGain -> "App Duck ${(input.appGain * 100).toInt()}%"
                input.isUsbDirectActive -> "USB SW Gain"
                input.systemVolumeFixed -> "Fixed Hardware"
                !sysVolKnown -> EM_DASH
                sysVolAtMax -> "0.0 dB (Max)"
                else -> "${input.systemVolume}/${input.systemVolumeMax} (Digital)"
            }
            val volState = when {
                !unityAppGain -> StageState.LOSSY
                input.isUsbDirectActive && input.isUsbHardwareVolume -> StageState.PASSED
                input.isUsbDirectActive -> StageState.ACTIVE
                input.systemVolumeFixed || sysVolAtMax -> StageState.PASSED
                !sysVolKnown -> StageState.UNKNOWN
                else -> StageState.LOSSY
            }
            add(
                SignalStage(
                    kind = SignalStageKind.GAIN_VOLUME,
                    title = "Gain & Volume",
                    value = volValue,
                    detail = when {
                        !unityAppGain -> "System or fade attenuation active"
                        input.isUsbDirectActive && input.isUsbHardwareVolume -> "USB DAC hardware volume active"
                        input.isUsbDirectActive -> "Software volume scaling active"
                        !sysVolKnown -> "System volume level unknown"
                        sysVolAtMax || input.systemVolumeFixed -> "Full digital output level"
                        else -> "System digital volume active"
                    },
                    state = volState,
                )
            )

            // 7. Transport
            val transportState = when {
                input.isUsbDirectActive && input.isUsbClockMatched -> StageState.PASSED
                input.isUsbDirectActive -> StageState.ACTIVE
                input.isOboeMmapActive -> StageState.PASSED
                input.route == OutputRoute.UNKNOWN -> StageState.UNKNOWN
                else -> StageState.LOSSY
            }
            add(
                SignalStage(
                    kind = SignalStageKind.TRANSPORT,
                    title = "Transport",
                    value = input.driverLabel?.takeIf { it.isNotBlank() } ?: EM_DASH,
                    detail = when {
                        input.isUsbDirectActive && input.isUsbClockMatched ->
                            "usbdevfs exclusive · GET_CUR clock locked"
                        input.isUsbDirectActive ->
                            "usbdevfs exclusive · clock unverified"
                        input.isOboeMmapActive ->
                            "Oboe MMAP direct to HAL · vendor post-HAL unverified"
                        else -> "Routes through Android AudioFlinger mixer"
                    },
                    state = transportState,
                )
            )

            // 8. Physical Output
            add(
                SignalStage(
                    kind = SignalStageKind.OUTPUT,
                    title = "Output",
                    value = input.endpointLabel?.takeIf { it.isNotBlank() } ?: EM_DASH,
                    detail = when (input.route) {
                        OutputRoute.BLUETOOTH_A2DP -> "Lossy wireless re-encoding over A2DP"
                        OutputRoute.BLUETOOTH_LE -> "Lossy wireless re-encoding over LE Audio"
                        OutputRoute.USB_DIRECT -> "External USB DAC hardware"
                        OutputRoute.WIRED_HEADSET -> "3.5mm / analog wired output"
                        OutputRoute.SPEAKER -> "Internal device speaker"
                        OutputRoute.OBOE_MMAP -> "Direct HAL endpoint"
                        OutputRoute.AUDIOTRACK_MIXER -> "Platform mixer endpoint"
                        OutputRoute.UNKNOWN -> "Output device unknown"
                    },
                    state = when {
                        isBluetooth -> StageState.LOSSY
                        input.route == OutputRoute.UNKNOWN -> StageState.UNKNOWN
                        else -> StageState.PASSED
                    },
                )
            )
        }

        return SignalPathReport(
            verdict = verdict,
            isBitPerfect = bitPerfect,
            directToHal = directToHal,
            route = input.route,
            driverLabel = input.driverLabel?.ifBlank { EM_DASH } ?: EM_DASH,
            endpointLabel = input.endpointLabel?.ifBlank { EM_DASH } ?: EM_DASH,
            sourceFormatLabel = input.sourceFormatLabel?.ifBlank { EM_DASH } ?: EM_DASH,
            sourceOriginLabel = input.sourceOriginLabel?.takeIf { it.isNotBlank() },
            outputRateHz = input.outputRateHz,
            outputBitDepth = input.outputBitDepth,
            hardwareVolumeActive = input.isUsbHardwareVolume,
            isResampled = resampled,
            isUpscaledSuspect = suspectUpscale,
            stages = stages,
        )
    }

    private fun formatRateKhz(rateHz: Int): String {
        val khz = rateHz / 1000.0
        val tenths = (khz * 10.0).toInt()
        return if (tenths % 10 == 0) "${tenths / 10} kHz" else "${tenths / 10}.${tenths % 10} kHz"
    }

    private fun formatOneDecimal(value: Float): String {
        val tenths = (value * 10f).toInt()
        return "${tenths / 10}.${kotlin.math.abs(tenths % 10)}"
    }
}

fun AudioManager.readSystemMusicVolume(): Triple<Int, Int, Boolean> = runCatching {
    Triple(
        getStreamVolume(AudioManager.STREAM_MUSIC),
        getStreamMaxVolume(AudioManager.STREAM_MUSIC),
        isVolumeFixed,
    )
}.getOrDefault(Triple(-1, -1, false))
