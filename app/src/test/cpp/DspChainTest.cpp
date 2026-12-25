// Host test for the DSP chain. CI compiles it together with DspChain.cpp and runs it.
#include "../../main/cpp/DspChain.h"

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <limits>
#include <vector>

using acoustiq::audio::DspChain;

namespace {

int failures = 0;

void check(bool ok, const char* what) {
    std::printf("%s %s\n", ok ? "ok  " : "FAIL", what);
    if (!ok) ++failures;
}

std::vector<float> sine(double freq, float amplitude, int frames) {
    std::vector<float> out(static_cast<std::size_t>(frames) * 2);
    for (int i = 0; i < frames; ++i) {
        const auto v = static_cast<float>(amplitude * std::sin(2.0 * M_PI * freq * i / 48000.0));
        out[2 * i] = v;
        out[2 * i + 1] = -v;
    }
    return out;
}

float peakOf(const std::vector<float>& samples, std::size_t from = 0) {
    float peak = 0.0f;
    for (std::size_t i = from; i < samples.size(); ++i) peak = std::max(peak, std::abs(samples[i]));
    return peak;
}

void limiterHoldsItsCeiling() {
    DspChain chain;
    chain.configure(48000.0, 2);
    chain.setLimiter(true, -1.0f);
    const float ceiling = std::pow(10.0f, -1.0f / 20.0f);
    for (const double freq : {40.0, 997.0, 11025.0}) {
        auto loud = sine(freq, 4.0f, 48000);
        chain.processFloat(loud.data(), 48000, 2);
        check(peakOf(loud) <= ceiling + 1e-5f, "limiter never passes its ceiling");
    }
    auto quiet = sine(997.0, 0.1f, 96000);
    chain.processFloat(quiet.data(), 96000, 2);
    check(std::abs(peakOf(quiet, 96000) - 0.1f) < 0.001f, "limiter lets go again after a loud passage");
}

void brokenSamplesDoNotSpread() {
    DspChain chain;
    chain.configure(48000.0, 2);
    DspChain::EqBandConfig band;
    band.gainDb = 6.0f;
    chain.setEq(true, 0.0f, true, &band, 1);
    auto samples = sine(1000.0, 0.5f, 4800);
    samples[100] = std::numeric_limits<float>::quiet_NaN();
    samples[201] = std::numeric_limits<float>::infinity();
    chain.processFloat(samples.data(), 4800, 2);
    bool finite = true;
    for (const float v : samples) finite = finite && std::isfinite(v);
    check(finite, "a broken sample does not poison the filters");
}

void boostedPcmSaturates() {
    DspChain chain;
    chain.configure(48000.0, 2);
    DspChain::EqBandConfig band;
    band.gainDb = 0.0f;
    chain.setEq(true, 12.0f, false, &band, 1);
    chain.setDither(DspChain::DitherMode::Off);
    std::vector<std::int16_t> pcm(48000 * 2, 30000);
    chain.processPcm(reinterpret_cast<std::uint8_t*>(pcm.data()), pcm.size() * 2, DspChain::kPcm16);
    bool wrapped = false;
    for (const auto v : pcm) wrapped = wrapped || v < 0;
    check(!wrapped, "16-bit output clips instead of wrapping around");
    check(pcm.back() == 32767, "16-bit output reaches full scale");
}

void autoPreampCoversNarrowBoosts() {
    for (const float freq : {61.0f, 1033.0f, 3377.0f, 9871.0f}) {
        DspChain::EqBandConfig band;
        band.freqHz = freq;
        band.gainDb = 9.0f;
        band.q = 20.0f;
        const float preamp = DspChain::computeAutoPreampDb(&band, 1);
        check(std::abs(preamp + 9.0f) < 0.05f, "automatic preamp covers a narrow boost");
    }
}

void bypassLeavesEveryBit() {
    DspChain chain;
    chain.configure(48000.0, 2);
    chain.setLimiter(true, -6.0f);
    chain.setBitPerfectBypass(true);
    const auto original = sine(997.0, 1.0f, 4800);
    auto samples = original;
    const bool changed = chain.processFloat(samples.data(), 4800, 2);
    check(!changed && std::memcmp(samples.data(), original.data(), samples.size() * sizeof(float)) == 0,
          "bypass leaves every bit alone");
}

}  // namespace

int main() {
    limiterHoldsItsCeiling();
    brokenSamplesDoNotSpread();
    boostedPcmSaturates();
    autoPreampCoversNarrowBoosts();
    bypassLeavesEveryBit();
    return failures == 0 ? 0 : 1;
}
