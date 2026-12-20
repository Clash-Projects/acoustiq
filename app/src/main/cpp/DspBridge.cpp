// JNI surface for com.clashprojects.acoustiq.dsp.NativeDspEngine.

#include "DspChain.h"

#include <jni.h>

#include <algorithm>
#include <array>
#include <cstdint>
#include <new>

namespace {

using acoustiq::audio::DspChain;

DspChain* fromHandle(jlong handle) noexcept {
    return reinterpret_cast<DspChain*>(static_cast<std::uintptr_t>(handle));
}

}  // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_com_clashprojects_acoustiq_dsp_NativeDspEngine_nativeCreate(JNIEnv*, jclass) {
    return static_cast<jlong>(reinterpret_cast<std::uintptr_t>(new (std::nothrow) DspChain()));
}

extern "C" JNIEXPORT void JNICALL
Java_com_clashprojects_acoustiq_dsp_NativeDspEngine_nativeDestroy(JNIEnv*, jclass, jlong handle) {
    delete fromHandle(handle);
}

extern "C" JNIEXPORT void JNICALL
Java_com_clashprojects_acoustiq_dsp_NativeDspEngine_nativeConfigure(
    JNIEnv*, jclass, jlong handle, jdouble sampleRateHz, jint channels) {
    if (auto* dsp = fromHandle(handle)) {
        dsp->configure(sampleRateHz, channels);
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_clashprojects_acoustiq_dsp_NativeDspEngine_nativeReset(JNIEnv*, jclass, jlong handle) {
    if (auto* dsp = fromHandle(handle)) dsp->reset();
}

extern "C" JNIEXPORT void JNICALL
Java_com_clashprojects_acoustiq_dsp_NativeDspEngine_nativeSetBitPerfectBypass(
    JNIEnv*, jclass, jlong handle, jboolean bypass) {
    if (auto* dsp = fromHandle(handle)) dsp->setBitPerfectBypass(bypass == JNI_TRUE);
}

extern "C" JNIEXPORT void JNICALL
Java_com_clashprojects_acoustiq_dsp_NativeDspEngine_nativeSetExtraGainDb(
    JNIEnv*, jclass, jlong handle, jfloat gainDb) {
    if (auto* dsp = fromHandle(handle)) dsp->setExtraGainDb(gainDb);
}

extern "C" JNIEXPORT void JNICALL
Java_com_clashprojects_acoustiq_dsp_NativeDspEngine_nativeSetEq(
    JNIEnv* env,
    jclass,
    jlong handle,
    jboolean enabled,
    jfloat manualPreampDb,
    jboolean autoPreamp,
    jintArray typesArr,
    jfloatArray freqsArr,
    jfloatArray gainsArr,
    jfloatArray qsArr,
    jbooleanArray enabledArr) {
    auto* dsp = fromHandle(handle);
    if (dsp == nullptr) return;

    if (typesArr == nullptr || freqsArr == nullptr || gainsArr == nullptr
        || qsArr == nullptr || enabledArr == nullptr) {
        dsp->setEq(enabled == JNI_TRUE, manualPreampDb, autoPreamp == JNI_TRUE, nullptr, 0);
        return;
    }

    const jsize nTypes = env->GetArrayLength(typesArr);
    const jsize nFreqs = env->GetArrayLength(freqsArr);
    const jsize nGains = env->GetArrayLength(gainsArr);
    const jsize nQs = env->GetArrayLength(qsArr);
    const jsize nEn = env->GetArrayLength(enabledArr);
    const jsize count = std::min({
        nTypes, nFreqs, nGains, nQs, nEn, static_cast<jsize>(DspChain::kMaxEqBands)
    });

    std::array<jint, DspChain::kMaxEqBands> types{};
    std::array<jfloat, DspChain::kMaxEqBands> freqs{};
    std::array<jfloat, DspChain::kMaxEqBands> gains{};
    std::array<jfloat, DspChain::kMaxEqBands> qs{};
    std::array<jboolean, DspChain::kMaxEqBands> bandEnabled{};

    if (count > 0) {
        env->GetIntArrayRegion(typesArr, 0, count, types.data());
        env->GetFloatArrayRegion(freqsArr, 0, count, freqs.data());
        env->GetFloatArrayRegion(gainsArr, 0, count, gains.data());
        env->GetFloatArrayRegion(qsArr, 0, count, qs.data());
        env->GetBooleanArrayRegion(enabledArr, 0, count, bandEnabled.data());
    }

    std::array<DspChain::EqBandConfig, DspChain::kMaxEqBands> bands{};
    for (jsize i = 0; i < count; ++i) {
        const auto rawType = std::clamp(types[i], 0, 4);
        bands[i] = DspChain::EqBandConfig{
            .type = static_cast<DspChain::FilterType>(rawType),
            .freqHz = freqs[i],
            .gainDb = gains[i],
            .q = qs[i],
            .enabled = bandEnabled[i] == JNI_TRUE,
        };
    }

    dsp->setEq(
        enabled == JNI_TRUE,
        manualPreampDb,
        autoPreamp == JNI_TRUE,
        bands.data(),
        static_cast<std::size_t>(count));
}

extern "C" JNIEXPORT void JNICALL
Java_com_clashprojects_acoustiq_dsp_NativeDspEngine_nativeSetCrossfeed(
    JNIEnv*, jclass, jlong handle, jint modeOrdinal) {
    if (auto* dsp = fromHandle(handle)) {
        const auto clamped = std::clamp(modeOrdinal, 0, 4);
        dsp->setCrossfeed(static_cast<DspChain::CrossfeedMode>(clamped));
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_clashprojects_acoustiq_dsp_NativeDspEngine_nativeSetLimiter(
    JNIEnv*, jclass, jlong handle, jboolean enabled, jfloat ceilingDbfs) {
    if (auto* dsp = fromHandle(handle)) {
        dsp->setLimiter(enabled == JNI_TRUE, ceilingDbfs);
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_clashprojects_acoustiq_dsp_NativeDspEngine_nativeSetDither(
    JNIEnv*, jclass, jlong handle, jint modeOrdinal) {
    if (auto* dsp = fromHandle(handle)) {
        const auto clamped = std::clamp(modeOrdinal, 0, 3);
        dsp->setDither(static_cast<DspChain::DitherMode>(clamped));
    }
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_clashprojects_acoustiq_dsp_NativeDspEngine_nativeIsEngaged(JNIEnv*, jclass, jlong handle) {
    auto* dsp = fromHandle(handle);
    return (dsp != nullptr && dsp->isEngaged()) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jfloat JNICALL
Java_com_clashprojects_acoustiq_dsp_NativeDspEngine_nativeEffectivePreampDb(JNIEnv*, jclass, jlong handle) {
    auto* dsp = fromHandle(handle);
    return dsp != nullptr ? dsp->effectivePreampDb() : 0.0f;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_clashprojects_acoustiq_dsp_NativeDspEngine_nativeProcessFloat(
    JNIEnv* env, jclass, jlong handle, jfloatArray samples, jint frameCount, jint channelCount) {
    auto* dsp = fromHandle(handle);
    if (dsp == nullptr || samples == nullptr || frameCount <= 0 || channelCount <= 0) return JNI_FALSE;
    jfloat* ptr = static_cast<jfloat*>(env->GetPrimitiveArrayCritical(samples, nullptr));
    if (ptr == nullptr) return JNI_FALSE;
    const bool modified = dsp->processFloat(ptr, frameCount, channelCount);
    env->ReleasePrimitiveArrayCritical(samples, ptr, modified ? 0 : JNI_ABORT);
    return modified ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_clashprojects_acoustiq_dsp_NativeDspEngine_nativeProcessPcm(
    JNIEnv* env, jclass, jlong handle, jbyteArray pcmBytes, jint byteCount, jint encoding) {
    auto* dsp = fromHandle(handle);
    if (dsp == nullptr || pcmBytes == nullptr || byteCount <= 0) return JNI_FALSE;
    auto* ptr = static_cast<std::uint8_t*>(env->GetPrimitiveArrayCritical(pcmBytes, nullptr));
    if (ptr == nullptr) return JNI_FALSE;
    const bool modified = dsp->processPcm(ptr, static_cast<std::size_t>(byteCount), encoding);
    env->ReleasePrimitiveArrayCritical(pcmBytes, ptr, modified ? 0 : JNI_ABORT);
    return modified ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_clashprojects_acoustiq_dsp_NativeDspEngine_nativeComputeResponseDb(
    JNIEnv* env,
    jclass,
    jlong handle,
    jdouble sampleRateHz,
    jfloatArray freqsHz,
    jfloatArray outDb) {
    auto* dsp = fromHandle(handle);
    if (dsp == nullptr || freqsHz == nullptr || outDb == nullptr) return JNI_FALSE;
    const jsize count = std::min(env->GetArrayLength(freqsHz), env->GetArrayLength(outDb));
    if (count <= 0) return JNI_FALSE;

    jfloat* fPtr = env->GetFloatArrayElements(freqsHz, nullptr);
    jfloat* oPtr = env->GetFloatArrayElements(outDb, nullptr);
    if (fPtr == nullptr || oPtr == nullptr) {
        if (fPtr != nullptr) env->ReleaseFloatArrayElements(freqsHz, fPtr, JNI_ABORT);
        if (oPtr != nullptr) env->ReleaseFloatArrayElements(outDb, oPtr, JNI_ABORT);
        return JNI_FALSE;
    }

    dsp->computeResponseDb(sampleRateHz, fPtr, oPtr, static_cast<std::size_t>(count));
    env->ReleaseFloatArrayElements(freqsHz, fPtr, JNI_ABORT);
    env->ReleaseFloatArrayElements(outDb, oPtr, 0);
    return JNI_TRUE;
}
