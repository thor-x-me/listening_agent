// JNI glue between com.example.listening_agent.transcription.WhisperNative (Kotlin) and
// whisper.cpp's C API (whisper.h).
//
// IMPORTANT: the package "com.example.listening_agent.transcription" contains a literal
// underscore in "listening_agent". JNI's symbol-mangling scheme requires every such
// underscore to be escaped as "_1" in the exported native symbol name, or the JVM won't be
// able to resolve these functions at runtime (UnsatisfiedLinkError, no compile-time warning).
#include <jni.h>
#include <android/log.h>
#include "whisper.h"

#define LOG_TAG "WhisperEngine"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

extern "C" JNIEXPORT jlong JNICALL
Java_com_example_listening_1agent_transcription_WhisperNative_initContext(
        JNIEnv *env, jobject /*thiz*/, jstring modelPath) {
    const char *path = env->GetStringUTFChars(modelPath, nullptr);
    if (path == nullptr) {
        return 0;
    }

    struct whisper_context_params cparams = whisper_context_default_params();
    cparams.use_gpu = false; // no GPU backend is compiled in; be explicit rather than relying
                              // on whatever whisper.cpp's default happens to be upstream.

    struct whisper_context *ctx = whisper_init_from_file_with_params(path, cparams);
    env->ReleaseStringUTFChars(modelPath, path);

    if (ctx == nullptr) {
        LOGE("whisper_init_from_file_with_params failed");
    }
    return reinterpret_cast<jlong>(ctx);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_listening_1agent_transcription_WhisperNative_freeContext(
        JNIEnv * /*env*/, jobject /*thiz*/, jlong contextPtr) {
    if (contextPtr == 0) {
        return;
    }
    whisper_free(reinterpret_cast<struct whisper_context *>(contextPtr));
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_listening_1agent_transcription_WhisperNative_fullTranscribe(
        JNIEnv *env, jobject /*thiz*/, jlong contextPtr, jint numThreads, jfloatArray audioData) {
    auto *ctx = reinterpret_cast<struct whisper_context *>(contextPtr);
    if (ctx == nullptr) {
        LOGE("fullTranscribe called with null context");
        return -1;
    }

    jsize numSamples = env->GetArrayLength(audioData);
    jfloat *samples = env->GetFloatArrayElements(audioData, nullptr);
    if (samples == nullptr) {
        return -1;
    }

    struct whisper_full_params wparams = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    wparams.n_threads = numThreads > 0 ? numThreads : 2;
    wparams.translate = false;      // keep the transcript in its original (detected) language
    wparams.language = "auto";      // multilingual auto-detect
    wparams.detect_language = false; // language = "auto" already triggers detection in whisper_full()
    wparams.no_timestamps = true;    // only running text is needed for the Discord transcript
    wparams.print_progress = false;
    wparams.print_special = false;
    wparams.print_realtime = false;

    int result = whisper_full(ctx, wparams, samples, numSamples);

    // JNI_ABORT: we never wrote into `samples`, so skip copying it back to the JVM array.
    env->ReleaseFloatArrayElements(audioData, samples, JNI_ABORT);

    if (result != 0) {
        LOGE("whisper_full failed with code %d", result);
    }
    return result;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_listening_1agent_transcription_WhisperNative_getTextSegmentCount(
        JNIEnv * /*env*/, jobject /*thiz*/, jlong contextPtr) {
    auto *ctx = reinterpret_cast<struct whisper_context *>(contextPtr);
    return ctx != nullptr ? whisper_full_n_segments(ctx) : 0;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_listening_1agent_transcription_WhisperNative_getTextSegment(
        JNIEnv *env, jobject /*thiz*/, jlong contextPtr, jint index) {
    auto *ctx = reinterpret_cast<struct whisper_context *>(contextPtr);
    if (ctx == nullptr) {
        return env->NewStringUTF("");
    }
    const char *text = whisper_full_get_segment_text(ctx, index);
    return env->NewStringUTF(text != nullptr ? text : "");
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_listening_1agent_transcription_WhisperNative_getDetectedLanguage(
        JNIEnv *env, jobject /*thiz*/, jlong contextPtr) {
    auto *ctx = reinterpret_cast<struct whisper_context *>(contextPtr);
    if (ctx == nullptr) {
        return env->NewStringUTF("");
    }
    int langId = whisper_full_lang_id(ctx);
    const char *lang = whisper_lang_str(langId);
    return env->NewStringUTF(lang != nullptr ? lang : "");
}
