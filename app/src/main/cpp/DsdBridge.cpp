// JNI surface for com.clashprojects.acoustiq.formats.NativeDsdDecimator.

#include "DsdDecimator.h"

#include <jni.h>

#include <cstdint>
#include <new>

namespace {

using acoustiq::audio::DsdDecimator;

DsdDecimator* fromHandle(jlong handle) noexcept {
    return reinterpret_cast<DsdDecimator*>(static_cast<std::uintptr_t>(handle));
}

}  // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_com_clashprojects_acoustiq_formats_NativeDsdDecimator_nativeCreate(JNIEnv*, jclass) {
    return static_cast<jlong>(reinterpret_cast<std::uintptr_t>(new (std::nothrow) DsdDecimator()));
}

extern "C" JNIEXPORT void JNICALL
Java_com_clashprojects_acoustiq_formats_NativeDsdDecimator_nativeDestroy(JNIEnv*, jclass, jlong handle) {
    delete fromHandle(handle);
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_clashprojects_acoustiq_formats_NativeDsdDecimator_nativeConfigure(
    JNIEnv*,
    jclass,
    jlong handle,
    jint dsdRateHz,
    jint targetPcmRateHz,
    jint channels,
    jboolean lsbFirst,
    jfloat gainDb) {
    auto* dec = fromHandle(handle);
    if (dec == nullptr) return JNI_FALSE;
    return dec->configure(dsdRateHz, targetPcmRateHz, channels, lsbFirst == JNI_TRUE, gainDb)
        ? JNI_TRUE
        : JNI_FALSE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_clashprojects_acoustiq_formats_NativeDsdDecimator_nativeReset(JNIEnv*, jclass, jlong handle) {
    if (auto* dec = fromHandle(handle)) dec->reset();
}

extern "C" JNIEXPORT jint JNICALL
Java_com_clashprojects_acoustiq_formats_NativeDsdDecimator_nativeProcessPlanar(
    JNIEnv* env,
    jclass,
    jlong handle,
    jbyteArray leftArr,
    jbyteArray rightArr,
    jint inputBytesPerChannel,
    jfloatArray outArr,
    jint maxOutFrames) {
    auto* dec = fromHandle(handle);
    if (dec == nullptr || leftArr == nullptr || outArr == nullptr
        || inputBytesPerChannel <= 0 || maxOutFrames <= 0) {
        return 0;
    }

    jbyte* leftPtr = env->GetByteArrayElements(leftArr, nullptr);
    jbyte* rightPtr = (rightArr != nullptr) ? env->GetByteArrayElements(rightArr, nullptr) : nullptr;
    jfloat* outPtr = env->GetFloatArrayElements(outArr, nullptr);

    if (leftPtr == nullptr || outPtr == nullptr) {
        if (leftPtr != nullptr) env->ReleaseByteArrayElements(leftArr, leftPtr, JNI_ABORT);
        if (rightPtr != nullptr) env->ReleaseByteArrayElements(rightArr, rightPtr, JNI_ABORT);
        if (outPtr != nullptr) env->ReleaseFloatArrayElements(outArr, outPtr, JNI_ABORT);
        return 0;
    }

    const jint written = dec->processPlanar(
        reinterpret_cast<const std::uint8_t*>(leftPtr),
        reinterpret_cast<const std::uint8_t*>(rightPtr),
        static_cast<std::size_t>(inputBytesPerChannel),
        outPtr,
        maxOutFrames);

    env->ReleaseByteArrayElements(leftArr, leftPtr, JNI_ABORT);
    if (rightPtr != nullptr) env->ReleaseByteArrayElements(rightArr, rightPtr, JNI_ABORT);
    env->ReleaseFloatArrayElements(outArr, outPtr, written > 0 ? 0 : JNI_ABORT);
    return written;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_clashprojects_acoustiq_formats_NativeDsdDecimator_nativeChooseTargetRate(
    JNIEnv*, jclass, jint dsdRateHz, jboolean dacSupports176k) {
    return DsdDecimator::chooseTargetPcmRate(dsdRateHz, dacSupports176k == JNI_TRUE);
}
