// JNI adapter: converts Java arguments, runs the native pipeline, and turns C++ failures
// into Java exceptions. The algorithm lives in peak_pipeline and signalgo.
#include <jni.h>

#include <exception>
#include <utility>
#include <vector>

#include "peak_pipeline.h"

static_assert(sizeof(jdouble) == sizeof(double), "jdouble must match double");

namespace {

void throwJavaException(JNIEnv* env, const char* className, const char* message) {
    if (env->ExceptionCheck()) {
        return;
    }
    jclass exceptionClass = env->FindClass(className);
    if (exceptionClass != nullptr) {
        env->ThrowNew(exceptionClass, message);
        env->DeleteLocalRef(exceptionClass);
    }
}

} // namespace

extern "C" JNIEXPORT jint JNICALL
Java_com_algorigo_peakcount_NativePeakCounter_countPeaks(
        JNIEnv* env,
        jclass /* clazz */,
        jdoubleArray samples,
        jdouble subtractAlpha,
        jdouble emaAlpha,
        jdouble minProminence,
        jdouble maxProminence,
        jdouble minWidth,
        jdouble maxWidth,
        jint windowLength,
        jdouble relativeHeight) {

    if (samples == nullptr) {
        throwJavaException(env, "java/lang/IllegalArgumentException", "Array must not be null");
        return 0;
    }

    try {
        const jsize size = env->GetArrayLength(samples);
        if (size <= 0) {
            return 0;
        }

        // One bulk copy; the pipeline filters this buffer in place.
        std::vector<double> data(static_cast<size_t>(size));
        env->GetDoubleArrayRegion(samples, 0, size, data.data());
        if (env->ExceptionCheck()) {
            return 0;
        }

        const peakcount::PeakCriteria criteria{
                minProminence, maxProminence, minWidth, maxWidth, windowLength, relativeHeight};
        return peakcount::count_peaks(std::move(data), subtractAlpha, emaAlpha, criteria);
    } catch (const std::exception& e) {
        throwJavaException(env, "java/lang/RuntimeException", e.what());
        return 0;
    } catch (...) {
        throwJavaException(env, "java/lang/RuntimeException", "Unknown error occurred in native code");
        return 0;
    }
}
