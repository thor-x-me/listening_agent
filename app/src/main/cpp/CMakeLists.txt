# Native build for the on-device Whisper transcription engine.
#
# Vendored whisper.cpp pinned at tag v1.9.4 (commit 927cfce34f31707e17f2bff35c349632fb9e2c3a,
# cloned 2026-09-17) lives in ./whisper.cpp/ with .git and non-load-bearing directories
# (examples, tests, bindings, server, docs, models, alternate GPU backends) stripped.
#
# We deliberately do NOT add_subdirectory() the vendored repo root -- its CMakeLists.txt
# pulls in tests/examples/optional backends we don't want. Instead we FetchContent only the
# ggml/ subtree (self-contained) and compile src/whisper.cpp directly as a source file,
# mirroring the pattern used by the official examples/whisper.android reference project.
cmake_minimum_required(VERSION 3.22.1)
project("whisperengine")

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

set(WHISPER_SRC_DIR ${CMAKE_CURRENT_SOURCE_DIR}/whisper.cpp)

# --- Android-safe ggml options ---
# GGML_NATIVE/GGML_OPENMP/GGML_LLAMAFILE OFF are the documented requirements for cross-
# compiling ggml-based projects (whisper.cpp/llama.cpp share this ggml core) to Android via
# the NDK: GGML_NATIVE would pass -march=native (meaningless when cross-compiling), and the
# NDK does not reliably ship libomp, so GGML_OPENMP would break linking.
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(GGML_LLAMAFILE OFF CACHE BOOL "" FORCE)
set(GGML_CPU_ALL_VARIANTS OFF CACHE BOOL "" FORCE)
set(GGML_VULKAN OFF CACHE BOOL "" FORCE)
set(GGML_METAL OFF CACHE BOOL "" FORCE)
set(GGML_CUDA OFF CACHE BOOL "" FORCE)
set(GGML_BLAS OFF CACHE BOOL "" FORCE)
# Statically link ggml into our one .so so Gradle never has to bundle/order multiple
# native libraries per ABI -- a common source of UnsatisfiedLinkError in whisper.cpp/
# llama.cpp Android integrations that leave BUILD_SHARED_LIBS at ggml's own default (ON).
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)

include(FetchContent)
FetchContent_Declare(ggml SOURCE_DIR ${WHISPER_SRC_DIR}/ggml)
FetchContent_MakeAvailable(ggml)

find_library(LOG_LIB log)
find_library(ANDROID_LIB android)

add_library(
    whisperengine
    SHARED
    jni_bridge.cpp
    ${WHISPER_SRC_DIR}/src/whisper.cpp
)

target_include_directories(
    whisperengine PRIVATE
    ${WHISPER_SRC_DIR}/include
    ${WHISPER_SRC_DIR}/src
    ${WHISPER_SRC_DIR}/ggml/include
)

# Upstream's own CMakeLists.txt injects this via target_compile_definitions() on its "whisper"
# target; since we compile src/whisper.cpp directly rather than using that build file, we need
# to define it ourselves. Keep this in sync with the pinned tag above.
target_compile_definitions(whisperengine PRIVATE WHISPER_VERSION="1.9.4")

# No explicit -march= flag: with minSdk 32, effectively all real devices are arm64-v8a
# baseline AArch64, so we skip the official example's 3-way ABI-variant build (fp16/dotprod
# fast paths with runtime CPU-feature-detection fallback) in favor of zero SIGILL risk on
# oddball chips. Revisit only if profiling shows tiny-model inference is too slow.
if (NOT CMAKE_BUILD_TYPE STREQUAL "Debug")
    target_compile_options(whisperengine PRIVATE
        -O3 -fvisibility=hidden -fvisibility-inlines-hidden
        -ffunction-sections -fdata-sections)
    target_link_options(whisperengine PRIVATE -Wl,--gc-sections)
endif()

target_link_libraries(whisperengine PRIVATE ggml ${LOG_LIB} ${ANDROID_LIB})
