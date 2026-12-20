#pragma once

#include <array>
#include <cstddef>
#include <cstdint>
#include <vector>

namespace acoustiq::audio {

// Lightweight stereo 1-bit DSD-to-PCM decimator using precomputed 256-entry
// FIR byte lookup tables (8 DSD bits per table lookup).
//
// Design choices:
// - Supports DSD64 (2.8224 MHz), DSD128 (5.6448 MHz), DSD256 (11.2896 MHz),
//   and DSD512 (22.5792 MHz) targeting clean 44.1 kHz integer multiples
//   (44.1 kHz, 88.2 kHz, or 176.4 kHz).
// - Applies -6 dB SACD reconstruction headroom by default so ultrasonic-heavy
//   DSD masters do not clip on PCM conversion.
// - Handles both LSB-first (.dsf) and MSB-first (.dff) bit ordering cleanly.
// - Pure standard C++ (no Android headers) so it can be host-tested with g++.
class DsdDecimator final {
public:
    static constexpr std::size_t kMaxChannels = 2;
    static constexpr std::size_t kTapsPerByte = 16; // 128-tap windowed-sinc FIR (16 bytes)

    DsdDecimator() noexcept = default;
    ~DsdDecimator() = default;

    DsdDecimator(const DsdDecimator&) = delete;
    DsdDecimator& operator=(const DsdDecimator&) = delete;

    // Configures input DSD bit rate (e.g. 2822400 for DSD64), target PCM rate
    // (e.g. 88200 or 176400), channel count (1 or 2), and bit order.
    // Returns true if the ratio is a valid multiple of 8 bits per PCM frame.
    bool configure(
        std::int32_t dsdRateHz,
        std::int32_t targetPcmRateHz,
        std::int32_t channels,
        bool lsbFirst,
        float gainDb = -6.0f) noexcept;

    void reset() noexcept;

    [[nodiscard]] bool isConfigured() const noexcept { return configured_; }
    [[nodiscard]] std::int32_t targetPcmRateHz() const noexcept { return targetPcmRateHz_; }
    [[nodiscard]] std::int32_t channels() const noexcept { return channels_; }
    [[nodiscard]] std::int32_t bytesPerChannelPerPcmFrame() const noexcept {
        return bytesPerPcmFrame_;
    }

    // Decimates planar per-channel DSD bytes into interleaved float32 PCM.
    // `leftBytes` / `rightBytes` hold `inputBytesPerChannel` bytes each
    // (pass `nullptr` for `rightBytes` when mono).
    // Returns the number of stereo/mono PCM frames written into `outFloat`
    // (bounded by `maxOutFrames`).
    std::int32_t processPlanar(
        const std::uint8_t* leftBytes,
        const std::uint8_t* rightBytes,
        std::size_t inputBytesPerChannel,
        float* outFloat,
        std::int32_t maxOutFrames) noexcept;

    // Recommended PCM target rate for a given DSD bit rate and route preference.
    static std::int32_t chooseTargetPcmRate(
        std::int32_t dsdRateHz,
        bool dacSupports176k) noexcept;

private:
    void buildFilterTables(std::int32_t decimationFactor, bool lsbFirst) noexcept;

    bool configured_ = false;
    std::int32_t dsdRateHz_ = 0;
    std::int32_t targetPcmRateHz_ = 88200;
    std::int32_t channels_ = 2;
    std::int32_t decimation_ = 32;
    std::int32_t bytesPerPcmFrame_ = 4;
    bool lsbFirst_ = true;
    double gainLinear_ = 0.5011872336272722; // -6.0 dB

    // Windowed-sinc FIR byte lookup tables:
    // tables_[byteOffset][byteValue] -> weighted sum of those 8 bits.
    std::vector<std::array<double, 256>> tables_{};
    std::size_t numFilterBytes_ = 0;

    // Circular byte history per channel + fractional phase counter.
    std::vector<std::uint8_t> history_[kMaxChannels]{};
    std::size_t historyPos_ = 0;
    std::int32_t pendingBytes_ = 0;
};

}  // namespace acoustiq::audio
