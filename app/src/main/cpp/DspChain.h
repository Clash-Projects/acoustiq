#pragma once

#include <array>
#include <atomic>
#include <cstddef>
#include <cstdint>
#include <mutex>

namespace acoustiq::audio {

// Stereo floating-point DSP chain:
//   Preamp -> 10-band Parametric EQ -> Headphone Crossfeed -> True-Peak Limiter -> TPDF Dither.
//
// Threading model:
// - Control methods (setEq, setCrossfeed, setLimiter, setDither, setBitPerfectBypass) may be
//   called from any thread. They update a mutex-guarded staging config and bump configRevision_.
// - processFloat() / processPcm() run lock-free on the audio thread using try_lock only when
//   configRevision_ advances, so steady-state audio processing never blocks or allocates.
// - No Android headers are included here so DspChain.cpp can be unit-tested natively on host.
class DspChain final {
public:
    static constexpr std::size_t kMaxEqBands = 10;
    static constexpr std::size_t kMaxChannels = 2;
    static constexpr std::size_t kCrossfeedDelayCap = 512;

    // PCM encodings shared with InternalDirectStream / NativeDspEngine.
    static constexpr std::int32_t kPcm16 = 0;
    static constexpr std::int32_t kPcm24Packed = 1;
    static constexpr std::int32_t kPcm32 = 2;
    static constexpr std::int32_t kPcmFloat = 3;

    enum class FilterType : std::int32_t {
        Peaking = 0,
        LowShelf = 1,
        HighShelf = 2,
        LowPass = 3,
        HighPass = 4,
    };

    enum class CrossfeedMode : std::int32_t {
        Off = 0,
        Bs2b = 1,
        ChuMoy = 2,
        JanMeier = 3,
        SpeakerAngle = 4,
    };

    enum class DitherMode : std::int32_t {
        Auto = 0,        // TPDF dither only when quantizing down to 16-bit integer
        Off = 1,         // Round without dither
        Tpdf = 2,        // Always apply TPDF dither on 16/24-bit integer output
        NoiseShaped = 3, // TPDF + 1st-order error-feedback noise shaping on 16/24-bit output
    };

    struct EqBandConfig {
        FilterType type = FilterType::Peaking;
        float freqHz = 1000.0f;
        float gainDb = 0.0f;
        float q = 1.414f;
        bool enabled = true;
    };

    struct BiquadCoeffs {
        double b0 = 1.0;
        double b1 = 0.0;
        double b2 = 0.0;
        double a1 = 0.0;
        double a2 = 0.0;
    };

    DspChain() noexcept = default;
    ~DspChain() = default;

    DspChain(const DspChain&) = delete;
    DspChain& operator=(const DspChain&) = delete;

    void configure(double sampleRateHz, std::int32_t channels) noexcept;
    void reset() noexcept;

    void setBitPerfectBypass(bool bypass) noexcept;
    void setExtraGainDb(float gainDb) noexcept;
    void setEq(
        bool enabled,
        float manualPreampDb,
        bool autoPreamp,
        const EqBandConfig* bands,
        std::size_t bandCount) noexcept;
    void setCrossfeed(CrossfeedMode mode) noexcept;
    void setLimiter(bool enabled, float ceilingDbfs = -0.3f) noexcept;
    void setDither(DitherMode mode) noexcept;

    [[nodiscard]] bool isEngaged() const noexcept;
    [[nodiscard]] bool isBitPerfectBypass() const noexcept {
        return bitPerfectBypass_.load(std::memory_order_acquire);
    }
    [[nodiscard]] float effectivePreampDb() const noexcept;

    // Interleaved float32 processing in-place. Returns true if samples were modified.
    bool processFloat(float* interleaved, std::int32_t frameCount, std::int32_t channelCount) noexcept;

    // Interleaved PCM processing in-place using InternalDirectStream encoding IDs.
    // Returns true if samples were modified (false when truly bypassed).
    bool processPcm(std::uint8_t* data, std::size_t byteCount, std::int32_t encoding) noexcept;

    // Computes total EQ magnitude response (in dB, including effective preamp) at each frequency.
    void computeResponseDb(
        double sampleRateHz,
        const float* freqsHz,
        float* outDb,
        std::size_t count) const noexcept;

    // Pure math helpers shared with tests.
    static BiquadCoeffs computeBiquad(
        FilterType type,
        double sampleRateHz,
        double freqHz,
        double gainDb,
        double q) noexcept;
    static double biquadMagnitudeDb(
        const BiquadCoeffs& c,
        double sampleRateHz,
        double freqHz) noexcept;
    static float computeAutoPreampDb(
        const EqBandConfig* bands,
        std::size_t bandCount,
        double sampleRateHz = 48000.0) noexcept;

private:
    struct StagedConfig {
        bool eqEnabled = false;
        float manualPreampDb = 0.0f;
        bool autoPreamp = true;
        std::array<EqBandConfig, kMaxEqBands> bands{};
        std::size_t bandCount = 0;
        CrossfeedMode crossfeed = CrossfeedMode::Off;
        bool limiterEnabled = false;
        float limiterCeilingDbfs = -0.3f;
        DitherMode dither = DitherMode::Auto;
        float extraGainDb = 0.0f;
    };

    struct BiquadState {
        BiquadCoeffs coeffs{};
        std::array<double, kMaxChannels> z1{};
        std::array<double, kMaxChannels> z2{};
        bool active = false;
    };

    struct CrossfeedState {
        CrossfeedMode mode = CrossfeedMode::Off;
        // One-pole low-pass for cross-fed signal (simulates head shadowing).
        double lpAlpha = 0.0;
        double lpStateL = 0.0;
        double lpStateR = 0.0;
        // Direct-path attenuation & cross-feed gain.
        double directGain = 1.0;
        double crossGain = 0.0;
        // Short interaural delay ring buffer (circular).
        std::array<double, kCrossfeedDelayCap> delayL{};
        std::array<double, kCrossfeedDelayCap> delayR{};
        std::size_t delayWriteIdx = 0;
        std::size_t delaySamples = 0;
        bool active = false;
    };

    struct LimiterState {
        bool enabled = false;
        double ceilingLinear = 0.9660508789898133; // -0.3 dBFS
        double gain = 1.0;
        double releaseCoeff = 0.999;
        // Previous 3 samples per channel for 4-point cubic inter-sample peak estimation.
        std::array<std::array<double, 3>, kMaxChannels> hist{};
    };

    struct DitherState {
        std::uint32_t rng = 0x6D2B79F5u;
        std::array<double, kMaxChannels> err1{};
    };

    void refreshActiveConfigLocked(const StagedConfig& cfg) noexcept;
    void syncConfigIfNeeded() noexcept;
    void updateCrossfeedParams(CrossfeedMode mode) noexcept;
    void updateLimiterParams(bool enabled, float ceilingDbfs) noexcept;
    void updateEngagedFlag() noexcept;
    void clearFilterState() noexcept;
    double nextTpdf() noexcept;
    double estimateInterSamplePeak(std::size_t ch, double x0) noexcept;

    mutable std::mutex configLock_;
    StagedConfig staged_{};
    std::atomic<std::uint64_t> configRevision_{1};
    std::uint64_t appliedRevision_{0};
    std::atomic<bool> bitPerfectBypass_{false};
    std::atomic<bool> engaged_{false};
    std::atomic<float> effectivePreampDb_{0.0f};

    // Audio-thread active state (no locks needed during processing).
    double sampleRateHz_ = 48000.0;
    std::int32_t channels_ = 2;
    bool activeEqEnabled_ = false;
    double targetPreampLinear_ = 1.0;
    double currentPreampLinear_ = 1.0;
    DitherMode activeDither_ = DitherMode::Auto;

    std::array<BiquadState, kMaxEqBands> eqStages_{};
    CrossfeedState crossfeed_{};
    LimiterState limiter_{};
    DitherState dither_{};
};

}  // namespace acoustiq::audio
