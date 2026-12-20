#include "DsdDecimator.h"

#include <algorithm>
#include <cmath>

namespace acoustiq::audio {
namespace {

constexpr double kPi = 3.14159265358979323846;

inline double dbToLinear(double db) noexcept {
    return std::pow(10.0, db / 20.0);
}

// Blackman-Harris 4-term window for deep ultrasonic stopband attenuation.
inline double blackmanHarris(std::size_t n, std::size_t total) noexcept {
    if (total <= 1) return 1.0;
    const double t = 2.0 * kPi * static_cast<double>(n) / static_cast<double>(total - 1);
    return 0.35875
        - 0.48829 * std::cos(t)
        + 0.14128 * std::cos(2.0 * t)
        - 0.01168 * std::cos(3.0 * t);
}

inline double sinc(double x) noexcept {
    if (std::abs(x) < 1e-12) return 1.0;
    return std::sin(kPi * x) / (kPi * x);
}

}  // namespace

std::int32_t DsdDecimator::chooseTargetPcmRate(
    std::int32_t dsdRateHz,
    bool dacSupports176k) noexcept {
    if (dsdRateHz <= 0) return 88200;
    // Use 44.1 kHz integer multiples for clean decimation ratios.
    const bool isBase48 = (dsdRateHz % 48000) == 0 && (dsdRateHz % 44100) != 0;
    if (isBase48) {
        return dacSupports176k ? 192000 : 96000;
    }
    return dacSupports176k ? 176400 : 88200;
}

bool DsdDecimator::configure(
    std::int32_t dsdRateHz,
    std::int32_t targetPcmRateHz,
    std::int32_t channels,
    bool lsbFirst,
    float gainDb) noexcept {
    configured_ = false;
    if (dsdRateHz <= 0 || targetPcmRateHz <= 0) return false;

    const std::int32_t safeCh = std::clamp(channels, 1, static_cast<std::int32_t>(kMaxChannels));
    if ((dsdRateHz % targetPcmRateHz) != 0) return false;
    const std::int32_t ratio = dsdRateHz / targetPcmRateHz;
    if (ratio < 8 || (ratio % 8) != 0 || ratio > 512) return false;

    dsdRateHz_ = dsdRateHz;
    targetPcmRateHz_ = targetPcmRateHz;
    channels_ = safeCh;
    decimation_ = ratio;
    bytesPerPcmFrame_ = ratio / 8;
    lsbFirst_ = lsbFirst;
    gainLinear_ = dbToLinear(std::clamp(static_cast<double>(gainDb), -18.0, 6.0));

    buildFilterTables(ratio, lsbFirst);
    reset();
    configured_ = true;
    return true;
}

void DsdDecimator::buildFilterTables(std::int32_t decimationFactor, bool lsbFirst) noexcept {
    // Choose a clean transition band covering 4x the decimation ratio (min 128 taps)
    // so ultrasonic DSD modulator noise is strongly attenuated before downsampling.
    const std::size_t rawTaps = static_cast<std::size_t>(std::max(128, decimationFactor * 4));
    numFilterBytes_ = (rawTaps + 7) / 8;
    const std::size_t totalTaps = numFilterBytes_ * 8;

    // Low-pass cutoff at ~0.40 * Nyquist of target PCM rate (smooth rolloff around ~30-35 kHz at 88.2 kHz).
    const double cutoffNormalized = 0.40 / static_cast<double>(decimationFactor);
    const double mid = static_cast<double>(totalTaps - 1) * 0.5;

    std::vector<double> taps(totalTaps, 0.0);
    double sum = 0.0;
    for (std::size_t i = 0; i < totalTaps; ++i) {
        const double w = blackmanHarris(i, totalTaps);
        const double h = 2.0 * cutoffNormalized * sinc(2.0 * cutoffNormalized * (static_cast<double>(i) - mid));
        taps[i] = w * h;
        sum += taps[i];
    }
    if (std::abs(sum) > 1e-12) {
        for (double& t : taps) t /= sum;
    }

    tables_.assign(numFilterBytes_, {});
    for (std::size_t b = 0; b < numFilterBytes_; ++b) {
        auto& lut = tables_[b];
        for (int byteVal = 0; byteVal < 256; ++byteVal) {
            double acc = 0.0;
            for (int bit = 0; bit < 8; ++bit) {
                const int shift = lsbFirst ? bit : (7 - bit);
                const double s = ((byteVal >> shift) & 1) ? 1.0 : -1.0;
                acc += s * taps[b * 8 + static_cast<std::size_t>(bit)];
            }
            lut[static_cast<std::size_t>(byteVal)] = acc;
        }
    }

    for (auto& h : history_) {
        h.assign(numFilterBytes_, 0x69u); // 0x69 alternates 0/1 -> neutral DSD silence
    }
}

void DsdDecimator::reset() noexcept {
    // 0x69 (LSB) and 0x96 (MSB) are balanced alternating patterns representing DSD silence.
    const std::uint8_t silenceByte = lsbFirst_ ? 0x69u : 0x96u;
    for (auto& h : history_) {
        std::fill(h.begin(), h.end(), silenceByte);
    }
    historyPos_ = 0;
    pendingBytes_ = 0;
}

std::int32_t DsdDecimator::processPlanar(
    const std::uint8_t* leftBytes,
    const std::uint8_t* rightBytes,
    std::size_t inputBytesPerChannel,
    float* outFloat,
    std::int32_t maxOutFrames) noexcept {
    if (!configured_ || leftBytes == nullptr || outFloat == nullptr || maxOutFrames <= 0) {
        return 0;
    }
    if (numFilterBytes_ == 0 || bytesPerPcmFrame_ <= 0) return 0;

    const std::uint8_t* chPtrs[kMaxChannels] = {
        leftBytes,
        (channels_ == 2 && rightBytes != nullptr) ? rightBytes : leftBytes,
    };

    std::int32_t outFrames = 0;
    for (std::size_t i = 0; i < inputBytesPerChannel; ++i) {
        // Push newest byte into circular history (index historyPos_).
        for (std::int32_t ch = 0; ch < channels_; ++ch) {
            history_[ch][historyPos_] = chPtrs[ch][i];
        }
        historyPos_ = (historyPos_ + 1) % numFilterBytes_;
        pendingBytes_++;

        if (pendingBytes_ < bytesPerPcmFrame_) continue;
        pendingBytes_ = 0;

        if (outFrames >= maxOutFrames) break;

        for (std::int32_t ch = 0; ch < channels_; ++ch) {
            const auto& hist = history_[ch];
            double acc = 0.0;
            // Walk from oldest byte (historyPos_) to newest byte.
            std::size_t idx = historyPos_;
            for (std::size_t b = 0; b < numFilterBytes_; ++b) {
                acc += tables_[b][hist[idx]];
                idx++;
                if (idx == numFilterBytes_) idx = 0;
            }
            const float sample = static_cast<float>(std::clamp(acc * gainLinear_, -1.0, 1.0));
            outFloat[outFrames * channels_ + ch] = sample;
        }
        outFrames++;
    }

    return outFrames;
}

}  // namespace acoustiq::audio
