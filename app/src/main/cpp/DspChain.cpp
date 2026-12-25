#include "DspChain.h"

#include <algorithm>
#include <cmath>
#include <cstring>
#include <vector>

namespace acoustiq::audio {
namespace {

constexpr double kPi = 3.14159265358979323846;
constexpr double kMinDb = -24.0;
constexpr double kMaxDb = 24.0;
constexpr double kMinFreqHz = 10.0;
constexpr double kMinQ = 0.1;
constexpr double kMaxQ = 20.0;
constexpr double kEpsilon = 1e-6;
constexpr double kMaxPreampDb = 12.0;
constexpr double kMinPreampDb = -24.0;
constexpr std::size_t kAutoPreampGridPoints = 128;

inline double dbToLinear(double db) noexcept {
    return std::pow(10.0, db / 20.0);
}

inline double clampFreq(double freqHz, double sampleRateHz) noexcept {
    const double nyquistLimit = std::max(kMinFreqHz, sampleRateHz * 0.49);
    return std::clamp(freqHz, kMinFreqHz, nyquistLimit);
}

inline bool isFlatGain(double db) noexcept {
    return std::abs(db) < 0.01;
}

inline std::int32_t readInt24(const std::uint8_t* p) noexcept {
    const auto u = static_cast<std::uint32_t>(p[0])
        | (static_cast<std::uint32_t>(p[1]) << 8)
        | (static_cast<std::uint32_t>(p[2]) << 16);
    return (u & 0x00800000u) ? static_cast<std::int32_t>(u | 0xFF000000u)
                             : static_cast<std::int32_t>(u);
}

inline void writeInt24(std::uint8_t* p, std::int32_t v) noexcept {
    const auto u = static_cast<std::uint32_t>(v);
    p[0] = static_cast<std::uint8_t>(u & 0xFFu);
    p[1] = static_cast<std::uint8_t>((u >> 8) & 0xFFu);
    p[2] = static_cast<std::uint8_t>((u >> 16) & 0xFFu);
}

// Fast 4-point cubic Catmull-Rom interpolation at phase t in (0, 1) between p1 and p2.
inline double cubicSample(double p0, double p1, double p2, double p3, double t) noexcept {
    const double a0 = -0.5 * p0 + 1.5 * p1 - 1.5 * p2 + 0.5 * p3;
    const double a1 = p0 - 2.5 * p1 + 2.0 * p2 - 0.5 * p3;
    const double a2 = -0.5 * p0 + 0.5 * p2;
    const double a3 = p1;
    return ((a0 * t + a1) * t + a2) * t + a3;
}

}  // namespace

DspChain::BiquadCoeffs DspChain::computeBiquad(
    FilterType type,
    double sampleRateHz,
    double freqHz,
    double gainDb,
    double q) noexcept {
    BiquadCoeffs out{};
    const double fs = std::max(8000.0, sampleRateHz);
    const double f0 = clampFreq(freqHz, fs);
    const double safeQ = std::clamp(q, kMinQ, kMaxQ);
    const double safeGain = std::clamp(gainDb, kMinDb, kMaxDb);

    // Peaking and shelf filters with ~0 dB gain are exact identity filters.
    if ((type == FilterType::Peaking || type == FilterType::LowShelf || type == FilterType::HighShelf)
        && isFlatGain(safeGain)) {
        return out;
    }

    const double w0 = 2.0 * kPi * f0 / fs;
    const double cosW0 = std::cos(w0);
    const double sinW0 = std::sin(w0);
    const double alpha = sinW0 / (2.0 * safeQ);
    const double a = std::pow(10.0, safeGain / 40.0);

    double b0 = 1.0, b1 = 0.0, b2 = 0.0;
    double a0 = 1.0, a1 = 0.0, a2 = 0.0;

    switch (type) {
        case FilterType::Peaking: {
            b0 = 1.0 + alpha * a;
            b1 = -2.0 * cosW0;
            b2 = 1.0 - alpha * a;
            a0 = 1.0 + alpha / a;
            a1 = -2.0 * cosW0;
            a2 = 1.0 - alpha / a;
            break;
        }
        case FilterType::LowShelf: {
            const double twoSqrtAAlpha = 2.0 * std::sqrt(a) * alpha;
            b0 = a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha);
            b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0);
            b2 = a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha);
            a0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha;
            a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0);
            a2 = (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha;
            break;
        }
        case FilterType::HighShelf: {
            const double twoSqrtAAlpha = 2.0 * std::sqrt(a) * alpha;
            b0 = a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha);
            b1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0);
            b2 = a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha);
            a0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha;
            a1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW0);
            a2 = (a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha;
            break;
        }
        case FilterType::LowPass: {
            b0 = (1.0 - cosW0) * 0.5;
            b1 = 1.0 - cosW0;
            b2 = (1.0 - cosW0) * 0.5;
            a0 = 1.0 + alpha;
            a1 = -2.0 * cosW0;
            a2 = 1.0 - alpha;
            break;
        }
        case FilterType::HighPass: {
            b0 = (1.0 + cosW0) * 0.5;
            b1 = -(1.0 + cosW0);
            b2 = (1.0 + cosW0) * 0.5;
            a0 = 1.0 + alpha;
            a1 = -2.0 * cosW0;
            a2 = 1.0 - alpha;
            break;
        }
    }

    if (std::abs(a0) < 1e-12 || !std::isfinite(a0)) return out;
    out.b0 = b0 / a0;
    out.b1 = b1 / a0;
    out.b2 = b2 / a0;
    out.a1 = a1 / a0;
    out.a2 = a2 / a0;
    return out;
}

double DspChain::biquadMagnitudeDb(
    const BiquadCoeffs& c,
    double sampleRateHz,
    double freqHz) noexcept {
    const double fs = std::max(8000.0, sampleRateHz);
    const double w = 2.0 * kPi * clampFreq(freqHz, fs) / fs;
    const double cw = std::cos(w);
    const double sw = std::sin(w);
    const double c2w = std::cos(2.0 * w);
    const double s2w = std::sin(2.0 * w);

    const double numRe = c.b0 + c.b1 * cw + c.b2 * c2w;
    const double numIm = -(c.b1 * sw + c.b2 * s2w);
    const double denRe = 1.0 + c.a1 * cw + c.a2 * c2w;
    const double denIm = -(c.a1 * sw + c.a2 * s2w);

    const double numMagSq = numRe * numRe + numIm * numIm;
    const double denMagSq = denRe * denRe + denIm * denIm;
    if (denMagSq <= 1e-18 || numMagSq <= 1e-18) return -120.0;
    return 10.0 * std::log10(numMagSq / denMagSq);
}

float DspChain::computeAutoPreampDb(
    const EqBandConfig* bands,
    std::size_t bandCount,
    double sampleRateHz) noexcept {
    if (bands == nullptr || bandCount == 0) return 0.0f;
    const double fs = std::max(8000.0, sampleRateHz);
    const double fMin = 20.0;
    const double fMax = std::min(20000.0, fs * 0.48);
    const std::size_t count = std::min(bandCount, kMaxEqBands);

    std::array<BiquadCoeffs, kMaxEqBands> coeffs{};
    std::array<bool, kMaxEqBands> active{};
    for (std::size_t i = 0; i < count; ++i) {
        if (!bands[i].enabled) continue;
        coeffs[i] = computeBiquad(bands[i].type, fs, bands[i].freqHz, bands[i].gainDb, bands[i].q);
        active[i] = true;
    }

    double maxPeakDb = 0.0;
    const double logRatio = std::log(fMax / fMin);
    const auto measure = [&](double freq) {
        double totalDb = 0.0;
        for (std::size_t i = 0; i < count; ++i) {
            if (!active[i]) continue;
            totalDb += biquadMagnitudeDb(coeffs[i], fs, freq);
        }
        if (totalDb > maxPeakDb) maxPeakDb = totalDb;
    };
    for (std::size_t p = 0; p < kAutoPreampGridPoints; ++p) {
        const double t = static_cast<double>(p) / static_cast<double>(kAutoPreampGridPoints - 1);
        measure(fMin * std::exp(t * logRatio));
    }
    // A narrow boost fits between two grid points, so its own centre is measured too.
    for (std::size_t i = 0; i < count; ++i) {
        if (active[i]) measure(bands[i].freqHz);
    }

    // Reserve negative headroom matching the tallest combined boost (no automatic positive boost).
    return static_cast<float>(std::clamp(-maxPeakDb, kMinPreampDb, 0.0));
}

void DspChain::configure(double sampleRateHz, std::int32_t channels) noexcept {
    sampleRateHz_ = std::clamp(sampleRateHz, 8000.0, 768000.0);
    channels_ = std::clamp(channels, 1, static_cast<std::int32_t>(kMaxChannels));
    clearFilterState();

    std::lock_guard<std::mutex> guard(configLock_);
    refreshActiveConfigLocked(staged_);
    appliedRevision_ = configRevision_.load(std::memory_order_acquire);
}

void DspChain::reset() noexcept {
    clearFilterState();
    currentPreampLinear_ = targetPreampLinear_;
}

void DspChain::clearFilterState() noexcept {
    for (auto& s : eqStages_) {
        s.z1.fill(0.0);
        s.z2.fill(0.0);
    }
    crossfeed_.lpStateL = 0.0;
    crossfeed_.lpStateR = 0.0;
    crossfeed_.delayL.fill(0.0);
    crossfeed_.delayR.fill(0.0);
    crossfeed_.delayWriteIdx = 0;
    limiter_.gain = 1.0;
    for (auto& chHist : limiter_.hist) {
        chHist.fill(0.0);
    }
    dither_.err1.fill(0.0);
}

void DspChain::setBitPerfectBypass(bool bypass) noexcept {
    bitPerfectBypass_.store(bypass, std::memory_order_release);
    updateEngagedFlag();
}

void DspChain::setExtraGainDb(float gainDb) noexcept {
    const float clamped = std::isfinite(gainDb)
        ? std::clamp(gainDb, -24.0f, 12.0f)
        : 0.0f;
    {
        std::lock_guard<std::mutex> guard(configLock_);
        staged_.extraGainDb = clamped;
    }
    configRevision_.fetch_add(1, std::memory_order_release);
    updateEngagedFlag();
}

void DspChain::setEq(
    bool enabled,
    float manualPreampDb,
    bool autoPreamp,
    const EqBandConfig* bands,
    std::size_t bandCount) noexcept {
    {
        std::lock_guard<std::mutex> guard(configLock_);
        staged_.eqEnabled = enabled;
        staged_.manualPreampDb = std::isfinite(manualPreampDb)
            ? std::clamp(manualPreampDb, static_cast<float>(kMinPreampDb), static_cast<float>(kMaxPreampDb))
            : 0.0f;
        staged_.autoPreamp = autoPreamp;
        const std::size_t count = (bands != nullptr) ? std::min(bandCount, kMaxEqBands) : 0;
        staged_.bandCount = count;
        for (std::size_t i = 0; i < count; ++i) {
            EqBandConfig b = bands[i];
            b.freqHz = std::isfinite(b.freqHz) ? std::clamp(b.freqHz, 10.0f, 24000.0f) : 1000.0f;
            b.gainDb = std::isfinite(b.gainDb) ? std::clamp(b.gainDb, -24.0f, 24.0f) : 0.0f;
            b.q = std::isfinite(b.q) ? std::clamp(b.q, 0.1f, 20.0f) : 1.414f;
            staged_.bands[i] = b;
        }
    }
    configRevision_.fetch_add(1, std::memory_order_release);
    updateEngagedFlag();
}

void DspChain::setCrossfeed(CrossfeedMode mode) noexcept {
    {
        std::lock_guard<std::mutex> guard(configLock_);
        staged_.crossfeed = mode;
    }
    configRevision_.fetch_add(1, std::memory_order_release);
    updateEngagedFlag();
}

void DspChain::setLimiter(bool enabled, float ceilingDbfs) noexcept {
    {
        std::lock_guard<std::mutex> guard(configLock_);
        staged_.limiterEnabled = enabled;
        staged_.limiterCeilingDbfs = std::isfinite(ceilingDbfs)
            ? std::clamp(ceilingDbfs, -12.0f, 0.0f)
            : -0.3f;
    }
    configRevision_.fetch_add(1, std::memory_order_release);
    updateEngagedFlag();
}

void DspChain::setDither(DitherMode mode) noexcept {
    {
        std::lock_guard<std::mutex> guard(configLock_);
        staged_.dither = mode;
    }
    configRevision_.fetch_add(1, std::memory_order_release);
}

void DspChain::updateEngagedFlag() noexcept {
    if (bitPerfectBypass_.load(std::memory_order_acquire)) {
        engaged_.store(false, std::memory_order_release);
        return;
    }

    bool active = false;
    float preampOut = 0.0f;
    {
        std::lock_guard<std::mutex> guard(configLock_);
        if (staged_.eqEnabled) {
            const float autoHeadroom = staged_.autoPreamp
                ? computeAutoPreampDb(staged_.bands.data(), staged_.bandCount, sampleRateHz_)
                : 0.0f;
            preampOut = std::clamp(
                staged_.manualPreampDb + autoHeadroom,
                static_cast<float>(kMinPreampDb),
                static_cast<float>(kMaxPreampDb));
            if (!isFlatGain(preampOut)) active = true;
            for (std::size_t i = 0; i < staged_.bandCount; ++i) {
                const auto& b = staged_.bands[i];
                if (!b.enabled) continue;
                if (b.type == FilterType::LowPass || b.type == FilterType::HighPass
                    || !isFlatGain(b.gainDb)) {
                    active = true;
                    break;
                }
            }
        }
        if (!isFlatGain(staged_.extraGainDb)) active = true;
        if (staged_.crossfeed != CrossfeedMode::Off) active = true;
        if (staged_.limiterEnabled) active = true;
    }

    effectivePreampDb_.store(preampOut, std::memory_order_release);
    engaged_.store(active, std::memory_order_release);
}

bool DspChain::isEngaged() const noexcept {
    return engaged_.load(std::memory_order_acquire);
}

float DspChain::effectivePreampDb() const noexcept {
    return effectivePreampDb_.load(std::memory_order_acquire);
}

void DspChain::syncConfigIfNeeded() noexcept {
    const auto rev = configRevision_.load(std::memory_order_acquire);
    if (rev == appliedRevision_) return;
    std::unique_lock<std::mutex> guard(configLock_, std::try_to_lock);
    if (!guard.owns_lock()) return;
    refreshActiveConfigLocked(staged_);
    appliedRevision_ = rev;
}

void DspChain::refreshActiveConfigLocked(const StagedConfig& cfg) noexcept {
    activeEqEnabled_ = cfg.eqEnabled;
    activeDither_ = cfg.dither;

    double totalPreampDb = static_cast<double>(cfg.extraGainDb);
    if (cfg.eqEnabled) {
        const float autoHeadroom = cfg.autoPreamp
            ? computeAutoPreampDb(cfg.bands.data(), cfg.bandCount, sampleRateHz_)
            : 0.0f;
        const double eqPreamp = std::clamp(
            static_cast<double>(cfg.manualPreampDb + autoHeadroom),
            kMinPreampDb,
            kMaxPreampDb);
        totalPreampDb += eqPreamp;
        effectivePreampDb_.store(static_cast<float>(eqPreamp), std::memory_order_release);

        for (std::size_t i = 0; i < kMaxEqBands; ++i) {
            if (i < cfg.bandCount && cfg.bands[i].enabled) {
                const auto& b = cfg.bands[i];
                const bool nonIdentity =
                    b.type == FilterType::LowPass || b.type == FilterType::HighPass || !isFlatGain(b.gainDb);
                eqStages_[i].coeffs = computeBiquad(b.type, sampleRateHz_, b.freqHz, b.gainDb, b.q);
                eqStages_[i].active = nonIdentity;
            } else {
                eqStages_[i].coeffs = BiquadCoeffs{};
                eqStages_[i].active = false;
            }
        }
    } else {
        effectivePreampDb_.store(0.0f, std::memory_order_release);
        for (auto& s : eqStages_) {
            s.coeffs = BiquadCoeffs{};
            s.active = false;
        }
    }

    targetPreampLinear_ = dbToLinear(totalPreampDb);
    updateCrossfeedParams(cfg.crossfeed);
    updateLimiterParams(cfg.limiterEnabled, cfg.limiterCeilingDbfs);
}

void DspChain::updateCrossfeedParams(CrossfeedMode mode) noexcept {
    if (crossfeed_.mode != mode) {
        crossfeed_.lpStateL = 0.0;
        crossfeed_.lpStateR = 0.0;
        crossfeed_.delayL.fill(0.0);
        crossfeed_.delayR.fill(0.0);
        crossfeed_.delayWriteIdx = 0;
    }
    crossfeed_.mode = mode;
    if (mode == CrossfeedMode::Off) {
        crossfeed_.active = false;
        crossfeed_.directGain = 1.0;
        crossfeed_.crossGain = 0.0;
        crossfeed_.delaySamples = 0;
        return;
    }

    // Standard headphone crossfeed parameters (cutoff Hz, feed level dB, interaural delay us).
    double cutoffHz = 700.0;
    double feedLevelDb = -4.5;
    double delayUs = 260.0;
    switch (mode) {
        case CrossfeedMode::Bs2b:
            cutoffHz = 700.0;
            feedLevelDb = -4.5;
            delayUs = 260.0;
            break;
        case CrossfeedMode::ChuMoy:
            cutoffHz = 700.0;
            feedLevelDb = -6.0;
            delayUs = 220.0;
            break;
        case CrossfeedMode::JanMeier:
            cutoffHz = 650.0;
            feedLevelDb = -9.5;
            delayUs = 180.0;
            break;
        case CrossfeedMode::SpeakerAngle:
            cutoffHz = 850.0;
            feedLevelDb = -3.5;
            delayUs = 320.0;
            break;
        case CrossfeedMode::Off:
            break;
    }

    const double crossLinear = dbToLinear(feedLevelDb);
    // Normalize direct + cross low-frequency sum so overall bass loudness stays balanced.
    const double norm = 1.0 / (1.0 + crossLinear);
    crossfeed_.directGain = norm;
    crossfeed_.crossGain = crossLinear * norm;
    crossfeed_.lpAlpha = 1.0 - std::exp(-2.0 * kPi * cutoffHz / sampleRateHz_);
    crossfeed_.delaySamples = std::min(
        kCrossfeedDelayCap - 1,
        static_cast<std::size_t>(std::lround(sampleRateHz_ * delayUs * 1e-6)));
    crossfeed_.active = true;
}

void DspChain::updateLimiterParams(bool enabled, float ceilingDbfs) noexcept {
    limiter_.enabled = enabled;
    limiter_.ceilingLinear = dbToLinear(std::clamp(static_cast<double>(ceilingDbfs), -12.0, 0.0));
    // Smooth ~120 ms release time constant so peaks return naturally without pumping.
    limiter_.releaseCoeff = std::exp(-1.0 / (sampleRateHz_ * 0.120));
    if (!enabled) {
        limiter_.gain = 1.0;
        for (auto& chHist : limiter_.hist) {
            chHist.fill(0.0);
        }
    }
}

double DspChain::estimateInterSamplePeak(std::size_t ch, double x0) noexcept {
    auto& h = limiter_.hist[ch];
    const double p0 = h[0];
    const double p1 = h[1];
    const double p2 = h[2];
    const double p3 = x0;
    h[0] = p1;
    h[1] = p2;
    h[2] = p3;

    double peak = std::abs(x0);
    // Evaluate 3 inter-sample midpoints between p1 and p2 (4x oversampling peak estimate).
    peak = std::max(peak, std::abs(cubicSample(p0, p1, p2, p3, 0.25)));
    peak = std::max(peak, std::abs(cubicSample(p0, p1, p2, p3, 0.50)));
    peak = std::max(peak, std::abs(cubicSample(p0, p1, p2, p3, 0.75)));
    return peak;
}

double DspChain::nextTpdf() noexcept {
    std::uint32_t x = dither_.rng;
    x ^= x << 13;
    x ^= x >> 17;
    x ^= x << 5;
    const double u1 = static_cast<double>(x) / 4294967296.0;
    x ^= x << 13;
    x ^= x >> 17;
    x ^= x << 5;
    const double u2 = static_cast<double>(x) / 4294967296.0;
    dither_.rng = x;
    return u1 - u2; // Triangular PDF in [-1.0, +1.0]
}

bool DspChain::processFloat(float* interleaved, std::int32_t frameCount, std::int32_t channelCount) noexcept {
    if (interleaved == nullptr || frameCount <= 0) return false;
    if (bitPerfectBypass_.load(std::memory_order_acquire)) return false;

    syncConfigIfNeeded();
    if (!engaged_.load(std::memory_order_acquire)) return false;

    const std::int32_t chCount = std::clamp(channelCount, 1, static_cast<std::int32_t>(kMaxChannels));
    const double smoothStep = 1.0 / std::max(1.0, sampleRateHz_ * 0.005); // ~5 ms ramp
    const bool hasActiveEq = activeEqEnabled_;
    const bool doCrossfeed = crossfeed_.active && chCount == 2;
    const bool doLimiter = limiter_.enabled;

    for (std::int32_t frame = 0; frame < frameCount; ++frame) {
        if (std::abs(targetPreampLinear_ - currentPreampLinear_) > kEpsilon) {
            const double delta = targetPreampLinear_ - currentPreampLinear_;
            currentPreampLinear_ += delta * std::min(1.0, smoothStep * 8.0);
        } else {
            currentPreampLinear_ = targetPreampLinear_;
        }

        double s[kMaxChannels] = {0.0, 0.0};
        const std::size_t base = static_cast<std::size_t>(frame) * static_cast<std::size_t>(chCount);
        for (std::int32_t ch = 0; ch < chCount; ++ch) {
            double v = static_cast<double>(interleaved[base + ch]) * currentPreampLinear_;
            if (!std::isfinite(v)) v = 0.0;

            if (hasActiveEq) {
                for (auto& stage : eqStages_) {
                    if (!stage.active) continue;
                    // Direct Form II Transposed biquad.
                    const double y = stage.coeffs.b0 * v + stage.z1[ch];
                    stage.z1[ch] = stage.coeffs.b1 * v - stage.coeffs.a1 * y + stage.z2[ch];
                    stage.z2[ch] = stage.coeffs.b2 * v - stage.coeffs.a2 * y;
                    v = y;
                }
            }
            s[ch] = v;
        }

        if (doCrossfeed) {
            const double inL = s[0];
            const double inR = s[1];

            // Push into interaural delay ring buffer and read delayed opposite sample.
            const std::size_t w = crossfeed_.delayWriteIdx;
            crossfeed_.delayL[w] = inL;
            crossfeed_.delayR[w] = inR;
            const std::size_t r = (w + kCrossfeedDelayCap - crossfeed_.delaySamples) % kCrossfeedDelayCap;
            crossfeed_.delayWriteIdx = (w + 1) % kCrossfeedDelayCap;

            const double delL = crossfeed_.delayL[r];
            const double delR = crossfeed_.delayR[r];

            crossfeed_.lpStateL += crossfeed_.lpAlpha * (delL - crossfeed_.lpStateL);
            crossfeed_.lpStateR += crossfeed_.lpAlpha * (delR - crossfeed_.lpStateR);

            s[0] = inL * crossfeed_.directGain + crossfeed_.lpStateR * crossfeed_.crossGain;
            s[1] = inR * crossfeed_.directGain + crossfeed_.lpStateL * crossfeed_.crossGain;
        }

        if (doLimiter) {
            double peak = 0.0;
            for (std::int32_t ch = 0; ch < chCount; ++ch) {
                peak = std::max(peak, estimateInterSamplePeak(static_cast<std::size_t>(ch), s[ch]));
            }
            const double desiredGain = (peak > limiter_.ceilingLinear && peak > 0.0)
                ? (limiter_.ceilingLinear / peak)
                : 1.0;
            if (desiredGain < limiter_.gain) {
                // Fast attack so peaks cannot clip.
                limiter_.gain = desiredGain;
            } else {
                // Smooth release back toward unity.
                limiter_.gain = limiter_.releaseCoeff * limiter_.gain + (1.0 - limiter_.releaseCoeff) * desiredGain;
            }
            for (std::int32_t ch = 0; ch < chCount; ++ch) {
                s[ch] = std::clamp(s[ch] * limiter_.gain, -limiter_.ceilingLinear, limiter_.ceilingLinear);
            }
        }

        for (std::int32_t ch = 0; ch < chCount; ++ch) {
            interleaved[base + ch] = static_cast<float>(s[ch]);
        }
    }

    return true;
}

bool DspChain::processPcm(std::uint8_t* data, std::size_t byteCount, std::int32_t encoding) noexcept {
    if (data == nullptr || byteCount == 0) return false;
    if (bitPerfectBypass_.load(std::memory_order_acquire)) return false;

    syncConfigIfNeeded();
    if (!engaged_.load(std::memory_order_acquire)) return false;

    std::size_t bytesPerSample = 0;
    switch (encoding) {
        case kPcm16: bytesPerSample = 2; break;
        case kPcm24Packed: bytesPerSample = 3; break;
        case kPcm32:
        case kPcmFloat: bytesPerSample = 4; break;
        default: return false;
    }

    const std::size_t chCount = static_cast<std::size_t>(std::max(1, channels_));
    const std::size_t totalSamples = byteCount / bytesPerSample;
    const std::size_t frames = totalSamples / chCount;
    if (frames == 0) return false;

    if (encoding == kPcmFloat) {
        return processFloat(reinterpret_cast<float*>(data), static_cast<std::int32_t>(frames), channels_);
    }

    thread_local std::vector<float> scratch;
    const std::size_t sampleCount = frames * chCount;
    if (scratch.size() < sampleCount) scratch.resize(sampleCount);

    for (std::size_t i = 0; i < sampleCount; ++i) {
        switch (encoding) {
            case kPcm16: {
                std::int16_t v;
                std::memcpy(&v, data + i * 2, 2);
                scratch[i] = static_cast<float>(static_cast<double>(v) / 32768.0);
                break;
            }
            case kPcm24Packed: {
                const std::int32_t v = readInt24(data + i * 3);
                scratch[i] = static_cast<float>(static_cast<double>(v) / 8388608.0);
                break;
            }
            case kPcm32: {
                std::int32_t v;
                std::memcpy(&v, data + i * 4, 4);
                scratch[i] = static_cast<float>(static_cast<double>(v) / 2147483648.0);
                break;
            }
            default:
                break;
        }
    }

    if (!processFloat(scratch.data(), static_cast<std::int32_t>(frames), channels_)) {
        return false;
    }

    const bool useTpdf = (activeDither_ == DitherMode::Tpdf || activeDither_ == DitherMode::NoiseShaped)
        || (activeDither_ == DitherMode::Auto && encoding == kPcm16);
    const bool useNoiseShape = (activeDither_ == DitherMode::NoiseShaped);

    for (std::size_t i = 0; i < sampleCount; ++i) {
        const std::size_t ch = i % chCount;
        double x = static_cast<double>(scratch[i]);
        if (!std::isfinite(x)) x = 0.0;

        switch (encoding) {
            case kPcm16: {
                double scaled = x * 32768.0;
                if (useNoiseShape) scaled += dither_.err1[ch];
                if (useTpdf) scaled += nextTpdf();
                const double rounded = std::clamp(std::rint(scaled), -32768.0, 32767.0);
                if (useNoiseShape) {
                    // Only accumulate error when signal is non-zero to prevent idle floor drift.
                    dither_.err1[ch] = (std::abs(x) > 1e-7) ? (scaled - rounded) * 0.5 : 0.0;
                }
                const auto q = static_cast<std::int16_t>(rounded);
                std::memcpy(data + i * 2, &q, 2);
                break;
            }
            case kPcm24Packed: {
                double scaled = x * 8388608.0;
                if (useNoiseShape) scaled += dither_.err1[ch];
                if (useTpdf && activeDither_ != DitherMode::Auto) scaled += nextTpdf();
                const double rounded = std::clamp(std::rint(scaled), -8388608.0, 8388607.0);
                if (useNoiseShape) {
                    dither_.err1[ch] = (std::abs(x) > 1e-7) ? (scaled - rounded) * 0.5 : 0.0;
                }
                writeInt24(data + i * 3, static_cast<std::int32_t>(rounded));
                break;
            }
            case kPcm32: {
                const double scaled = std::clamp(x * 2147483648.0, -2147483648.0, 2147483647.0);
                const auto q = static_cast<std::int32_t>(std::llrint(scaled));
                std::memcpy(data + i * 4, &q, 4);
                break;
            }
            default:
                break;
        }
    }

    return true;
}

void DspChain::computeResponseDb(
    double sampleRateHz,
    const float* freqsHz,
    float* outDb,
    std::size_t count) const noexcept {
    if (freqsHz == nullptr || outDb == nullptr || count == 0) return;

    StagedConfig copy;
    {
        std::lock_guard<std::mutex> guard(configLock_);
        copy = staged_;
    }

    if (!copy.eqEnabled) {
        std::fill_n(outDb, count, 0.0f);
        return;
    }

    const double fs = std::max(8000.0, sampleRateHz);
    const float autoHeadroom = copy.autoPreamp
        ? computeAutoPreampDb(copy.bands.data(), copy.bandCount, fs)
        : 0.0f;
    const double preampDb = std::clamp(
        static_cast<double>(copy.manualPreampDb + autoHeadroom),
        kMinPreampDb,
        kMaxPreampDb);

    std::array<BiquadCoeffs, kMaxEqBands> coeffs{};
    std::array<bool, kMaxEqBands> active{};
    for (std::size_t i = 0; i < copy.bandCount; ++i) {
        if (!copy.bands[i].enabled) continue;
        coeffs[i] = computeBiquad(copy.bands[i].type, fs, copy.bands[i].freqHz, copy.bands[i].gainDb, copy.bands[i].q);
        active[i] = true;
    }

    for (std::size_t p = 0; p < count; ++p) {
        double total = preampDb;
        const double f = static_cast<double>(freqsHz[p]);
        for (std::size_t i = 0; i < copy.bandCount; ++i) {
            if (!active[i]) continue;
            total += biquadMagnitudeDb(coeffs[i], fs, f);
        }
        outDb[p] = static_cast<float>(total);
    }
}

}  // namespace acoustiq::audio
